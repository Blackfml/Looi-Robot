# LOOI PC Agent (v4) — o computador que o LOOI pode ver, só com a sua permissão

Agente local em Python que permite ao LOOI (app Android `com.looi.app`) **olhar sua tela quando você pedir**, saber qual janela está ativa, controlar mídia, copiar texto para a área de transferência e abrir links **https**. Ele não é um servidor de shell: a IA não pode executar comandos, mexer em arquivos nem controlar o mouse/teclado.

## O que ele faz

- **Pareamento por QR Code** (TLS + token de 256 bits + fingerprint pinado). O QR contém `name`, `host` da rede local, `port` (padrão 8765), `tls: true`, `fingerprint` SHA-256 do certificado e `token`.
- **WebSocket+TLS** em `wss://0.0.0.0:8765/ws`; o primeiro pacote precisa ser `{"type":"auth","token":"..."}`. Token errado é fechado com código 4003. O app confere o fingerprint do certificado; não há CA pública envolvida.
- **mDNS** `_looi-pc._tcp.local.` para o Android reencontrar o PC se o IP mudar.
- **Status a cada 5 s**: app ativo, título, tempo ocioso, bloqueado/pausado, monitor.
- **Captura sob demanda** (`request_screen`) em memória (mss + Pillow): JPEG, redimensiona para `maxWidth` (limite 1920), qualidade 30–85, `mode: active_window` recorta a janela ativa quando a plataforma permite. Nada de screenshots em disco.
- **Privacidade obrigatória**: se o app/título combinar com a blacklist (bancos, gerenciadores de senha, abas anônimas/incógnito etc.), o agente envia `screen_blocked` e **não captura**. O título sensível não aparece no `pc_status`.
- **Acompanhamento** (`set_watch_mode`): a cada `intervalSec` (30–300 s) captura e compara `dHash` 64 bits; só transmite (`pc_watch`) quando a diferença de Hamming passa de `minDiffBits`.
- **Controles permitidos**: `clipboard_set` (texto limitado a 4000 chars), `media_control` (`play_pause`, `next`, `prev`, `vol_up`, `vol_down`, `mute`) e `open_url` (somente `https://`, sem shell).
- **Bandeja/janela** (`tray_app.py`): QR Code, pausar/retomar (atalho global `Ctrl+Shift+L`), trocar monitor, gerar novo token, abrir config/blacklist, sair. O ícone muda de cor (verde conectado, amarelo pausado, cinza aguardando).

## Instalação

Requisitos: Python 3.10+ (Windows, Linux ou macOS). No Windows/Linux recomendado criar um ambiente virtual:

```bash
cd pc-agent
python -m venv .venv
# Windows: .venv\Scripts\activate
# Linux/macOS: source .venv/bin/activate
pip install -r requirements.txt
```

Dependências: `mss`, `Pillow`, `qrcode`, `cryptography`, `websockets`, `zeroconf`, `pynput` (bandeja/atalho) e `pytest` (testes). A bandeja usa `tkinter` (já vem no Python do Windows; no Linux instale `python3-tk`) e `pystray`/`Pillow` são opcionais se você usar só a janela Tk.

## Como rodar

```bash
python main.py
```

