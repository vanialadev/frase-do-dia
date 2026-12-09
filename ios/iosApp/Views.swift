import Shared
import SwiftUI

struct RootView: View {
    @EnvironmentObject private var model: AppModel
    @Environment(\.scenePhase) private var scenePhase

    var body: some View {
        Group {
            if model.user == nil {
                AuthView()
            } else if let home = model.home {
                if home.preferences.configured {
                    MainTabs(home: home)
                } else {
                    withBanner { NavigationStack { SetupView(preferences: home.preferences) } }
                }
            } else if let error = model.error {
                VStack(spacing: 16) {
                    Text(error).multilineTextAlignment(.center)
                    Button("Tentar de novo") { Task { await model.refresh() } }
                    Button("Sair") { model.signOut() }
                }
                .padding(32)
            } else {
                ProgressView()
            }
        }
        .task(id: model.user?.email) {
            await model.refresh()
            if model.user != nil { await Store.restore(model: model) }
        }
        .task { await Store.listen(model: model) }
        // Ao voltar para o app: o dia pode ter virado e o plano de avisos precisa avançar.
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { Task { await model.refresh() } }
        }
        .alert(model.notice ?? "", isPresented: Binding(get: { model.notice != nil }, set: { if !$0 { model.notice = nil } })) {
            Button("OK", role: .cancel) {}
        }
    }

    private func withBanner(@ViewBuilder content: () -> some View) -> some View {
        VStack(spacing: 0) {
            content().frame(maxHeight: .infinity)
            if !model.premium { BannerAdView().frame(width: 320, height: 50) }
        }
    }
}

struct MainTabs: View {
    let home: Home
    @EnvironmentObject private var model: AppModel

    var body: some View {
        TabView {
            tab("Hoje", icon: "sun.max") { TodayView(home: home) }
            tab("Favoritos", icon: "heart") { FavoritesView(home: home) }
            tab("Ajustes", icon: "gearshape") { SettingsView(home: home) }
        }
    }

    private func tab(_ title: String, icon: String, @ViewBuilder content: () -> some View) -> some View {
        VStack(spacing: 0) {
            NavigationStack { content() }.frame(maxHeight: .infinity)
            if !model.premium { BannerAdView().frame(width: 320, height: 50) }
        }
        .tabItem { Label(title, systemImage: icon) }
    }
}

struct TodayView: View {
    let home: Home

    var body: some View {
        let today = Today.companion.of(plan: home.plan, moment: Moment.companion.now())
        ScrollView {
            VStack(spacing: 12) {
                if let streak = home.streak, streak.current > 0 { StreakCard(streak: streak) }
                ForEach(today.messages, id: \.time) { message in
                    QuoteCard(home: home, quote: message.quote, time: message.time)
                }
                if let next = today.nextTime {
                    Text("A próxima chega às \(next).").foregroundStyle(.secondary)
                }
            }
            .padding(16)
        }
        .navigationTitle("Frase do Dia")
    }
}

private struct StreakCard: View {
    let streak: Streak

    var body: some View {
        let days = streak.current == 1 ? "1 dia" : "\(streak.current) dias"
        VStack(alignment: .leading, spacing: 6) {
            Text("Sequência: \(days)").font(.headline)
            if streak.celebrating { Text("Parabéns! Você chegou a \(days) seguidos.") }
            Text("Recorde: \(streak.best) · Perdões neste mês: \(streak.forgivesLeft)")
                .font(.caption).foregroundStyle(.secondary)
            if streak.forgiven { Text("Um perdão do mês salvou a sua sequência.").font(.caption).foregroundStyle(.secondary) }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
    }
}

struct FavoritesView: View {
    let home: Home

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                if home.favorites.isEmpty {
                    Text("Toque no coração para guardar uma frase aqui.")
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(32)
                }
                ForEach(home.favorites, id: \.id) { QuoteCard(home: home, quote: $0, time: nil) }
            }
            .padding(16)
        }
        .navigationTitle("Favoritos")
    }
}

private struct QuoteCard: View {
    let home: Home
    let quote: Quote
    let time: String?
    @EnvironmentObject private var model: AppModel
    @State private var sharing = false

    var body: some View {
        let favorite = home.favorites.contains { $0.id == quote.id }
        let category = home.preferences.categoryName(id: quote.category)
        VStack(alignment: .leading, spacing: 14) {
            Text([time, category].compactMap { $0 }.joined(separator: " · "))
                .font(.caption)
                .foregroundStyle(.secondary)
            Text(quote.text).font(.title2)
            HStack(spacing: 24) {
                Spacer()
                // Frase própria não vai para os favoritos: ela já é sua.
                if !quote.custom {
                    Button { Task { await model.toggle(quote) } } label: {
                        Image(systemName: favorite ? "heart.fill" : "heart")
                    }
                    .accessibilityLabel(favorite ? "Remover dos favoritos" : "Favoritar")
                }
                Button { sharing = true } label: {
                    Image(systemName: "square.and.arrow.up")
                }
                .accessibilityLabel("Compartilhar")
            }
            .font(.title3)
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
        .sheet(isPresented: $sharing) { ShareSheet(quote: quote, home: home) }
    }
}

struct SettingsView: View {
    let home: Home
    @EnvironmentObject private var model: AppModel
    @State private var confirming = false
    @AppStorage("theme") private var theme = "system"

    var body: some View {
        Form {
            Section {
                LabeledContent("Nome", value: model.user?.name ?? "")
                LabeledContent("E-mail", value: model.user?.email ?? "")
                LabeledContent("Plano", value: model.premium ? "Premium" : "Grátis")
            }
            Section("Tema") {
                Picker("Tema", selection: $theme) {
                    Text("Automático").tag("system")
                    Text("Claro").tag("light")
                    Text("Escuro").tag("dark")
                }
                .pickerStyle(.segmented)
            }
            Section {
                NavigationLink(model.premium ? "Minha assinatura" : "Conhecer o Premium") { PremiumView() }
                NavigationLink("Mensagens e horários") { SetupView(preferences: home.preferences) }
                NavigationLink("Minhas frases") { CustomQuotesView(preferences: home.preferences) }
                if let url = URL(string: model.quotes.privacyUrl) { Link("Política de privacidade", destination: url) }
            }
            Section {
                Button("Sair") { model.signOut() }
                Button("Excluir conta", role: .destructive) { confirming = true }
            }
        }
        .navigationTitle("Ajustes")
        .confirmationDialog("Excluir conta?", isPresented: $confirming, titleVisibility: .visible) {
            Button("Excluir", role: .destructive) { Task { await model.deleteAccount() } }
        } message: {
            Text("Tudo é apagado e não dá para desfazer. A assinatura precisa ser cancelada na App Store.")
        }
    }
}
