# J.A.R.V.I.S. Android (Esqueleto Mínimo)

Esqueleto mínimo em Kotlin + Jetpack Compose pronto para compilar na nuvem via **GitHub Actions** e gerar o `app-debug.apk`.

## Estrutura
- `app/src/main/java/com/seuprojeto/jarvis/MainActivity.kt` — Tela principal simples com botão de envio para testar a API do Gemini.
- `app/src/main/java/com/seuprojeto/jarvis/agent/jarvis_voice/JarvisAiClient.kt` — Cliente HTTP nativo para a API do Gemini.
- `app/src/main/AndroidManifest.xml` — Permissões (`INTERNET`, `RECORD_AUDIO`) e configuração da Activity.
- `app/build.gradle.kts` — Configuração do app com Compose e `BuildConfig.GEMINI_API_KEY`.
- `.github/workflows/build-apk.yml` — Workflow automático para gerar o APK no GitHub Actions.

## Como gerar o APK no GitHub
1. Crie um repositório no GitHub e suba todos os arquivos deste projeto (mantendo a estrutura de pastas).
2. Vá em **Settings > Secrets and variables > Actions > New repository secret**.
3. Crie o secret **`GEMINI_API_KEY`** com a sua chave do Google AI Studio.
4. Vá na aba **Actions**, selecione **Build JARVIS Debug APK** e clique em **Run workflow**.
5. Quando ficar verde, baixe o artifact **`jarvis-debug-apk`** (`app-debug.apk`).
