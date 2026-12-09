import SwiftUI
import WidgetKit

/// O resumo que o app grava no App Group. É o mesmo formato escrito por WidgetStore.swift no app.
struct WidgetSnapshot: Codable {
    struct Item: Codable { let date: String; let time: String; let text: String; let category: String }
    let items: [Item]
    let streak: Int
    let premium: Bool
    let theme: String
}

private let groupId = "group.app.phrases.daily"

struct PhraseEntry: TimelineEntry {
    let date: Date
    let item: WidgetSnapshot.Item?
    let streak: Int
    let premium: Bool
    let theme: String
}

struct PhraseProvider: TimelineProvider {
    private func load() -> WidgetSnapshot? {
        guard let data = UserDefaults(suiteName: groupId)?.data(forKey: "snapshot") else { return nil }
        return try? JSONDecoder().decode(WidgetSnapshot.self, from: data)
    }

    private static let parser: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "yyyy-MM-dd HH:mm"
        f.locale = Locale(identifier: "en_US_POSIX")
        return f
    }()

    func placeholder(in context: Context) -> PhraseEntry {
        PhraseEntry(date: .now, item: .init(date: "", time: "", text: "Um passo de cada vez.", category: "Reflexão"), streak: 3, premium: false, theme: "system")
    }

    func getSnapshot(in context: Context, completion: @escaping (PhraseEntry) -> Void) {
        completion(timeline().entries.first ?? placeholder(in: context))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<PhraseEntry>) -> Void) {
        completion(timeline())
    }

    /// Uma entrada por frase do dia: a troca acontece no horário dela, sem abrir o app.
    private func timeline() -> Timeline<PhraseEntry> {
        let now = Date()
        guard let snapshot = load() else {
            return Timeline(entries: [PhraseEntry(date: now, item: nil, streak: 0, premium: false, theme: "system")], policy: .after(now.addingTimeInterval(3600)))
        }
        let today = Self.parser.string(from: now).prefix(10)
        let timed = snapshot.items.compactMap { item -> (Date, WidgetSnapshot.Item)? in
            Self.parser.date(from: "\(item.date) \(item.time)").map { ($0, item) }
        }.sorted { $0.0 < $1.0 }
        let todays = timed.filter { $0.1.date == today }
        let current = todays.last { $0.0 <= now }?.1 ?? todays.first?.1
        var entries = [PhraseEntry(date: now, item: current, streak: snapshot.streak, premium: snapshot.premium, theme: snapshot.theme)]
        for (when, item) in timed where when > now {
            entries.append(PhraseEntry(date: when, item: item, streak: snapshot.streak, premium: snapshot.premium, theme: snapshot.theme))
        }
        return Timeline(entries: entries, policy: .atEnd)
    }
}

struct PhraseWidgetView: View {
    let entry: PhraseEntry
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var systemScheme

    private var dark: Bool {
        switch entry.theme {
        case "dark": true
        case "light": false
        default: systemScheme == .dark
        }
    }

    var body: some View {
        let ink: Color = (entry.premium || dark) ? .white : Color(red: 0.13, green: 0.13, blue: 0.13)
        VStack(alignment: .leading, spacing: 6) {
            Text(entry.item?.category ?? "Frase do Dia").font(.caption2).opacity(0.8)
            Text(entry.item?.text ?? "Abra o app para carregar a frase de hoje.")
                .font(.system(size: family == .systemSmall ? 15 : 18, weight: .bold, design: .serif))
                .minimumScaleFactor(0.6)
            Spacer(minLength: 0)
            if family == .systemMedium && entry.streak > 0 {
                Text("Sequência: \(entry.streak == 1 ? "1 dia" : "\(entry.streak) dias")").font(.caption)
            }
        }
        .foregroundStyle(ink)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        .containerBackground(for: .widget) {
            if entry.premium {
                LinearGradient(colors: [Color(red: 0.51, green: 0.30, blue: 0.61), Color(red: 0.82, green: 0.31, blue: 0.84)], startPoint: .top, endPoint: .bottom)
            } else if dark {
                Color(red: 0.13, green: 0.15, blue: 0.16)
            } else {
                Color(red: 0.97, green: 0.95, blue: 0.91)
            }
        }
        // Toque abre o app (a tela "Hoje" é a primeira).
        .widgetURL(URL(string: "frasedodia://hoje"))
    }
}

@main
struct PhraseWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "PhraseWidget", provider: PhraseProvider()) { entry in
            PhraseWidgetView(entry: entry)
        }
        .configurationDisplayName("Frase do Dia")
        .description("A frase do momento na tela inicial.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}
