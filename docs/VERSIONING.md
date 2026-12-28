# Versionamento — Tela Fácil

Regra oficial de versões do aplicativo. Vale para todo PR e toda distribuição.

## `versionName` — SemVer (`MAJOR.MINOR.PATCH`)

Definido em `app/build.gradle.kts` (`defaultConfig.versionName`).

- **PATCH** (`1.1.0` → `1.1.1`): correção de defeito, sem funcionalidade nova.
- **MINOR** (`1.1.0` → `1.2.0`): funcionalidade nova compatível com o uso atual.
- **MAJOR** (`1.1.0` → `2.0.0`): quebra de comportamento, de dados ou de compatibilidade.

## `versionCode`

- Inteiro definido em `app/build.gradle.kts` (`defaultConfig.versionCode`).
- Sobe **+1 a cada build publicado ou teste distribuído** (APK/AAB enviado a alguém, Release, prerelease ou loja). Nunca reutilizar nem diminuir — a Google Play exige código maior a cada envio.

## Tags e releases

- Release oficial: tag `v<versionName>` (ex.: `v1.1.0`), igual ao `versionName` do build.
- Prerelease de teste: tag `teste-<data>` (ex.: `teste-2026-12-23`), marcada como prerelease.

## Nos PRs

**Toda vez que algo for corrigido, a versão deve ser alterada** (regra de Washington, 2026-12-23): correção sobe o PATCH do `versionName` e +1 no `versionCode`; funcionalidade nova sobe o MINOR (PATCH zera) e +1 no `versionCode`. Nenhum PR de correção ou funcionalidade mergeia sem o bump correspondente — sem exceção de "bump depois".

## Histórico

