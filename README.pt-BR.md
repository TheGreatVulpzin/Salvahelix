[Read the README in English here! / Leia o README em inglês aqui!](README.md)

# Salvahelix

![Versão: 1.1](https://img.shields.io/badge/vers%C3%A3o-1.1-ff69b4)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
![Language: Java](https://img.shields.io/badge/language-Java-ED8B00)
![Platform: Windows](https://img.shields.io/badge/platform-Windows-lightgrey)

### SoundHelix, mas agora para Windows modernos!

Hellooo! O Salvahelix é uma versão modificada do [SoundHelix](https://www.soundhelix.com) que compõe uma música inteira a partir de um nome.
Digite qualquer coisa, escolha um estilo e pronto, a música é gerada na hora!
Por enquanto ele é bem básico, mas eu pretendo atualizar mais no futuro com mais recursos, então fique de olho nas novas atualizações!!

![A janela do Salvahelix tocando uma música](docs/images/window-pt.png)

## O Que Tem Nele?

- **Três estilos:** Piano, Piano 2 (a grande sequência) e Percussão.
- **Sortear nome:** Sem ideia? Deixe ele inventar um.
- **Instrumentos:** Ligue e desligue cada um, até com a música tocando!
- **Salvar:** Gostou? Exporte em WAV ou MIDI, só com os instrumentos que você deixou ligados.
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
| `F7` | Tocar |
| `F8` | Parar |
| `Ctrl+S` | Salvar |
| `F1` | Sobre |

## Desenvolvimento

Você precisa do JDK 17 ou mais novo.

| Sistema | Compilar | Abrir |
| --- | --- | --- |
| Windows | `compilar.bat` | `abrir.bat` |
| Linux | `./compilar.sh` | `./abrir.sh` |

O resultado fica em `build/app/Salvahelix.jar`.

- `src/salvahelix`: a janela, os textos, a geração e a exportação.
- `src/com/soundhelix`: o SoundHelix, com correções.
- `app`: os estilos, os sons e os ícones. Para trocar um ícone, troque o `.png` em `app/icones`.
- `res`: a fonte pixelada e o script que faz ela.
- `launcher`: o código do `Salvahelix.exe`, compilado com o [Zig](https://ziglang.org).

## Créditos

- **Vulpzin** e **Feliperia:** o Salvahelix.
- **Thomas Schürger:** o [SoundHelix](https://www.soundhelix.com), que compõe as músicas.
- **Tim Brechbill:** o TimGM6mb, o banco de sons.
- **Huw D M Davies e Dmitry Timoshkov:** a fonte, do projeto [Wine](https://www.winehq.org).

## Licença

O Salvahelix está licenciado sob a GNU General Public License v3.0. Veja [LICENSE](LICENSE) para detalhes. A fonte e o banco de sons têm licenças próprias, que estão em [LICENSES/Credits.txt](LICENSES/Credits.txt).

## Aviso de IA

Este repositório foi criado com a ajuda do Claude Code para o código. Maaaaasss, eu tive que orientar bastante a caçamba da IA para fazer o que eu queria da forma que queria...
