import Shared
import StoreKit

/// Um plano como a App Store oferece para esta pessoa.
struct Offer: Identifiable {
    let product: Product
    let name: String
    let price: String
    let trial: String?
    var id: String { product.id }
}

@MainActor
enum Store {
    static func offers() async -> [Offer] {
        let ids = Plans.shared.all.map(\.id)
        guard let products = try? await Product.products(for: ids) else { return [] }
        var result: [Offer] = []
        for plan in Plans.shared.all {
            guard let product = products.first(where: { $0.id == plan.id }),
                  let subscription = product.subscription else { continue }
            var trial: String?
            // Cada pessoa tem direito a um teste grátis só.
            if let intro = subscription.introductoryOffer, intro.paymentMode == .freeTrial,
               await subscription.isEligibleForIntroOffer {
                trial = describe(intro.period)
            }
            let price = "\(product.displayPrice) por \(describe(subscription.subscriptionPeriod))"
            result.append(Offer(product: product, name: plan.name, price: price, trial: trial))
        }
        return result
    }

    /// Devolve a mensagem de erro, ou nil se deu certo ou a pessoa desistiu.
    static func buy(_ offer: Offer, model: AppModel) async -> String? {
        do {
            guard case .success(let verification) = try await offer.product.purchase() else { return nil }
            return await send(verification, model: model)
        } catch {
            return "A compra não foi concluída."
        }
    }

    /// Reenvia as assinaturas ativas ao servidor: renova a validade e serve para "Restaurar compras".
    @discardableResult
    static func restore(model: AppModel) async -> Int {
        var count = 0
        for await verification in Transaction.currentEntitlements {
            _ = await send(verification, model: model)
            count += 1
        }
        return count
    }

    /// Renovações e compras aprovadas depois chegam por aqui.
    static func listen(model: AppModel) async {
        for await verification in Transaction.updates {
            _ = await send(verification, model: model)
        }
    }

    private static func send(_ verification: VerificationResult<Transaction>, model: AppModel) async -> String? {
        guard case .verified(let transaction) = verification else { return "Compra não verificada." }
        // Quem decide se é Premium é o servidor, conferindo a assinatura da Apple.
        if let failure = try? await model.quotes.activateApple(transaction: verification.jwsRepresentation) {
            return failure
        }
        await transaction.finish()
        await model.refresh()
        return nil
    }

    private static func describe(_ period: Product.SubscriptionPeriod) -> String {
        var value = period.value
        var unit = period.unit
        // A loja informa uma semana como 7 dias.
        if unit == .day && value % 7 == 0 { (unit, value) = (.week, value / 7) }
        let names: (String, String)
        switch unit {
        case .day: names = ("dia", "dias")
        case .week: names = ("semana", "semanas")
        case .month: names = ("mês", "meses")
        default: names = ("ano", "anos")
        }
        return "\(value) \(value == 1 ? names.0 : names.1)"
    }
}
