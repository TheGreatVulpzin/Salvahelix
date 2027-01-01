package salvahelix;

import static salvahelix.Styles.*;

import com.soundhelix.misc.*;
import java.io.*;
import java.util.*;
import org.w3c.dom.*;

/** Um estilo aberto para edicao. Trabalha direto no XML do SoundHelix: o que o Styler nao conhece fica como estava. */
final class StyleDoc {
    Document d; List<Row> rows = new ArrayList<>();
    /** Uma nota do ritmo: valor, tamanho em ticks e forca ("" = maxima). */
    record Hit(String value, int len, String velocity, boolean legato) {}
    /** O ritmo de um instrumento: uma voz, ou tres quando o acorde tem um ritmo por nota. "free": o SoundHelix sorteia. */
    static final class Rhythm {
        boolean free, pad; int len; List<Hit[]> voices = new ArrayList<>();
        boolean on(int k) { for (Hit[] v : voices) if (v[k] != null) return true; return false; }
    }
    static final int CHORD = 0, BASS = 1, SINGLE = 2, RANDOM = 3, STEPS = 0, AUTO = 1, HELD = 2;

    // ---------- abrir e gravar ----------
    static StyleDoc of(Engine.Style s) throws Exception { StyleDoc x = new StyleDoc(); x.d = parse(java.nio.file.Files.readString(path(s.file()).toPath()), true); x.meta(s); return x; }
    static StyleDoc read(byte[] b, String name) throws Exception { StyleDoc x = new StyleDoc(); x.d = parse(new org.xml.sax.InputSource(new ByteArrayInputStream(b)), true); x.meta(Styles.read(x.d, name)); return x; }
    /** Um estilo em branco, sem instrumentos e sem acordes. O SoundHelix exige um acorde: "empty" marca o que so existe para ele, e os instrumentos tocam a root. */
    static StyleDoc blank(String name, String author) throws Exception {
        StyleDoc x = new StyleDoc(); x.d = parse("<SoundHelix version=\"0.9\"><salvahelix/><songNameEngine class=\"CFGSongNameEngine\"><variable name=\"songName\">Salvahelix</variable></songNameEngine><structure><bars><random min=\"96\" max=\"128\" step=\"16\"/></bars><beatsPerBar>4</beatsPerBar><ticksPerBeat>4</ticksPerBeat><maxVelocity>1000</maxVelocity></structure>"
            + "<harmonyEngine class=\"PatternHarmonyEngine\"><crossoverPitch>3</crossoverPitch><chordPattern minimizeChordDistance=\"false\" empty=\"true\">0:4:7/4</chordPattern><chordRandomTable>C</chordRandomTable></harmonyEngine>"
            + "<arrangementEngine class=\"SimpleArrangementEngine\"><constraintMode>greedy</constraintMode><maxIterations>1000</maxIterations><minActivityCount>1</minActivityCount><maxActivityCount>1</maxActivityCount><maxActivityChangeCount>2</maxActivityChangeCount><startActivityCounts>1</startActivityCounts><stopActivityCounts>1</stopActivityCounts></arrangementEngine>"
            + "<player class=\"MidiPlayer\"><bpm><random min=\"110\" max=\"130\"/></bpm><transposition><random min=\"65\" max=\"69\"/></transposition><groove>100</groove><beforePlayWaitTicks>0</beforePlayWaitTicks><afterPlayWaitTicks>0</afterPlayWaitTicks><device name=\"device1\" clockSynchronization=\"true\">Gervill</device></player></SoundHelix>", false);
        Element m = kid(x.root(), "salvahelix"); m.setAttribute("pt", name); m.setAttribute("en", name); m.setAttribute("author", author); m.setAttribute("min", "16"); m.setAttribute("max", "400");
        return x;
    }
    Element root() { return d.getDocumentElement(); }
    Element meta() { return kid(root(), "salvahelix"); }
    private Element arr() { return kid(root(), "arrangementEngine"); }
    private Element player() { return kid(root(), "player"); }
    private Element structure() { return kid(root(), "structure"); }
    Element harmony() { return kid(root(), "harmonyEngine"); }
    private Element make(String tag, String text) { Element e = d.createElement(tag); if (text != null) e.setTextContent(text); return e; }
    /** Troca o texto de um filho, criando-o se faltar. */
    private Element put(Element p, String tag, String text) { Element e = kid(p, tag); if (e == null) p.appendChild(e = make(tag, null)); e.setTextContent(text); return e; }

    String xml() {
        try {
            var t = javax.xml.transform.TransformerFactory.newInstance().newTransformer(); t.setOutputProperty("encoding", "UTF-8"); StringWriter w = new StringWriter();
            d.setXmlStandalone(true); t.transform(new javax.xml.transform.dom.DOMSource(d), new javax.xml.transform.stream.StreamResult(w)); return w.toString();
        } catch (javax.xml.transform.TransformerException e) { throw new IllegalStateException(e); }
    }
    void load(String xml) { try { d = parse(xml, false); } catch (Exception e) { throw new IllegalStateException(e); } build(); }
    Engine.Style style() throws Exception { return Styles.read(d, "estilos/previa.xml"); }

    /** Poe no arquivo o nome, o autor e os instrumentos, se ainda nao estiverem la. */
    private void meta(Engine.Style s) {
        Element m = meta();
        if (m == null) {
            root().insertBefore(m = make("salvahelix", null), root().getFirstChild()); m.setAttribute("pt", s.pt()); m.setAttribute("en", s.en()); m.setAttribute("author", s.author()); m.setAttribute("min", "" + s.minBars()); m.setAttribute("max", "" + s.maxBars());
            for (Engine.Part p : s.parts()) { Element e = make("part", null); e.setAttribute("pt", p.pt()); e.setAttribute("en", p.en()); e.setAttribute("channel", "" + (p.channel() + 1)); if (!p.pitches().isEmpty()) e.setAttribute("pitches", join(p.pitches())); m.appendChild(e); }
        }
        build();
    }
    private static String join(Collection<Integer> n) { StringJoiner j = new StringJoiner(","); for (int i : new TreeSet<>(n)) j.add("" + i); return j.toString(); }

