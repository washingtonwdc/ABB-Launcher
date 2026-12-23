# DESIGN.md — ABB-Launcher (Sistema de Design Sênior Anti-Slop)

> Referência obrigatória de UI/UX para todas as telas do **ABB-Launcher** (Android nativo: **Kotlin + Material Design 3 + ViewBinding + ConstraintLayout**).  
> Complementa a skill instalada em [`.agent/skills/anti-slop-design/SKILL.md`](.agent/skills/anti-slop-design/SKILL.md) (módulos `16-mobile-app-patterns.md` e `17-app-screen-rules.md`).

---

## 1. Princípios Anti-Slop para Usabilidade Sênior

1. **Zero estética genérica de IA**: proibido usar roxo/violeta (`purple_*`), gradientes decorativos, sombras difusas ou cards brancos empilhados sem hierarquia clara.
2. **Ícones vetoriais limpos (VectorDrawable / SVG)**: nunca usar emojis como ícones principais dos blocos da Tela Inicial ou botões de navegação. Usar vetores com traço firme (`strokeWidth: 2.3dp`, `36dp–40dp`).
3. **Sem rolagem na Tela Inicial**: a navegação principal usa **paginação explícita em 3 páginas** (`◀ ANTERIOR | 1 / 3 | PRÓXIMO ▶`) com grade uniforme `3x2`.
4. **Prevenção de erros antes de conveniência**:
   - Toda ligação exige **modal grande de confirmação** (`✓ SIM, LIGAR AGORA` / `✕ NÃO, VOLTAR`).
   - Ações destrutivas ou protegidas (ex: apagar atalho) exigem **segurar > 5 segundos + PIN da Família**.
   - Remédios marcados como tomados oferecem **Desfazer** imediato.
5. **Silêncio visual no áudio**: a narração por voz (`pt-BR`, voz natural/neural) funciona sem poluir a tela com faixas ou toasts de transcrição.

---

## 2. Tokens de Cor (Alinhados com `res/values/colors.xml`)

### Tema 1 — Claro Alto Contraste (Padrão)
| Token | Hex | Uso |
| :--- | :--- | :--- |
| `background_primary` | `#F1F5F9` / `#F8FAFC` | Fundo geral das telas |
| `card_background` | `#FFFFFF` | Superfície de cards e modais |
| `border_default` | `#94A3B8` | Bordas firmes (`2dp–3dp`) |
| `text_primary` | `#0F172A` | Títulos, relógio e textos principais (AAA) |
| `text_secondary` | `#1E3A8A` / `#475569` | Data, subtítulos e rótulos |
| `primary_blue_dark` | `#1E40AF` / `#1D4ED8` | Ação primária e paginação ativa |
| `success_green_dark` | `#15803D` | Ligar, confirmar, "Já tomei" |
| `sos_red_dark` | `#B91C1C` / `#991B1B` | Emergência / SOS |

### Tema 2 — Escuro OLED
- Fundo `#000000`, superfície `#121212`, bordas `#475569`, texto `#FFFFFF`, secundário `#93C5FD`, destaque `#2563EB`.

### Tema 3 — Amarelo e Preto (Baixa Visão)
- Fundo `#000000`, superfície `#000000`, texto e ícones `#FFEB3B`, bordas grossas `4dp` em `#FFEB3B`, botões primários fundo `#FFEB3B` com texto `#000000`.

### Paleta Semântica Única dos Blocos (Zero "Arco-Íris")
O aplicativo usa **apenas 4 cores funcionais** em todas as telas — sem cores aleatórias por aplicativo:
- **Verde Ação & Saúde (`#15803D`)**: Telefone, WhatsApp, Remédios, Ligar, Confirmar, Já Tomei.
- **Azul Confiança (`#1D4ED8`)**: Favoritos, SMS, Paginação ativa, Ações primárias e Atalhos de contato.
- **Grafite Ferramentas (`#1E293B`)**: Câmera, Aplicativos, Lupa, Lanterna, Galeria, Configurações e Área da Família.
- **Vermelho Emergência (`#B91C1C` / `#991B1B`)**: **Exclusivo** para SOS, Desligar chamada e alertas críticos.

---

## 3. Tipografia e Escala

