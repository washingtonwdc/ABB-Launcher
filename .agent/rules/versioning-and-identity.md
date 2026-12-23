---
trigger: always_on
description: Regra obrigatória de versionamento SemVer (docs/VERSIONING.md) e identidade visual Papel Quente (abb_*) do ABB Launcher.
---

# Versionamento e Identidade Visual — ABB Launcher

## 1. Versionamento Obrigatório (Sem Exceção)
Siga estritamente `docs/VERSIONING.md` em todo PR, correção ou funcionalidade:
- **Toda correção de bug** exige bump de **PATCH** no `versionName` (ex.: `1.1.0` → `1.1.1`) e **+1 no `versionCode`** em `app/build.gradle.kts`.
- **Toda funcionalidade nova** exige bump de **MINOR** (zerando PATCH, ex.: `1.1.0` → `1.2.0`) e **+1 no `versionCode`**.
- **Mudança que quebra compatibilidade** exige bump de **MAJOR** e **+1 no `versionCode`**.
- **Nunca** entregue ou mergeie correção/feature sem o bump correspondente ("bump depois" é proibido).
- **Tags**: `v<versionName>` para release oficial; `teste-<data>` (ex.: `teste-2026-12-23`) para prerelease de teste.
- **Histórico**: registre toda nova versão na tabela de `docs/VERSIONING.md` no mesmo PR.

## 2. Identidade Visual Única (Papel Quente)
- Use exclusivamente a paleta **Papel Quente** definida nos tokens `abb_*` em `app/src/main/res/values/colors.xml`.
- Nenhuma tela ou componente deve inventar cores soltas fora dos tokens `abb_*`.
