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

## Verificação

O fluxo em `.github/workflows/windows.yml` instala as dependências no Windows e executa o smoke test da interface (`--smoke`).

## Notas do Projeto / Roadmap

- **Outras competições**: suporte planejado para expandir os alertas e placares para outras competições e ligas esportivas além das atuais.

