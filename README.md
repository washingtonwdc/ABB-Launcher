# ABB Launcher

Launcher Android nativo (**Kotlin + Material Design 3 + ViewBinding**) projetado para **idosos e pessoas com baixa visão ou pouca familiaridade digital**, focado em clareza visual, prevenção de erros e autonomia segura.

- **Baixar APK pronto para instalar:** [Última Release (GitHub Releases)](https://github.com/washingtonwdc/ABB-Launcher/releases/latest)
- **Testar no navegador (Emulador Android):** [ABB Launcher no Appetize.io](https://appetize.io/app/zcyewzgnsmhynm2g3pnqflkrj4)
- **Sistema de Design e Diretrizes UI/UX:** [`DESIGN.md`](DESIGN.md)
- **Versionamento:** [`docs/VERSIONING.md`](docs/VERSIONING.md) — SemVer, `versionCode` e tags de release/teste

---

## Principais Funcionalidades

### Tela Inicial Responsiva em 3 Páginas (Substitui o Launcher Padrão)
- **Substituição em 1 toque (`ROLE_HOME`)**: banner discreto na Página 1 e card em Configurações para definir o ABB Launcher como a Tela Inicial padrão do Android.
- **Modo Imersivo Inferior (Immersive Sticky)**: oculta a barra inferior de botões do Android (`◀ ● ■`) para que a barra de paginação do aplicativo (`◀ ANTERIOR | 1 / 3 | PRÓXIMO ▶`) ocupe o rodapé com clareza.
- **Página 1 — Essenciais**:
  - Cabeçalho limpo com **Relógio** (fala a hora apenas ao segurar ~0,7s, sem avisos visuais sobrepostos) e botão **Assistente do Google**.
  - **Painel de Notificações Inteligente**: rotaciona automaticamente a cada **20 segundos** entre remédios pendentes e avisos recebidos; **permanece 100% oculto quando não há notificações**.
  - Grade `2×3` (ou `3×2` em paisagem) com altura dinâmica calculada pela tela real do aparelho.
  - Barra **SOS** (`segurar 2s–5s`) exclusiva da Página 1, posicionada acima da paginação.
- **Página 2 — Utilitários e Ajustes**: 6 botões uniformes (`SMS`, `Lupa`, `Lanterna`, `Galeria`, `Configurações` e `Família`).
- **Página 3 — Atalhos Personalizáveis**:
  - Permite adicionar atalhos de **Contatos** (escolhendo o tamanho na grade: `1×1 Normal`, `2×1 Largo`, `2×2 Grande` ou `2×3 Tela Toda`) e **Aplicativos**.
  - **Exclusão protegida**: para apagar um atalho é necessário segurar o `✕` por **mais de 5 segundos** e confirmar com o **PIN da Família**.

### Acessibilidade, Voz e Prevenção de Erros
- **Paleta Única de 4 Funções** (ver [`DESIGN.md`](DESIGN.md)):
  - Verde (`#15803D`): Comunicação & Saúde (`Telefone`, `Mensagens`, `Remédios`, confirmar ações).
  - Azul (`#1D4ED8`): Pessoas & Navegação (`Favoritos`, `SMS`, paginação ativa).
  - Grafite (`#1E293B`): Ferramentas do sistema (`Câmera`, `Aplicativos`, `Lupa`, `Lanterna`, `Galeria`, `Configurações`, `Família`).
  - Vermelho (`#B91C1C`): Exclusivo para **SOS** e encerrar chamada.
- **3 Temas de Alto Contraste**: Claro Alto Contraste, Escuro OLED e Amarelo e Preto (Baixa Visão).
- **Tempo do Clique configurável**: `Imediato`, `1 segundo` ou `2 segundos` com barra de progresso e feedback háptico (vibração).
- **Voz Natural `pt-BR` (`SeniorTtsHelper`)**: seleciona automaticamente a voz neural/natural em português do Brasil instalada no aparelho, com velocidade configurável (`Devagar` ou `Normal`).
- **Confirmação antes de ligar** e **Desfazer** em remédios e discador.

### Saúde, Segurança e Ferramentas
- **SOS Avançado**: envio de SMS com localização GPS + ligação no viva-voz + **Modo de Teste simulado** (na Área da Família, sem ligar de verdade).
- **Lupa Digital (Câmera Microscópio)**: câmera traseira em tela cheia, zoom com botões `- / +`, congelamento de imagem e lanterna.
- **Remédios**: cadastro com lembrete diário, marcação de dose tomada e desfazer.
- **Detecção de Queda**, **Bloqueador de Spam**, **Monitor de Bateria**, **Leitor de Notificações** e **Controle Remoto por SMS**.
- **Área da Família protegida por PIN**: checklist inicial de configuração, tempo do SOS e gestão de segurança.

---

## Estrutura do Projeto

```text
ABB-Launcher/
├── DESIGN.md                              # Sistema de design sênior anti-slop
├── .agent/skills/anti-slop-design/        # Skill mobile anti-slop instalada
├── .github/workflows/build.yml            # CI: testes, lint, APK e deploy Appetize.io
├── app/src/main/
│   ├── AndroidManifest.xml                # Filtros CATEGORY_HOME / DEFAULT / LAUNCHER
│   ├── assets/config_default.json         # Grade padrão (paleta única de 4 cores)
│   ├── java/com/abb/launcher/
│   │   ├── MainActivity.kt                # Home responsiva em 3 páginas + Assistente + SOS
│   │   ├── SettingsActivity.kt            # Configurações de acessibilidade, clique, voz e launcher padrão
│   │   ├── ui/DynamicGridAdapter.kt       # Grade responsiva + toque longo + exclusão >5s
│   │   ├── utils/
│   │   │   ├── DefaultLauncherHelper.kt   # ROLE_HOME / ACTION_HOME_SETTINGS
│   │   │   ├── CustomShortcutsRepository.kt
│   │   │   ├── NotificationInboxRepository.kt
│   │   │   ├── SeniorTtsHelper.kt         # Seleção de voz natural pt-BR
│   │   │   ├── SeniorPrefs.kt
│   │   │   ├── SeniorThemePalette.kt      # Temas + Immersive Sticky nav bar
│   │   │   └── TouchGuard.kt              # Debounce, clique 0s/1s/2s e vibração
│   │   └── features/                      # Saúde, Monitor, Remoto SMS, Spam, Lupa e Notificações
│   └── res/                               # Layouts XML, drawables vetoriais e strings pt-BR
└── app/src/test/                          # Testes unitários JUnit
```

---

## Requisitos e Compilação

- **Android 7.0 (API 24)** ou superior (Android 10+ recomendado para `RoleManager.ROLE_HOME`).
- **JDK 17** e Android SDK 34.

```bash
# Rodar testes unitários
./gradlew testDebugUnitTest

# Gerar APK de debug
./gradlew assembleDebug
```

O APK gerado fica em `app/build/outputs/apk/debug/app-debug.apk` e também é publicado automaticamente na aba **Actions** e em **[Releases](https://github.com/washingtonwdc/ABB-Launcher/releases/latest)**.

### Gerar APK e AAB de Release Assinado (Google Play / Menos avisos do Play Protect)

O workflow [`.github/workflows/build.yml`](.github/workflows/build.yml) gera automaticamente `app-release.apk` e `app-release.aab` assinados sempre que estes 4 **Secrets** estiverem configurados em **Settings → Secrets and variables → Actions**:

1. Gere a chave (uma única vez) no seu computador:
```bash
keytool -genkey -v -keystore abb-release.jks -alias abb_key -keyalg RSA -keysize 2048 -validity 10000
base64 -w 0 abb-release.jks > abb-release.jks.b64
```
2. Adicione os 4 Secrets no GitHub:
   - `RELEASE_KEYSTORE_B64`: conteúdo do arquivo `abb-release.jks.b64`
   - `RELEASE_STORE_PASSWORD`: senha do keystore
   - `RELEASE_KEY_ALIAS`: `abb_key`
   - `RELEASE_KEY_PASSWORD`: senha da chave
3. A cada push na `main` (ou tag `v*`), o GitHub Actions gera o artefato **`ABB-Launcher-release-signed`** (APK + AAB) e anexa automaticamente o APK assinado na Release da tag.

## Licença

MIT License.
