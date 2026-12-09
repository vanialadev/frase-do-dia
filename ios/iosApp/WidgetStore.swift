import Foundation
import Shared
import WidgetKit

/// Grava o resumo que o widget lê, no App Group compartilhado com ele. O widget não chama a internet.
enum WidgetStore {
    private struct Snapshot: Codable {
        struct Item: Codable { let date: String; let time: String; let text: String; let category: String }
        let items: [Item]
        let streak: Int
        let premium: Bool
        let theme: String
    }

    private static let groupId = "group.app.phrases.daily"

    static func save(home: Home) {
        let items = home.plan.map {
            Snapshot.Item(date: $0.date, time: $0.time, text: $0.quote.text, category: home.preferences.categoryName(id: $0.quote.category))
        }
        let theme = UserDefaults.standard.string(forKey: "theme") ?? "system"
        let snapshot = Snapshot(items: items, streak: Int(home.streak?.current ?? 0), premium: home.preferences.premium, theme: theme)
        if let data = try? JSONEncoder().encode(snapshot) {
            UserDefaults(suiteName: groupId)?.set(data, forKey: "snapshot")
            WidgetCenter.shared.reloadAllTimelines()
        }
    }

    /// Ao sair da conta o widget esquece tudo.
    static func clear() {
        UserDefaults(suiteName: groupId)?.removeObject(forKey: "snapshot")
        WidgetCenter.shared.reloadAllTimelines()
    }
}
