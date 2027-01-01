package salvahelix;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Collator;
import java.util.*;
import org.w3c.dom.*;

/**
 * Os estilos: os tres da 1.1, os outros de app/examples e os do usuario, na pasta "estilos" da configuracao.
 * O elemento salvahelix, no comeco do XML, guarda o nome, o autor e os instrumentos. O SoundHelix nao o le.
 */
final class Styles {
    /** Nunca encolhe: uma musica aberta aponta para o seu estilo pela posicao. O que sai entra em GONE. */
    static final List<Engine.Style> ALL = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final Set<Engine.Style> GONE = Collections.newSetFromMap(new IdentityHashMap<>());
    static final int VOLUME = 78, PAN = 50, GATE = 100;

    private static Engine.Part p(String pt, String en, int ch, Integer... n) { return new Engine.Part(pt, en, ch - 1, Set.of(n)); }
    static {
        String ts = "Thomas Schürger";
        ALL.add(new Engine.Style("Piano", "Piano", "Piano.xml", true, 96, 192, List.of(
            p("Melodia", "Melody", 3), p("Acompanhamento", "Accompaniment", 2), p("Arpejo", "Arpeggio", 1), p("Fundo", "Pad", 4),
            p("Baixo", "Bass", 5), p("Baixo aleatório", "Random bass", 6), p("Bateria", "Drums", 10)), List.of(), ts, 120, 144, 4, 4));
        ALL.add(new Engine.Style("Piano 2", "Piano 2", "Piano2.xml", true, 80, 200, List.of(
            p("Melodia", "Melody", 3), p("Melodia 2", "Melody 2", 4), p("Acompanhamento", "Accompaniment", 2), p("Baixo", "Bass", 1)), List.of(), ts, 120, 134, 4, 4));
        ALL.add(new Engine.Style("Percussão", "Percussion", "Percussion.xml", false, 32, 400, List.of(
            p("Bumbo", "Bass drum", 10, 36), p("Caixa e palmas", "Snare and clap", 10, 38, 39),
            p("Pratos", "Cymbals", 10, 42, 46, 49, 53), p("Tons", "Toms", 10, 41, 43, 45, 47, 48, 50),
            p("Congas e timbales", "Congas and timbales", 10, 60, 61, 62, 63, 64, 65, 66),
            p("Madeira", "Wood", 10, 75, 76, 77), p("Outros", "Others", 10)), List.of(), ts, 124, 138, 4, 4));
        File[] l = new File(Engine.appDir(), "examples").listFiles((d, n) -> n.endsWith(".xml"));
        if (l != null) { Arrays.sort(l, Comparator.comparing(File::getName)); for (File f : l) if (find(f.getName()) < 0) add(f, f.getName()); }
    }
    private static void add(File f, String key) { try { ALL.add(read(Files.readString(f.toPath(), StandardCharsets.UTF_8), key)); } catch (Exception e) { System.err.println("estilo recusado: " + f + ": " + e); } }

