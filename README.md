# ABB Launcher 🧓📱

Um launcher Android **inteligente e acessível**, projetado especificamente para idosos e pessoas com dificuldades visuais ou motoras. Combina uma interface simplificada com recursos avançados de configuração via IA.

## ✨ Funcionalidades Principais

### 🏠 Interface Adaptativa
- **Grid Simplificado**: Acesso rápido a até 6 atalhos essenciais (Telefone, WhatsApp, SOS, etc.).
- **Design de Alto Contraste**: Ícones grandes e textos legíveis (mínimo 20sp) para fácil visualização.
- **Performance Otimizada**: Carregamento assíncrono de ícones para evitar travamentos em dispositivos mais antigos.

### 🆘 Sistema de Emergência (SOS) Avançado
- **Acionamento Seguro**: Contagem regressiva de 5 segundos para evitar acionamentos acidentais.
- **Feedback Sensorial**:
  - 📳 **Vibração**: Feedback háptico a cada segundo da contagem.
  - 🔊 **Som**: Bipes de alerta durante a contagem.
- **Ações Automáticas**:
  - Envia SMS com localização GPS precisa (ou cache se GPS indisponível).
  - Realiza chamada automática para o contato de emergência.
  - Mantém a tela ligada durante toda a operação de emergência.

### 🤖 Configuração Assistida por IA
- **Setup Wizard**: Um assistente inicial configura o launcher baseado nas necessidades do usuário:
  - **Baixa Visão**: Ajusta automaticamente o tamanho da fonte e contraste.
  - **Tremor nas Mãos**: Aumenta a tolerância ao toque e tamanho dos botões.
- **Perfis Personalizados**: Criação automática de arquivos de configuração (`config.json`) adaptados ao perfil.

### 🌍 Internacionalização
- Suporte completo a múltiplos idiomas (Strings extraídas para `strings.xml`).
- Detecção automática do idioma do sistema para rótulos e mensagens.

### 🛠️ Outros Recursos
- **Lupa Digital**: Ferramenta de acessibilidade com zoom e lanterna para leitura de textos pequenos.
- **Saúde e Segurança**:
  - **Lembrete de Medicamentos**: Cadastro visual de remédios com foto e alarmes.
  - **Detecção de Queda**: Monitoramento via acelerômetro com acionamento automático do SOS.
  - **Monitor de Bateria**: Alerta cuidadores via SMS se a bateria estiver crítica (< 15%).
- **Proteção e Acessibilidade**:
  - **Bloqueador de Spam**: Bloqueia chamadas de números fora da lista de contatos (configurável).
  - **Leitor de Notificações**: Lê em voz alta (TTS) mensagens do WhatsApp e outros apps selecionados.
- **Discador Integrado**: Teclas grandes e suporte a chamadas internacionais (long-press no '0' para '+').
- **Gerenciador de Permissões**: Verificação e solicitação de permissões em tempo de execução (Android 6.0+).
- **Configurações Rápidas**: Acesso facilitado a Wi-Fi, Lanterna, Brilho e Volume.

## 📋 Requisitos Técnicos

- **Android 7.0 (Nougat)** ou superior (Android 10+ recomendado).
- **Permissões Necessárias**:
  - `CALL_PHONE`: Para realizar chamadas.
  - `SEND_SMS`: Para envio de alertas SOS.
  - `ACCESS_FINE_LOCATION`: Para envio de localização no SOS.
  - `READ_CONTACTS`: Para exibir favoritos e discagem rápida.
  - `CAMERA`: Para Lupa Digital e foto de medicamentos.
  - `FOREGROUND_SERVICE`: Para detecção de quedas.

## 📦 Estrutura do Projeto

```
ABB/
├── app/
│   ├── src/main/
│   │   ├── java/com/abb/launcher/
│   │   │   ├── features/          # Novas funcionalidades modulares
│   │   │   │   ├── health/        # Lembretes, Detecção de Queda
│   │   │   │   ├── monitor/       # Monitor de Bateria
│   │   │   │   ├── remote/        # Configuração Remota via SMS
│   │   │   │   ├── shield/        # Bloqueador de Spam
│   │   │   │   └── tools/         # Lupa, Leitor de Notificações
│   │   │   ├── model/             # Modelos de dados
│   │   │   ├── ui/                # Componentes de UI
│   │   │   ├── utils/             # Utilitários
│   │   │   ├── MainActivity.kt    # Tela principal
│   │   │   └── ...
│   │   ├── res/
│   │   │   ├── layout/            # Layouts XML otimizados
│   │   │   ├── values/            # Strings (i18n), Cores
│   │   │   └── xml/               # File Provider paths
│   │   └── AndroidManifest.xml
│   └── build.gradle.kts
└── README.md
```

## 🚀 Como Compilar

### Opção 1: Android Studio (Local)
1. Clone o repositório.
2. Abra no Android Studio Ladybug (ou superior).
3. Aguarde a sincronização do Gradle.
4. Execute no dispositivo ou emulador (**Build > Run**).

### Opção 2: Linha de Comando
```bash
./gradlew assembleDebug
```
O APK será gerado em `app/build/outputs/apk/debug/`.

### 🧩 Solução de Problemas (SDK Android)
Se o Gradle falhar com erro **"SDK location not found"**, configure o caminho do SDK Android:
- **Variável de ambiente**: defina `ANDROID_HOME` (ou `ANDROID_SDK_ROOT`) apontando para o diretório do SDK.
- **Arquivo `local.properties`**: crie na raiz do projeto com o conteúdo:
  ```properties
  sdk.dir=/caminho/para/Android/Sdk
  ```
- **Caminhos padrão do SDK** (ajuste conforme o seu sistema):
  - **Windows**: `C:\\Users\\<seu-usuario>\\AppData\\Local\\Android\\Sdk`
  - **macOS**: `~/Library/Android/sdk`
  - **Linux**: `~/Android/Sdk`

Depois disso, execute novamente `./gradlew assembleDebug` (ou `gradlew.bat assembleDebug` no Windows).

## 👨‍💻 Melhorias Recentes (Changelog)

- **Performance**: Migração para **Kotlin Coroutines** no carregamento de apps e ícones (`AllAppsActivity`, `DynamicGridAdapter`).
- **Compatibilidade**: Correção da API de SMS para Android 12+ (`SmsManager`).
- **UX/UI**: 
  - Adicionado loading spinner ao carregar lista de apps.
  - Melhorado feedback visual e sonoro no modo SOS.
  - Tratamento de textos longos e internacionalização completa.
- **Novas Features**: Lupa Digital, Detector de Quedas, Lembrete de Remédios, Bloqueador de Spam, Leitor de Notificações.

## 📄 Licença

MIT License - Desenvolvido para ajudar.
