# Rafa Stuff Rooms Island (Windows)

Versão dedicada **exclusivamente para Windows 10 e Windows 11** da ilha para desktop com futebol ao vivo, prévias animadas, lançador de aplicativos e controles de música.

> Este repositório é o porte focado somente em Windows (derivado de `jgzinhoooo/rafa-stuff-rooms-island`, sem os arquivos de Linux).

## Central de utilidades

Abra o botão de quatro quadrados na Island ou **Central de utilidades** no ícone da bandeja do Windows. As nove páginas são navegáveis por botões ou pelas abas:

- **Downloads:** acompanha arquivos parciais de navegadores na pasta Downloads do Windows, com tamanho gravado, velocidade estimada e gráfico. Não presume a porcentagem nem o tempo restante quando o navegador não fornece o tamanho total.
- **Bandeja:** arraste ou escolha arquivos e pastas; copie a seleção para a área de transferência ou abra a pasta de origem. Guarda somente referências da sessão e nunca deleta o arquivo original.
- **Copiados:** histórico opcional de até 20 textos, somente na memória desta sessão; desativado de fábrica. Ative em Island Config e evite copiar credenciais enquanto estiver ativo. Não compartilha o histórico com o painel Android.
- **Clima, Sol e Lua, Ar:** configure a cidade no Island Config. A previsão e os indicadores de qualidade do ar vêm do [Open-Meteo](https://open-meteo.com/) e [CAMS](https://atmosphere.copernicus.eu/), a cada 15 minutos quando configurados. A fase lunar é uma estimativa astronômica. Não usa GPS ou geolocalização por IP.
- **Calendário:** navegue entre os meses ou volte à data atual.
- **Hardware:** CPU, motor 3D da GPU, RAM, volume do usuário e taxas de rede, mesmo fora de jogos.
- **Bluetooth:** dispositivos conectados reportados pelo Windows, com nível de bateria apenas quando fornecido pelo driver.

Os indicadores de câmera e microfone consultam a atividade reportada pelo Windows para o usuário atual, sem capturar áudio ou vídeo. Podem não detectar todos os aplicativos. É possível desativá-los no Island Config. As novas páginas são exclusivas do desktop nesta etapa.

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

No ícone do Island perto do relógio, abra **Atualizações** para buscar uma versão, iniciar a instalação e acompanhar o progresso no PC, mesmo com o modo celular ativado.

## Recursos no Windows

O porte inclui placares e animações, atalhos do Menu Iniciar com ícones em alta resolução, indicador de bateria fraca e integração com sessões de mídia do Windows para título, artista, pausa e troca de faixa. A disponibilidade dos dados depende do player.

## Island no Android por USB

O app Android é compatível com Android 10 ou superior. A ocultação automática requer o **Island 2.0.9** ou superior no Windows. O painel fica em tela cheia, em pé ou deitado, com a tela ligada enquanto está aberto.

1. Instale o [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) no PC e habilite a depuração USB no celular.
2. Baixe o APK Android indicado na [release mais recente](https://github.com/jgzinhoooo/rafa-stuff-rooms-island-windows/releases/latest). Conecte o cabo, autorize este computador no Android e instale o APK com `adb install -r <arquivo-apk>`.
3. Execute `adb reverse tcp:8765 tcp:8765` no PC e abra o **Island** nos dois dispositivos.
4. A ilha desaparece do desktop quando o app conecta. No Android, a tela de repouso mostra relógio, data e bateria do celular sobre o papel de parede. O relógio dá lugar a uma atividade por vez, como um placar, alerta ou faixa tocando.

A partir do **Island 2.1.0**, a tela de música pode mostrar a capa e controlar a reprodução no Windows. As ações disponíveis dependem do player e da faixa atual.

No **Android 1.3.3**, a capa começa sozinha no centro, desliza pro lado do título e, em seguida, o painel e os controles aparecem. O player continua na tela enquanto a sessão de mídia estiver ativa no Windows, mesmo com a faixa pausada.

O painel **Gaming** mostra o jogo detectado pelo Windows e suas métricas disponíveis no PC. No Android 1.7.1, toque em **›** para abrir **Atalhos** e use a barra lateral para acessar **Automático**, **Multimídia**, **Gaming**, **Futebol**, **Controles do PC** ou **Assistente**. Use **‹** para fechar o menu.

Os placares de futebol e os avisos de partida têm prioridade na tela principal. Quando há um jogo de PC e uma faixa tocando, o modo automático alterna entre Gaming e Multimídia a cada 12 segundos. Com o **Island 2.6.0** no Windows, após 60 segundos sem atividade de teclado ou mouse, o painel automático mostra o relógio, a data e a bateria.

### Atalhos do PC

Com o **Island 2.5.0** ou superior no PC e o cabo conectado, abra o menu lateral e toque em **Atalhos** para buscar e abrir aplicativos, jogos detectados e pastas padrão do Windows. Os favoritos ficam salvos no celular.

Em **Controles do PC**, você pode ajustar ou silenciar o volume do Windows, tirar um print da tela principal e iniciar ou parar a gravação de uma janela compatível pela Xbox Game Bar. Os prints ficam em **Imagens → Island** no PC. [Recursos de captura da Xbox Game Bar](https://support.microsoft.com/pt-br/accessibility/windows/use-a-screen-reader-to-record-your-screen-with-xbox-game-bar)

### Controles Gaming no PC

Com o **Island 2.3.0** no Windows e o **Android 1.4.0**, a tela Gaming pode abrir a Xbox Game Bar e enviar os atalhos de iniciar ou parar gravação e capturar a janela do jogo. O Windows precisa disponibilizar a captura para cada ação. O painel do Moto exibe separadamente o FPS do compositor do Windows e a frequência do monitor. [Atalhos da Xbox Game Bar](https://support.microsoft.com/en-us/accessibility/windows/use-a-screen-reader-to-record-your-screen-with-xbox-game-bar)

Em um Lenovo LOQ compatível, **Modo LOQ** exibe os perfis que podem ser lidos e aplicados pelo Windows. Quando o acesso direto estiver indisponível, pode abrir o Lenovo Vantage se ele estiver instalado. [Modos de operação do Lenovo LOQ](https://download.lenovo.com/pccbbs/pubs/loq_15_16/html_en/EN/intro_operation_mode_legion.html)

**Controles rápidos** lista atalhos básicos de teclado e mouse. Bindings personalizados e experiências do Roblox podem usar outras teclas. [Minecraft](https://www.minecraft.net/en-us/article/minecraft-controls) · [Roblox](https://create.roblox.com/docs/input) · [Fortnite](https://www.hp.com/us-en/tech-takes/gaming/explainer/be-wary-of-fortnite-scams.html) · [Valorant](https://keymap.io/controls/valorant/) · [CS2](https://counterstrikego.com/guides/cs2-controls/) · [GTA V](https://www.modandkey.com/gta-5-controls) · [Arma 3](https://community.bistudio.com/wiki/Arma_3_Getting_Started)

Ao fechar o app ou desconectar o cabo, a ilha volta ao desktop em alguns segundos. Se reconectar o cabo, execute o comando `adb reverse` novamente. Para usar o painel pelo navegador, abra `http://127.0.0.1:8765` no Android e marque **Modo celular (USB) · manter ilha oculta** na bandeja do Windows.

## Assistente com a sua API

Com o **Island 2.2.2** no Windows, clique com o botão direito no ícone perto do relógio e escolha **Configurar assistente**. Informe o endpoint, o identificador do modelo e a chave. Com o cabo conectado, abra **Assistente** no Android. O app **1.3.4** ou superior atualiza a configuração mesmo com a conversa aberta. Também é possível configurar pelo próprio Android.

O assistente usa o formato Chat Completions. Use o modelo habilitado na sua conta e o endpoint apropriado ao provedor.

| Provedor | Endpoint |
| --- | --- |
| OpenAI | `https://api.openai.com/v1/chat/completions` |
| Gemini | `https://generativelanguage.googleapis.com/v1beta/openai/chat/completions` |
| Outro provedor compatível | URL HTTPS fornecida por ele |

A chave fica criptografada no perfil do Windows. Quando a configuração é feita pelo PC, só o endpoint, o modelo e o status da chave são sincronizados com o Android. O provedor recebe as mensagens quando você envia uma pergunta. Cada nova pergunta inclui as mensagens recentes da conversa.

Para falar com o assistente, ative a escuta no app e permita o uso do microfone. Diga **Island** e a pergunta de uma vez, ou diga **Island**, espere a indicação **Ouvindo seu pedido…** e faça a pergunta. A resposta aparece no chat. A escuta pausa quando o app sai da tela. O serviço de voz do Android pode precisar de internet. O Island envia o texto reconhecido ao provedor da IA.

## Verificação

O fluxo em `.github/workflows/windows.yml` instala as dependências no Windows e executa o smoke test da interface (`--smoke`).

Para compilar o Android no Windows, use um JDK, o Android SDK Platform 35 e o Build Tools 35.0.0. Execute `tools/build-android.ps1 -AndroidJar <caminho-android.jar> -BuildTools <pasta-build-tools>`. O script grava o APK assinado em `android/dist` e mantém a chave local em `%LOCALAPPDATA%\IslandAndroid\signing`, para que atualizações possam ser assinadas pela mesma chave.

## Notas do Projeto / Roadmap

- **Outras competições**: suporte planejado para expandir os alertas e placares para outras competições e ligas esportivas além das atuais.
- **Bluetooth**: opção futura. O modo requer pareamento autenticado entre os aparelhos e um canal criptografado para comandos e respostas. A chave da API fica no Windows.

