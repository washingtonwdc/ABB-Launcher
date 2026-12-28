# DESIGN.md — Tela Fácil (Sistema de Design Sênior Papel Quente)

> Referência obrigatória de UI/UX para todas as telas do **Tela Fácil** (`com.telafacil.launcher`, Android nativo: **Kotlin + Material Design 3 + ViewBinding + ConstraintLayout**).  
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

### Tema 1 — Papel Quente / Claro Alto Contraste (Padrão)
| Token | Hex | Uso |
| :--- | :--- | :--- |
| `abb_background` | `#FFF8EC` | Fundo geral creme (reduz ofuscamento, contraste 17,6:1) |
| `abb_surface` | `#FFFFFF` | Superfície de cards, pílulas e modais |
| `abb_surface_variant` | `#F7ECD7` | Superfícies secundárias e variantes |
| `abb_border` | `#E4D3B8` | Bordas firmes (`2dp–3dp`) e botões secundários |
| `abb_text_primary` | `#1A1207` | Títulos, relógio e textos principais (AAA) |
| `abb_text_secondary` | `#4A3826` | Data, subtítulos e rótulos |
| `abb_primary` | `#7A3E00` | Ação primária, ligar, confirmar e paginação ativa |
| `abb_sos` | `#9E001B` | Exclusivo para Emergência / SOS e alertas de atraso |

### Tema 2 — Escuro OLED
- Fundo `#000000`, superfície `#111827`, bordas `#374151`, texto `#FFFFFF`, secundário `#93C5FD`, destaque `#2563EB`.

### Tema 3 — Amarelo e Preto (Baixa Visão)
- Fundo `#000000`, superfície `#000000`, texto e ícones `#FFE600`, bordas grossas `4dp–6px` em `#FFE600`, botões primários fundo `#FFE600` com texto `#000000`.

---

## 3. Tipografia e Escala

- Família: `sans-serif` / `Roboto` com peso forte (`bold` / `sans-serif-black`) nos elementos acionáveis.
- Multiplicadores configuráveis em **Configurações**:
  - **Normal**: `1.0x`
  - **Grande (Padrão)**: `1.22x`
  - **Extra Grande**: `1.40x`
- Tamanhos mínimos base (em `sp`):
  - Relógio principal: `52sp–56sp` com dígitos tabulares (`tnum`), centralizado.
  - Títulos de tela: `22sp–32sp`.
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

### Tela Inicial (3 Páginas, Grade `2×3` Uniforme + Barra SOS Fixa)
- **Página 1 (`1 / 3`)**:
  - Cabeçalho: pílula de **Bateria (`%`)** à esquerda + botão **Assistente do Google** (ícone original) à direita; **Relógio centralizado** (`tnum`, fala a hora ao clicar) e **Data centralizada** logo abaixo.
  - **Área de Notificações Inteligente**: exibe remédios pendentes/atrasados (borda `abb_sos`, botão `✓ Já tomei` e estado pós-confirmação com `↶ Desfazer`) e avisos recebidos com rotação automática a cada **20 segundos**. **Fica oculta quando não há pendências.**
  - Grade `2×3`: Telefone, Favoritos, WhatsApp/Mensagens, Câmera, Remédios, Aplicativos.
- **Barra SOS fixa (`segurar 2s–5s`)**: permanece visível em **todas as páginas** da Tela Inicial, posicionada acima da paginação (`◀ ANTERIOR | 1 / 3 | PRÓXIMO ▶`).
- **Página 2 (`2 / 3`)**:
  - Sem relógio e sem notificações (grade livre `2×3`): SMS, Lupa, Lanterna, Galeria, Configurações, Área da Família.
- **Página 3 (`3 / 3`) — Atalhos Personalizáveis**:
  - Permite adicionar atalhos de **Contatos** (com foto) ou **Aplicativos** via `+ Adicionar Atalho`.
  - **Atalhos de Contato** permitem escolher o tamanho na grade conforme espaços livres (`6` no total): `1x1 Normal`, `2x1 Largo`, `2x2 Grande` ou `2x3 Tela Toda`.
  - **Remoção segura**: segurar o `✕` por **> 5 segundos** + confirmar com **PIN da Família**.

### Telas Utilitárias Essenciais
- **Lupa (Microscópio)**: câmera traseira ao vivo, zoom `1.0x–5.0x` com indicador visível, botão **Congelar imagem** e filtro **Alto Contraste**.
- **Configurações**: Brilho, Volume, Wi-Fi, Lanterna, Tema (`Papel Quente`, `Escuro`, `Amarelo e Preto`), Tamanho da Letra, Tempo do Clique, Vibração e Voz (`pt-BR` natural) — sem exigir PIN.
- **Área da Família (PIN)**: checklist inicial, seletor inline do tempo do SOS (`2s | 3s | 4s | 5s`) e modo **Testar SOS (Simulação)**.

---

## 6. Checklist Antes de Finalizar Qualquer Tela Android

- [ ] Nenhum texto quebrando em 2 linhas em botões de barra superior ou paginação.
- [ ] Todos os botões têm altura `>= 54dp` e contraste mínimo WCAG AA/AAA nos 3 temas.
- [ ] Nenhum emoji usado como ícone principal de tile ou ação.
- [ ] Fluxos críticos (ligar, SOS, apagar atalho) possuem prevenção de toque acidental.
- [ ] Nenhuma tela exige gestos complexos (pinça, swipe oculto ou menu hambúrguer).
