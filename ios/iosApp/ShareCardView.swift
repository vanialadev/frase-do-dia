import SwiftUI
import Shared

enum CardFormat: String, CaseIterable, Identifiable {
    case stories = "Stories (1080×1920)"
    case feed = "Feed (1080×1080)"
    var id: String { rawValue }
    var size: CGSize { self == .stories ? CGSize(width: 1080, height: 1920) : CGSize(width: 1080, height: 1080) }
}

/// Fundos do cartão: os grátis são gradientes dos temas; os do Premium são texturas desenhadas no próprio app.
enum CardBackground: String, CaseIterable, Identifiable {
    case dawn = "Amanhecer", ocean = "Oceano", night = "Noite", bubbles = "Bolhas", lines = "Linhas", grid = "Grade"
    var id: String { rawValue }
    var premium: Bool { [.bubbles, .lines, .grid].contains(self) }
    var colors: [Color] {
        switch self {
        case .dawn: [Color(red: 1, green: 0.72, blue: 0.37), Color(red: 0.93, green: 0.56, blue: 0.01)]
        case .ocean: [Color(red: 0.13, green: 0.58, blue: 0.69), Color(red: 0.43, green: 0.84, blue: 0.93)]
        case .night: [Color(red: 0.14, green: 0.15, blue: 0.15), Color(red: 0.25, green: 0.26, blue: 0.27)]
        case .bubbles: [Color(red: 0.51, green: 0.30, blue: 0.61), Color(red: 0.82, green: 0.31, blue: 0.84)]
        case .lines: [Color(red: 0.06, green: 0.13, blue: 0.15), Color(red: 0.17, green: 0.33, blue: 0.39)]
        case .grid: [Color(red: 0.07, green: 0.31, blue: 0.37), Color(red: 0.44, green: 0.70, blue: 0.50)]
        }
    }
}

/// A imagem em si. O texto encolhe até caber, sem nunca ser cortado.
struct ShareCardView: View {
    let quote: String
    let category: String
    let format: CardFormat
    let background: CardBackground

    var body: some View {
        let size = format.size
        ZStack {
            LinearGradient(colors: background.colors, startPoint: .top, endPoint: .bottom)
            texture(size: size)
            VStack {
                Text(category.uppercased()).font(.system(size: 38)).opacity(0.85)
                Spacer()
                Text("“\(quote.trimmingCharacters(in: .whitespacesAndNewlines))”")
                    .font(.system(size: 110, weight: .bold, design: .serif))
                    .multilineTextAlignment(.center)
                    .minimumScaleFactor(0.36)
                    .shadow(color: .black.opacity(0.4), radius: 4, y: 3)
                    .frame(width: size.width * 0.8, height: size.height * 0.6)
                Spacer()
                Text("Frase do Dia").font(.system(size: 34)).opacity(0.7)
            }
            .foregroundStyle(.white)
            .padding(.vertical, size.height * 0.06)
        }
        .frame(width: size.width, height: size.height)
    }

    @ViewBuilder
    private func texture(size: CGSize) -> some View {
        switch background {
        case .bubbles:
            Canvas { context, _ in
                for i in 0..<14 {
                    let r = CGFloat(80 + (i % 5) * 60)
                    let x = CGFloat(i * 197 % Int(size.width)), y = CGFloat(i * 331 % Int(size.height))
                    context.stroke(Path(ellipseIn: CGRect(x: x - r, y: y - r, width: 2 * r, height: 2 * r)), with: .color(.white.opacity(0.13)), lineWidth: 6)
                }
            }
        case .lines:
            Canvas { context, _ in
                var x = -size.height
                while x < size.width {
                    var p = Path(); p.move(to: CGPoint(x: x, y: size.height)); p.addLine(to: CGPoint(x: x + size.height, y: 0))
                    context.stroke(p, with: .color(.white.opacity(0.13)), lineWidth: 6)
                    x += 90
                }
            }
        case .grid:
            Canvas { context, _ in
                var x: CGFloat = 0
                while x < size.width { var p = Path(); p.move(to: CGPoint(x: x, y: 0)); p.addLine(to: CGPoint(x: x, y: size.height)); context.stroke(p, with: .color(.white.opacity(0.13)), lineWidth: 6); x += 120 }
                var y: CGFloat = 0
                while y < size.height { var p = Path(); p.move(to: CGPoint(x: 0, y: y)); p.addLine(to: CGPoint(x: size.width, y: y)); context.stroke(p, with: .color(.white.opacity(0.13)), lineWidth: 6); y += 120 }
            }
        default:
            EmptyView()
        }
    }
}

/// Escolhe formato e fundo, mostra uma prévia e abre o menu de compartilhar. Tudo é montado no aparelho.
struct ShareSheet: View {
    let quote: Quote
    let home: Home
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var format = CardFormat.stories
    @State private var background = CardBackground.dawn

    var body: some View {
        NavigationStack {
            Form {
                Picker("Formato", selection: $format) {
                    ForEach(CardFormat.allCases) { Text($0.rawValue).tag($0) }
                }
                Picker("Fundo", selection: $background) {
                    ForEach(CardBackground.allCases) { item in
                        let locked = item.premium && !model.premium
                        Text(locked ? "\(item.rawValue) (Premium)" : item.rawValue).tag(item).disabled(locked)
                    }
                }
                Section {
                    ShareCardView(quote: quote.text, category: home.preferences.categoryName(id: quote.category), format: format, background: background)
                        .scaleEffect(0.28, anchor: .topLeading)
                        .frame(width: format.size.width * 0.28, height: format.size.height * 0.28, alignment: .topLeading)
                        .frame(maxWidth: .infinity)
                }
                Section {
                    if let image = render() {
                        ShareLink(item: image, preview: SharePreview("Frase do Dia", image: image)) { Label("Compartilhar imagem", systemImage: "square.and.arrow.up") }
                    }
                    ShareLink(item: model.quotes.shareText(quote: quote)) { Label("Só texto", systemImage: "text.quote") }
                }
            }
            .navigationTitle("Compartilhar")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Fechar") { dismiss() } } }
        }
        .presentationDetents([.large])
    }

    @MainActor
    private func render() -> Image? {
        let renderer = ImageRenderer(content: ShareCardView(
            quote: quote.text, category: home.preferences.categoryName(id: quote.category), format: format, background: background,
        ))
        renderer.scale = 1
        return renderer.uiImage.map { Image(uiImage: $0) }
    }
}
