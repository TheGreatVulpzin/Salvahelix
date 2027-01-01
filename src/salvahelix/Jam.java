package salvahelix;

import java.io.File;
import java.util.*;

/** Acha o midis2jam2 instalado. A banda 3D le os modelos dele, que nao vem com o programa. */
final class Jam {
    /** O arquivo do midis2jam2, na pasta escolhida ou nas pastas de costume. Devolve null se nao achar. Demora um pouco: nao chamar na linha da tela. */
    static File find() {
        List<String> l = new ArrayList<>(); l.add(App.cfg("banda.pasta", "")); for (String s : new String[] {"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA"}) { String v = System.getenv(s); if (v != null) l.add(s.startsWith("L") ? v + "\\Programs" : v); }
        for (String s : l) if (!s.isEmpty()) { File f = in(new File(s)); if (f != null) return f; } return null;
    }
    /** O arquivo mais novo que serve, na pasta ou na subpasta "midis2jam2". */
    static File in(File dir) {
        for (File d : new File[] {dir, new File(dir, "midis2jam2")}) {
            File[] l = d.listFiles(f -> f.isFile() && f.getName().toLowerCase(Locale.ROOT).matches("midis2jam2.*\\.jar")); if (l == null) continue;
            Arrays.sort(l, Comparator.comparingLong(File::lastModified).reversed()); for (File f : l) if (Installed.fits(f)) return f;
        } return null;
    }
}
