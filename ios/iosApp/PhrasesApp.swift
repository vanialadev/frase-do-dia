import AppTrackingTransparency
import GoogleMobileAds
import Shared
import SwiftUI
import UserMessagingPlatform

@main
struct PhrasesApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @StateObject private var model = AppModel()
    @AppStorage("theme") private var theme = "system"
    @State private var adsStarted = false

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(model)
                .preferredColorScheme(theme == "light" ? .light : theme == "dark" ? .dark : nil)
                .task { await requestAdConsent() }
        }
    }

    /// Consentimento (LGPD/GDPR) e, no iOS, a permissão de rastreamento, antes de iniciar os anúncios.
    @MainActor
    private func requestAdConsent() async {
        do {
            try await UMPConsentInformation.sharedInstance.requestConsentInfoUpdate(with: UMPRequestParameters())
            try await UMPConsentForm.loadAndPresentIfRequired(from: nil)
        } catch {
            // Sem rede ou sem formulário: segue com o que já foi decidido antes.
        }
        if UMPConsentInformation.sharedInstance.canRequestAds, !adsStarted {
            adsStarted = true
            _ = await ATTrackingManager.requestTrackingAuthorization()
            MobileAds.shared.start(completionHandler: nil)
        }
    }
}
