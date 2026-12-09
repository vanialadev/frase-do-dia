import Shared
import StoreKit
import SwiftUI

struct PremiumView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.dismiss) private var dismiss
    @State private var offers: [Offer]?
    @State private var message: String?
    @State private var managing = false

    var body: some View {
        Form {
            Section {
                Label("Sem anúncios", systemImage: "checkmark.circle")
                Label("Até 10 mensagens por dia", systemImage: "checkmark.circle")
                Label("Você escolhe os horários", systemImage: "checkmark.circle")
                Label("Temas exclusivos", systemImage: "checkmark.circle")
            }
            if model.premium {
                Section("Sua assinatura está ativa") {
                    Button("Gerenciar assinatura") { managing = true }
                }
            } else {
                plans
            }
            if let message {
                Text(message).foregroundStyle(.red)
            }
            Section {
                if let url = URL(string: model.quotes.privacyUrl) { Link("Política de privacidade", destination: url) }
                Link("Termos de uso", destination: URL(string: "https://www.apple.com/legal/internet-services/itunes/dev/stdeula/")!)
                Button("Fechar") { dismiss() }
            }
        }
        .navigationTitle("Premium")
        .manageSubscriptionsSheet(isPresented: $managing)
        .task { offers = await Store.offers() }
    }

    @ViewBuilder
    private var plans: some View {
        Section {
            if let offers {
                if offers.isEmpty { Text("Os planos ainda não estão disponíveis neste aparelho.") }
                ForEach(offers) { offer in
                    Button {
                        Task { message = await Store.buy(offer, model: model) }
                    } label: {
                        VStack(alignment: .leading) {
                            Text(offer.name).font(.headline)
                            Text(offer.trial.map { "\($0) grátis, depois \(offer.price)" } ?? offer.price)
                                .font(.subheadline)
                        }
                    }
                }
            } else {
                ProgressView()
            }
        } footer: {
            Text("A assinatura renova sozinha até ser cancelada na App Store. Cancele antes do fim do teste para não ser cobrado.")
        }
        Section {
            Button("Restaurar compras") {
                Task {
                    if await Store.restore(model: model) == 0 { message = "Nenhuma assinatura encontrada nesta conta Apple." }
                }
            }
            #if DEBUG
            // Só existe na versão de desenvolvimento, e o servidor de produção recusa.
            Button("Simular assinatura (teste)") { Task { await simulate() } }
            #endif
        }
    }

    #if DEBUG
    private func simulate() async {
        let payload: [String: Any] = [
            "environment": "Xcode",
            "bundleId": "app.phrases.daily",
            "productId": "premium_monthly",
            "originalTransactionId": UUID().uuidString,
            "expiresDate": Int(Date().addingTimeInterval(7 * 86_400).timeIntervalSince1970 * 1000),
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: payload) else { return }
        let encoded = data.base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
        message = try? await model.quotes.activateApple(transaction: "e30.\(encoded).teste")
        if message == nil { await model.refresh() }
    }
    #endif
}
