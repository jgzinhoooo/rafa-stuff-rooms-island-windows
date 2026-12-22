# Changelog — Rafa Stuff Rooms Island (Windows)

## v2.7.1
- Padroniza os créditos e metadados dos executáveis com a marca Rafa Stuff Rooms.
- Adiciona uma verificação automática de atribuição antes de gerar novas builds.

## v2.7.0
- Nova central de utilidades do desktop: downloads, bandeja de arquivos, histórico opcional de textos, clima, Sol e Lua, qualidade do ar, calendário, hardware e Bluetooth.
- Indicadores locais de câmera e microfone com nomes de aplicativos quando reportados pelo Windows.
- Player multimídia respeita as capacidades da sessão de mídia; ajustes na abertura da interface.
- Configuração de cidade e privacidade pelo Island Config. O Android permanece compatível, sem alterações de protocolo.
- Downloads e fase lunar são estimativas; dados de hardware e privacidade dependem do suporte do sistema.

## Android v1.7.1
- O menu abre em Atalhos, com a navegação lateral, Favoritos, busca e atalhos em grade.

## v2.6.0
- **Android 1.7.0** com painel lateral neon e a aba Multimídia. Use **›** para abrir o painel sobre a tela e **‹** para fechar.
- O modo automático prioriza os placares de futebol, mostra o relógio após um minuto de inatividade do PC e alterna entre Gaming e Multimídia quando há jogo e música tocando.
- A animação de entrada da mídia acompanha a troca de faixa.

## Android v1.6.1
- O botão **Menu** reúne os acessos ao painel automático, Música, Gaming, Atalhos, Controles do PC e Assistente.

## v2.5.0
- **Android 1.6.0** com lançador Atalhos. Busque apps, jogos e pastas do PC, filtre por categoria e marque favoritos no celular.
- **Controles do PC** reúne volume, captura da tela e gravação. Acesse essa tela a partir de Atalhos.

## v2.4.0
- **Android 1.5.0** com tela Atalhos para ajustar e silenciar o volume do Windows, tirar print da tela principal e iniciar ou parar a gravação pela Xbox Game Bar.
- Atalhos para Música e Gaming no celular. Os prints são salvos em Imagens → Island no PC.

## Android v1.4.1
- O Gaming aparece automaticamente quando o PC detecta um jogo e a música está pausada ou ausente. Com música tocando, o botão Gaming alterna entre as telas.
- A tela escolhida manualmente fica ativa durante o mesmo jogo, inclusive ao girar o celular.

## v2.3.0
- **Android 1.4.0** com Controles rápidos para sete jogos de PC, acesso ao modo do Lenovo LOQ e botões para overlay, gravação e captura pela Xbox Game Bar.
- O Island muda o perfil térmico quando o firmware e o Windows permitem. Quando o acesso direto estiver indisponível, o botão pode abrir o Lenovo Vantage.
- O modo Gaming detecta os executáveis comuns do Arma 3 e distingue FPS do compositor da frequência do monitor.
- Ao ouvir “Island”, o assistente indica quando o microfone está pronto para receber a pergunta e avisa se o tempo de escuta acabar.

## Android v1.3.6
- O modo de voz tenta o reconhecimento padrão do Android quando o reconhecimento offline falha.
- O Assistente aguarda a configuração do Windows antes de enviar a primeira pergunta reconhecida pela voz.

## Android v1.3.5
- Novo painel Gaming em tela cheia, com o nome do jogo detectado, barras de CPU, GPU e RAM e, quando disponíveis, FPS do compositor e frequência do monitor.
- Com uma faixa e um jogo ativos, os botões Gaming e Música permitem alternar as telas sem interromper a reprodução.

## v2.2.2
- **Configurar assistente** na bandeja do Windows permite salvar o endpoint, o modelo e a chave no PC.
- **Android 1.3.4** atualiza o status e o modelo pelo USB enquanto o assistente está aberto. A chave fica protegida no perfil do Windows.

## v2.2.1
- **Android 1.3.3** mantém o player na tela enquanto o Windows envia uma faixa, inclusive durante a pausa. Na entrada, a capa aparece sozinha, desliza pro lado do título e dá lugar ao painel completo.
- O menu **Atualizações** na bandeja do Windows oferece a busca de versões e mostra a porcentagem e a etapa do download e instalação mesmo no modo celular.

## Android v1.3.2
- Entrada animada na tela de mídia com destaque inicial na capa, seguida dos dados da faixa e controles.
- A entrada acontece no início, ao retomar a reprodução ou na troca de faixa. A animação respeita a configuração do Android.