    // ---------- instrumentos ----------
    /** Uma linha do Styler: uma trilha, ou uma peca da bateria dentro dela. */
    final class Row {
        final Element track; final int drum; Element part;
        Row(Element t, int i) { track = t; drum = i; }
        boolean isDrum() { return drum >= 0; }
        Element engine() { return kid(track, "sequenceEngine"); }
        /** Onde fica o patternEngine. */
        Element holder() { return isDrum() ? kids(engine(), "pattern").get(drum) : engine(); }
        String name() { return part.getAttribute(Lang.pt ? "pt" : "en"); }
        void name(String s) { if (!s.equals(name())) { part.setAttribute("pt", s); part.setAttribute("en", s); } }
        int get(String a, int d) { return part.hasAttribute(a) ? Integer.parseInt(part.getAttribute(a)) : d; }
        void set(String a, int v, int d) { if (v == d) part.removeAttribute(a); else part.setAttribute(a, "" + v); }
        boolean on() { return !part.getAttribute("mute").equals("true"); }
        void on(boolean b) { if (b) part.removeAttribute("mute"); else part.setAttribute("mute", "true"); }
        Element map() { String id = text(track, "instrument", ""); for (Element e : kids(player(), "map")) if (e.getAttribute("instrument").equals(id)) return e; return null; }
        int channel() { Element m = map(); return m == null || !m.hasAttribute("channel") ? 0 : Integer.parseInt(m.getAttribute("channel")) - 1; }
        int program() { Element m = map(); return m == null || !m.hasAttribute("program") ? 0 : Integer.parseInt(m.getAttribute("program")) - 1; }
        List<Integer> pitches() { if (!isDrum()) return List.of(); List<Integer> l = new ArrayList<>(); Element p = kid(holder(), "pitch"), r = kid(p, "random"); if (r == null) l.add(Integer.parseInt(p.getTextContent().trim())); else if (r.hasAttribute("list")) for (String s : r.getAttribute("list").split("[|,]")) l.add(Integer.parseInt(s.trim())); else { int[] v = range(p, 36); for (int i = v[0]; i <= v[1]; i++) l.add(i); } return l; }
        int sound() { return isDrum() ? pitches().get(0) : program(); }
        List<Element> vectors() { return kids(track, "activityVector"); }
        String vector() { List<Element> l = vectors(); return l.isEmpty() ? "" : l.get(Math.min(l.size() - 1, Math.max(0, drum))).getTextContent().trim(); }
    }
    private static boolean is(Element engine, String c) { return engine.getAttribute("class").endsWith(c + "SequenceEngine"); }
    private static boolean isDrums(Element track) { Element e = kid(track, "sequenceEngine"); return e != null && is(e, "Drum"); }

    /** Le as trilhas e da um instrumento da lista a cada linha. As pecas da bateria ficam separadas. */
    private void build() {
        rows = new ArrayList<>(); for (Element t : kids(arr(), "track")) { if (kid(t, "sequenceEngine") == null) continue; if (isDrums(t)) { int n = kids(kid(t, "sequenceEngine"), "pattern").size(); for (int i = 0; i < n; i++) if (kid(kids(kid(t, "sequenceEngine"), "pattern").get(i), "pitch") != null) rows.add(new Row(t, i)); } else rows.add(new Row(t, -1)); }
        List<Element> old = kids(meta(), "part"); Map<Row, Integer> order = new IdentityHashMap<>(); Map<String, Element> made = new LinkedHashMap<>();
        for (Row r : rows) {
            int ch = r.channel(); List<Integer> n = r.pitches(); int best = -1;
            for (int i = 0; i < old.size(); i++) { Element e = old.get(i); if (Integer.parseInt(e.getAttribute("channel")) - 1 != ch) continue; String p = e.getAttribute("pitches"); if (p.isBlank()) { if (best < 0) best = i; } else if (!n.isEmpty() && Arrays.asList(p.split(" *, *")).contains("" + n.get(0))) { best = i; break; } }
            order.put(r, best < 0 ? 999 : best); String id = ch + ":" + (r.isDrum() ? n.get(0) : ""); Element was = best < 0 ? null : old.get(best);
            r.part = made.computeIfAbsent(id, k -> {
                Element e = was == null ? make("part", null) : (Element) was.cloneNode(false); e.setAttribute("channel", "" + (ch + 1));
                if (r.isDrum()) { if (was == null || !was.getAttribute("pitches").equals(join(n))) { e.setAttribute("pt", Sounds.drum(n.get(0), true)); e.setAttribute("en", Sounds.drum(n.get(0), false)); } e.setAttribute("pitches", join(n)); }
                else if (was == null) { e.setAttribute("pt", Sounds.name(r.program(), true)); e.setAttribute("en", Sounds.name(r.program(), false)); }
                return e;
            });
        }
        rows.sort(Comparator.comparing(order::get)); for (Element e : old) meta().removeChild(e); Set<Element> in = Collections.newSetFromMap(new IdentityHashMap<>()); for (Row r : rows) if (in.add(r.part)) meta().appendChild(r.part);
    }

