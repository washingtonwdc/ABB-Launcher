# Tela Fácil — Versão 0.04.04

Launcher Android nativo (**Kotlin + Material Design 3**) projetado para **idosos e pessoas com baixa visão ou pouca familiaridade digital**, focado em clareza visual, prevenção de erros e autonomia segura.

- **Baixar APK pronto para instalar:** [`releases/Tela-Facil-v0.04.04.apk`](releases/Tela-Facil-v0.04.04.apk) (`versionCode 42`)
- **Testar no navegador (Emulador Android):** [Tela Fácil no Appetize.io](https://appetize.io/app/zcyewzgnsmhynm2g3pnqflkrj4)
- **Sistema de Design e Diretrizes UI/UX:** [`DESIGN.md`](DESIGN.md)
- **Versionamento:** [`docs/VERSIONING.md`](docs/VERSIONING.md) — SemVer, `versionCode` e tags de release/teste

---

## Principais Funcionalidades

### Tela Inicial Flexível e Onboarding Leve
- **Apresentação Inicial (Onboarding)**: explica brevemente as permissões essenciais com opção de configurar PIN da família e favoritos depois nas Configurações.
- **Substituição em 1 toque (`ROLE_HOME`)**: banner discreto na Página 1 e card em Configurações para definir o Tela Fácil como a Tela Inicial padrão do Android.
- **Navegação adaptável**: escolha entre **botões grandes (`Anterior | 1 / 3 | Próximo`)**, **deslizar entre páginas (swipe circular)** ou **rolagem contínua**, além de **gesto de pinça** para pular direto entre páginas.
- **Grade configurável (`1×3`, `2×2`, `2×3`, `3×3`)** e **Editor de posições** na área de trabalho (segurar e arrastar quando habilitado nas Configurações).
- **Página 1 — Essenciais**: cabeçalho compacto com hora (fala a hora ao tocar/segurar) + Google Assistente, painel inteligente de remédios/notificações/bateria baixa (`<15%`).
- **Barra SOS fixa (`segurar 2s–5s`)**: sempre visível em todas as páginas da Tela Inicial.
- **Página 3 — Meus Atalhos**: adicione atalhos de **Contatos** (com foto e tamanho variável), **Conversa direta no WhatsApp** (favoritos, agenda completa ou manual) e **Aplicativos**.

### Acessibilidade, Voz e Identidade Visual
- **Identidade Visual Única — Paleta "Papel Quente" (`abb_*`)** (ver [`DESIGN.md`](DESIGN.md)).
- **4 Temas de Alto Contraste**: Papel Quente (Padrão), Escuro OLED, Amarelo e Preto e Verde Sálvia, além de **6 papéis de parede** e foto da galeria.
- **Configurações Modulares com Pesquisa Rápida**: organizadas em 7 módulos claros (*Início rápido*, *Segurança/SOS*, *Chamadas*, *Aparência e estilo*, *Tela inicial e ícones*, *Voz e acessibilidade*, *Tela, áudio e sistema*).
- **Tempo do Clique configurável** (`Imediato`, `1s` ou `2s`), **Proteção Anti-Tremor** e **Voz Natural `pt-BR`** (`SeniorTtsHelper`).

### Saúde, Segurança e Comunicação
- **Discador Amplo**: visor grande, `+ Adicionar`, `Apagar`, tecla `0 / +`, `★ Favorito` para ligar em 1 toque e confirmação opcional antes de ligar.
- **Chamadas**: **Viva-voz padrão** ao atender/ligar, **Atendimento automático** para número familiar confiável e **Filtro avançado de chamadas** (Lista Negra, bloquear não salvos, Lista Permitida).
- **SOS Avançado & Tela de Bloqueio Sênior**: envio de SMS com localização GPS, Modo de Teste simulado, Detecção de Queda calibrável e Tela de Bloqueio Sênior independente.
- **Ferramentas**: Lupa Digital, Lanterna, Remédios (com Desfazer), Agenda Própria, Modo Lista e Leitor de Notificações.

---

## Estrutura do Projeto

```text
Tela Fácil/
├── DESIGN.md                              # Sistema de design sênior Papel Quente
├── docs/VERSIONING.md                     # Regras de versionamento SemVer e histórico
├── releases/Tela-Facil-v0.03.00.apk      # APK compilado da versão 0.03.00 (versionCode 35)
├── .github/workflows/build.yml            # CI: testes, lint, APK e release
├── app/src/main/
│   ├── AndroidManifest.xml                # Filtros CATEGORY_HOME / DEFAULT / LAUNCHER
│   ├── assets/config_default.json         # Grade padrão
│   ├── java/com/telafacil/launcher/
│   │   ├── MainActivity.kt                # Home em páginas/swipe/rolagem + pinça + drag-and-drop
│   │   ├── OnboardingActivity.kt          # Tela de apresentação inicial e permissões
│   │   ├── ContactsActivity.kt            # Favoritos com foto e confirmação antes de ligar
│   │   ├── DialerActivity.kt              # Discador com + Adicionar, Favoritos e Desfazer
│   │   ├── SettingsActivity.kt            # Configurações modulares com busca em tempo real
│   │   ├── SeniorLockScreenService.kt     # Tela de Bloqueio Sênior independente
│   │   ├── ui/DynamicGridAdapter.kt       # Grade fixa + modo edição por arrastar
│   │   ├── utils/                         # SeniorPrefs, SeniorThemePalette, TouchGuard, etc.
│   │   └── features/                      # Remédios, Queda, Chamadas, Filtro, Remoto SMS e Lupa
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

O APK pronto da versão atual fica em [`releases/Tela-Facil-v0.03.00.apk`](releases/Tela-Facil-v0.03.00.apk) (e o build local em `app/build/outputs/apk/debug/app-debug.apk`), além de ser publicado automaticamente na aba **Actions** e em **[Releases](https://github.com/washingtonwdc/Tela-Facil/releases/latest)**.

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