## v2.2.0
- **Android 1.3.1** com Assistente. Configure um endpoint compatível com Chat Completions, o modelo e a própria chave no app.
- O Windows envia as mensagens ao provedor escolhido por HTTPS e protege a chave para o usuário local.
- Escuta opcional no Android para iniciar uma pergunta dizendo **Island**. O app usa o reconhecimento de voz configurado no aparelho.
- A tela de música indica quando o Island do Windows precisa de atualização para liberar os controles.

## v2.1.0
- **Android 1.2.0** com relógio, data e bateria do celular sobre um fundo de ondas violeta e azul.
- A tela de música recebe capa, faixa, artista e progresso do Windows. Os controles disponíveis são enviados ao player pelo cabo USB.
- O painel de futebol destaca o placar e exibe escudos, autores dos gols e estatísticas quando disponíveis.

## v2.0.9
- O app Android exibe uma atividade por vez em tela cheia e aceita o celular deitado. Abrir o app por USB oculta a ilha no Windows, que volta alguns segundos após a desconexão.
- O teste do executável valida a interface e a comunicação por USB antes de carregar a bandeja e iniciar os processos em segundo plano.

## v2.0.8
- Libera os objetos do Qt antes que o processo encerre e verifica a inicialização do executável antes de publicar o pacote.

## v2.0.7
- **Modo celular por USB** na bandeja do Windows. A ilha oculta a janela no PC e envia placares, eventos de futebol, música, alertas, bateria e métricas de jogos para um painel no navegador do celular.
- O painel e o Windows vêm no mesmo pacote. A conexão verifica a versão do protocolo e se recupera quando o PC volta a responder.

## v2.0.6
- **Sistema de comandos CMD (`scoreboard` e `island`)**: novos comandos instalados em `WindowsApps` (`scoreboard barcelona`, `scoreboard auto`, `island scoreboard ...`, `island focus ...`, `island devtools`, `island config`, `island logs`, `island open`).
- **Busca e priorização dinâmica de placar (`Scores.js` + `Dot.qml`)**: ao definir um time pelo CMD (`scoreboard barcelona`) ou pelo Lançador da Island, ele procura o jogo ao vivo desse time em toda a API da ESPN e o exibe no lugar do jogo atual (com aviso do próximo/último jogo caso não esteja ao vivo).

## v2.0.5
- **Metadados oficiais PE (`version_info.py`)**: `Island.exe`, `Island Installer.exe` e `Island Config.exe` agora incluem fabricante, produto, descrição, versão e copyright oficial (`Island Proprietary License`).
- **Licença no Instalador**: `LICENSE` embutida no `Island Installer.exe` e no pacote instalado, com botão **"Ver Licença"** e aviso de copyright.
- **CI preparado para assinatura digital Authenticode**: `.github/workflows/build-windows.yml` pronto para assinar os binários com `signtool.exe` assim que um certificado PFX (`WINDOWS_CERT_PFX`) for configurado nos secrets.

## v2.0.4
- **Correção definitiva de sobreposição (`HWND_TOPMOST`)**: verificação a cada `250 ms` de troca de janela em primeiro plano e janelas sobrepostas na ordem Z (`GW_HWNDPREV` + filtro `DWMWA_CLOAKED`), com repromoção forçada (`HWND_NOTOPMOST` -> `HWND_TOPMOST`) e gancho em `heightChanged` para a Island nunca ficar atrás de outros apps.

## v2.0.3
- **Novo painel expandido do Modo Gaming**: ao expandir a Island em jogo (ou na prévia), exibe card completo com nome do jogo, tempo de sessão, badge FPS/Hz, barras animadas de **CPU** (com GHz), **GPU** e **RAM** (com GB usados/total) e atalhos rápidos (`Silenciar` e `Ajustes`), além de visual aprimorado na pílula compacta.
- **Tooltips estilizados (`IslandTip`)**: substituídas as caixas padrão do sistema ("Continuar", "Pausar", botões e apps) por balões escuros arredondados combinando com as cores da Island.

## v2.0.2
- **Reabertura e recuperação automática ao abrir o app**: clicar em `Island` / `Island.exe` com uma instância já aberta agora acorda e revela a ilha na tela imediatamente (ou reinicia o processo se ele tiver travado).
- **Proteção contra fechamento acidental (`Alt+F4`)**: `QQuickView` não desaparece mais mantendo o processo preso em segundo plano.
- **Inicialização com o Windows corrigida**: define `StartupApproved\Run` como habilitado em `config.py`, corrige diretório de trabalho na inicialização do Windows, ajusta `Iniciar-Windows.cmd` para abrir `Island.exe` direto, remove `.cmd` legado do Menu Iniciar e faz o `Island Installer` fechar processos em segundo plano antes de atualizar.