    private String fresh(String base, java.util.function.Predicate<String> used) { for (int i = 1; ; i++) if (!used.test(base + i)) return base + i; }
    private Element vectorOf(String name) { for (Element e : kids(arr(), "activityVector")) if (e.getAttribute("name").equals(name)) return e; return null; }
    private Element newVector(Element like) {
        Element e = like == null ? make("activityVector", null) : (Element) like.cloneNode(true); e.setAttribute("name", fresh("toca", n -> vectorOf(n) != null)); List<Element> l = kids(arr(), "activityVector"), t = kids(arr(), "track");
        arr().insertBefore(e, !l.isEmpty() ? l.get(l.size() - 1).getNextSibling() : t.isEmpty() ? null : t.get(0)); return e;
    }
    /** Com restricoes frouxas, qualquer mudanca do usuario ainda gera musica. "more": quantos vetores entraram ou sairam. */
    private void loose(int more) {
        put(arr(), "constraintMode", "greedy"); put(arr(), "maxIterations", "1000"); int all = Math.max(1, kids(arr(), "activityVector").size());
        if (more != 0) { int max = Math.max(1, Math.min(all, range(kid(arr(), "maxActivityCount"), all)[1] + more)); put(arr(), "maxActivityCount", "" + max); put(arr(), "minActivityCount", "" + Math.min(max, range(kid(arr(), "minActivityCount"), 1)[0])); }
        int max = range(kid(arr(), "maxActivityCount"), all)[1], min = Math.min(max, range(kid(arr(), "minActivityCount"), 1)[0]), step = range(kid(arr(), "maxActivityChangeCount"), 2)[0]; if (step < 1) put(arr(), "maxActivityChangeCount", "1");
        for (String t : new String[] {"startActivityCounts", "stopActivityCounts"}) { // longe demais do minimo, o SoundHelix nunca acha a proxima quantidade
            Element e = kid(arr(), t); if (e == null) continue; Element r = kid(e, "random"); java.util.function.UnaryOperator<String> fix = v -> java.util.regex.Pattern.compile("\\d+").matcher(v).replaceAll(m -> "" + Math.max(Math.max(1, min - 1), Math.min(max, Integer.parseInt(m.group()))));
            if (r == null) e.setTextContent(fix.apply(e.getTextContent())); else if (r.hasAttribute("list")) r.setAttribute("list", fix.apply(r.getAttribute("list"))); else for (String x : new String[] {"min", "max"}) r.setAttribute(x, fix.apply(r.getAttribute(x)));
        }
        meta().setAttribute("min", "16"); meta().setAttribute("max", "400");
    }
    /** De 0 a 100: a parte da musica em que o instrumento toca. */
    int presence(Row r) { Element e = vectorOf(r.vector()); if (e == null) return 50; int lo = pct(e, "minActive", 0), hi = pct(e, "maxActive", 100); return (lo + hi) / 2; }
    private static int pct(Element e, String tag, int d) { try { return Math.max(0, Math.min(100, range(kid(e, tag), d)[0])); } catch (RuntimeException x) { return d; } }
    void presence(Row r, int v) {
        if (v == presence(r)) return; Element e = vectorOf(r.vector()); int users = 0; for (Row x : rows) if (x.vector().equals(r.vector())) users++;
        if (e == null || users > 1) { e = newVector(e); r.vectors().get(Math.min(r.vectors().size() - 1, Math.max(0, r.drum))).setTextContent(e.getAttribute("name")); loose(1); } else loose(0);
        int lo = Math.max(0, v - 10), hi = Math.min(100, v + 10); put(e, "minActive", "" + (lo + Math.max(0, 2 * v - lo - hi))); put(e, "maxActive", "" + (hi - Math.max(0, lo + hi - 2 * v))); kid(e, "minActive").removeAttribute("allowInactive");
    }
    void sound(Row r, int v) {
        boolean auto = bare(r.name()).equals(r.isDrum() ? Sounds.drum(r.sound()) : Sounds.name(r.program()));
        if (r.isDrum()) { put(r.holder(), "pitch", "" + v); r.part.setAttribute("pitches", "" + v); } else r.map().setAttribute("program", "" + (v + 1));
        if (auto) { r.part.setAttribute("pt", r.isDrum() ? Sounds.drum(v, true) : Sounds.name(v, true)); r.part.setAttribute("en", r.isDrum() ? Sounds.drum(v, false) : Sounds.name(v, false)); number(r); }
    }
    private static String bare(String n) { return n.replaceFirst(" \\(\\d+\\)$", ""); }
    /** Dois instrumentos com o mesmo nome confundem: o segundo vira "Piano (2)". */
    private Row number(Row me) {
        for (String l : new String[] {"pt", "en"}) { String b = bare(me.part.getAttribute(l)), n = b; for (int i = 2; ; i++) { String t = n; if (rows.stream().noneMatch(r -> r.part != me.part && r.part.getAttribute(l).equals(t))) break; n = b + " (" + i + ")"; } me.part.setAttribute(l, n); } return me;
    }
    /** Muda a posicao na lista. A musica continua a mesma: so a ordem dos nomes no arquivo muda. */
    void move(int from, int to) { Element p = rows.get(from).part, q = rows.get(to).part; if (p == q) return; meta().removeChild(p); meta().insertBefore(p, to > from ? q.getNextSibling() : q); build(); }
    /** Os sons parecidos da bateria, para a copia de uma peca. */
    private static final int[][] LIKE = {{35, 36}, {38, 40, 37, 39}, {42, 44, 46}, {49, 57, 55, 52}, {51, 59, 53}, {41, 43, 45, 47, 48, 50}, {60, 61}, {62, 63, 64}, {65, 66}, {67, 68}, {69, 70}, {71, 72}, {73, 74}, {75, 76, 77}, {78, 79}, {80, 81}};
    private int like(int pitch) { for (int[] l : LIKE) for (int p : l) if (p == pitch) for (int x : l) if (!taken(null, x)) return x; return freeDrum(); }
    /**
     * Outra faixa igual, logo abaixo, com os seus proprios ajustes. Ela toca nas mesmas partes da musica. Uma peca da
     * bateria ganha um som parecido: no MIDI, duas pecas com o mesmo som seriam uma so.
     */
    Row copy(Row r) {
        Element t = (Element) r.track.cloneNode(true); NamedNodeMap was = r.part.cloneNode(false).getAttributes(); int at = rows.indexOf(r);
        String old = text(r.track, "instrument", ""), id = fresh("som", n -> kids(player(), "map").stream().anyMatch(e -> e.getAttribute("instrument").equals(n))); put(t, "instrument", id);
        Element m = (Element) r.map().cloneNode(true); m.setAttribute("instrument", id); player().insertBefore(m, r.map().getNextSibling());
        if (r.isDrum()) {
            int p = like(r.sound()); Element e = kid(t, "sequenceEngine"), v = make("activityVector", r.vector()); List<Element> l = kids(e, "pattern"); for (Element x : kids(e, null)) if (x != l.get(r.drum)) e.removeChild(x); put(l.get(r.drum), "pitch", "" + p); for (Element x : kids(t, "activityVector")) t.removeChild(x); t.appendChild(v);
        } else {
            String from = "" + (r.channel() + 1), ch = "" + (freeChannel() + 1); m.setAttribute("channel", ch);
            for (Element e : kids(player(), null)) { // os efeitos do instrumento vao junto
                String n = e.getNodeName().toLowerCase(Locale.ROOT); Element c = (Element) e.cloneNode(true);
                if (n.equals("controllervalue") && e.getAttribute("channel").equals(from)) c.setAttribute("channel", ch); else if (n.endsWith("lfo") && text(e, "instrument", "").equals(old)) put(c, "instrument", id); else if (n.endsWith("lfo") && e.getAttribute("instrument").equals(old)) c.setAttribute("instrument", id); else continue; player().insertBefore(c, e.getNextSibling());
            }
        }
        arr().appendChild(t); Row n = last(t); boolean drum = r.isDrum() && bare(was.getNamedItem(Lang.pt ? "pt" : "en").getNodeValue()).equals(Sounds.drum(r.sound()));
        for (int i = 0; i < was.getLength(); i++) { String k = was.item(i).getNodeName(); if (!k.equals("channel") && !k.equals("pitches") && !(drum && (k.equals("pt") || k.equals("en")))) n.part.setAttribute(k, was.item(i).getNodeValue()); }
        number(n); while (at + 1 < rows.size() && rows.get(at + 1).part == rows.get(at).part) at++; move(rows.indexOf(n), at + 1); for (Row x : rows) if (x.track == t) return x; throw new IllegalStateException();
    }
    /** Outra linha ja usa esta peca da bateria? */
    boolean taken(Row me, int pitch) { for (Row r : rows) if (r != me && r.isDrum() && r.pitches().contains(pitch)) return true; return false; }

