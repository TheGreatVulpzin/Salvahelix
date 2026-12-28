# Salvahelix

Gerador de músicas aleatórias para Windows, em Java/Swing, com visual de Windows 98. Feito por Vulpzin e Feliperia, com base no SoundHelix 0.9 (GPL-3). Textos e conversa em português do Brasil.

## Situação

- Versão 1.1 pronta. Esta pasta é o repositório git (branch `main`). `../Salvahelix-1.1.zip` é o programa montado para Windows.
- Repositório privado no GitHub: `TheGreatVulpzin/Salvahelix`, licença GPL-3.
- Próximo passo pedido: melhorar a interface e as funcionalidades (1.2).

## Compilar e abrir

`compilar.bat` e `abrir.bat` (JDK 17+). Testados no Windows 10 com o JDK 21 em 28/12/2026. O resultado vai para `build/app/`.

O pacote final é: `Salvahelix.exe` + `app/` (jar, estilos, sons) + `java/` (JRE 25 para Windows, tirado do pacote jdk4py do PyPI) + `LICENSES/` + `LEIA-ME.txt`. O `.exe` sai de `launcher/` com Zig: `zig rc` no `.rc` e `zig cc -target x86_64-windows-gnu -O2 -s -Wl,--subsystem,windows`.

## Código (`src/salvahelix`)

- `App`: janela e fluxo. Posições fixas em pixels da época, multiplicadas por `W98.S`.
- `W98`: controles desenhados à mão (botões, listas, menus, janelas). Não usar o visual do sistema: o modo Clássico não existe desde o Windows 8.
- `Engine`: gera com o SoundHelix, separa uma trilha MIDI por instrumento, exporta MIDI/WAV, sorteia nomes.
- `Lang`: todos os textos, em português e inglês. `&` marca a letra sublinhada.
- `Icons16`: ícones próprios da barra. `WinIcons`: lê `app/icones` e ícones do Windows do usuário.
- `src/org/apache/log4j`: substituto mínimo do log4j 1.2, de propósito.

## Cuidados

- O mesmo nome com os mesmos ajustes tem de gerar sempre a mesma música. Nada de `new Random()` sem semente na geração.
- Cada estilo tem limite de compassos (`minBars`/`maxBars` em `Engine.STYLES`). Fora dele, o SoundHelix entra em laço infinito; por isso há limite de 8 s.
- Precisa de `--add-exports java.desktop/com.sun.media.sound=ALL-UNNAMED`.
- Ao mudar as fontes em `res/`, usar `res/fonte.py` (pixels de 13 px da MS Sans Serif do Wine).
- Os ícones de `app/icones` vão no repositório, por decisão do Vulpzin (28/12/2026). São cópias do pacote "cool old icons" (`12-Projetos/Maptori/retro-editor-icons/icon-pack`). São da Microsoft e a GPL não os cobre. O ícone do `.exe` no repositório ainda é a hélice própria.
- O exemplo Popcorn do SoundHelix ficou de fora por causa da melodia protegida.

## Preferências do Vulpzin neste projeto

- Confirmar com ele cada detalhe de design e texto antes de dar por fechado, de preferência com print.
- Fidelidade ao Windows 98, com recursos prontos quando houver.
- Barra de botões com ícones de 16x16 e texto embaixo. Sem contagem de instrumentos na barra de status. Ajustes só com "Automático" e "Manual".

## Ideias para a 1.2 (nenhuma aprovada ainda)

Volume geral e por instrumento; carregar outro banco `.sf2`; histórico e favoritos; salvar em MP3/OGG; gerar várias de uma vez; estilos novos; modo para jogos (loop e instrumentos separados).
