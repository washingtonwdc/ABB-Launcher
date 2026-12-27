# Tela Fácil (Tela Fácil)

Launcher Android nativo (**Kotlin + Material Design 3 + ViewBinding**) projetado para **idosos e pessoas com baixa visão ou pouca familiaridade digital**, focado em clareza visual, prevenção de erros e autonomia segura.

- **Baixar APK pronto para instalar:** [Última Release (GitHub Releases)](https://github.com/washingtonwdc/Tela-Facil/releases/latest)
- **Testar no navegador (Emulador Android):** [Tela Fácil no Appetize.io](https://appetize.io/app/zcyewzgnsmhynm2g3pnqflkrj4)
- **Sistema de Design e Diretrizes UI/UX:** [`DESIGN.md`](DESIGN.md)
- **Versionamento:** [`docs/VERSIONING.md`](docs/VERSIONING.md) — SemVer, `versionCode` e tags de release/teste

---

## Principais Funcionalidades

### Tela Inicial Responsiva em 3 Páginas (Substitui o Launcher Padrão)
- **Substituição em 1 toque (`ROLE_HOME`)**: banner discreto na Página 1 e card em Configurações para definir o Tela Fácil como a Tela Inicial padrão do Android.
- **Modo Imersivo Inferior (Immersive Sticky)**: oculta a barra inferior de botões do Android (`◀ ● ■`) para que a barra de paginação do aplicativo (`◀ ANTERIOR | 1 / 3 | PRÓXIMO ▶`) ocupe o rodapé com clareza.
- **Página 1 — Essenciais**:
  - Cabeçalho com **pílula de bateria (`%`)** à esquerda, botão **Assistente do Google** (com ícone original) à direita, **Relógio centralizado** (dígitos tabulares `tnum`, fala a hora ao clicar) e **Data centralizada**.
  - **Painel de Notificações Inteligente**: rotaciona automaticamente a cada **20 segundos** entre remédios pendentes/atrasados (com botão **✓ Já tomei** e estado **↶ Desfazer** após confirmar) e avisos recebidos; **permanece oculto quando não há pendências**.
  - Grade `2×3` (ou `3×2` em paisagem) com altura fixa por célula.
- **Barra SOS fixa (`segurar 2s–5s`)**: sempre visível em **todas as páginas** da Tela Inicial, posicionada acima da paginação.
- **Página 2 — Utilitários e Ajustes**: 6 botões uniformes (`SMS`, `Lupa`, `Lanterna`, `Galeria`, `Configurações` e `Família`).
- **Página 3 — Atalhos Personalizáveis**:
  - Permite adicionar atalhos de **Contatos** (com foto e escolha de tamanho na grade: `1×1 Normal`, `2×1 Largo`, `2×2 Grande` ou `2×3 Tela Toda`) e **Aplicativos**.
  - **Exclusão protegida**: para apagar um atalho é necessário segurar o `✕` por **mais de 5 segundos** e confirmar com o **PIN da Família**.

### Acessibilidade, Voz e Prevenção de Erros
- **Identidade Visual Única — Paleta "Papel Quente" (`abb_*`)** (ver [`DESIGN.md`](DESIGN.md)):
  - Fundo creme suave (`#FFF8EC`) que reduz o ofuscamento do branco puro, superfície `#FFFFFF`, bordas `#E4D3B8`, ação primária marrom quente (`#7A3E00`), texto `#1A1207` (contraste 17,6:1) e SOS vermelho (`#9E001B`).
- **3 Temas de Alto Contraste**: Papel Quente (Padrão), Escuro OLED e Amarelo e Preto (Baixa Visão), aplicados em todas as telas.
- **Tempo do Clique configurável**: `Imediato`, `1 segundo` ou `2 segundos` com barra de progresso e feedback háptico (vibração).
- **Voz Natural `pt-BR` (`SeniorTtsHelper`)**: seleciona automaticamente a voz neural/natural em português do Brasil instalada no aparelho, com velocidade configurável (`Devagar` ou `Normal`).
- **Confirmação antes de ligar** e **Desfazer** em remédios (Home e tela de Remédios) e no discador.

### Saúde, Segurança e Ferramentas
- **SOS Avançado**: envio de SMS com localização GPS + ligação no viva-voz + **Modo de Teste simulado** (na Área da Família, sem ligar de verdade).
- **Lupa Digital (Câmera Microscópio)**: câmera traseira em tela cheia, zoom com botões `- / +`, congelamento de imagem e lanterna.
- **Remédios**: cadastro com foto da caixa e lembrete diário, marcação de dose tomada e **↶ Desfazer** mesmo quando todas as doses do dia já foram tomadas.
- **Agenda Própria**, **Detecção de Queda** (com calibrador), **Toques Próprios Altos**, **Bloqueador de Spam**, **Monitor de Bateria**, **Leitor de Notificações** e **Controle Remoto por SMS**.
- **Área da Família protegida por PIN**: checklist inicial de configuração, seletor inline de tempo do SOS (`2s | 3s | 4s | 5s`) e gestão de segurança.

---

## Estrutura do Projeto

```text
Tela Fácil/
├── DESIGN.md                              # Sistema de design sênior Papel Quente
├── docs/VERSIONING.md                     # Regras de versionamento SemVer e histórico
├── releases/Tela-Facil-v0.01.00.apk      # APK compilado da versão 0.01.00 (versionCode 32)
├── .github/workflows/build.yml            # CI: testes, lint, APK e release
├── app/src/main/
│   ├── AndroidManifest.xml                # Filtros CATEGORY_HOME / DEFAULT / LAUNCHER
│   ├── assets/config_default.json         # Grade padrão
│   ├── java/com/abb/launcher/
│   │   ├── MainActivity.kt                # Home responsiva em 3 páginas + bateria/hora + SOS fixo
│   │   ├── ContactsActivity.kt            # Favoritos com foto e confirmação antes de ligar
│   │   ├── DialerActivity.kt              # Discador com Desfazer e validação de número
│   │   ├── CaregiverAreaActivity.kt       # Área da Família (PIN, checklist, SOS 2s–5s e teste)
│   │   ├── SettingsActivity.kt            # Configurações de tema, fonte, clique, voz e launcher
│   │   ├── ui/DynamicGridAdapter.kt       # Grade fixa + toque longo + exclusão >5s
│   │   ├── utils/
│   │   │   ├── DefaultLauncherHelper.kt   # ROLE_HOME / ACTION_HOME_SETTINGS
│   │   │   ├── CustomShortcutsRepository.kt
│   │   │   ├── NotificationInboxRepository.kt
│   │   │   ├── SeniorTtsHelper.kt         # Seleção de voz natural pt-BR
│   │   │   ├── SeniorPrefs.kt
│   │   │   ├── SeniorThemePalette.kt      # Papel Quente, Escuro OLED, Amarelo e Preto
│   │   │   └── TouchGuard.kt              # Debounce, clique 0s/1s/2s e vibração
│   │   └── features/                      # Remédios, Queda, Monitor, Remoto SMS, Spam e Lupa
│   └── res/                               # Layouts XML, tokens abb_* e strings pt-BR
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

O APK pronto da versão atual fica em [`releases/Tela-Facil-v0.01.00.apk`](releases/Tela-Facil-v0.01.00.apk) (e o build local em `app/build/outputs/apk/debug/app-debug.apk`), além de ser publicado automaticamente na aba **Actions** e em **[Releases](https://github.com/washingtonwdc/Tela-Facil/releases/latest)**.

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
3. A cada push na `main` (ou tag `v*`), o GitHub Actions gera o artefato **`Tela-Facil-release-signed`** (APK + AAB) e anexa automaticamente o APK assinado na Release da tag.

## Licença

MIT License.