    /** A nota que o instrumento toca no lugar do C4 (60). Fora do C, ele sai do tom dos outros: foi pedido assim. */
    int root(Row r) { return 60 + range(kid(r.track, "transposition"), 0)[0]; }
    void root(Row r, int note) { put(r.track, "transposition", "" + (note - 60)); }
    int octave(Row r) { return 4 + Math.floorDiv(range(kid(r.track, "transposition"), 0)[0], 12); }
    void octave(Row r, int o) { put(r.track, "transposition", "" + ((o - 4) * 12 + Math.floorMod(range(kid(r.track, "transposition"), 0)[0], 12))); }

    private Row track(int channel, int program, String engine) {
        String id = fresh("som", n -> kids(player(), "map").stream().anyMatch(e -> e.getAttribute("instrument").equals(n))); Element t = make("track", null), m = make("map", null), s = make("sequenceEngine", null), v = newVector(null), dev = kid(player(), "device");
        m.setAttribute("instrument", id); m.setAttribute("device", dev == null ? "device1" : dev.getAttribute("name")); m.setAttribute("channel", "" + (channel + 1)); if (program >= 0) m.setAttribute("program", "" + (program + 1));
        List<Element> maps = kids(player(), "map"); player().insertBefore(m, maps.isEmpty() ? null : maps.get(maps.size() - 1).getNextSibling());
        v.appendChild(make("minActive", "40")); v.appendChild(make("maxActive", "80")); s.setAttribute("class", engine + "SequenceEngine"); t.appendChild(make("instrument", id)); t.appendChild(make("velocity", "" + Math.max(1, range(kid(structure(), "maxVelocity"), 32767)[0] * 7 / 10))); t.appendChild(s); t.appendChild(make("activityVector", v.getAttribute("name"))); arr().appendChild(t); loose(kids(arr(), "activityVector").size() > 1 ? 1 : 0); return new Row(t, -1);
    }
    private Row last(Element t) { build(); for (Row r : rows) if (r.track == t) return r; throw new IllegalStateException(); }
    /** Um canal livre, ou -1: o MIDI so tem 15 fora da bateria. */
    int freeChannel() { Set<Integer> u = new HashSet<>(); for (Element m : kids(player(), "map")) u.add(Integer.parseInt(m.getAttribute("channel")) - 1); for (int c = 0; c < 16; c++) if (c != 9 && !u.contains(c)) return c; return -1; }
    Row addInstrument(int program, int kind) { Row r = track(freeChannel(), program, "Pattern"); Rhythm q = empty(barTicks()); kind(r, kind, q); if (kind == BASS) octave(r, 2); return number(last(r.track)); }
    Row addDrum(int pitch) { Row r = track(9, -1, "Drum"); Element p = make("pattern", null); p.appendChild(make("pitch", "" + pitch)); p.appendChild(engine("-/" + barTicks())); r.engine().appendChild(p); return last(r.track); }
    /** A primeira peca da bateria que ninguem usa, das mais comuns para as mais raras; -1 se acabaram. */
    int freeDrum() { for (int p : new int[] {36, 38, 42, 46, 39, 49, 54, 45, 48, 41, 37, 51, 56, 70, 69, 63, 64, 62, 75, 76, 77}) if (!taken(null, p)) return p; for (int p = Sounds.FIRST; p <= Sounds.LAST; p++) if (!taken(null, p)) return p; return -1; }

