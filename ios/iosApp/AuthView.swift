import Shared
import SwiftUI

struct AuthView: View {
    @EnvironmentObject private var model: AppModel
    @State private var creating = true
    @State private var name = ""
    @State private var email = ""
    @State private var password = ""
    @State private var message: String?
    @State private var busy = false

    var body: some View {
        NavigationStack {
            Form {
                Section(creating ? "Crie sua conta para começar" : "Entre na sua conta") {
                    if creating {
                        TextField("Nome", text: $name).textContentType(.name)
                    }
                    TextField("E-mail", text: $email)
                        .textContentType(.emailAddress)
                        .keyboardType(.emailAddress)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    SecureField("Senha (8+ caracteres)", text: $password)
                        .textContentType(.password)
                }
                if !model.auth.configured {
                    Text("O Firebase ainda não foi configurado: adicione o GoogleService-Info.plist (veja o README).")
                        .foregroundStyle(.red)
                }
                if let message {
                    Text(message).foregroundStyle(.red)
                }
                Section {
                    Button(busy ? "Aguarde…" : creating ? "Criar conta" : "Entrar") { Task { await submit() } }
                        .disabled(busy)
                    Button(creating ? "Já tenho conta" : "Criar uma conta") {
                        creating.toggle()
                        message = nil
                    }
                    if !creating {
                        Button("Esqueci a senha") {
                            Task {
                                let failure = try? await model.auth.forgotPassword(email: email)
                                message = failure ?? "Se a conta existir, o link chega por e-mail."
                            }
                        }
                    }
                }
            }
            .navigationTitle("Frase do Dia")
        }
    }

    private func submit() async {
        busy = true
        defer { busy = false }
        message = nil
        let result = creating
            ? try? await model.auth.register(name: name, email: email, password: password)
            : try? await model.auth.login(email: email, password: password)
        message = result?.error
        if let user = result?.user { model.user = user }
    }
}
