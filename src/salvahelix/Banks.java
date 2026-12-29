package salvahelix;

import java.io.*;
import java.nio.file.Files;
import java.util.*;

/** Os bancos de sons da lista de Opcoes: os da pasta "soundfonts", ao lado do programa, e atalhos para os de outras pastas. */
final class Banks {
    static File dir() { return new File(Engine.appDir().getAbsoluteFile().getParentFile(), "soundfonts"); }
    /** Um caminho por linha. */
    private static File file() { return new File(App.cfgFile.getParentFile(), "soundfonts.txt"); }

    private static boolean inside(File f) { return dir().equals(f.getAbsoluteFile().getParentFile()); }
    private static List<File> links() {
        List<File> l = new ArrayList<>(); if (file().isFile()) try { for (String s : Files.readAllLines(file().toPath())) if (!s.isBlank()) l.add(new File(s.trim())); } catch (IOException e) { e.printStackTrace(); }
        return l;
    }
    private static void store(List<File> l) { try { file().getParentFile().mkdirs(); Files.write(file().toPath(), l.stream().map(File::getPath).toList()); } catch (IOException e) { e.printStackTrace(); } }

    static boolean linked(File f) { return f != null && links().contains(f); }
    static void link(File f) { List<File> l = links(); if (!inside(f) && !l.contains(f)) { l.add(f); store(l); } }
    /** Tira so o atalho; o arquivo continua no lugar. */
    static void unlink(File f) { List<File> l = links(); if (l.remove(f)) store(l); }

    /** Primeiro os da pasta, em ordem de nome, depois os atalhos cujo arquivo existe. */
    static List<File> all() {
        List<File> l = new ArrayList<>(); File[] in = dir().listFiles(f -> f.isFile() && f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(sf2|dls)"));
        if (in != null) { Arrays.sort(in, Comparator.comparing(f -> f.getName().toLowerCase(Locale.ROOT))); l.addAll(List.of(in)); }
        for (File f : links()) if (f.isFile() && !l.contains(f)) l.add(f);
        return l;
    }

    /** Os da pasta sao guardados so pelo nome: a pasta do programa pode mudar de lugar. */
    static String key(File f) { return inside(f) ? f.getName() : f.getPath(); }
    static File from(String key) { File f = new File(key); return f.isAbsolute() ? f : new File(dir(), key); }
}