- Abre a janela com o QR Code. No LOOI: **PC → Escanear QR Code do PC** (ou cole o JSON do QR no campo manual).
- Config, certificado, chave e blacklist ficam em `~/.looi-pc-agent/` (no Windows, `C:\Users\<você>\.looi-pc-agent\`).
- Janela/bandeja: **Mostrar QR Code**, **Pausar/Retomar (Ctrl+Shift+L)**, **Trocar Monitor**, **Gerar Novo Token**, **Abrir Config**, **Abrir Blacklist**, **Sair**.
- Ao trocar o token, os clientes conectados são desconectados e você precisa escanear o QR novo.
- Sem interface gráfica: `python main.py --no-tray` (o servidor roda e imprime o payload de pareamento no terminal). Para só gerar o QR em outro dispositivo: `python main.py --print-qr`.
- Opções: `--config-dir`, `--host`, `--port`, `--verbose`.

No Android, a aba **PC** permite: conectar/desconectar/desparear, escolher monitor, **Olhar minha tela agora**, modo **Sob Demanda / Acompanhamento / Modo Cinema**, intervalo do acompanhamento, pausa saudável, permissões de mídia/clipboard/URL (todas desligadas por padrão exceto pausa saudável).

## Privacidade (leia antes de usar)

- Edite `~/.looi-pc-agent/privacy_blacklist.json` para adicionar apps/títulos/termos que você nunca quer que o LOOI veja. Os termos obrigatórios (Nubank, Itaú, Bradesco, Caixa, Santander, Inter, C6, Banco do Brasil, Pix, checkout, Mercado Pago, PagSeguro, PayPal, 1Password, Bitwarden, KeePass, LastPass, Dashlane, incognito/inprivate, navegação privativa, janela/aba anônima, senha/password/cofre/authenticator/2FA) **continuam sempre ativos** mesmo que você apague do arquivo.
- A comparação ignora acentos e maiúsculas; termos curtos (até 5 letras, como `pix`, `inter`, `caixa`) usam limite de palavra para não bloquear “pixel” ou “printer”.
- Quando bloqueado: `pc_status` vai com `blocked: true` e sem app/título; `request_screen` responde `screen_blocked` (`janela_privada`) sem chamar a captura.
- **Nunca** há gravação de screenshot em disco, execução de comandos de shell, envio de teclado ou leitura de arquivos. O token e a chave privada TLS ficam só na sua máquina com permissão restrita (0600).
- O modo **Acompanhamento** só envia quadros quando a imagem muda além do limiar; ainda assim, se você não quiser nenhuma captura automática, deixe o modo em **Sob Demanda** e/ou pause pelo atalho.
- O backup JSON do Android não inclui token nem chave de API.

## Protocolo resumido

Cliente → PC:
- `{"type":"auth","token":"..."}`
- `{"type":"request_screen","requestId":"uuid","monitorId":1,"maxWidth":1024,"quality":65,"mode":"full_or_active_window"|"active_window"}`
- `{"type":"set_watch_mode","enabled":true,"intervalSec":60,"minDiffBits":10}`
- `{"type":"set_paused","paused":true}`
- `{"type":"clipboard_set","text":"..."}`, `{"type":"media_control","action":"play_pause"}`, `{"type":"open_url","url":"https://..."}`

PC → cliente:
- `{"type":"hello_ok","monitors":[{"id":1,"w":1920,"h":1080,"primary":true}],"paused":false,...}`
- `{"type":"pc_status","app":"...","title":"...","idleSec":12,"blocked":false,"paused":false,"monitorId":1}`
- `{"type":"screen_frame","requestId":"uuid","data":"<base64 JPEG>","width":1024,"height":576,"changed":true}`
- `{"type":"screen_blocked","requestId":"uuid","reason":"janela_privada"|"pausado"}`
- `{"type":"pc_watch","monitorId":1,"changed":true,"diffBits":12,"hash":"...","width":...,"height":...,"data":"<base64 JPEG>","at":...}` (quadro só quando o dHash muda; o app pode ignorar se não usar o modo)
- `{"type":"ack","for":"...","ok":true}` / `{"type":"error","message":"..."}` (falhas de `request_screen` incluem `"requestId"` para o app encerrar a espera na hora)

## Testes

```bash
cd pc-agent
pytest -q
```

Os testes cobrem a blacklist de privacidade (bancos, senhas, abas anônimas, termos customizados e limites de palavra), dHash/Hamming/ChangeTracker e o protocolo do servidor com WebSocket falso (token inválido, `hello_ok`, captura, janela bloqueada sem captura, pausa sem captura, JSON inválido, mídia inválida, URL não-https rejeitada e rotação de token).

## Limitações honestas

- Captura de janela ativa depende de APIs do sistema: no Windows usa `GetWindowRect`; no Linux usa `xdotool` se instalado; no macOS cai para a tela inteira. Sem permissão de gravação de tela no macOS, a captura falha e retorna erro.
- Controles de mídia/volume usam teclas de mídia no Windows, `playerctl`/`pactl`/`amixer` no Linux e `osascript` no macOS; se a ferramenta não existir, a ação retorna `ok: false`.
- A bandeja global (`pystray`/`pynput`) pode não funcionar em alguns ambientes Linux sem X11/AppIndicator; nesse caso use a janela Tk ou `--no-tray`.
- O `pc_watch` é um extra do agente; o app Android atual prioriza o modo sob demanda e o status para sugestões de pausa/cinema. Quadros de acompanhamento não são usados para gastar API automaticamente.
- O agente não substitui antivírus/firewall: use só na sua rede local e não exponha a porta 8765 na internet.