## v2.0.1
- **Inteligência semântica e tolerância a erros (`LauncherIntel.js`)**: o lançador agora entende perguntas naturais, localização e erros de digitação (ex.: `hortifruti mais perto`, `ortfruti pertu`, `chorme`, `famarci perto`).
- **Recomendações inteligentes**: pesquisas de locais recomendam **Google Maps** e **Waze** no topo com correção automática (`"Entendido: ..."`), além de **Calculadora instantânea** (com cópia via `Enter`), **Clima**, **Google Shopping / Mercado Livre**, **YouTube** e **ChatGPT**.
- Busca de arquivos em `main.py` agora também ignora acentos e aceita pequenas variações de escrita.

## v1.0.38
- **Qualquer app instalado**: `apps.py` agora também lê `App Paths` do Registro do Windows (`HKLM`/`HKCU`) e `%LOCALAPPDATA%\Programs` (até 400 apps).
- **Busca de arquivos**: o lançador agora pesquisa arquivos em Área de Trabalho, Documentos, Downloads, Imagens, Músicas e Vídeos e abre direto com `Enter`.
- **Ações rápidas**: adicionadas ações integradas no lançador como **Perguntar ao ChatGPT**, **Pesquisar no Google**, **Pesquisar no YouTube**, **Bloquear tela**, **Abrir Downloads/Documentos**, **Island Config** e **Logs**.

## v1.0.37 (patch 2)
- Corrigida a lista de aplicativos em `apps.py` (removido limite antigo de 16 apps, incluída Área de Trabalho e `Get-StartApps` para encontrar apps Steam como **OBS Studio** e apps da Microsoft Store).
- Adicionado suporte em `open_app()` para abrir URLs (`steam://...`) e apps UWP (`shell:AppsFolder\...`).

## v1.0.37 (patch 1)
- Corrigido o foco automático no campo de busca do lançador (`AttachThreadInput` + `SetForegroundWindow` sem recriar a janela) para continuar digitando direto após pressionar a primeira letra na área de trabalho.
- Corrigida a exibição dos ícones dos aplicativos no lançador (removido prefixo `file:///` duplicado e adicionado badge de inicial quando não há ícone).

## v1.0.37
- Novo **Lançador de Aplicativos animado** na Island (estilo KRunner/Spotlight do Linux): quando nenhum app está selecionado na área de trabalho (`Progman`/`WorkerW`), basta digitar qualquer letra ou número para abrir a busca animada com ícones, filtro instantâneo, navegação por setas e `Enter` para abrir o aplicativo (ou clicar em `⌘` no cabeçalho).
- Descoberta de aplicativos ampliada para até 120 apps do Menu Iniciar em `apps.py`.

## v1.0.36 (patch 3)
- Tempo de exibição do `musicIntroCard` ampliado (`3,8 s` ou ajustado automaticamente ao tamanho do título) antes de abrir o player completo.
- Quando o nome da música é grande, ele rola até o final, para no fim e então anima a entrada do artista e álbum abaixo.
- Centralizados os textos (`TOCANDO AGORA`, título, artista e álbum) e arredondados os cantos das capas (`RoundedArt` com `MultiEffect`).

## v1.0.35
- Animação de música estilo **spotlight de futebol**: ao iniciar ou trocar de faixa, a Island expande (`392 px`) sem os botões de mídia, a capa surge no centro e desliza para a esquerda enquanto título, artista e álbum entram animados pela direita (com rolagem horizontal), depois transiciona suavemente para o player multimídia completo e fecha normalmente.

## v1.0.34
- Nova sequência animada ao iniciar ou trocar de música:
  1. Primeiro expande rapidamente sem botões, deslizando a capa para a esquerda enquanto título, artista e álbum surgem animados na direita (com rolagem horizontal para texto longo).
  2. Em seguida transiciona para o modo multimídia completo com controles e barra de progresso.
  3. Por fim recolhe normalmente de volta ao modo padrão.

## v1.0.33
- Animação rápida de expansão (`fastReveal`, `170 ms`) ao iniciar ou trocar de música, com capa de um lado, rolagem horizontal (marquee) para exibir o nome completo da música, artista e **álbum** (extraído via `album_title`).
- **Island Installer** agora usa apenas redirecionamento direto (`releases/latest`), funcionando 100% sem chamadas à API do GitHub.

