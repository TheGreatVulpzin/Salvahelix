# Salvahelix

Gerador de músicas aleatórias para Windows, com visual de Windows 98. Digite um nome, escolha um estilo e ele compõe uma música: o mesmo nome, com os mesmos ajustes, sempre gera a mesma música. Funciona sem internet.

![Janela principal do Salvahelix](docs/janela.png)

Feito por **Vulpzin** e **Feliperia**, com base no [SoundHelix](https://www.soundhelix.com) 0.9, de Thomas Schürger.

## O que faz

- Três estilos: Piano, Piano 2 e Percussão
- Modo automático ou manual, com BPM, tom e duração
- Liga e desliga cada instrumento, até com a música tocando
- Salva em WAV e MIDI
- Português e inglês

## Compilar

Precisa do JDK 17 ou mais novo.

| Sistema | Compilar | Abrir |
|---|---|---|
| Windows | `compilar.bat` | `abrir.bat` |
| Linux | `./compilar.sh` | `./abrir.sh` |

O resultado vai para `build/app/Salvahelix.jar`.

Para criar o `Salvahelix.exe`, compile `launcher/salva.c` com o recurso `launcher/salva.rc` (usei o [Zig](https://ziglang.org)) e coloque ao lado dele as pastas `app` e `java`, esta com um Java para Windows.

## Pastas

- `src/salvahelix`: janela, textos, geração e exportação
- `src/com/soundhelix`: o SoundHelix, com correções
- `app`: estilos em XML e banco de sons
- `res`: fonte pixelada e o programa que a gera

Para usar outros ícones, crie a pasta `app/icones` com `gerar.png`, `tocar.png`, `parar.png`, `salvar.png`, `opcoes.png` e `sobre.png`, em 16×16.

## Licença

[GPL versão 3](LICENSE). A fonte e o banco de sons têm licenças próprias: veja [licencas/Creditos.txt](licencas/Creditos.txt).
