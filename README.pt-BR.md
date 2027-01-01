[Read the README in English here! / Leia o README em inglês aqui!](README.md)

# Salvahelix

![Versão: 1.4](https://img.shields.io/badge/vers%C3%A3o-1.4-ff69b4)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
![Language: Java](https://img.shields.io/badge/language-Java-ED8B00)
![Platform: Windows](https://img.shields.io/badge/platform-Windows-lightgrey)

### SoundHelix, mas agora para Windows modernos!

Hellooo! O Salvahelix é uma versão modificada do [SoundHelix](https://www.soundhelix.com) que compõe uma música inteira a partir de um nome.
Digite qualquer coisa, escolha um estilo e pronto, a música é gerada na hora!
Por enquanto ele é bem básico, mas eu pretendo atualizar mais no futuro com mais recursos, então fique de olho nas novas atualizações!!

![A janela do Salvahelix tocando uma música](docs/images/window-pt.png)

## O Que Tem Nele?

- **25 estilos:** Piano, Piano 2 (a grande sequência), Percussão, Rock, Samba, Funk americano, Techno e mais.
- **SalvaHelix Styler:** Uma DAW simples, faça o seu próprio estilo com um piano roll completo e um Channel Rack no estilo do Fruity Loops!
- **Gerenciador de Estilos:** Ouça, oculte, importe e exporte estilos.
- **Visualizador:** Barras, ondas, Geiss, MilkDrop e uma banda 3D. A banda 3D precisa do [midis2jam2](https://github.com/wyskoj/midis2jam2/releases) 2.2.0 ou mais novo instalado no seu PC.
- **Sortear nome:** Sem ideia? Deixe ele inventar um.
- **Instrumentos:** Ligue e desligue cada um, até com a música tocando!
- **Reprodução:** Pause, mude o volume ou deixe a música repetindo.
- **Mixer de volume:** Dê um volume para cada instrumento, igual no Windows antigo.
- **Histórico e favoritos:** As últimas 20 músicas ficam guardadas, e as favoritas ficam pelo tempo que você quiser.
- **Salvar:** Gostou? Exporte em WAV, MP3 ou MIDI, só com os instrumentos que você deixou ligados.
- **Gerar em lote:** Faça várias músicas de uma vez, com nomes aleatórios ou com a sua lista.
- **Exportar loop:** Salve um trecho da música que repete sem falha, ótimo para jogos! Cada instrumento pode ter o próprio arquivo.
- **Bancos de sons:** Coloque os seus arquivos `.sf2` na pasta `soundfonts` e escolha um em **Opções**.
- **Ajuda:** Aperte `F1` e veja a ajuda do programa inteiro!
- **Dois idiomas:** Português e inglês.

## Início Rápido

1. Baixe o zip mais recente (`Salvahelix-<version>.zip`) em [Releases](https://github.com/TheGreatVulpzin/Salvahelix/releases).
2. Extraia o zip em uma pasta nova.
3. Abra `Salvahelix.exe`.
4. Digite um nome, ou clique em **Sortear nome**.
5. Clique em **Tocar**. Gostou? Clique em **Salvar**!

Você não precisa instalar o Java, o zip já vem com ele embutido!

| Atalho | O que faz |
| --- | --- |
| `F5` | Gerar |
| `F6` | Sortear nome |
| `F7` | Tocar ou pausar |
| `F8` | Parar |
| `F9` | Repetir |
| `Ctrl+S` | Salvar |
| `Ctrl+D` | Adicionar aos favoritos |
| `Ctrl+H` | Histórico e favoritos |
| `Ctrl+M` | Mixer de volume |
| `Ctrl+G` | Gerar em lote |
| `Ctrl+E` | Exportar loop |
| `Ctrl+T` | Gerenciador de Estilos |
| `Ctrl+U` | Visualizador |
| `F1` | Ajuda |

## Desenvolvimento

Você precisa do JDK 17 ou mais novo.

| Sistema | Compilar | Abrir |
| --- | --- | --- |
| Windows | `compilar.bat` | `abrir.bat` |
| Linux | `./compilar.sh` | `./abrir.sh` |

O resultado fica em `build/app/Salvahelix.jar`.

- `src/salvahelix`: a janela, os textos, a geração e a exportação.
- `src/com/soundhelix`: o SoundHelix, com correções.
- `app`: os estilos, os sons, os ícones e a biblioteca de MP3. Para trocar um ícone, troque o `.png` em `app/icones`.
- `res`: a fonte pixelada e o script que faz ela.
- `launcher`: o código do `Salvahelix.exe`, compilado com o MSVC.

## Créditos

- **Vulpzin** e **Feliperia:** o Salvahelix.
- **Thomas Schürger:** o [SoundHelix](https://www.soundhelix.com), que compõe as músicas.
- **Tim Brechbill:** o TimGM6mb, o banco de sons.
- **Projeto LAME, Ken Handel, Vadym Vikulin e Hanns Holger Rutz:** o [jump3r](https://codeberg.org/sciss/jump3r), que salva os arquivos MP3.
- **Huw D M Davies e Dmitry Timoshkov:** a fonte, do projeto [Wine](https://www.winehq.org).

## Licença

O Salvahelix está licenciado sob a GNU General Public License v3.0. Veja [LICENSE](LICENSE) para detalhes. A fonte, o banco de sons e o jump3r têm licenças próprias, que estão em [LICENSES/Credits.txt](LICENSES/Credits.txt).

## Aviso de IA

Este repositório foi criado com a ajuda do Claude Code para o código. Maaaaasss, eu tive que orientar bastante a caçamba da IA para fazer o que eu queria da forma que queria...
