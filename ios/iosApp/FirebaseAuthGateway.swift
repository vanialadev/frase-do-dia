import FirebaseAuth
import FirebaseCore
import Foundation
import Shared

/// Login, cadastro e recuperação de senha pelo Firebase Authentication.
final class FirebaseAuthGateway: NSObject, AuthGateway {
    /// O arquivo GoogleService-Info.plist vem do Console do Firebase (veja o README).
    let configured: Bool = FirebaseApp.app() != nil

    func currentUser() -> Shared.User? {
        guard configured, let user = Auth.auth().currentUser else { return nil }
        let email = user.email ?? ""
        let name = user.displayName.flatMap { $0.isEmpty ? nil : $0 } ?? String(email.split(separator: "@").first ?? "")
        return Shared.User(name: name, email: email)
    }

    func idToken(completionHandler: @escaping (String?, Error?) -> Void) {
        guard configured, let user = Auth.auth().currentUser else { return completionHandler(nil, nil) }
        user.getIDToken { token, _ in completionHandler(token, nil) }
    }

    func signUp(name: String, email: String, password: String, completionHandler: @escaping (Shared.AuthResult?, Error?) -> Void) {
        guard configured else { return completionHandler(Self.failure("O Firebase ainda não foi configurado neste app."), nil) }
        Task {
            do {
                let created = try await Auth.auth().createUser(withEmail: email, password: password)
                let change = created.user.createProfileChangeRequest()
                change.displayName = name
                try await change.commitChanges()
                // Renova o token para o servidor já receber o nome.
                _ = try await created.user.getIDTokenResult(forcingRefresh: true)
                completionHandler(Shared.AuthResult(user: Shared.User(name: name, email: email), error: nil), nil)
            } catch {
                completionHandler(Self.failure(Self.message(error)), nil)
            }
        }
    }

    func signIn(email: String, password: String, completionHandler: @escaping (Shared.AuthResult?, Error?) -> Void) {
        guard configured else { return completionHandler(Self.failure("O Firebase ainda não foi configurado neste app."), nil) }
        Task {
            do {
                _ = try await Auth.auth().signIn(withEmail: email, password: password)
                completionHandler(Shared.AuthResult(user: self.currentUser(), error: nil), nil)
            } catch {
                completionHandler(Self.failure(Self.message(error)), nil)
            }
        }
    }

    func sendPasswordReset(email: String, completionHandler: @escaping (String?, Error?) -> Void) {
        guard configured else { return completionHandler("O Firebase ainda não foi configurado neste app.", nil) }
        Task {
            do {
                try await Auth.auth().sendPasswordReset(withEmail: email)
                completionHandler(nil, nil)
            } catch {
                // Não revela se o e-mail tem conta.
                let code = AuthErrorCode(rawValue: (error as NSError).code)
                completionHandler(code == .userNotFound ? nil : Self.message(error), nil)
            }
        }
    }

    func deleteLogin(completionHandler: @escaping (String?, Error?) -> Void) {
        guard let user = Auth.auth().currentUser else { return completionHandler(nil, nil) }
        Task {
            do {
                try await user.delete()
                completionHandler(nil, nil)
            } catch {
                completionHandler(Self.message(error), nil)
            }
        }
    }

    func signOut() {
        if configured { try? Auth.auth().signOut() }
    }

    private static func failure(_ message: String) -> Shared.AuthResult { Shared.AuthResult(user: nil, error: message) }

    private static func message(_ error: Error) -> String {
        switch AuthErrorCode(rawValue: (error as NSError).code) {
        case .weakPassword: return "Escolha uma senha mais forte."
        case .emailAlreadyInUse: return "Já existe uma conta com esse e-mail."
        case .wrongPassword, .userNotFound, .invalidCredential, .invalidEmail: return "E-mail ou senha incorretos."
        case .requiresRecentLogin: return "Por segurança, saia, entre de novo e tente excluir a conta."
        case .tooManyRequests: return "Muitas tentativas. Espere um pouco."
        case .networkError: return "Sem conexão. Confira a internet e tente de novo."
        default: return "Algo deu errado. Tente de novo."
        }
    }
}