## v1.0.32
- Adicionado fallback direto via `github.com/.../releases/latest` no **Island Installer** e no **Updater** para evitar o erro `HTTP Error 403: rate limit exceeded` da API do GitHub.

## v1.0.31
- Reforçada a prioridade de sobreposição no Windows (`HWND_TOPMOST` + `WS_EX_NOACTIVATE` via `SetWindowPos`) para manter a Island sempre na frente dos aplicativos e jogos em tela cheia sem roubar foco.

## v1.0.30
- Modo **`jogos`** agora também exibe o placar de futebol ao vivo na pílula quando nenhum jogo de PC está aberto (e alterna para CPU/GPU/RAM/FPS quando um jogo abre).
- Opção **`futebol`** destacada antes de **`jogos`** em **Preferência de exibição** no **Island Config**.

## v1.0.29
- Nos modos **`jogos`** e **`futebol`**, o placar/stats permanecem visíveis continuamente e a multimídia aparece apenas por alguns segundos quando a música muda.
- Removido o aviso repetitivo de 30 minutos no modo **`futebol`**, já que o placar fica visível o tempo todo na pílula.

## v1.0.28
- Adicionada opção **`futebol`** na **Preferência de exibição** (`multimidia`, `dot`, `jogos`, `futebol`).
- Corrigida a prioridade dos modos **`jogos`** e **`futebol`** para aparecerem na pílula mesmo quando há música tocando.

## v1.0.27
- Adicionado visualizador de **Logs de atualização** (notas de cada versão direto do GitHub e `CHANGELOG.md`) no **Island Config** e no menu da bandeja (`--logs`).

## v1.0.26
- Adicionada **Preferência de exibição** (`multimidia`, `dot`, `jogos`) no **Island Config** com atualização ao vivo.
- Adicionadas notas de roadmap no `README.md` para futuras competições esportivas.

## v1.0.25
- Texto do mini player de música centralizado quando cabe na pílula e rolagem marquee (pausa 2s + desliza para a esquerda) quando é muito grande.

## v1.0.24
- Melhoria na nitidez de imagens (`mipmap`, `smooth`, `sourceSize` ampliado e ícones 128×128).
- Adicionada fonte **Plus Jakarta Sans** em toda a interface.

## v1.0.23
- Mini player de música alternando a cada 10s entre nome da música e artista com animação vertical.

## v1.0.22
- Correção da leitura de FPS em jogos DXGI Flip-Model (como Roblox) exibindo a taxa do monitor (`Hz`) em vez de `1 FPS` falso.

## v1.0.21
- Animação suave de slide vertical + fade na troca entre `RAM` e `FPS` no Modo Gaming.

## v1.0.20
- Adicionado **Modo Gaming** automático para jogos conhecidos (Roblox, Minecraft, Valorant, CS2, GTA V, FiveM, Fortnite, LoL, etc.) com CPU, GPU e alternância RAM/FPS a cada 1s.

## v1.0.19
- Correção de UTF-8 BOM no comando `devtools-island` e sincronização do menu da bandeja em `aboutToShow`.

## v1.0.18
- Correção na comparação de versão para nunca oferecer a própria versão instalada como atualização.

## v1.0.17
- Validação `--smoke` 100% silenciosa durante atualizações e comando `devtools-island` no CMD/PowerShell.

## v1.0.16
- Trava de instância única (`Local\RafaStuffRoomsIslandMutex`) e `tray.hide()` ao sair.

## v1.0.15
- Build `--onedir` para `Island.exe` e `Island Config.exe`, eliminando erros de `python311.dll` no `Temp\_MEI`.

## v1.0.14
- Filtro de dispositivos Bluetooth realmente conectados (`DEVPKEY_Device_IsConnected`).

## v1.0.13
- Bateria de dispositivos Bluetooth em carrossel animado e retorno automático do modo música após 5s.

## v1.0.12
- Aviso de atualização sob clique (**Atualizar**) sem fechar a Island automaticamente, e seletor de 36 times populares no **Island Config**.

## v1.0.0 – v1.0.11
- Porte exclusivo para Windows 10/11, correção de ícones SVG/64px, capa de álbum via Windows Media Session, barrinha interativa de progresso, ícone próprio, inicialização com o Windows, exibição da versão instalada e sistema de atualização com validação SHA-256 + rollback automático.
