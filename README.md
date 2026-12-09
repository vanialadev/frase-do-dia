# Frase do Dia

App em Kotlin Multiplatform: lógica compartilhada, telas nativas, back-end em Node e Firebase para login e avisos.

| Pasta | Conteúdo |
|---|---|
| `shared/` | Modelos, regras e chamadas ao back-end (Kotlin) |
| `android/` | Telas em Jetpack Compose |
| `ios/` | Telas em SwiftUI |
| `backend/` | API em Node (Fastify + Postgres) |

## Firebase (já criado)

Projeto `frase-do-dia-ed00c`, plano grátis. Login por e-mail/senha ativo (recuperação de senha inclusa).

- **Android:** `android/app/google-services.json` (fora do git). Para outra máquina: Console do Firebase > Configurações do projeto > app Android > baixar o arquivo.
- **iOS:** `ios/iosApp/GoogleService-Info.plist` (fora do git). Mesmo caminho no Console, no app Apple.
- **Back-end:** variáveis `FIREBASE_PROJECT_ID` e `FIREBASE_SERVICE_ACCOUNT` (conta de serviço em JSON numa linha). Estão no painel do Render. Nunca coloque essa chave no git: o repositório é público. A cópia local fica fora do projeto, em `~/secrets/`.
- **Avisos no iPhone:** ainda desligados. Exigem a conta paga da Apple e uma chave APNs em Firebase > Configurações > Cloud Messaging.

## Back-end no ar

`https://frase-do-dia-api.onrender.com` (Render, plano grátis, definido em `render.yaml`). A senha da página `/admin` está em `ADMIN_PASSWORD`, no painel do Render. O plano grátis dorme após um tempo parado, então os avisos podem atrasar.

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
- **Minhas frases:** o usuário escreve as próprias frases (até 10 no grátis, 500 no Premium, 280 caracteres cada), só ele vê, e escolhe se misturam com as do app ou se aparecem só as dele.
- **Sequência:** conta os dias seguidos em que a frase foi aberta, com recorde e marcos de 7, 30, 100 e 365 dias. Um dia perdido é perdoado 1 vez por mês no grátis e 2 no Premium. Às 20h, quem ainda não abriu recebe um aviso. Regra em `backend/src/streak.js`.
- **Cartão de imagem:** o botão de compartilhar gera uma imagem 1080×1920 ou 1080×1080 no próprio aparelho. Fundos grátis em gradiente; texturas extras no Premium.
- **Widget:** pequeno e médio, no Android e no iOS, mostrando a frase do momento (e a sequência no médio). Lê um resumo guardado no aparelho, sem internet. No iOS usa o App Group `group.app.phrases.daily`, que exige conta de desenvolvedor Apple.
- **Chaves de API do Google:** as chaves do app Android e iOS estão restritas ao pacote/bundle `app.phrases.daily`. A do Android aceita só o certificado de debug: ao publicar, adicione o SHA-1 do certificado de release (e o do Play App Signing) em Google Cloud > Credentials.

## Antes de publicar

- AdMob: os apps Frase do Dia (Android e iOS) e os banners já existem na sua conta e estão ligados ao release (debug usa IDs de teste). Falta completar o perfil de pagamento, vincular as lojas quando o app for publicado e configurar a mensagem de consentimento em Privacidade e mensagens. Novos anúncios podem levar até 1 hora para aparecer.
- iOS: criar os produtos de assinatura no App Store Connect (a lista `SKAdNetworkItems` do Google já está no `Info.plist`; revisar de tempos em tempos).
- Android: criar os produtos de assinatura no Google Play e a conta de serviço (`GOOGLE_SERVICE_ACCOUNT`) para validar compras.
- Conferir a política de privacidade (`/privacidade`), o identificador final do app (`app.phrases.daily`) e o ícone.
- O Postgres grátis do Render expira em cerca de 30 dias: migrar para outro banco ou plano pago.
- Android já usa target SDK 36. Conferir o Xcode exigido pela App Store na hora de publicar.
