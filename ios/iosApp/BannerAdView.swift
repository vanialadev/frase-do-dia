import GoogleMobileAds
import SwiftUI

struct BannerAdView: UIViewRepresentable {
    // ID de TESTE do AdMob. Antes de publicar, troque pelo seu (e o app ID no Info.plist).
    private let unitID = "ca-app-pub-3940256099942544/2934735716"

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