    void remove(Row r) {
        Element eng = r.engine(); String id = text(r.track, "instrument", ""), vec = r.vector();
        if (r.isDrum() && kids(eng, "pattern").size() > 1) { eng.removeChild(r.holder()); if (r.vectors().size() > 1) r.track.removeChild(r.vectors().get(r.drum)); for (Element c : kids(eng, "conditionalPattern")) if (!shift(c, r.drum)) eng.removeChild(c); }
        else {
            arr().removeChild(r.track);
            if (kids(arr(), "track").stream().noneMatch(t -> text(t, "instrument", "").equals(id))) { if (r.map() != null) player().removeChild(r.map()); lfo("instrument", id); }
        }
        if (kids(arr(), "track").stream().noneMatch(t -> kids(t, "activityVector").stream().anyMatch(v -> v.getTextContent().trim().equals(vec)))) { Element v = vectorOf(vec); if (v != null) arr().removeChild(v); lfo("activityVector", vec); loose(-1); } else loose(0);
        kept.clear(); notes.clear(); build();
    }
    /** Tira os efeitos que apontam para algo que saiu. */
    private void lfo(String tag, String name) { for (Element e : kids(player(), null)) if (e.getNodeName().toLowerCase(Locale.ROOT).endsWith("lfo") && (text(e, tag, "").equals(name) || e.getAttribute(tag).equals(name))) player().removeChild(e); }
    /** Ajusta uma virada da bateria quando a peca "i" sai. Devolve false se a virada era dela. */
    private boolean shift(Element c, int i) {
        try {
            Element t = kid(c, "target"); StringJoiner j = new StringJoiner(","); for (String s : t.getTextContent().split(",")) { int k = Integer.parseInt(s.trim()); if (k == i) return false; j.add("" + (k > i ? k - 1 : k)); } t.setTextContent(j.toString());
            for (String tag : new String[] {"condition", "precondition", "postcondition"}) for (Element e : kids(c, tag)) { if (kid(e, "random") != null) return false; StringJoiner side = new StringJoiner(">"); for (String s : e.getTextContent().trim().split(">")) { if (s.length() <= i || s.contains(",")) return false; side.add(s.substring(0, i) + s.substring(i + 1)); } e.setTextContent(side.toString()); }
            return true;
        } catch (RuntimeException e) { return false; }
    }

    // ---------- ritmo ----------
    int beats() { return range(kid(structure(), "beatsPerBar"), 4)[0]; }
    int ticks() { return range(kid(structure(), "ticksPerBeat"), 4)[0]; }
    int barTicks() { return beats() * ticks(); }
    static Rhythm empty(int len) { Rhythm r = new Rhythm(); r.len = len; r.voices.add(new Hit[len]); return r; }
    private Element engine(String pattern) { Element e = make("patternEngine", null); e.setAttribute("class", "StringPatternEngine"); e.appendChild(make("string", pattern)); return e; }