    // ---------- lista ----------
    static final String OWN = "estilos/";
    static File dir() { return new File(App.cfgFile.getParentFile(), "estilos"); }
    static boolean own(Engine.Style s) { return s.file().startsWith(OWN); }
    static File path(String key) { return key.startsWith(OWN) ? new File(dir(), key.substring(OWN.length())) : new File(Engine.appDir(), "examples/" + key); }
    static boolean gone(int i) { return GONE.contains(ALL.get(i)); }
    /** A posicao do estilo deste arquivo, ou -1. */
    static int find(String key) { for (int i = 0; i < ALL.size(); i++) if (!gone(i) && ALL.get(i).file().equals(key)) return i; return -1; }
    /** Entra o que apareceu na pasta do usuario e sai o que foi apagado dela. Diz se mudou algo. */
    static boolean scan() {
        boolean changed = false; File[] l = dir().listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".xml")); if (l == null) l = new File[0];
        for (int i = 0; i < ALL.size(); i++) if (own(ALL.get(i)) && !gone(i) && !path(ALL.get(i).file()).isFile()) { GONE.add(ALL.get(i)); changed = true; }
        for (File f : l) if (find(OWN + f.getName()) < 0) { int n = ALL.size(); add(f, OWN + f.getName()); changed |= ALL.size() > n; }
        return changed;
    }
    /** Grava um estilo do usuario; sem "key", cria um arquivo novo. Devolve a posicao na lista. */
    static int save(String xml, String key, String name) throws Exception {
        if (key == null) { String b = Tools.slug(name); key = OWN + b + ".xml"; for (int i = 2; path(key).exists(); i++) key = OWN + b + "-" + i + ".xml"; }
        if (!key.startsWith(OWN)) throw new IOException("estilo de fabrica: " + key); Engine.Style s = read(xml, key); File f = path(key), t = new File(f.getPath() + ".tmp"); f.getParentFile().mkdirs(); Files.writeString(t.toPath(), xml, StandardCharsets.UTF_8); Files.move(t.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        int old = find(key); ALL.add(s); int now = ALL.size() - 1; if (old >= 0) { GONE.add(ALL.get(old)); History.moved(old, now); } return now;
    }
    static boolean remove(int i) { Engine.Style s = ALL.get(i); if (!own(s) || !path(s.file()).delete() && path(s.file()).exists()) return false; GONE.add(s); hide(i, false); History.moved(i, -1); return true; }
    /** O nome, com um numero no fim se outro estilo ja o usa. */
    static String unique(String n) { String r = n; for (int i = 2; used(r); i++) r = n + " " + i; return r; }
    private static boolean used(String n) { for (int i = 0; i < ALL.size(); i++) if (!gone(i) && ALL.get(i).name().equalsIgnoreCase(n)) return true; return false; }

    private static Set<String> hiddenKeys() { Set<String> s = new LinkedHashSet<>(List.of(App.cfg("estilos.ocultos", "").split("\\|"))); s.remove(""); return s; }
    static boolean hidden(int i) { return hiddenKeys().contains(ALL.get(i).file()); }
    static void hide(int i, boolean b) { Set<String> s = hiddenKeys(); if (b) s.add(ALL.get(i).file()); else s.remove(ALL.get(i).file()); App.CFG.setProperty("estilos.ocultos", String.join("|", s)); App.store(); }
    /** Em ordem de nome. */
    static List<Integer> sorted(java.util.function.IntPredicate which) {
        List<Integer> l = new ArrayList<>(); for (int i = 0; i < ALL.size(); i++) if (!gone(i) && which.test(i)) l.add(i);
        Collator c = Collator.getInstance(Lang.pt ? new Locale("pt", "BR") : Locale.ENGLISH); l.sort(Comparator.comparing((Integer i) -> ALL.get(i).name(), c)); return l;
    }

    // ---------- leitura ----------
    /** Le um XML sem aceitar DTD nem arquivos de fora: um estilo pode vir de outra pessoa. */
    static Document parse(String xml, boolean include) throws Exception { return parse(new org.xml.sax.InputSource(new StringReader(xml.startsWith("\uFEFF") ? xml.substring(1) : xml)), include); }
    static Document parse(org.xml.sax.InputSource in0, boolean include) throws Exception {
        var f = javax.xml.parsers.DocumentBuilderFactory.newInstance(); f.setNamespaceAware(true); f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var b = f.newDocumentBuilder(); b.setErrorHandler(null); Document d = b.parse(in0);
        NodeList l = d.getElementsByTagNameNS("*", "include"); for (int i = 0; i < l.getLength(); i++) if (!((Element) l.item(i)).getAttribute("href").matches("\\.\\./includes/[\\w-]+\\.xml")) throw new IOException("include de fora: " + ((Element) l.item(i)).getAttribute("href"));
        NodeList all = d.getElementsByTagName("*"); for (int i = 0; i < all.getLength(); i++) if (((Element) all.item(i)).getAttribute("class").contains(".")) throw new IOException("classe de fora: " + ((Element) all.item(i)).getAttribute("class"));
        if (include) while (l.getLength() > 0) { // o editor precisa ver os acordes, que podem estar no arquivo comum
            Element e = (Element) l.item(0); Document in = parse(Files.readString(new File(Engine.appDir(), "includes/" + new File(e.getAttribute("href")).getName()).toPath(), StandardCharsets.UTF_8), false);
            e.getParentNode().replaceChild(d.importNode(in.getDocumentElement(), true), e); l = d.getElementsByTagNameNS("*", "include");
        }
        return d;
    }
    static List<Element> kids(Node n, String tag) { List<Element> l = new ArrayList<>(); if (n != null) for (Node c = n.getFirstChild(); c != null; c = c.getNextSibling()) if (c instanceof Element e && (tag == null || e.getNodeName().equals(tag))) l.add(e); return l; }
    static Element kid(Node n, String tag) { List<Element> l = kids(n, tag); return l.isEmpty() ? null : l.get(0); }
    static String text(Node n, String tag, String d) { Element e = kid(n, tag); return e == null || e.getTextContent().isBlank() ? d : e.getTextContent().trim(); }
    /** Menor e maior valor de um numero que pode ser sorteado. */
    static int[] range(Element e, int d) {
        if (e == null) return new int[] {d, d}; Element r = kid(e, "random");
        if (r == null) { int v = (int) Double.parseDouble(e.getTextContent().trim()); return new int[] {v, v}; }
        if (r.hasAttribute("list")) { int[] v = Arrays.stream(r.getAttribute("list").split("\\|")).mapToInt(x -> (int) Double.parseDouble(x.trim())).sorted().toArray(); return new int[] {v[0], v[v.length - 1]}; }
        return new int[] {(int) Double.parseDouble(r.getAttribute("min")), (int) Double.parseDouble(r.getAttribute("max"))};
    }
    private static int num(Element e, String a, int d) { return e.hasAttribute(a) ? Integer.parseInt(e.getAttribute(a)) : d; }

    static Engine.Style read(String xml, String key) throws Exception { return read(parse(xml, false), key); }
    static Engine.Style read(Document d, String key) throws Exception {
        Element root = d.getDocumentElement(), pl = kid(root, "player"), st = kid(root, "structure"), me = kid(root, "salvahelix"); if (pl == null || st == null || kid(root, "arrangementEngine") == null) throw new IOException("nao e um estilo do SoundHelix");
        int beats = range(kid(st, "beatsPerBar"), 4)[0], tpb = range(kid(st, "ticksPerBeat"), 4)[0]; int[] bpm = range(kid(pl, "bpm"), 120), bars = range(kid(st, "bars"), 128); if (beats < 1 || tpb < 1 || bpm[0] < 1) throw new IOException("numeros invalidos");
        List<Engine.Part> on = new ArrayList<>(), off = new ArrayList<>(); String base = new File(key).getName().replaceFirst("(?i)\\.xml$", ""), pt = base, en = base, author = ""; boolean greedy = text(kid(root, "arrangementEngine"), "constraintMode", "exact").equalsIgnoreCase("greedy");
        int min = greedy ? 16 : bars[0], max = greedy ? 400 : bars[1];
        if (me != null) {
            pt = me.getAttribute("pt"); en = me.hasAttribute("en") ? me.getAttribute("en") : pt; author = me.getAttribute("author"); min = num(me, "min", min); max = num(me, "max", max); if (pt.isBlank()) throw new IOException("estilo sem nome");
            for (Element e : kids(me, "part")) {
                Set<Integer> n = new TreeSet<>(); for (String s : e.getAttribute("pitches").split(",")) if (!s.isBlank()) n.add(Integer.parseInt(s.trim())); int ch = num(e, "channel", 0) - 1; if (ch < 0 || ch > 15) throw new IOException("canal invalido");
                Engine.Part p = new Engine.Part(e.getAttribute("pt"), e.hasAttribute("en") ? e.getAttribute("en") : e.getAttribute("pt"), ch, n, num(e, "volume", VOLUME), num(e, "pan", PAN), num(e, "force", 100), num(e, "gate", GATE)); (e.getAttribute("mute").equals("true") ? off : on).add(p);
            }
        } else { // um arquivo comum do SoundHelix: um instrumento por canal
            Set<Integer> seen = new HashSet<>(); Set<String> used = new HashSet<>();
            for (Element e : kids(pl, "map")) { int ch = num(e, "channel", 1) - 1; if (!seen.add(ch)) continue; String n = ch == 9 ? Sounds.kit() : e.hasAttribute("program") ? Sounds.name(num(e, "program", 1) - 1) : e.getAttribute("instrument"), u = n; for (int i = 2; !used.add(u); i++) u = n + " " + i; on.add(new Engine.Part(u, u, ch, Set.of())); }
        }
        if (on.isEmpty() && off.isEmpty()) throw new IOException("sem instrumentos");
        return new Engine.Style(pt, en, key, on.stream().anyMatch(p -> p.channel() != 9), min, max, List.copyOf(on), List.copyOf(off), author, bpm[0], bpm[1], beats, tpb, me == null || tpb % 2 != 0 ? 0 : Math.max(0, Math.min(100, num(me, "swing", 0))));
    }
}
