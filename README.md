# LOOI Robot

Aplicativo Android do LOOI, um companheiro de tela cheia com rosto expressivo, conversa por voz/texto, câmera, memória, lembretes e integração com um PC na rede local. O repositório também contém o **LOOI PC Agent**, agente em Python que permite ao aplicativo ver a tela do computador somente com autorização e com bloqueio de janelas sensíveis.

Versão atual: **4.1** (`com.looi.app`, Android 8.0+ / API 26+).

## Recursos

- Rosto animado em tela cheia com emoções, olhar, gestos, tema sazonal e modo de economia de energia.
- Conversa por texto, fala e modo **Ao vivo** (Gemini Live), com wake word configurável e entrada por voz.
- **Palavra-chave LOOI**: escuta local com Vosk pt-BR (0 tokens), resposta por voz sem abrir o chat, conversa contínua de cerca de 8 segundos e barge-in manual pelo botão de voz. O reconhecimento do comando usa o serviço de voz do Android; nenhum áudio vai ao Gemini durante a espera.
- **Câmera**: acompanhamento de rosto, reconhecimento de pessoas, objetos, gestos, leitura de texto (OCR), QR Code e fotos com filtro.
- **Caixa**: Memórias, Pessoas, Diário e Música.
- **Relógio**: hora, agenda, lembretes únicos ou diários, adiamento, briefing da manhã e lembretes de bem-estar.
- **Jogos**, personalização de humor/personalidade e hub de configurações.
- **Computador**: pareamento por QR Code com o PC Agent, visualização da tela sob demanda ou em acompanhamento, status da janela ativa, controles de mídia, clipboard e abertura de links HTTPS.
- Notificações, atalho flutuante e tela sempre ligada opcionais.

## Requisitos

Para o aplicativo Android:

- JDK 17.
- Android SDK Platform 35 e Build Tools 35.0.0 (definidos em `app/build.gradle.kts`).
- Gradle Wrapper 8.7, incluído no repositório (`./gradlew`).

Para o PC Agent:

- Python 3.10 ou superior.
- Dependências de `pc-agent/requirements.txt`.
- Windows, Linux ou macOS. Alguns recursos dependem de ferramentas do sistema; veja [pc-agent/README.md](pc-agent/README.md).

No Termux/ARM64 é necessário um toolchain Android com JDK 17, SDK 35, Build Tools 35.0.0 e `aapt2` nativo da arquitetura. O Gradle Wrapper é o mesmo; ajuste o ambiente local conforme o seu toolchain.

## Como compilar o app

```bash
git clone https://github.com/Blackfml/Looi-Robot.git
cd Looi-Robot

# Testes unitários + APK debug
./gradlew --no-daemon testDebugUnitTest assembleDebug

# APK de release para distribuição interna
./gradlew --no-daemon assembleRelease
```

Artefatos gerados:

- Debug: `app/build/outputs/apk/debug/app-debug.apk`
- Release: `app/build/outputs/apk/release/app-release.apk`

O build `release` atual usa a configuração de assinatura de debug para builds internos de teste. Para publicar em uma loja, configure um keystore próprio em `app/build.gradle.kts` sem versionar a chave.

O SDK pode ser indicado por `ANDROID_HOME`/`ANDROID_SDK_ROOT` ou por `local.properties` (`sdk.dir=...`), que não é versionado.

## Testes

Testes unitários Android (JUnit):

```bash
./gradlew --no-daemon testDebugUnitTest
```

Testes do PC Agent (pytest):

```bash
python3 -m pytest -q pc-agent/tests
```

A CI em `.github/workflows/ci.yml` executa os testes Android com o Gradle Wrapper e a suíte do PC Agent em Python 3.12. Testes visuais, de câmera, microfone, alarmes e pareamento real precisam ser feitos em aparelho Android.

## Configuração da API Gemini

A chave da API é informada pelo usuário no onboarding ou nas configurações do app. Ela não fica no código-fonte, não é incluída em backups JSON e é armazenada localmente com `EncryptedSharedPreferences`. O app precisa de internet para os recursos de IA.

## PC Agent

O PC Agent é um servidor WebSocket+TLS local, com pareamento por QR Code, fingerprint de certificado e token. Ele não oferece shell, controle de mouse/teclado nem leitura de arquivos.

Início rápido:

```bash
cd pc-agent
python -m venv .venv
# Windows: .venv\Scripts\activate
# Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt
python main.py
```

No LOOI, abra **Config → Computador**, escaneie o QR Code exibido pelo agente e autorize a captura quando pedir. O QR contém o token de pareamento: não compartilhe sua imagem.

O agente aplica uma blacklist de privacidade antes de capturar (bancos, gerenciadores de senha, abas anônimas etc.), e janelas bloqueadas retornam `screen_blocked` sem screenshot. Detalhes de funcionamento, bandeja, atalhos, protocolo e limitações estão em [pc-agent/README.md](pc-agent/README.md).

## Privacidade e segurança

- O app usa `android:allowBackup="false"` e regras de extração que bloqueiam backup em nuvem.
- A exportação manual de backup não inclui a chave Gemini nem o token de pareamento do PC.
- Logs do app passam por redação de `api_key`, `token`, `authorization`/`Bearer` e parâmetros sensíveis de URL.
- O pareamento com o PC usa TLS com fingerprint SHA-256 pinado e token de 256 bits.
- O PC Agent captura imagens em memória, sem gravá-las em disco, e respeita a blacklist de privacidade configurada.
- Não exponha a porta do PC Agent (padrão `8765`) na internet; use apenas na rede local.

## Estrutura do repositório

```text
app/       Aplicativo Android (Kotlin, Jetpack Compose, Room, CameraX, ML Kit)
pc-agent/  Agente local para PC (Python, WebSocket+TLS, mss, Pillow)
gradle/    Arquivos do Gradle Wrapper
.github/   Integração contínua
```

## Limitações conhecidas

- A CI valida compilação e testes unitários; não há emulador/aparelho real para validar câmera, áudio, FGS, overlay, gestos ou pareamento.
- Alarmes exatos dependem da permissão especial do Android 12+; quando ela não está liberada, o app usa alarmes aproximados.
- A captura da janela ativa do PC depende de APIs e ferramentas de cada sistema operacional; no macOS o agente cai para a tela inteira.
- O modo de acompanhamento do PC (`pc_watch`) é opcional e envia quadros apenas quando a imagem muda além do limiar configurado.
- Recursos de IA, clima e notícias dependem de rede e das chaves/serviços configurados pelo usuário.