    /** O ritmo mostrado: a primeira variante, quando ha mais de uma. */
    Rhythm rhythm(Row r) {
        Rhythm q = new Rhythm(); Element h = r.holder(), e = r.engine(); int bar = barTicks();
        try {
            if (!r.isDrum() && is(e, "Pad")) { q = empty(bar); q.pad = true; q.voices.get(0)[0] = new Hit("0", bar, "", false); return q; }
            List<Element> pe; Element g = kid(h, "patternEngines"); boolean arp = !r.isDrum() && is(e, "Arpeggio");
            if (g != null) pe = kids(g, "patternEngine"); else pe = kids(h, "patternEngine").subList(0, 1);
            List<Hit[]> v = new ArrayList<>(); for (Element p : pe) v.add(notes(p));
            if (arp) { Hit[] best = v.get(0); for (Hit[] x : v) if (x.length == bar || best.length != bar && x.length > best.length) best = x; v = new ArrayList<>(); v.add(best); }
            int len = 1; for (Hit[] x : v) len = lcm(len, x.length); if (len > 1024) throw new IllegalArgumentException("ritmo longo demais"); q.len = len; while (q.len < bar && bar % q.len == 0) q.len = Math.min(bar, q.len * 2 <= bar && bar % (q.len * 2) == 0 ? q.len * 2 : bar);
            for (Hit[] x : v) { Hit[] y = new Hit[q.len]; for (int i = 0; i < q.len; i++) y[i] = x[i % x.length]; q.voices.add(y); } return q;
        } catch (RuntimeException x) { q = empty(bar); q.free = true; return q; }
    }
    private static int lcm(int a, int b) { int x = a, y = b; while (y != 0) { int t = x % y; x = y; y = t; } return a / x * b; }
    private Hit[] notes(Element pe) {
        if (!pe.getAttribute("class").equals("StringPatternEngine")) throw new IllegalArgumentException("sorteado"); Element s = kid(pe, "string"), rnd = kid(s, "random"); String t = rnd == null ? s.getTextContent() : rnd.getAttribute("list").split("\\|")[0];
        int own = s.hasAttribute("ticksPerBeat") ? Integer.parseInt(s.getAttribute("ticksPerBeat")) : ticks(); if (own < 1) own = ticks(); return hits(t, own, ticks());
    }
    private static Hit[] hits(String t, int own, int ticks) {
        List<Hit> l = new ArrayList<>();
        for (String x : Pattern.expand(t.replaceAll("\\s+", "")).split(",")) {
            String[] a = x.split(":"), b = a[0].split("/"); int n = b.length > 1 ? Integer.parseInt(b[1]) : 1; if (n * ticks % own != 0) throw new IllegalArgumentException("ticks"); n = n * ticks / own; boolean lg = b[0].endsWith("~"); String v = lg ? b[0].substring(0, b[0].length() - 1) : b[0];
            l.add(v.equals("-") ? null : new Hit(v, n, a.length > 1 ? a[1] : "", lg)); for (int i = 1; i < n; i++) l.add(null);
        }
        return l.toArray(new Hit[0]);
    }
    static String write(Hit[] v) {
        StringJoiner j = new StringJoiner(","); for (int i = 0; i < v.length; ) {
            int next = i + 1; while (next < v.length && v[next] == null) next++; int room = next - i;
            if (v[i] == null) { j.add(room == 1 ? "-" : "-/" + room); i = next; continue; }
            Hit h = v[i]; int n = Math.max(1, Math.min(h.len, room)); j.add(h.value + (h.legato && n == room ? "~" : "") + (n == 1 ? "" : "/" + n) + (h.velocity.isEmpty() ? "" : ":" + h.velocity)); if (room > n) j.add(room - n == 1 ? "-" : "-/" + (room - n)); i = next;
        }
        return j.toString();
    }
    /** Liga ou desliga um passo. O ritmo passa a ser so este, sem as outras variantes. */
    void set(Row r, int k, boolean on) {
        Rhythm q = rhythm(r); if (q.free) q = empty(q.len); if (q.on(k) == on && !q.pad) return;
        int next = k + 1; while (next < q.len && !q.on(next)) next++; int len = Math.max(1, Math.min(next - k, ticks()));
        for (int vi = 0; vi < q.voices.size(); vi++) { Hit[] v = q.voices.get(vi); if (!on) { v[k] = null; continue; } Hit near = null; for (int i = 1; i <= q.len && near == null; i++) near = v[Math.floorMod(k - i, q.len)]; String val = r.isDrum() || near == null ? q.voices.size() > 1 ? "" + vi : first(r) : near.value; v[k] = new Hit(val.equals("+") || val.equals("*") ? "#" : val, len, near == null ? "" : near.velocity, false); }
        rhythm(r, q);
    }
    private String first(Row r) { return !r.isDrum() && is(r.engine(), "Melody") ? "#" : "0"; }
    void rhythm(Row r, Rhythm q) {
        if (mode(r) != STEPS) keep(r); Element h = r.holder(), e = r.engine(); boolean multi = !r.isDrum() && is(e, "MultiPattern");
        if (!r.isDrum() && is(e, "Pad")) { boolean one = kind(r) == BASS; e.setAttribute("class", one ? "PatternSequenceEngine" : "ChordSequenceEngine"); for (String t : new String[] {"retriggerPitches", "obeyChordSections", "velocity", one ? "offsets" : "velocity"}) if (kid(e, t) != null) e.removeChild(kid(e, t)); }
        if (!r.isDrum() && is(e, "Arpeggio")) e.setAttribute("class", "PatternSequenceEngine");
        for (Element x : kids(h, "patternEngines")) h.removeChild(x); for (Element x : kids(h, "patternEngine")) h.removeChild(x);
        if (multi) { Element g = make("patternEngines", null); for (Hit[] v : q.voices) g.appendChild(engine(write(v))); h.appendChild(g); } else h.appendChild(engine(write(q.voices.get(0))));
    }

    // ---------- passos, automatico e continuo ----------
    /** O ritmo que cada instrumento tinha em cada modo, para trocar de modo e voltar sem perder nada. */
    private final Map<String, Element> kept = new HashMap<>(); /** As notas de quem esta no continuo, que so toca o acorde ou a nota principal. */ private final Map<String, Integer> notes = new HashMap<>();
    /** Duas trilhas podem usar o mesmo instrumento: a posicao tambem conta. */
    private String id(Row r) { return kids(arr(), "track").indexOf(r.track) + ":" + text(r.track, "instrument", ""); }
    private int notes(Row r, int mode) { int k = kind(r); return mode == HELD && k == BASS ? notes.getOrDefault(id(r), k) : k; }
    int mode(Row r) { Rhythm q = rhythm(r); return q.pad ? HELD : q.free ? AUTO : STEPS; }
    private String place(Row r, int m) { return id(r) + ":" + (r.isDrum() ? r.sound() : "") + ":" + beats() + "x" + ticks() + ":" + m; }
    private void keep(Row r) { int m = mode(r); kept.put(place(r, m), (Element) r.holder().cloneNode(true)); }
    /** Passos: a pessoa monta o ritmo. Automatico: o SoundHelix sorteia. Continuo: cada nota dura o acorde inteiro. */
    void mode(Row r, int m) {
        int now = mode(r); if (m == now || m == HELD && r.isDrum()) return; int k = r.isDrum() ? BASS : notes(r, now); Element old = kept.get(place(r, m)); keep(r); if (m == HELD) notes.put(id(r), k);
        if (old != null) { swap(r, old); return; }
        if (m == HELD) { held(r, k); return; }
        Rhythm q = empty(barTicks()); int n = 0; for (int i = 0; i < q.len; i += ticks()) q.voices.get(0)[i] = new Hit(k == RANDOM ? "#" : k == SINGLE ? "" + new int[] {0, 1, 2, 1}[n++ % 4] : "0", ticks(), "", false);
        if (!r.isDrum() && (is(r.engine(), "MultiPattern") || now == HELD && k != CHORD)) kind(r, k, q); else rhythm(r, q); if (m == AUTO) r.holder().replaceChild(random(r.isDrum() ? -1 : k), kid(r.holder(), "patternEngine"));
    }
    private void swap(Row r, Element old) { Element h = r.holder(); h.getParentNode().replaceChild(d.importNode(old, true), h); }
    /** Um acorde inteiro, ou so a nota principal. */
    private void held(Row r, int k) { Element e = r.engine(); String all = is(e, "Chord") ? text(e, "offsets", "0,1,2") : "0,1,2"; while (e.hasChildNodes()) e.removeChild(e.getFirstChild()); e.setAttribute("class", "PadSequenceEngine"); e.appendChild(make("offsets", k == CHORD ? all : "0")); }
    /** Um ritmo que o SoundHelix sorteia em cada musica: quatro compassos, com o mesmo comeco. */
    private Element random(int k) {
        int bar = barTicks(), u = Math.max(1, ticks() / 4), max = range(kid(structure(), "maxVelocity"), 32767)[0]; Element e = make("patternEngine", null); e.setAttribute("class", "RandomPatternEngine"); String two = u + "," + 2 * u;
        String[] v = {"uniquePatternParts", "false", "patternTicks", "" + bar, "patternString", "A1,A2,A1,A3", "noteProbability", k == CHORD ? "50" : "60", "legatoProbability", "0", "minVelocity", "" + Math.max(1, max * 7 / 10), "maxVelocity", "" + max, "minActiveTicks", "" + Math.max(1, bar / 4), "maxActiveTicks", "" + bar,
            "offsets", k == SINGLE ? "0,1,2" : k == RANDOM ? "#,#,+" : "0", "noteLengths", k < 0 ? "" + u : k == CHORD ? 2 * u + "," + 4 * u : two, "pauseLengths", k == CHORD ? "" + 2 * u : two, "pitchVelocityCorrelation", "0", "velocityExponent", "1"};
        for (int i = 0; i < v.length; i += 2) e.appendChild(make(v[i], v[i + 1])); return e;
    }

