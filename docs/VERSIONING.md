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
| 2.19.0 | 31 | 2026-12-27 | Tela de apresentação inicial (Onboarding) com ilustração Nano Banana explicando permissões de forma leve (adiando PIN e Favoritos para as Configurações), subdivisão de "Aparência, voz e acessibilidade" em 3 módulos claros no Hub de Configurações (Aparência e estilo, Tela inicial e ícones, Voz e acessibilidade) revisada com swarm, e novos papéis de parede Nano Banana para Coisas Fofas e Flores |
| 2.18.0 | 30 | 2026-12-27 | Configurações reorganizadas em Hub Modular por categorias (Início Rápido, Segurança/SOS, Chamadas, Aparência/Voz e Tela/Sistema) com barra de pesquisa rápida em tempo real e navegação com Voltar para o menu |
| 2.17.0 | 29 | 2026-12-27 | Layout do Discador atualizado conforme maquete: botões simétricos `+ Adicionar` e `Apagar`, tecla `0 / +` (segurar `0` insere `+`), menu rápido ao tocar em `+ Adicionar` e seletor direto de Favoritos ao tocar em `★ Favorito` com campo vazio |
| 2.16.0 | 28 | 2026-12-27 | Módulo editor de posições na área de trabalho: opção nas Configurações para habilitar o modo segurar e arrastar (ItemTouchHelper) na Home e na Página 3, com banner "Modo edição" e botão Concluir para salvar e sair |
| 2.15.0 | 27 | 2026-12-27 | Gesto de pinça na tela inicial (fechar os dedos abre o seletor rápido de páginas com resumo; abrir os dedos volta à Página 1/topo) e toque no indicador de página para escolher qualquer tela direto |
| 2.14.0 | 26 | 2026-12-27 | Tela de Bloqueio Sênior independente da detecção de queda e sem interromper chamadas/SOS, proteção de números SOS e atendimento automático no filtro de chamadas, capacidade da Página 3 adaptada à grade selecionada, botão "Bloquear PIN agora" nas Configurações, seletor de Agenda completa no atalho do WhatsApp, aviso discreto de bateria abaixo de 15% na Home, e navegação por Swipe circular ou Rolagem contínua ao desmarcar paginação por botões |
| 2.13.0 | 25 | 2026-12-27 | Atalho direto de conversa do WhatsApp na Página 3 (selecionando dos Favoritos ou digitando o número) |
| 2.12.0 | 24 | 2026-12-27 | Viva-voz ativado por padrão ao atender ou fazer chamadas (desabilitável nas Configurações) e botão `+ Adicionar` no Modo Lista com suporte a adicionar Contato, Aplicativo ou Configurações e remover/ocultar ícones |
| 2.11.0 | 23 | 2026-12-27 | Filtro avançado de chamadas nas Configurações (modos Lista Negra, bloquear não salvos, apenas Favoritos/Lista Permitida ou somente Lista Permitida), novo modelo de cores extensível **Verde Sálvia** aplicado em todos os módulos, ícones reais nos seletores e Modo Lista aprimorado com Favoritos e `+ Adicionar`, além de alinhamento uniforme de botões em Lupa/Câmera, Lista e Discador |
| 2.10.2 | 22 | 2026-12-27 | Convite de cadastro do contato SOS movido para o próprio botão SOS inferior (com opção de desativar nas Configurações), tolerância de 1 minuto sem pedir senha ao sair das Configurações, detecção de queda desativada por padrão e bem menos sensível (padrão Baixa) com seletor e botão Salvar direto na calibração |
| 2.10.1 | 21 | 2026-12-27 | Cabeçalho da Home mais compacto sem pílula de bateria: hora ao lado do Google Assistente, leitura da hora ao segurar por 1 segundo e opção nas Configurações (desativada por padrão) para alternar a data por 1s a cada 5s no lugar da hora |
| 2.10.0 | 20 | 2026-12-27 | Papéis de parede na Home e Tela de Bloqueio (6 temas padrão + foto da galeria com cartões translúcidos), Tela de Bloqueio Sênior ao ligar a tela com relógio gigante e SOS, e Discador organizado com favoritos em 1 toque no topo |
| 2.9.0 | 19 | 2026-12-27 | Seletor de tamanho da grade de ícones (`1×3`, `2×2`, `2×3`, `3×3`) nas Configurações e organizador completo para reordenar, trocar de posição ou substituir ícones nas Páginas 1, 2 e 3 |
| 2.8.1 | 18 | 2026-12-27 | Carregamento assíncrono com indicador visual imediato e lista pesquisável com `RecyclerView` ao adicionar atalho de aplicativo |
| 2.8.0 | 17 | 2026-12-27 | Unificação das Configurações e Área da Família sem duplicidades, ativação do `NotificationReaderService`, correção do `SetupWizard`/`SmsActivity`/`ContactsActivity`/`CallActivity`, migração de todos os popups para `SeniorOptionDialog` e suporte completo a temas em todas as telas |
| 2.7.1 | 16 | 2026-12-27 | Novo popup padronizado `SeniorOptionDialog` (identidade Papel Quente, cards 18dp com ícones e botão Cancelar >= 64dp) nos fluxos de Novo Atalho |
| 2.7.0 | 15 | 2026-12-27 | Atendimento automático em viva-voz para número familiar confiável configurado nas Configurações (escuta do ambiente / conversa direta via `CallService` + `CallActivity`) |
| 2.6.0 | 14 | 2026-12-27 | Teste ao vivo da calibração de queda com solavancos do celular (`FallCalibrationTestDialog` com leitura em tempo real do acelerômetro em `g` e confirmação sem disparar SOS) |
| 2.5.1 | 13 | 2026-12-27 | Correção da tela SOS: pílula de bateria sem corte na borda direita, banner de modo teste arredondado e rótulos sem ALL-CAPS |
| 2.5.0 | 12 | 2026-12-27 | Padronização anti-slop de todos os botões (`bg_btn_standard` 18dp, `minHeight >= 64dp`, botão Voltar nunca vermelho na Lupa) e teclado numérico próprio para PIN (sem abrir o teclado do celular) |
| 2.4.0 | 11 | 2026-12-27 | Botão do Google Assistente com ícone original no topo da Home e leitura da hora ao clicar diretamente no relógio |
| 2.3.0 | 10 | 2026-12-27 | Seleção múltipla de favoritos na inicialização, módulo próprio de contatos/favoritos exibindo apenas foto e nome (sem número e sem abrir app nativo) |
| 2.2.0 | 9 | 2026-12-27 | Senha (PIN) da família solicitada na inicialização (com opção "Deixar para depois"), proteção do ícone de Configurações por senha e acesso unificado à Área da Família e PIN dentro de Configurações |
| 2.1.0 | 8 | 2026-12-27 | Compatibilidade para distribuição direta de APK (sem bloqueio antifraude do Play Protect): removidas `SEND_SMS`, `RECEIVE_SMS`, `READ_SMS` e `BIND_NOTIFICATION_LISTENER_SERVICE`; envio de SMS via app padrão (`ACTION_SENDTO`) |
| 2.0.1 | 7 | 2026-12-27 | Auditoria final: renomeação de `Theme.ABBLauncher` para `Theme.TelaFacil` e atualização do APK oficial `Tela-Facil-v2.0.1.apk` |
| 2.0.0 | 6 | 2026-12-27 | Migração completa de identidade: repositório `Tela-Facil`, `applicationId` e pacotes Kotlin `com.telafacil.launcher` |
| 1.2.2 | 5 | 2026-12-27 | Novo ícone adaptativo **Tela Fácil** (casa com 4 blocos grandes na paleta Papel Quente `#7A3E00` / `#FFF8EC`) |
| 1.2.1 | 4 | 2026-12-27 | Novo nome oficial exibido no aplicativo e documentação: **Tela Fácil** (mantendo `applicationId` `com.telafacil.launcher`) |
| 1.2.0 | 3 | 2026-12-27 | Novo layout alinhado ao preview: barra de bateria e botão Ouvir hora na Home, relógio centralizado, Desfazer em remédios, barra SOS fixa em todas as páginas, seletor inline de tempo do SOS (2s–5s) na Área da Família e temas Papel Quente / Escuro / Amarelo e Preto aplicados em todas as telas |
| 1.1.0 | 2 | 2026-12-23 | Agenda própria, foto em atalho de contato, grade fixa, correções do discador, calibrador de detecção de queda, toques próprios altos, paleta Papel Quente, comando GPS por SMS e localização no SOS |
| 1.0.0 | 1 | — | Versão inicial |
