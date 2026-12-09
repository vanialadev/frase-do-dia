# Frase do Dia

App em Kotlin Multiplatform: lógica compartilhada, telas nativas, back-end em Node e Firebase para login e avisos.

| Pasta | Conteúdo |
|---|---|
| `shared/` | Modelos, regras e chamadas ao back-end (Kotlin) |
| `android/` | Telas em Jetpack Compose |
| `ios/` | Telas em SwiftUI |
| `backend/` | API em Node (Fastify + Postgres) |

## Firebase (você cria a conta depois)

O app compila sem o Firebase, mas ninguém consegue entrar até a configuração ser feita.

1. Crie um projeto em https://console.firebase.google.com.
2. **Authentication** > Método de login > ative **E-mail/senha**. A recuperação de senha já é do Firebase.
3. **Android:** registre o app `app.phrases.daily` e salve o `google-services.json` em `android/app/`.
4. **iOS:** registre o app `app.phrases.daily` e salve o `GoogleService-Info.plist` em `ios/iosApp/`. Em Cloud Messaging, envie a chave APNs (exige a conta paga da Apple) e ative a capacidade *Push Notifications* no Xcode.
5. **Back-end** (`backend/.env`):
   - `FIREBASE_PROJECT_ID`: ID do projeto. Valida o login.
   - `FIREBASE_SERVICE_ACCOUNT`: conta de serviço em JSON numa linha (Configurações do projeto > Contas de serviço). Envia os avisos.

## Rodar

- **Back-end:** `cd backend && npm run setup && npm run dev` (porta 3100) e `npm test`. A senha da página `/admin` fica no `.env`.
- **Android:** `./gradlew :app:installDebug` dentro de `android/`, com `adb reverse tcp:3100 tcp:3100`.
- **iOS:** abra `ios/iosApp.xcodeproj` no Xcode e rode o esquema `iosApp` (o Premium de teste usa `ios/Premium.storekit`).
- **Testes do código compartilhado:** `cd android && ./gradlew testDebugUnitTest`

## Como funciona

- **Login:** o app entra pelo Firebase e manda o ID token ao back-end, que confere a assinatura. O back-end não guarda senha.
- **Avisos:** o back-end checa a cada minuto quem tem mensagem no horário (no fuso do aparelho) e envia pelo Firebase Cloud Messaging. O servidor precisa ficar ligado: em hospedagem que dorme (como o plano grátis do Render) os avisos atrasam ou não saem.
- **Frases novas:** página `/admin` do back-end.
- **Premium:** sem anúncios, até 10 mensagens por dia, horários à escolha e temas exclusivos. Planos: `premium_monthly` (teste de 1 semana), `premium_semiannual` (2 semanas) e `premium_yearly` (1 mês). A Apple não aceita 15 dias.
- **Tema:** Automático, Claro ou Escuro, em Ajustes.

## Antes de publicar

- Trocar os IDs de teste do AdMob (`android/app/build.gradle.kts`, `ios/Info.plist`, `ios/iosApp/BannerAdView.swift`).
- Pedir consentimento de anúncios (UMP) e, no iOS, o App Tracking Transparency; adicionar `SKAdNetworkItems`.
- Conferir a política de privacidade (`/privacidade`), o identificador final do app (`app.phrases.daily`) e o ícone.
- Hospedar o back-end num servidor que não durma, com `NODE_ENV=production` e sem `ALLOW_TEST_PURCHASES`.
- Atualizar versões exigidas pelas lojas (target SDK no Android, Xcode no iOS).