    int kind(Row r) {
        Element e = r.engine(); if (is(e, "Pad")) return text(e, "offsets", "0,1,2").contains(",") ? CHORD : BASS; if (is(e, "Chord") || is(e, "MultiPattern")) return CHORD; if (is(e, "Melody")) return RANDOM; if (is(e, "Arpeggio")) return SINGLE;
        Rhythm q = rhythm(r); if (q.free) { String o = text(kid(r.holder(), "patternEngine"), "offsets", ""); return octave(r) < 4 || !o.isEmpty() && o.replaceAll("[0,\\s]", "").isEmpty() ? BASS : SINGLE; } for (Hit h : q.voices.get(0)) if (h != null && !h.value.equals("0")) return octave(r) < 4 ? BASS : SINGLE; return BASS;
    }
    /** Troca as notas. O ritmo sorteado continua sorteado, e o continuo so vira passos quando as notas pedem um ritmo. */
    void kind(Row r, int k) {
        if (kind(r) == k) return; int m = mode(r); String id = id(r) + ":"; notes.remove(id(r)); kept.keySet().removeIf(x -> x.startsWith(id)); if (m == HELD && k <= BASS) { held(r, k); return; } Rhythm q = rhythm(r); kind(r, k, q);
        if (m == AUTO) { Element h = r.holder(); h.replaceChild(random(k), kid(h, "patternEngine")); }
    }
    private void kind(Row r, int k, Rhythm q) {
        if (q.free) for (int i = 0; i < q.len; i += ticks()) q.voices.get(0)[i] = new Hit("0", ticks(), "", false);
        Hit[] v = new Hit[q.len]; int n = 0; int[] up = {0, 1, 2, 1};
        for (int i = 0; i < q.len; i++) for (Hit[] x : q.voices) if (x[i] != null) { v[i] = new Hit(k == RANDOM ? "#" : k == SINGLE ? "" + up[n++ % 4] : "0", x[i].len, x[i].velocity, false); break; }
        Element e = r.engine(); while (e.hasChildNodes()) e.removeChild(e.getFirstChild()); e.setAttribute("class", new String[] {"Chord", "Pattern", "Pattern", "Melody"}[k] + "SequenceEngine"); if (k == CHORD) e.appendChild(make("offsets", "0,1,2")); if (k == RANDOM) { e.appendChild(make("melodies", "2")); e.appendChild(make("pitchDistances", "-2,-1,0,1,2")); e.appendChild(make("minPitch", "0")); e.appendChild(make("maxPitch", "14")); } e.appendChild(engine(write(v)));
    }

