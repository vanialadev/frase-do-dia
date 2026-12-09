import Shared
import SwiftUI

/// "Quantas mensagens e quando": aparece no primeiro acesso e em Ajustes.
struct SetupView: View {
    let preferences: Preferences
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var perDay: Int
    @State private var periods: Set<String>
    @State private var categories: Set<String>
    @State private var custom: Bool
    @State private var times: [Date]
    @State private var message: String?
    @State private var showPremium = false

    private let periodNames = [("MORNING", "Manhã"), ("AFTERNOON", "Tarde"), ("NIGHT", "Noite")]

    init(preferences: Preferences) {
        self.preferences = preferences
        _perDay = State(initialValue: Int(preferences.perDay))
        _periods = State(initialValue: Set(preferences.periods))
        _categories = State(initialValue: Set(preferences.categories))
        _custom = State(initialValue: !preferences.times.isEmpty)
        // Um horário por mensagem; os que faltam começam de hora em hora a partir das 8h.
        let saved = preferences.times.compactMap { Self.formatter.date(from: $0) }
        let rest = (saved.count..<10).compactMap { Self.formatter.date(from: String(format: "%02d:00", 8 + $0)) }
        _times = State(initialValue: saved + rest)
    }

    private static let formatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "HH:mm"
        return formatter
    }()

    var body: some View {
        Form {
            Section("Quantas por dia?") {
                Stepper("\(perDay) por dia", value: $perDay, in: 1...Int(preferences.limit))
                if !preferences.premium {
                    Button("Grátis até \(preferences.limit). No Premium, até 10.") { showPremium = true }
                }
            }
            Section("Quando?") {
                ForEach(periodNames, id: \.0) { id, name in
                    check(name, on: periods.contains(id)) { periods.formSymmetricDifference([id]) }
                }
                Toggle(preferences.premium ? "Escolher horários" : "Escolher horários 🔒", isOn: Binding(
                    get: { custom },
                    set: { if preferences.premium { custom = $0 } else { showPremium = true } }
                ))
                if custom {
                    ForEach(0..<perDay, id: \.self) { index in
                        DatePicker("Mensagem \(index + 1)", selection: $times[index], displayedComponents: .hourAndMinute)
                    }
                }
            }
            Section("Sobre o quê? (nenhum marcado = todos)") {
                ForEach(preferences.options, id: \.id) { option in
                    check(option.locked ? "\(option.name) 🔒" : option.name, on: categories.contains(option.id)) {
                        if option.locked { showPremium = true } else { categories.formSymmetricDifference([option.id]) }
                    }
                }
            }
            if let message {
                Text(message).foregroundStyle(.red)
            }
            Button("Salvar") { Task { await save() } }
        }
        .navigationTitle("Suas mensagens")
        .sheet(isPresented: $showPremium) { NavigationStack { PremiumView() } }
    }

    private func check(_ title: String, on: Bool, toggle: @escaping () -> Void) -> some View {
        Button(action: toggle) {
            HStack {
                Text(title).foregroundStyle(.primary)
                Spacer()
                if on { Image(systemName: "checkmark") }
            }
        }
        .accessibilityAddTraits(on ? .isSelected : [])
    }

    private func save() async {
        let chosen = custom ? times.prefix(perDay).map { Self.formatter.string(from: $0) } : []
        message = try? await model.quotes.save(
            perDay: Int32(perDay), periods: Array(periods), times: chosen, categories: Array(categories), customMode: model.home?.preferences.customMode ?? CustomMode.shared.MIXED
        )
        guard message == nil else { return }
        await Push.askPermission()
        await model.refresh()
        dismiss()
    }
}
