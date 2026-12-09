import FirebaseCore
import FirebaseMessaging
import Shared
import UIKit
import UserNotifications

/// Avisos pelo Firebase Cloud Messaging: o servidor envia no horário escolhido.
@MainActor
enum Push {
    private static let key = "pushToken"

    static func askPermission() async {
        let granted = (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])) ?? false
        if granted { UIApplication.shared.registerForRemoteNotifications() }
    }

    /// Diz ao servidor qual aparelho recebe os avisos (e o fuso horário dele).
    static func register(quotes: QuotesRepository) async {
        guard FirebaseApp.app() != nil, let token = try? await Messaging.messaging().token() else { return }
        if (try? await quotes.registerDevice(token: token, platform: "IOS")) == nil {
            UserDefaults.standard.set(token, forKey: key)
        }
    }

    /// Ao sair da conta: este aparelho para de receber os avisos dela.
    static func unregister(quotes: QuotesRepository) async {
        guard let token = UserDefaults.standard.string(forKey: key) else { return }
        _ = try? await quotes.unregisterDevice(token: token)
        UserDefaults.standard.removeObject(forKey: key)
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        // Sem o GoogleService-Info.plist o app abre, mas mostra o aviso de configuração.
        if Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil {
            FirebaseApp.configure()
        }
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    // Com o app aberto, o aviso também aparece.
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .sound]
    }
}
