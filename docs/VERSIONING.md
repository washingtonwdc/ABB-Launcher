# Histórico de Versionamento — ABB-Launcher

Este projeto segue **Semantic Versioning (`MAJOR.MINOR.PATCH`)** com incremento monotônico de `versionCode` a cada build/PR distribuído.

| Versão (`versionName`) | `versionCode` | Data | Tipo | Resumo das Alterações |
| :--- | :---: | :---: | :--- | :--- |
| **1.1.1** | 2 | 2026-12-26 | `PATCH` | Revisão completa e correção de 11 bugs de runtime/UX: correção do `SetupWizardActivity` (preservando a grade moderna de 12 botões), blindagem do `TouchGuard` contra vazamento de timers e reciclagem de `ViewHolder`, correção do modo sem paginação (sem perder relógio/SOS), atualização instantânea de notificações na Home, carregamento assíncrono do seletor de apps (anti-ANR), `PhoneUtils.buildTelUri` + `try/catch` em chamadas de atalhos, fallback seguro de `ROLE_HOME`, hardening de desserialização Gson e correção do aviso `ClickableViewAccessibility` no Lint. |
| **1.1.0** | 1 | 2026-12-23 | `MINOR` | Experiência sênior completa: Design System Anti-Slop, 3 páginas responsivas (incluindo Página 3 personalizável), SOS na zona do polegar com segurar configurável (2–5s) + Modo Teste, Favoritos no próprio app, Discador T9 com `+` e Desfazer, Remédios com Próxima Dose em destaque, Área da Família protegida, TTS natural pt-BR, `ROLE_HOME` e modo imersivo. |
| **1.0.0** | 1 | 2026-12-22 | `MAJOR` | Versão inicial com correções de estabilidade, segurança (SMS remoto com PIN, CallShield fail-open, Detecção de Queda), acessibilidade WCAG e integração Firebase Crashlytics. |
