# Salvahelix

Gerador de músicas aleatórias para Windows, em Java/Swing, com visual de Windows 98. Feito por Vulpzin e Feliperia, com base no SoundHelix 0.9 (GPL-3). Textos e conversa em português do Brasil.

## Situação

- Versão 1.1 pronta. Esta pasta é o repositório git (branch `main`). `../Salvahelix-1.1.zip` é o programa montado para Windows.
- Repositório público no GitHub: `TheGreatVulpzin/Salvahelix`, licença GPL-3.
- Versão 1.2 no branch `1.2`: pausar, volume geral, repetir, histórico e favoritos, salvar em MP3, nome sorteado ao abrir. Falta montar o pacote e publicar, com o OK do Vulpzin.

## Compilar e abrir

`compilar.bat` e `abrir.bat` (JDK 17+). Testados no Windows 10 com o JDK 21 em 28/12/2026. O resultado vai para `build/app/`.

## Release

Mesmo estilo do OpenSubRosa24. Uma tag anotada `vX.Y.Z` dispara `.github/workflows/release.yml`: compila, testa, monta `Salvahelix-<tag>.zip` com o `.sha256` e publica. A mensagem da tag vira o texto da release. Tag com `-` vira pre-release. Confirmar com o Vulpzin antes de enviar a tag.

- Local: `compilar.bat`, `tools\test.bat`, `tools\build_launcher.bat` (MSVC) e `tools\release\make_package.ps1 -Version v1.1.0`. O resultado vai para `build/package/`.
- Mudar a versão em `Lang.java` e em `launcher/salva.rc`. O pacote falha se a tag não bater.
- O zip traz `Salvahelix.exe`, `app/`, `java/` (feito com o `jlink` do JDK 21), `LICENSES/`, `LICENSE`, `LEIA-ME.txt` e `version.txt`.
- `tests/salvahelix/EngineTest.java` compara as músicas com as da 1.1. Se ele falhar, o mesmo nome passou a gerar outra música.

## Código (`src/salvahelix`)

- `App`: janela e fluxo. Posições fixas em pixels da época, multiplicadas por `W98.S`.
- `W98`: controles desenhados à mão (botões, listas, menus, janelas). Não usar o visual do sistema: o modo Clássico não existe desde o Windows 8.
- `Engine`: gera com o SoundHelix, separa uma trilha MIDI por instrumento, exporta MIDI/WAV/MP3, sorteia nomes.
- `History`: últimas 20 músicas e favoritas, no `config.properties`. Guarda só o nome e os ajustes, sem os instrumentos marcados (decisão do Vulpzin).
- `Lang`: todos os textos, em português e inglês. `&` marca a letra sublinhada.
- `Icons16`: ícones próprios da barra. `WinIcons`: lê `app/icones` e ícones do Windows do usuário.
- `src/org/apache/log4j`: substituto mínimo do log4j 1.2, de propósito.

## Cuidados

- O mesmo nome com os mesmos ajustes tem de gerar sempre a mesma música. Nada de `new Random()` sem semente na geração.
- Cada estilo tem limite de compassos (`minBars`/`maxBars` em `Engine.STYLES`). Fora dele, o SoundHelix entra em laço infinito; por isso há limite de 8 s.
- Precisa de `--add-exports java.desktop/com.sun.media.sound=ALL-UNNAMED`.
- Ao mudar as fontes em `res/`, usar `res/fonte.py` (pixels de 13 px da MS Sans Serif do Wine).
- Os ícones de `app/icones` vão no repositório, por decisão do Vulpzin (28/12/2026). São da Microsoft e a GPL não os cobre. O ícone do `.exe` é o teclado com notas, o mesmo do pacote da 1.1.
- O MP3 usa o jump3r 1.0.5 (LAME em Java, LGPL 2.1), em `app/lib`. Ele é lento: 4min53s de música levaram 73 s em um i3-5005U. O volume geral não muda os arquivos salvos.
- O exemplo Popcorn do SoundHelix ficou de fora por causa da melodia protegida.

## Preferências do Vulpzin neste projeto

- Confirmar com ele cada detalhe de design e texto antes de dar por fechado, de preferência com print.
- Fidelidade ao Windows 98, com recursos prontos quando houver.
- Barra de botões com ícones de 16x16 e texto embaixo. Sem contagem de instrumentos na barra de status. Ajustes só com "Automático" e "Manual".

## Ideias para depois da 1.2 (nenhuma aprovada ainda)

Volume por instrumento; carregar outro banco `.sf2`; gerar várias de uma vez; estilos novos; modo para jogos (loop e instrumentos separados).