- Família: `sans-serif` / `Roboto` com peso forte (`bold` / `sans-serif-black`) nos elementos acionáveis.
- Multiplicadores configuráveis em **Configurações**:
  - **Normal**: `1.0x`
  - **Grande (Padrão)**: `1.12x`
  - **Extra Grande**: `1.24x`
- Tamanhos mínimos base (em `sp`):
  - Relógio principal: `44sp` (fala a hora **apenas ao segurar por ~0,7s**, com vibração).
  - Títulos de tela: `22sp–28sp`.
  - Botões principais e rótulos de grade: `16sp–20sp` (nunca abaixo de `14sp`).
  - Teclado do discador e PIN: `24sp–36sp`.

---

## 4. Alvos de Toque, Tempo de Clique e Vibração

- **Altura mínima de botão**: `54dp` (padrão) e `64dp–72dp` para ações críticas (`LIGAR`, `DESLIGAR`, `CANCELAR SOS`).
- **Tempo de clique configurável** (`⚙️ Configurações`):
  - `Imediato` (`0s`)
  - `1 segundo` (barra de progresso na base do bloco)
  - `2 segundos` (proteção máxima contra tremores/toques acidentais)
- **Feedback háptico (`VibrationEffect`)**: pulso curto ao iniciar toque e pulso duplo ao confirmar ação (ligável/desligável).

---

## 5. Arquitetura das Telas Principais

### Tela Inicial (3 Páginas, Grade `3x2` Uniforme)
- **Página 1 (`1 / 3`)**:
  - Cabeçalho compacto: **Relógio à esquerda** (segurar para ouvir a hora) + botão **Assistente do Google** à direita; data por extenso logo abaixo.
  - **Área de Notificações Inteligente**: exibe remédios, mensagens, ligações perdidas e lembretes com rotação automática a cada **20 segundos** e botão `🔔 Todas`. **Fica 100% oculta quando não há notificações pendentes.**
  - Grade `3x2`: Telefone, Favoritos, WhatsApp, Câmera, Remédios, Aplicativos.
  - Barra **SOS** (`segurar 2s–5s`) posicionada **acima** da barra de paginação.
  - Paginação (`◀ ANTERIOR | 1 / 3 | PRÓXIMO ▶`) com altura fixa e texto em linha única.
- **Página 2 (`2 / 3`)**:
  - Sem relógio, sem notificações e sem SOS (grade livre `3x2`): SMS, Lupa, Lanterna (com selo discreto `ON/OFF`), Galeria, Configurações, Área da Família.
- **Página 3 (`3 / 3`) — Atalhos Personalizáveis**:
  - Permite adicionar atalhos de **Contatos** ou **Aplicativos** via `+ Adicionar Atalho`.
  - **Atalhos de Contato** permitem escolher o tamanho na grade conforme espaços livres (`6` no total): `1x1 Normal`, `2x1 Largo`, `2x2 Grande` ou `2x3 Tela Toda`.
  - **Remoção segura**: segurar o `✕` por **> 5 segundos** + confirmar com **PIN da Família**.

### Telas Utilitárias Essenciais
- **Lupa (Microscópio)**: câmera traseira ao vivo, zoom `1.0x–5.0x` com indicador visível, botão **Congelar imagem** e filtro **Alto Contraste**.
- **Configurações**: Wi-Fi, Bluetooth, Brilho, Tema, Tamanho da Letra, Tempo do Clique, Vibração e Voz (`pt-BR` natural + teste de voz) — sem exigir PIN.
- **Área da Família (PIN)**: checklist inicial, ajuste do tempo do SOS (`2s–5s`) e modo **Testar SOS (Simulação)**.

---

## 6. Checklist Antes de Finalizar Qualquer Tela Android

- [ ] Nenhum texto quebrando em 2 linhas em botões de barra superior ou paginação.
- [ ] Todos os botões têm altura `>= 54dp` e contraste mínimo WCAG AA/AAA nos 3 temas.
- [ ] Nenhum emoji usado como ícone principal de tile ou ação.
- [ ] Fluxos críticos (ligar, SOS, apagar atalho) possuem prevenção de toque acidental.
- [ ] Nenhuma tela exige gestos complexos (pinça, swipe oculto ou menu hambúrguer).
