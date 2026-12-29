[Leia o README em português aqui! / Read the README in Portuguese here!](README.pt-BR.md)

# Salvahelix

![Version: 1.3](https://img.shields.io/badge/version-1.3-ff69b4)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
![Language: Java](https://img.shields.io/badge/language-Java-ED8B00)
![Platform: Windows](https://img.shields.io/badge/platform-Windows-lightgrey)

### Soundhelix but now for modern windows!

Heyy! Salvahelix is a modified version of [SoundHelix](https://www.soundhelix.com) that composes a whole song from a name. 
Type anything, pick a style and that's it, the song is generated instantly!
Currently it is pretty bare, but I expect to update more in the future with more features, so watch for new updates!!

![The Salvahelix window playing a song](docs/images/window-en.png)

## What's in It?

- **Three styles:** Piano, Piano 2 (the great sequel) and Percussion.
- **Random name:** No ideas? Let it make one up.
- **Instruments:** Turn each one on and off, even while the song is playing!
- **Playback:** Pause, change the volume, or leave the song on repeat.
- **Volume mixer:** Give each instrument its own volume, just like in the old Windows.
- **History and favorites:** The last 20 songs are saved for you, and your favorites stay for as long as you want.
- **Save:** Liked it? Export to WAV, MP3 or MIDI, with only the instruments you left on.
- **Batch Gen:** Make a lot of songs at once, with random names or with your own list.
- **Export Loop:** Save a part of the song that repeats without a gap, great for games! Each instrument can have its own file.
- **Sound banks:** Put your `.sf2` files in the `soundfonts` folder and choose one in **Options**.
- **Two languages:** Portuguese and English.

## Quick Start

1. Download the latest zip (`Salvahelix-<version>.zip`) from [Releases](https://github.com/TheGreatVulpzin/Salvahelix/releases).
2. Extract the zip into a new folder.
3. Open `Salvahelix.exe`.
4. Type a name, or click **Random name**.
5. Click **Play**. Did you like it? Click **Save**!

You don't need to install Java, the zip already has it built-in!

| Shortcut | What it does |
| --- | --- |
| `F5` | Generate |
| `F6` | Random name |
| `F7` | Play or pause |
| `F8` | Stop |
| `F9` | Repeat |
| `Ctrl+S` | Save |
| `Ctrl+D` | Add to favorites |
| `Ctrl+H` | History and favorites |
| `Ctrl+M` | Volume mixer |
| `Ctrl+G` | Batch Gen |
| `Ctrl+E` | Export Loop |
| `F1` | About |

## Development

You need JDK 17 or newer.

| System | Build | Open |
| --- | --- | --- |
| Windows | `compilar.bat` | `abrir.bat` |
| Linux | `./compilar.sh` | `./abrir.sh` |

The result goes to `build/app/Salvahelix.jar`.

- `src/salvahelix`: the window, the texts, the generation and the export.
- `src/com/soundhelix`: SoundHelix, with fixes.
- `app`: the styles, the sounds, the icons and the MP3 library. To change an icon, replace its `.png` in `app/icones`.
- `res`: the pixel font and the script that makes it.
- `launcher`: the code of `Salvahelix.exe`, built with MSVC.

## Credits

- **Vulpzin** and **Feliperia:** Salvahelix.
- **Thomas Schürger:** [SoundHelix](https://www.soundhelix.com), which composes the songs.
- **Tim Brechbill:** TimGM6mb, the sound bank.
- **The LAME project, Ken Handel, Vadym Vikulin and Hanns Holger Rutz:** [jump3r](https://codeberg.org/sciss/jump3r), which saves the MP3 files.
- **Huw D M Davies and Dmitry Timoshkov:** the font, from the [Wine](https://www.winehq.org) project.

## License

Salvahelix is licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE) for details. The font, the sound bank and jump3r have their own licenses, listed in [LICENSES/Credits.txt](LICENSES/Credits.txt).

## AI Disclaimer

This repository was created with the help of Claude Code for the code. Howeverrr, I had to give the AI a lot of guidance to get what I wanted...
