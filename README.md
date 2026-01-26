# ABB Launcher 🧓📱

Um launcher Android acessível projetado para idosos, com interface simplificada e recursos de emergência.

## ✨ Funcionalidades

- 🏠 **Tela Inicial Simplificada**: Grid de 6 apps favoritos com ícones grandes
- 🆘 **Botão SOS**: Ligação de emergência com um toque + SMS com localização
- 👥 **Contatos Favoritos**: Lista de contatos marcados como favoritos
- ⚙️ **Configurações Simples**: Brilho, volume, Wi-Fi e lanterna
- 📱 **Todos os Apps**: Visualização de todos os apps instalados
- 🕐 **Relógio Grande**: Data e hora sempre visíveis
- 🔋 **Indicador de Bateria**: Status da bateria no topo

## 🎨 Design

- Alto contraste para melhor visibilidade
- Textos e ícones grandes (mínimo 20sp)
- Cores vibrantes e distintas
- Botões fáceis de tocar (mínimo 48dp)
- Tema escuro para economia de bateria

## 📋 Requisitos

- Android 7.0 (API 24) ou superior
- Permissões: Telefone, Contatos, SMS, Localização

## 🚀 Como Compilar

### Opção 1: Android Studio
1. Abra o projeto no Android Studio
2. Clique em **Build > Build APK(s)**
3. O APK estará em `app/build/outputs/apk/`

### Opção 2: Codemagic (Recomendado)
1. Faça push do código para o GitHub
2. Conecte o repositório ao [Codemagic](https://codemagic.io)
3. O build será feito automaticamente
4. Baixe o APK/AAB gerado

## 📦 Estrutura do Projeto

```
ABB/
├── app/
│   ├── src/main/
│   │   ├── java/com/abb/launcher/
│   │   │   ├── MainActivity.kt        # Tela principal
│   │   │   ├── AllAppsActivity.kt     # Lista de apps
│   │   │   ├── ContactsActivity.kt    # Contatos favoritos
│   │   │   ├── SOSActivity.kt         # Emergência
│   │   │   └── SettingsActivity.kt    # Configurações
│   │   ├── res/
│   │   │   ├── layout/                # Layouts XML
│   │   │   ├── values/                # Cores, strings, temas
│   │   │   ├── drawable/              # Ícones e shapes
│   │   │   └── mipmap/                # Ícone do app
│   │   └── AndroidManifest.xml
│   └── build.gradle.kts
├── build.gradle.kts
├── settings.gradle.kts
├── codemagic.yaml
└── README.md
```

## 📱 Como Usar

1. Instale o APK no dispositivo Android
2. Ao pressionar o botão Home, escolha "ABB Launcher"
3. Marque "Sempre" para definir como launcher padrão
4. Configure o contato de emergência na tela SOS

## 📄 Licença

MIT License - Use livremente!

## 👨‍💻 Desenvolvido por

Criado com ❤️ para facilitar o uso do smartphone por idosos.
