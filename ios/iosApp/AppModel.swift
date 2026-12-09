import Foundation
import Shared

@MainActor
final class AppModel: ObservableObject {
    private static let baseUrl = Bundle.main.object(forInfoDictionaryKey: "API_URL") as? String ?? ""
    private let gateway = FirebaseAuthGateway()
    private lazy var api = Api(baseUrl: AppModel.baseUrl, tokens: gateway)
    lazy var auth = AuthRepository(gateway: gateway, api: api)
    lazy var quotes = QuotesRepository(api: api)

    @Published var user: User?
    @Published var home: Home?
    @Published var error: String?
    /// Aviso curto para mostrar num alerta.
    @Published var notice: String?

    init() {
        user = auth.currentUser()
        api.onSessionExpired = { [weak self] in
            Task { @MainActor in self?.clear() }
        }
    }

    var premium: Bool { home?.preferences.premium ?? false }

    func refresh() async {
        guard user != nil else { return }
        guard let result = try? await quotes.load() else { return }
        error = result.error
        if let loaded = result.home {
            home = loaded
            WidgetStore.save(home: loaded)
            if loaded.preferences.configured { await Push.register(quotes: quotes) }
        }
    }

    func toggle(_ quote: Quote) async {
        let favorite = !(home?.favorites.contains { $0.id == quote.id } ?? false)
        if let failure = try? await quotes.setFavorite(quote: quote, favorite: favorite) {
            notice = failure
        } else {
            await refresh()
        }
    }

    func signOut() {
        Task {
            // Para de receber os avisos desta conta neste aparelho antes de sair.
            await Push.unregister(quotes: quotes)
            auth.logout()
            clear()
        }
    }

    func deleteAccount() async {
        if let failure = try? await auth.deleteAccount() {
            notice = failure
        } else {
            clear()
        }
    }

    private func clear() {
        WidgetStore.clear()
        user = nil
        home = nil
    }
}
