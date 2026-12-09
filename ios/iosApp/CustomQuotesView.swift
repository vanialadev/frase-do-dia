import SwiftUI
import Shared

/// "Minhas frases": escrever, editar e apagar as frases próprias e escolher como entram na rotação.
struct CustomQuotesView: View {
    let preferences: Preferences
    @EnvironmentObject private var model: AppModel
    @State private var data: CustomQuotes?
    @State private var text = ""
    @State private var category = "MOTIVACAO"
    @State private var editing: CustomQuote?
    @State private var message: String?

    private var mode: String { model.home?.preferences.customMode ?? preferences.customMode }
    private var maxLength: Int { Int(data?.maxLength ?? 280) }
    private var atLimit: Bool {
        guard let data, editing == nil else { return false }
        return data.items.count >= Int(data.limit)
    }

    var body: some View {
        Form {
            Section("Como aparecem") {
                Picker("Como aparecem", selection: Binding(get: { mode }, set: { setMode($0) })) {
                    Text("Misturadas").tag(CustomMode.shared.MIXED)
                    Text("Só as minhas").tag(CustomMode.shared.ONLY_MINE)
                }
                .pickerStyle(.segmented)
            }
            Section(data.map { "\($0.items.count) de \($0.limit) frases" } ?? "Minhas frases") {
                if atLimit && data?.premium == false {
                    Text("Você chegou ao limite grátis. O Premium libera muito mais.")
                    NavigationLink("Conhecer o Premium") { PremiumView() }
                } else {
                    TextField(editing == nil ? "Nova frase" : "Editando a frase", text: $text, axis: .vertical)
                        .lineLimit(2...6)
                        .onChange(of: text) { _, value in if value.count > maxLength { text = String(value.prefix(maxLength)) } }
                    Text("\(text.count)/\(maxLength)").font(.caption).foregroundStyle(.secondary)
                    Picker("Categoria (só um rótulo)", selection: $category) {
                        ForEach(preferences.options.filter { !$0.locked }, id: \.id) { Text($0.name).tag($0.id) }
                    }
                    Button(editing == nil ? "Adicionar" : "Salvar") { Task { await submit() } }
                    if editing != nil { Button("Cancelar") { editing = nil; text = "" } }
                }
                if let message { Text(message).foregroundStyle(.red) }
            }
            Section {
                ForEach(data?.items ?? [], id: \.id) { item in
                    VStack(alignment: .leading, spacing: 6) {
                        Text(preferences.categoryName(id: item.category)).font(.caption).foregroundStyle(.secondary)
                        Text(item.text)
                        HStack {
                            Button("Editar") { editing = item; text = item.text; category = item.category }
                            Spacer()
                            Button("Excluir", role: .destructive) { Task { await remove(item) } }
                        }
                        .buttonStyle(.borderless)
                    }
                }
            }
        }
        .navigationTitle("Minhas frases")
        .task { await reload() }
    }

    private func reload() async {
        guard let result = try? await model.quotes.loadCustom() else { return }
        if let custom = result.custom { data = custom }
        message = result.error
    }

    private func setMode(_ value: String) {
        Task {
            message = try? await model.quotes.saveCustomMode(preferences: model.home?.preferences ?? preferences, mode: value)
            if message == nil { await model.refresh() }
        }
    }

    private func submit() async {
        let failure: String?
        if let editing {
            failure = try? await model.quotes.updateCustom(id: editing.id, text: text, category: category, maxLength: Int32(maxLength))
        } else {
            failure = try? await model.quotes.addCustom(text: text, category: category, maxLength: Int32(maxLength))
        }
        message = failure
        guard failure == nil else { return }
        text = ""
        editing = nil
        await reload()
        await model.refresh()
    }

    private func remove(_ item: CustomQuote) async {
        message = try? await model.quotes.deleteCustom(id: item.id)
        guard message == nil else { return }
        if editing?.id == item.id { editing = nil; text = "" }
        await reload()
        await model.refresh()
    }
}
