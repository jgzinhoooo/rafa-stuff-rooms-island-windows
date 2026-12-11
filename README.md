# Rafa Stuff Rooms Island (Windows)

Versão dedicada **exclusivamente para Windows 10 e Windows 11** da ilha para desktop com futebol ao vivo, prévias animadas, lançador de aplicativos e controles de música.

> Este repositório é o porte focado somente em Windows (derivado de `jgzinhoooo/rafa-stuff-rooms-island`, sem os arquivos de Linux).

## Instalação (Windows 10 e 11)

Para instalar, extraia o projeto e abra **Island-Installer.cmd**. O **Island Installer** cria o ambiente Python, instala as dependências e cria atalhos no menu Iniciar.

Depois da instalação, use **Island Config** para escolher:

- times acompanhados;
- competições;
- alertas de gol, início, fim e notícias;
- posição da ilha;
- modo compacto;
- inicialização com o Windows.

As preferências ficam salvas em `%APPDATA%\Rafa Stuff Rooms\Island\config.json`. Para iniciar manualmente sem o instalador, ainda é possível usar **Iniciar-Windows.cmd**.

## Atualizações com segurança (Rollback)

O `windows/updater.py` verifica novas releases em `jgzinhoooo/rafa-stuff-rooms-island-windows`, valida a integridade do pacote (SHA-256 e `testzip`), executa um pré-teste (`Island.exe --smoke`) antes de substituir a instalação e faz backup automático em `Island.backup` com rollback caso a nova versão falhe.

## Recursos no Windows

O porte inclui placares e animações, atalhos do Menu Iniciar com ícones em alta resolução, indicador de bateria fraca e integração com sessões de mídia do Windows para título, artista, pausa e troca de faixa. A disponibilidade dos dados depende do player.

## Island no Android por USB

O app Android é compatível com Android 10 ou superior. A ocultação automática requer o **Island 2.0.9** ou superior no Windows. O painel fica em tela cheia, em pé ou deitado, com a tela ligada enquanto está aberto.

1. Instale o [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) no PC e habilite a depuração USB no celular.
2. Baixe o [APK do Android 1.3.2](https://github.com/jgzinhoooo/rafa-stuff-rooms-island-windows/releases/download/v2.2.0/Island-Android-1.3.2.apk). Conecte o cabo, autorize este computador no Android e instale o APK com `adb install -r Island-Android-1.3.2.apk`.
3. Execute `adb reverse tcp:8765 tcp:8765` no PC e abra o **Island** nos dois dispositivos.
4. A ilha desaparece do desktop quando o app conecta. No Android, a tela de repouso mostra relógio, data e bateria do celular sobre o papel de parede. O relógio dá lugar a uma atividade por vez, como um placar, alerta ou faixa tocando.

A partir do **Island 2.1.0**, a tela de música pode mostrar a capa e controlar a reprodução no Windows. As ações disponíveis dependem do player e da faixa atual.

No **Android 1.3.2**, a entrada do player começa pela capa e revela os controles em seguida quando a reprodução começa ou muda de faixa.

Ao fechar o app ou desconectar o cabo, a ilha volta ao desktop em alguns segundos. Se reconectar o cabo, execute o comando `adb reverse` novamente. Para usar o painel pelo navegador, abra `http://127.0.0.1:8765` no Android e marque **Modo celular (USB) · manter ilha oculta** na bandeja do Windows.

## Assistente com a sua API

Com o **Island 2.2.0** no Windows e o **Android 1.3.1** ou superior conectados por USB, abra **Assistente** no celular. Informe o endpoint, o identificador do modelo e sua chave. Salve a configuração e envie uma mensagem para iniciar a conversa.

O assistente usa o formato Chat Completions. Use o modelo habilitado na sua conta e o endpoint apropriado ao provedor.

| Provedor | Endpoint |
| --- | --- |
| OpenAI | `https://api.openai.com/v1/chat/completions` |
| Gemini | `https://generativelanguage.googleapis.com/v1beta/openai/chat/completions` |
| Outro provedor compatível | URL HTTPS fornecida por ele |

A chave fica criptografada no perfil do Windows. O provedor recebe as mensagens quando você envia uma pergunta. Cada nova pergunta inclui as mensagens recentes da conversa.

Para falar com o assistente, ative a escuta no app e permita o uso do microfone. Diga **Island**, seguido da pergunta, ou diga a pergunta logo após o app reconhecer o nome. A escuta pausa quando o app sai da tela. O serviço de voz do Android pode precisar de internet. O Island envia o texto reconhecido ao provedor da IA.

## Verificação

O fluxo em `.github/workflows/windows.yml` instala as dependências no Windows e executa o smoke test da interface (`--smoke`).

Para compilar o Android no Windows, use um JDK, o Android SDK Platform 35 e o Build Tools 35.0.0. Execute `tools/build-android.ps1 -AndroidJar <caminho-android.jar> -BuildTools <pasta-build-tools>`. O script grava o APK assinado em `android/dist` e mantém a chave local em `%LOCALAPPDATA%\IslandAndroid\signing`, para que atualizações possam ser assinadas pela mesma chave.

## Notas do Projeto / Roadmap

- **Outras competições**: suporte planejado para expandir os alertas e placares para outras competições e ligas esportivas além das atuais.

