package salvahelix;

import java.util.HashMap;
import java.util.Map;

/** Todos os textos do programa, em portugues e ingles. O & marca a letra sublinhada. */
final class Lang {
    static boolean pt = true;
    private static final Map<String, String[]> T = new HashMap<>();
    private static void t(String k, String p, String e) { T.put(k, new String[] {p, e}); }
    static String get(String k, Object... a) {
        String s = T.get(k)[pt ? 0 : 1];
        for (int i = 0; i < a.length; i++) s = s.replace("{" + i + "}", String.valueOf(a[i]));
        return s;
    }
    static {
        t("file", "&Arquivo", "&File"); t("music", "&Música", "&Music"); t("tools", "&Ferramentas", "&Tools"); t("optBtn", "Opções", "Options"); t("helpBtn", "Sobre", "About"); t("saveBtn", "Salvar", "Save"); t("max", "Maximizar", "Maximize"); t("docTitle", "{0} - Salvahelix", "{0} - Salvahelix"); t("help", "A&juda", "&Help");
        t("save", "&Salvar como...", "Save &as..."); t("exit", "Sai&r", "E&xit"); t("generate", "&Gerar", "&Generate"); t("random", "Sortear &nome", "Random &name");
        t("play", "&Tocar", "&Play"); t("stop", "&Parar", "S&top"); t("settings", "&Opções...", "&Options..."); t("about", "&Sobre o Salvahelix", "&About Salvahelix");
        t("gMusic", "Música", "Music"); t("name", "Nome:", "Name:"); t("style", "Estilo:", "Style:");
        t("gAdjust", "Ajustes", "Adjustments"); t("auto", "Automático", "Automatic"); t("manual", "Manual", "Manual");
        t("key", "Tom:", "Key:"); t("length", "Duração:", "Length:"); t("minutes", "minutos", "minutes"); t("bars", "compassos", "bars");
        t("gParts", "Instrumentos", "Instruments"); t("gPlay", "Reprodução", "Playback"); t("position", "Posição na música", "Position in the song");
        t("pause", "Pa&usar", "Pa&use"); t("paused", "Pausado", "Paused"); t("repeat", "&Repetir", "R&epeat"); t("volume", "Volume: {0}%", "Volume: {0}%");
        t("history", "&Histórico", "Hi&story"); t("favAdd", "&Adicionar aos favoritos", "&Add to favorites"); t("favDel", "&Remover dos favoritos", "&Remove from favorites"); t("histAll", "&Histórico e favoritos...", "&History and favorites...");
        t("histTitle", "Histórico e favoritos", "History and favorites"); t("show", "Mostrar:", "Show:"); t("histList", "Histórico", "History"); t("favList", "Favoritos", "Favorites"); t("histNone", "Nenhuma música ainda.", "No songs yet.");
        t("favorite", "&Favoritar", "&Favorite"); t("remove", "&Remover", "&Remove"); t("clear", "&Limpar", "&Clear"); t("closeBtn", "Fechar", "Close"); t("mClear", "Deseja apagar todo o histórico?\nOs favoritos continuam.", "Do you want to clear the whole history?\nThe favorites stay.");
        t("favAdded", "Adicionada aos favoritos", "Added to favorites"); t("favRemoved", "Removida dos favoritos", "Removed from favorites");
        t("ready", "Pronto", "Ready"); t("generating", "Gerando...", "Generating..."); t("playing", "Tocando \"{0}\"", "Playing \"{0}\""); t("done", "Música gerada", "Song generated");
        t("saveTitle", "Salvar música", "Save song"); t("saveIn", "Salvar em:", "Save in:"); t("fileName", "Nome do arquivo:", "File name:"); t("type", "Tipo:", "Type:");
        t("wav", "Áudio WAV (*.wav)", "WAV audio (*.wav)"); t("mid", "Arquivo MIDI (*.mid)", "MIDI file (*.mid)"); t("mp3", "Áudio MP3 (*.mp3)", "MP3 audio (*.mp3)");
        t("browse", "P&rocurar...", "&Browse..."); t("doSave", "&Salvar", "&Save"); t("cancel", "Cancelar", "Cancel"); t("ok", "OK", "OK"); t("yes", "&Sim", "&Yes"); t("no", "&Não", "&No");
        t("saving", "Salvando", "Saving"); t("savingFile", "Salvando \"{0}\"...", "Saving \"{0}\"..."); t("saved", "\"{0}\" salvo", "\"{0}\" saved");
        t("mName", "Digite um nome para a música.", "Type a name for the song."); t("mPart", "Escolha pelo menos um instrumento.", "Choose at least one instrument.");
        t("mExists", "\"{0}\" já existe.\nDeseja substituir?", "\"{0}\" already exists.\nDo you want to replace it?");
        t("mSave", "Não foi possível salvar o arquivo.\nVerifique a pasta e o espaço em disco.", "The file could not be saved.\nCheck the folder and the disk space.");
        t("mBpm", "O BPM deve ficar entre 40 e 240.", "BPM must be between 40 and 240.");
        t("mLenMin", "Neste estilo e BPM, a duração deve\nficar entre {0} e {1} minutos.", "For this style and BPM, the length must\nbe between {0} and {1} minutes.");
        t("mLenBars", "Neste estilo, a duração deve ficar\nentre {0} e {1} compassos.", "For this style, the length must be\nbetween {0} and {1} bars.");
        t("mGen", "Não foi possível gerar a música.\nTente outro nome ou outra duração.", "The song could not be generated.\nTry another name or length.");
        t("mSound", "Não foi possível abrir a saída de som.\nVocê ainda pode salvar a música.", "The sound output could not be opened.\nYou can still save the song.");
        t("mFileName", "Digite um nome de arquivo válido.", "Type a valid file name.");
        t("aboutTitle", "Sobre o Salvahelix", "About Salvahelix"); t("version", "Versão 1.2", "Version 1.2"); t("madeBy", "Feito por Vulpzin e Feliperia.", "Made by Vulpzin and Feliperia.");
        t("based", "Baseado no SoundHelix 0.9,\nde Thomas Schürger.", "Based on SoundHelix 0.9,\nby Thomas Schürger."); t("license", "Software livre, licença GPL versão 3.", "Free software, GPL version 3 license.");
        t("setTitle", "Opções", "Options"); t("language", "Idioma:", "Language:"); t("notes", "Escrita do tom:", "Key names:"); t("defKey", "Tom padrão:", "Default key:"); t("unit", "Duração em:", "Length in:");
        t("size", "Tamanho:", "Size:"); t("sizeAuto", "Automático", "Automatic"); t("icon", "Ícone:", "Icon:"); t("change", "&Trocar...", "C&hange...");
        t("iconTitle", "Trocar ícone", "Change icon"); t("iconFile", "Arquivo:", "File:"); t("iconPick", "Escolha um ícone:", "Choose an icon:"); t("iconNone", "Nenhum ícone encontrado.", "No icons found.");
        t("min", "Minimizar", "Minimize"); t("close", "Fechar", "Close");
    }
}