    // ---------- ajustes gerais ----------
    String name() { return meta().getAttribute(Lang.pt ? "pt" : "en"); }
    void name(String s) { if (!s.equals(name())) { meta().setAttribute("pt", s); meta().setAttribute("en", s); } }
    String author() { return meta().getAttribute("author"); }
    void author(String s) { meta().setAttribute("author", s); }
    /** De 0 a 100: quanto cada segundo passo atrasa. Em 100, ele cai no ultimo terco, como no jazz. */
    int swing() { return swings() && meta().hasAttribute("swing") ? Integer.parseInt(meta().getAttribute("swing")) : 0; }
    void swing(int v) { if (v == 0) meta().removeAttribute("swing"); else meta().setAttribute("swing", "" + v); }
    /** Os passos precisam formar pares. */
    boolean swings() { return ticks() % 2 == 0; }
    int[] bpm() { return range(kid(player(), "bpm"), 120); }
    void bpm(int a, int b) {
        int[] o = bpm(); if (o[0] == a && o[1] == b) return; Element e = put(player(), "bpm", a == b ? "" + a : ""); if (a != b) { Element r = make("random", null); r.setAttribute("min", "" + a); r.setAttribute("max", "" + b); e.appendChild(r); } bars();
    }
    /** De 3 a 4 minutos, em blocos de 16 compassos. */
    private void bars() {
        double q = (bpm()[0] + bpm()[1]) / 2.0 / beats(); int lo = (int) Math.max(1, Math.round(3 * q / 16)) * 16, hi = (int) Math.max(1, Math.round(4 * q / 16)) * 16; if (lo / q < 2.75) lo += 16; if (hi <= lo) hi = lo + 16; hi = Math.min(400, hi); lo = Math.min(lo, hi - 16);
        Element e = put(structure(), "bars", ""), r = make("random", null); r.setAttribute("min", "" + lo); r.setAttribute("max", "" + hi); r.setAttribute("step", "16"); e.appendChild(r); loose(0);
    }
    /** Muda o compasso. Os ritmos perdem ou repetem o fim de cada compasso, e os acordes acompanham. */
    void meter(int beats, int ticks) {
        int ob = beats(), ot = ticks(); if (ob == beats && ot == ticks) return; Map<Row, Rhythm> all = new LinkedHashMap<>(); for (Row r : rows) all.put(r, rhythm(r));
        List<Element> free = new ArrayList<>(); org.w3c.dom.NodeList l = arr().getElementsByTagName("patternEngine"); for (int i = 0; i < l.getLength(); i++) if (kid((Element) l.item(i), "patternTicks") != null) free.add((Element) l.item(i));
        put(structure(), "beatsPerBar", "" + beats); put(structure(), "ticksPerBeat", "" + ticks); int old = ob * ot, now = beats * ticks;
        all.forEach((r, q) -> {
            if (q.free || q.pad) return; int n = Math.max(1, (q.len + old - 1) / old); Rhythm w = new Rhythm(); w.len = n * now;
            for (Hit[] v : q.voices) { Hit[] x = new Hit[n * old]; for (int i = 0; i < x.length; i++) x[i] = v[i % q.len]; w.voices.add(fit(x, ob, ot, beats, ticks)); }
            rhythm(r, w);
        });
        for (Element e : free) random(e, ob, ot, beats, ticks);
        for (Element e : kids(harmony(), "chordPattern")) { StringJoiner j = new StringJoiner(","); for (String c : Pattern.expandPatternString(e.getTextContent().trim()).split(",")) { String[] p = c.trim().split("/"); j.add(p[0] + "/" + number(Double.parseDouble(p[1]) * beats / ob)); } e.setTextContent(j.toString()); }
        bars();
    }
    /** Passa um trecho para outro compasso: um compasso inteiro perde ou repete o ultimo tempo, um pedaco menor so estica. */
    private static Hit[] fit(Hit[] v, int ob, int ot, int beats, int ticks) {
        int old = ob * ot, now = beats * ticks; Hit[] x = new Hit[v.length * now / old]; boolean whole = v.length % old == 0;
        for (int i = 0; i < v.length; i++) if (!whole && v[i] != null) x[i * now / old] = new Hit(v[i].value, Math.max(1, v[i].len * now / old), v[i].velocity, v[i].legato);
        if (whole) for (int b = 0; b < v.length / old; b++) for (int t = 0; t < beats; t++) for (int i = 0; i < ot; i++) { Hit h = v[b * old + Math.min(t, ob - 1) * ot + i]; if (h != null) x[b * now + t * ticks + i * ticks / ot] = new Hit(h.value, Math.max(1, h.len * ticks / ot), h.velocity, h.legato); }
        return x;
    }
    /** O mesmo, para um ritmo que o SoundHelix sorteia. Se os pedacos nao cabem no compasso novo, fica um ritmo fixo. */
    private void random(Element e, int ob, int ot, int beats, int ticks) {
        int old = ob * ot, now = beats * ticks, n = range(kid(e, "patternTicks"), old)[0]; List<Element> l = kids(e, "pattern"); boolean fits = n * now % old == 0;
        for (String t : new String[] {"minActiveTicks", "maxActiveTicks"}) if (kid(e, t) != null) put(e, t, "" + range(kid(e, t), 1)[0] * now / old);
        if (l.isEmpty()) { put(e, "patternTicks", "" + Math.max(1, n * now / old)); put(e, "uniquePatternParts", "false"); return; }
        List<List<Hit[]>> all = new ArrayList<>(); for (Element p : l) { Element r = kid(p, "random"); List<Hit[]> a = new ArrayList<>(); for (String s : (r == null ? p.getTextContent() : r.getAttribute("list")).replaceAll("\\s", "").split("\\|")) { Hit[] h = hits(s, 1, 1); a.add(h); fits &= h.length * now % old == 0; } all.add(a); }
        if (fits) { put(e, "patternTicks", "" + n * now / old); put(e, "uniquePatternParts", "false"); for (int i = 0; i < l.size(); i++) { StringJoiner j = new StringJoiner("|"); for (Hit[] h : all.get(i)) j.add(write(fit(h, ob, ot, beats, ticks))); l.get(i).setTextContent(j.toString()); } return; }
        Hit[] one = all.get(0).get(0), x = new Hit[(n + old - 1) / old * old]; for (int i = 0; i < x.length; i++) x[i] = one[i % one.length]; e.getParentNode().replaceChild(engine(write(fit(x, ob, ot, beats, ticks))), e);
    }
    static String number(double v) { return v == Math.rint(v) ? "" + (long) v : "" + Math.round(v * 1000) / 1000.0; }
    /** So os vetores que alguma trilha usa contam: um acorde, ao menos, tem de soar. */
    boolean sounds() { for (Row r : rows) if (r.on()) { Rhythm q = rhythm(r); if (q.free || q.pad) return true; for (int i = 0; i < q.len; i++) if (q.on(i)) return true; } return false; }
}
