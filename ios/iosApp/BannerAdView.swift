import GoogleMobileAds
import SwiftUI

struct BannerAdView: UIViewRepresentable {
    // Debug usa o ID de TESTE do Google; o release usa o ID real do AdMob (nunca clique nos próprios anúncios reais).
    #if DEBUG
    private let unitID = "ca-app-pub-3940256099942544/2934735716"
    #else
    private let unitID = "ca-app-pub-5596348008142385/7905336637"
    #endif

    func makeUIView(context: Context) -> BannerView {
        let banner = BannerView(adSize: AdSizeBanner)
        banner.adUnitID = unitID
        banner.rootViewController = UIApplication.shared.connectedScenes
            .compactMap { ($0 as? UIWindowScene)?.keyWindow?.rootViewController }
            .first
        banner.load(Request())
        return banner
    }

    func updateUIView(_ uiView: BannerView, context: Context) {}
}