| Versão | versionCode | Data | Resumo |
| --- | --- | --- | --- |
| 0.06.21 | 70 | 2026-12-28 | Correção crítica de fechamento ao abrir (release R8 / Android 14–16): preserva `com.google.gson.**` e `TypeToken` no ProGuard/R8, evita iniciar `SeniorLockScreenService` em foreground por padrão na abertura, adiciona proteção `viewsInitialized` + captura de `Throwable` em `MainActivity` e remove `ACCESS_ADSERVICES_AD_ID` |
| 0.06.20 | 69 | 2026-12-28 | Conformidade Google Play Console (API 36): sobe `compileSdk`/`targetSdk` para 36 (Android 16) e remove permissão transitiva `AD_ID` (`tools:node="remove"` + `google_analytics_adid_collection_enabled=false`) |
| 0.06.19 | 68 | 2026-12-28 | Conformidade Google Play Store: sobe `compileSdk`/`targetSdk` para 35, remove permissão restrita `READ_SMS` (direcionando leitura ao app padrão de mensagens e mantendo envio de SOS), e restringe `USE_FULL_SCREEN_INTENT` exclusivamente ao alerta crítico de queda (`FallDetectionService` / `CATEGORY_ALARM`) |
| 0.06.18 | 67 | 2026-12-27 | Remove o botão `✕` dos atalhos na Tela Inicial, transforma o segurar por 10s no menu `Mover / Editar / Apagar` protegido por PIN da família, remove `(100% gratuito)` das configurações e aplica correções da auditoria Swarm |
| 0.06.17 | 66 | 2026-12-27 | Remove o indicador inferior `◀ X / Y ▶ (Deslize)` no modo de navegação por deslizar (`SWIPE`) da Tela Inicial |
| 0.06.16 | 65 | 2026-12-27 | Discador com fotos nos Favoritos rápidos, remoção das letras T9 do teclado e atalho de discagem rápida nas teclas 1 a 9 (segurar 3s para ligar, segurar 10s para configurar) |
| 0.06.15 | 64 | 2026-12-27 | Correções da auditoria final (Swarm): hold de 10s compatível com toque sustentado de 1s/2s, limpeza de listeners no TouchGuard, escala de fonte e fotos de contato sem corte, movimentação segura entre páginas e correção de persistência na migração |
| 0.06.14 | 63 | 2026-12-27 | Segurar qualquer aplicativo ou atalho por 10 segundos solicita a senha mestra da família e ativa o modo de movimentação entre páginas e reordenação na Tela Inicial |
| 0.06.13 | 62 | 2026-12-27 | Troca a posição do atalho `Lupa` com `Aplicativos` (colocando `Lupa` na Página 1 e `Aplicativos` na Página 2) |
| 0.06.12 | 61 | 2026-12-27 | Otimiza o espaço da tela de Favoritos (cabeçalho e rodapé compactos em uma linha + cartão otimizado) e adiciona nas Configurações a escolha do tamanho dos Favoritos (`Compacto`, `Médio`, `Grande`) além do modo (`Apenas foto e nome` ou `Cartão completo`) |
| 0.06.11 | 60 | 2026-12-27 | Ajusta a alternância entre relógio e data na Tela Inicial para 5 segundos em cada (5s hora / 5s data) |
| 0.06.10 | 59 | 2026-12-27 | Modulariza o escalonamento nítido de fonte com `FontScaleHelper` (sem borrar texto) aplicado em todo o aplicativo ao alterar o tamanho nas Configurações, e maximiza a foto dos contatos nos atalhos |
| 0.06.09 | 58 | 2026-12-27 | Amplia a foto do contato nos atalhos para preencher quase todo o botão e aplica correções da auditoria Swarm (keep ProGuard para `Reminder`, `POST_NOTIFICATIONS` + conclusão de lembrete único em `ReminderWorker`, `onDenied` no desbloqueio, tint do ícone em `MedicineAddActivity`, borda nas pílulas do Discador, PIN ao adicionar atalhos/contatos no Discador e confirmação ao desfazer remédio na Home) |
| 0.06.08 | 57 | 2026-12-27 | Deixa os módulos `Remédios` e `Lembretes` desmarcados e ocultos por padrão, aparecendo na Tela Inicial somente após serem ativados nas Configurações |
| 0.06.07 | 56 | 2026-12-27 | Protege também o `SetupWizardActivity` com o PIN da família e consolida a separação entre módulos livres para o idoso e módulos privados da família |
| 0.06.06 | 55 | 2026-12-27 | Refina o módulo `Lembretes` conforme o protótipo HTML: alternância de leitura em voz alta (Ouvir/Parar), miniatura de foto da caixa do remédio e estados visuais `✓ Já Tomou`, `CONFIRMAR QUE JÁ TOMOU`, `Alarme Tocando` e `Toca às HH:mm` |
| 0.06.05 | 54 | 2026-12-27 | Nova interface do módulo de medicamentos (`Novo remédio` com pílulas rápidas de dosagem, card de foto da caixa com visualização, horário clicável e toggle de lembrete diário) e novo módulo `Lembretes` na segunda página (linha do tempo Manhã/Tarde/Noite, leitura em voz alta, criação por voz e integração com remédios) |
| 0.06.04 | 53 | 2026-12-27 | Exige o PIN da família sempre que estiver configurado para entrar em Configurações ou executar qualquer procedimento de configuração fora do uso do idoso (Contatos, Remédios, Todos os Apps, Discador e Área do Cuidador), bloqueando imediatamente ao sair das Configurações |
| 0.06.03 | 52 | 2026-12-27 | Modulariza a padronização de pílulas com `PillLayoutHelper` e `TelaFacilButton.Pill`, alinhando todas as linhas de botões horizontais (`baselineAligned="false"` e altura uniforme) em SMS, Discador, Área do Cuidador, Todos os Apps, Lupa, Configurações e Paginação |
| 0.06.02 | 51 | 2026-12-27 | Padroniza altura fixa e alinhamento horizontal (`baselineAligned="false"`) das pílulas de resposta rápida no SMS, pílulas de favoritos e botões em linha em Configurações e Contatos, além de garantir que os botões da página 2, página 3 e seguintes mantenham o mesmo tamanho padrão dos botões da página 1 |
| 0.06.01 | 50 | 2026-12-27 | Oculta o card de solicitação de permissão no módulo SMS após a permissão `READ_SMS` ser concedida e ajusta o cabeçalho para exibir "Mensagens" por completo |
| 0.06.00 | 49 | 2026-12-27 | Novo módulo próprio de SMS (`SmsActivity`) com caixa de mensagens, respostas rápidas, seletor de contatos e envio automático em segundo plano via `SmsManager` (incluindo envio automático do SOS com localização) |
| 0.05.03 | 48 | 2026-12-27 | Correções da auditoria Swarm: envio de SMS no SOS ativo, ForegroundService Android 14 + FullScreenIntent na Tela de Bloqueio, regras ProGuard para modelos Gson, restauração de AudioManager em CallActivity/SOSActivity, permissão pendente no Discador, bloqueio de número oculto no filtro, PIN ao remover atalhos na Lista, telefone visível nos Favoritos, toque no relógio para falar hora e proteção de diálogos/TouchGuard/MediaPlayer |
| 0.05.02 | 47 | 2026-12-27 | Correção de crash ao aumentar/diminuir volume com modo Não Perturbe ativo (`SecurityException` ao alterar `STREAM_RING`) em `SettingsActivity` |
| 0.05.01 | 46 | 2026-12-27 | Adiciona 15 áudios neurais extras para os dígitos do Discador (`0–9`, `*`, `#`, `+`) e avisos fixos da tela SOS (total de 48 clipes em `res/raw/`) |
| 0.05.00 | 45 | 2026-12-27 | Voz neural amigável pré-gerada (`pt-BR-FranciscaNeural`) em `res/raw/` para todos os menus, páginas e avisos fixos conhecidos, com fallback automático para `TextToSpeech` em textos dinâmicos |
| 0.04.06 | 44 | 2026-12-27 | Remove transparência (`alpha 228`) dos blocos da grade inicial quando há papel de parede, eliminando os quadrados translúcidos dentro dos ícones |
| 0.04.05 | 43 | 2026-12-27 | Corrige alinhamento vertical e truncamento de texto dos botões Congelar e Lanterna no modo Lupa (`baselineAligned="false"` + 2 linhas) |
| 0.04.04 | 42 | 2026-12-27 | Correção da lanterna no modo Lupa (`MagnifierActivity`): observação do `TorchState`, tratamento de falha do `enableTorch` e fallback automático via `CameraManager` |
| 0.04.03 | 41 | 2026-12-27 | Ajuste automático da fonte nos blocos da grade inicial para que palavras longas como "Configurações" caibam inteiras sem quebra no meio |
| 0.04.02 | 40 | 2026-12-27 | Correção do bug dos ícones sem nomes quando há notificações na Tela 1 (ajuste proporcional da grade + re-medição ao exibir banner) e sincronização em tempo real do leitor de notificações com remoção automática ao dispensar e expiração de 24h |
| 0.04.01 | 39 | 2026-12-27 | Botões do ícone do aplicativo com cores Google (Azul, Verde, Amarelo e Vermelho) e correção no seletor de atalho de contato para solicitar permissão de Contatos e exibir toda a agenda antes do modo manual |
| 0.04.00 | 38 | 2026-12-27 | Correções na lógica das Configurações (trava de callbacks, PIN ao ativar proteção, busca/scroll e listeners de brilho), paletas de cores com contraste WCAG AAA + novo tema Azul Marinho Clássico e padronização das imagens para Full HD 1080×1920 |
| 0.03.02 | 37 | 2026-12-27 | Ícone do aplicativo atualizado com botões de Ligação, WhatsApp, Mensagens e SOS dentro da tela do celular |
| 0.03.01 | 36 | 2026-12-27 | Novo ícone do aplicativo representando uma tela de celular com botões grandes em alto contraste na paleta Papel Quente |
| 0.03.00 | 35 | 2026-12-27 | Alertas de bateria baixa restritos exclusivamente à área de trabalho (Tela 1), opção nas Configurações para exibir Favoritos como pílulas de foto e nome ou cartão completo, e grade/layout responsivos adaptados dinamicamente ao tamanho de qualquer tela |
| 0.02.00 | 34 | 2026-12-27 | Atalhos de contato na Página 3, Modo Lista e Organizador agora permitem escolher qualquer contato da agenda completa (favorito ou não), com busca rápida e entrada manual |
| 0.01.01 | 33 | 2026-12-27 | Correção: cadastrar contato de emergência (SOS) no SetupWizard não altera mais a grade de aplicativos (`HomeGridPreset`), tamanho da letra nem anti-tremor quando o usuário não mudou o perfil visual/motor |
| 0.01.00 | 32 | 2026-12-27 | Primeira versão consolidada (**0.01.00**): Launcher sênior Tela Fácil com identidade Papel Quente, Onboarding com explicação leve de permissões, Configurações Modulares com busca, Editor de posições por segurar e arrastar, Navegação por botões/swipe/rolagem/pinça, Discador amplo com Favoritos, Atendimento automático em viva-voz, Filtro avançado de chamadas, Lupa, Lanterna, Remédios, SOS com localização e papéis de parede |
