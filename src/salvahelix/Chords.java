package salvahelix;

import static salvahelix.Lang.get;
import static salvahelix.W98.*;

import com.soundhelix.misc.Chord;
import com.soundhelix.misc.Pattern;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import javax.sound.midi.*;
import javax.swing.*;
import javax.swing.Timer;
import org.w3c.dom.Element;

/** A janela Acordes: as sequencias do estilo num piano roll. Cada musica sorteia uma das sequencias. */
final class Chords {
    /** Um acorde, ou o comeco dele. "raw" guarda o sorteio do SoundHelix, ate alguem mexer. */
    static final class Block {
        int at, len; String raw; final TreeSet<Integer> notes = new TreeSet<>(); boolean section;
        Block(int a, int l) { at = a; len = l; }
        Block copy() { Block b = new Block(at, len); b.raw = raw; b.section = section; b.notes.addAll(notes); return b; }
        int end() { return at + len; }
        boolean full() { return notes.size() == 3; }
        boolean fits(int p) { return !notes.contains(p) && notes.size() < 3 && (notes.isEmpty() || Math.max(notes.last(), p) - Math.min(notes.first(), p) < 12); }
    }
    static final class Seq {
        String title; Element old; boolean touched; List<Block> blocks = new ArrayList<>();
        Seq copy() { Seq s = new Seq(); s.title = title; s.old = old; s.touched = touched; for (Block b : blocks) s.blocks.add(b.copy()); return s; }
        int end() { int e = 0; for (Block b : blocks) e = Math.max(e, b.end()); return e; }
    }
    static final int LOW = 36, HIGH = 96, KW = 32, W = 484, H = 360, NOTE = 0, CHORD = 1, ERASE = 2, AUTO = 8;
    static final int[][] KINDS = {{4, 7}, {3, 7}, {4, 10}, {3, 10}, {3, 6}, {4, 8}, {2, 7}, {5, 7}};
    /** Os acordes que o "Automatico (?)" sorteia: os seis da escala. Com menos, o SoundHelix pode nao achar um diferente dos vizinhos. */
    static final String TABLE = "C,Dm,Em,F,G,Am";
    private static final Color GHOST = new Color(0xA8C0E0), RED = new Color(0xC04040), GREEN = new Color(0x00A000), EDGE = new Color(0x909090);

    private final App a; private final StyleDoc doc; private final Window owner; private final Runnable ok; private final int beats, tpb, base; private int snap; /** Largura do tempo e altura da nota, que mudam com o zoom. */ int cw, rh = 12, zoom = 2;
    /** Largura (numerador e denominador) e altura da nota em cada zoom. */
    static final int[][] ZOOM = {{1, 2, 12}, {3, 4, 12}, {1, 1, 12}, {3, 2, 16}, {2, 1, 20}, {3, 1, 24}};
    List<Seq> seqs = new ArrayList<>(); int cur, tool = CHORD, kind, lastLen; double head;
    private final Deque<List<Seq>> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    Dlg d; final Tab tabs = new Tab(); final Roll roll = new Roll(); private final Ruler ruler = new Ruler(); final Keys keys = new Keys(); JScrollPane sp; private final Pick[] tools = new Pick[3]; private Tool bUndo, bRedo, bPlay, bStop; private JMenu mSeq;
    private boolean playing; private final Timer follow = new Timer(25, e -> step()); private Set<Integer> lit = Set.of();
    /** So a linha verde anda: redesenhar tudo a cada instante pesava. */
    private void step() { double b = a.pre.beat(), was = head; if (b > 0) { head = b; if (opt(FOLLOW)) show(head); } int x0 = (int) Math.round(Math.min(was, head) * cw) - 5, x1 = (int) Math.round(Math.max(was, head) * cw) + 6; roll.repaint(x0 * S, 0, (x1 - x0) * S, roll.getHeight()); ruler.repaint(x0 * S, 0, (x1 - x0) * S, ruler.getHeight()); Set<Integer> n = down(); if (!n.equals(lit)) { lit = n; keys.repaint(); ruler.repaint(); } }

    Chords(App app, Window w, StyleDoc x, Runnable changed) {
        a = app; owner = w; doc = x; ok = changed; beats = x.beats(); tpb = x.ticks(); grid(); cw = base = beats <= 2 ? 48 : beats == 3 ? 32 : 24; lastLen = beats * tpb;
        for (Element e : Styles.kids(x.harmony(), "chordPattern")) seqs.add(read(e)); if (seqs.isEmpty()) seqs.add(new Seq());
    }

    // ---------- do XML e para o XML ----------
    private String[][] tables() { return Styles.kids(doc.harmony(), "chordRandomTable").stream().map(e -> { Element r = Styles.kid(e, "random"); return (r == null ? e.getTextContent() : r.getAttribute("list").split("\\|")[0]).replaceAll("\\s", "").split(","); }).toArray(String[][]::new); }
    private Seq read(Element e) {
        Seq s = new Seq(); s.old = e; s.title = e.getAttribute("title"); if (e.hasAttribute("empty")) return s; int at = 0; String[][] t = tables(); List<Chord> done = new ArrayList<>(); List<String> raws = new ArrayList<>(); Element h = doc.harmony();
        int cross = num(e.getAttribute("crossoverPitch"), num(Styles.text(h, "crossoverPitch", ""), 3)); String mn = e.getAttribute("minimizeChordDistance"); boolean near = mn.isEmpty() ? !Styles.text(h, "minimizeChordDistance", "true").equals("false") : !mn.equals("false");
        for (String c : Pattern.expandPatternString(e.getTextContent().replaceAll("\\s", "")).split(",")) {
            String[] p = c.split("/"); String n = p[0]; Block b = new Block(at, Math.max(1, (int) (Double.parseDouble(p[1]) * tpb + .5))); if (n.startsWith("+")) { b.section = true; n = n.substring(1); } Chord k;
            if (n.startsWith("$")) { int i = Integer.parseInt(n.substring(1)); k = done.get(i); b.raw = raws.get(i); }
            else if (n.indexOf(':') < 0 && Character.isDigit(n.charAt(0))) { // um numero: o SoundHelix sorteia nesta tabela
                String num = n.split("!")[0]; b.raw = num; k = null; for (String x : t[Integer.parseInt(num)]) { Chord y = Chord.parseChord(x, cross); if (k == null) k = y; if (done.isEmpty() || !y.equalsNormalized(done.get(done.size() - 1))) { k = y; break; } }
            } else k = Chord.parseChord(n, cross);
            done.add(k); raws.add(b.raw); Chord show = near ? k.findChordClosestTo(done.get(0)) : k; for (int q : new int[] {show.getLowPitch(), show.getMiddlePitch(), show.getHighPitch()}) b.notes.add(60 + q); s.blocks.add(b); at += b.len;
        }
        return s;
    }
    private static int num(String s, int d) { try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return d; } }
    /** Sem espacos vazios: o acorde vai ate o proximo, e o ultimo ate o fim do compasso. */
    private String write(Seq s) {
        List<Block> l = s.blocks; StringJoiner j = new StringJoiner(","); int bar = beats * tpb;
        for (int i = 0; i < l.size(); i++) { Block b = l.get(i); int from = i == 0 ? 0 : b.at, to = i + 1 < l.size() ? l.get(i + 1).at : (b.end() + bar - 1) / bar * bar; Iterator<Integer> n = b.notes.iterator(); j.add((b.section ? "+" : "") + (b.raw != null ? b.raw : (n.next() - 60) + ":" + (n.next() - 60) + ":" + (n.next() - 60)) + "/" + StyleDoc.number((to - from) / (double) tpb)); }
        return j.toString();
    }
    private void done() {
        if (undo.isEmpty()) { d.dispose(); return; } // nada mudou
        for (int i = 0; i < seqs.size(); i++) { Seq s = seqs.get(i); if (s.blocks.isEmpty() && seqs.size() > 1) { choose(i); message(d, WARN, get("mSeqEmpty", title(i)), false); return; } for (Block b : s.blocks) if (!b.full()) { choose(i); show(b.at / (double) tpb); message(d, WARN, get("mChordRed", b.at / (beats * tpb) + 1, title(i)), false); return; } }
        Element h = doc.harmony(); int nt = tables().length; if (table() == nt && seqs.stream().anyMatch(s -> s.touched && s.blocks.stream().anyMatch(b -> ("" + nt).equals(b.raw)))) { Element e = doc.d.createElement("chordRandomTable"); e.setTextContent(TABLE); h.appendChild(e); }
        List<Element> old = Styles.kids(h, "chordPattern"); org.w3c.dom.Node next = old.isEmpty() ? h.getFirstChild() : old.get(old.size() - 1).getNextSibling(); for (Element e : old) h.removeChild(e);
        for (Seq s : seqs) {
            Element e = s.old != null ? (Element) s.old.cloneNode(true) : doc.d.createElement("chordPattern"); if (s.title == null || s.title.isEmpty()) e.removeAttribute("title"); else e.setAttribute("title", s.title);
            if (s.touched) { boolean no = s.blocks.isEmpty(); e.setTextContent(no ? "0:4:7/" + beats : write(s)); e.setAttribute("minimizeChordDistance", "false"); if (no) e.setAttribute("empty", "true"); else e.removeAttribute("empty"); } h.insertBefore(e, next);
        }
        d.dispose(); ok.run();
    }

    // ---------- janela ----------
    /** Botao da barra que fica apertado; com lista, a seta fica a direita. */
    final class Pick extends JButton {
        final int icon, me; final String s;
        Pick(String t, int ic, int k) { s = t; icon = ic; me = k; setBorder(null); setContentAreaFilled(false); setFocusable(false); setRolloverEnabled(true); getAccessibleContext().setAccessibleName(t); addActionListener(e -> { if (me == CHORD) kinds(); choose(this); }); }
        @Override protected void paintComponent(Graphics g) {
            int w = getWidth() / S, h = getHeight() / S, in = w - (me == CHORD ? 11 : 0); boolean dn = tool == me; int o = dn ? 1 : 0; rect(g, FACE, 0, 0, w, h);
            if (dn) { for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) if ((x + y) % 2 == 0) rect(g, Color.WHITE, x, y, 1, 1); edge(g, SHADOW, Color.WHITE, 0, 0, w, h); } else if (getModel().isRollover()) edge(g, Color.WHITE, SHADOW, 0, 0, w, h);
            Icons16.paint(g, icon, (in - 16) / 2 + o, 3 + o, true); label(g, s, (in - width(s, false)) / 2 + o, 32 + o, true); if (me == CHORD) for (int i = 0; i < 3; i++) rect(g, Color.BLACK, in + 1 + i, 17 + i, 5 - 2 * i, 1);
        }
    }
    /** O botao Repetir fica apertado enquanto a sequencia toca em volta. */
    final Tool bLoop = new Tool(plain(get("repeat")), Icons16.REPEAT, this::again) {
        @Override protected void paintComponent(Graphics g) {
            if (!looping()) { super.paintComponent(g); return; } int w = getWidth() / S, h = getHeight() / S; rect(g, FACE, 0, 0, w, h); for (int y = 1; y < h - 1; y++) for (int x = 1; x < w - 1; x++) if ((x + y) % 2 == 0) rect(g, Color.WHITE, x, y, 1, 1); edge(g, SHADOW, Color.WHITE, 0, 0, w, h);
            Icons16.paint(g, icon, (w - 16) / 2 + 1, 5, true); label(g, raw, (w - width(raw, false)) / 2 + 1, 34, true);
        }
    };
    static boolean looping() { return App.cfg("acordes.repetir", "nao").equals("sim"); }
    void again() { App.CFG.setProperty("acordes.repetir", looping() ? "nao" : "sim"); App.store(); bLoop.repaint(); if (playing) a.pre.loop(looping()); }
    private void choose(Pick p) { tool = p.me; roll.ghost = null; for (Pick x : tools) x.repaint(); roll.repaint(); }
    private JMenuItem[] kindItems() { String[] n = get("chordKinds").split(","); JMenuItem[] r = new JMenuItem[n.length + 2]; r[n.length + 1] = item(get("chordAuto"), "", () -> { kind = AUTO; choose(tools[CHORD]); }).check(kind == AUTO); for (int i = 0; i < n.length; i++) { int k = i; r[i] = item(n[i], "", () -> { kind = k; choose(tools[CHORD]); }).check(k == kind); } return r; }
    private void kinds() { popup(tools[CHORD], 0, 37, kindItems()); }
    static JPopupMenu popup(Component c, int x, int y, JMenuItem... items) { JPopupMenu p = menu("", items).getPopupMenu(); p.show(c, x * S, y * S); return p; }

    // ---------- opcoes ----------
    private static final String FOLLOW = "acompanhar", CLICK = "som";
    private static boolean opt(String k) { return App.cfg("acordes." + k, "sim").equals("sim"); }
    /** O som que toca os acordes nesta janela. O estilo nao guarda essa escolha. */
    static int program() { return Math.max(0, Math.min(127, num(App.cfg("acordes.instrumento", "0"), 0))); }
    private static int step0() { return Math.max(0, Math.min(2, num(App.cfg("acordes.grade", "0"), 0))); }
    private void grid() { snap = new int[] {Math.max(1, tpb / 2), tpb, beats * tpb}[step0()]; }
    void options() {
        Dlg o = new Dlg(d, get("chordOpt"), 260, 166, true).help(a, "opacordes"); JPanel p = o.p; Combo i = new Combo(Sounds.names()), s = new Combo(get("grids").split(",")); i.setSelectedIndex(program()); s.setSelectedIndex(step0());
        put(p, lbl(get("optInst"), i), 14, 34, 72, 21); put(p, i, 88, 34, 158, 21); put(p, lbl(get("optGrid"), s), 14, 61, 72, 21); put(p, s, 88, 61, 158, 21);
        Chk c = put(p, new Chk(plain(get("optNotes"))), 14, 89, 232, 18), f = put(p, new Chk(plain(get("optFollow"))), 14, 109, 232, 18); c.setSelected(opt(CLICK)); f.setSelected(opt(FOLLOW));
        Btn b = put(p, new Btn(get("ok"), () -> {
            boolean other = i.getSelectedIndex() != program(); App.CFG.setProperty("acordes.instrumento", "" + i.getSelectedIndex()); App.CFG.setProperty("acordes.grade", "" + s.getSelectedIndex()); App.CFG.setProperty("acordes." + CLICK, c.isSelected() ? "sim" : "nao"); App.CFG.setProperty("acordes." + FOLLOW, f.isSelected() ? "sim" : "nao"); App.store(); o.dispose();
            grid(); roll.ghost = null; roll.repaint(); if (other) { a.pre.warm(List.of(program())); if (playing) try { a.pre.swap(song()); } catch (InvalidMidiDataException e) { throw new IllegalStateException(e); } }
        }), 92, 134, 75, 23); put(p, new Btn(get("cancel"), o::dispose), 173, 134, 75, 23); o.open(b);
    }

    void open() { a.pre.warm(List.of(program())); build(); d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { a.pre.release(); if (playing) a.pre.stop(); follow.stop(); quiet.stop(); } }); d.open(null); }
    void build() {
        d = new Dlg(owner, get("chords"), W, H, true); JPanel p = d.p; JMenuBar mb = new JMenuBar(); mb.setBorder(null); mb.setOpaque(false); mb.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
        mSeq = menu(get("seqMenu")); JMenu mc = menu(get("chordMenu")); JMenu mv = menu(get("viewMenu")); onOpen(mv, () -> { Item in = item(get("zoomIn"), "Ctrl++", () -> zoom(zoom + 1, -1, -1)), out = item(get("zoomOut"), "Ctrl+-", () -> zoom(zoom - 1, -1, -1)), one = item(get("zoomOne"), "Ctrl+0", () -> zoom(2, -1, -1)); in.setEnabled(zoom < ZOOM.length - 1); out.setEnabled(zoom > 0); fill(mv, in, out, null, one); }); onOpen(mSeq, () -> { JMenuItem[] l = seqItems(cur); l = Arrays.copyOf(l, l.length + 2); l[l.length - 1] = item(get("repeat"), "F9", this::again).check(looping()); fill(mSeq, l); }); onOpen(mc, () -> fill(mc, kindItems()));
        mb.add(mSeq); mb.add(menu(get("editMenu"), item(get("undo"), "Ctrl+Z", this::undo), item(get("redo"), "Ctrl+Y", this::redo), null, item(get("clearAll"), "", this::clear), null, item(get("optM"), "", this::options))); mb.add(mv); mb.add(mc); mb.add(menu(get("help"), item(get("howTo"), "F1", this::help))); put(p, mb, 4, 22, 474, 18); stick(put(p, StyleManager.line(false), 4, 42, 476, 2), WIDE);
        tools[0] = put(p, new Pick(get("noteBtn"), Icons16.PENCIL, NOTE), 8, 45, 54, 37); tools[1] = put(p, new Pick(get("chordBtn"), Icons16.CHORD, CHORD), 64, 45, 62, 37); tools[2] = put(p, new Pick(get("eraser"), Icons16.ERASER, ERASE), 128, 45, 54, 37); put(p, StyleManager.line(true), 186, 47, 2, 33);
        bUndo = put(p, new Tool(plain(get("undo")), Icons16.UNDO, this::undo), 192, 45, 54, 37); bRedo = put(p, new Tool(plain(get("redo")), Icons16.REDO, this::redo), 248, 45, 54, 37); put(p, StyleManager.line(true), 306, 47, 2, 33);
        bPlay = put(p, new Tool(plain(get("play")), Icons16.PLAY, this::play), 312, 45, 54, 37); bStop = put(p, new Tool(plain(get("stop")), Icons16.STOP, () -> { if (playing) a.pre.stop(); head = 0; fresh = true; show(0); redraw(); }), 368, 45, 54, 37); put(p, bLoop, 424, 45, 54, 37); stick(put(p, StyleManager.line(false), 4, 84, 476, 2), WIDE);
        sp = App.scroll(roll, rh); sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_ALWAYS); JScrollBar hb = sp.getHorizontalScrollBar(); hb.setUI(new App.Scroll()); hb.setPreferredSize(new Dimension(16, 16 * S)); hb.setUnitIncrement(cw * S);
        sp.setColumnHeaderView(ruler); sp.setRowHeaderView(keys); sp.getColumnHeader().setBackground(FACE); sp.getRowHeader().setBackground(Color.WHITE); sp.setCorner(ScrollPaneConstants.UPPER_LEFT_CORNER, plate()); sp.setCorner(ScrollPaneConstants.LOWER_LEFT_CORNER, plate()); sp.setCorner(ScrollPaneConstants.UPPER_RIGHT_CORNER, plate()); sp.setCorner(ScrollPaneConstants.LOWER_RIGHT_CORNER, plate());
        stick(put(p, sp, 18, 113, 448, 208), WIDE | TALL); stick(put(p, tabs, 12, 89, 460, 238), WIDE | TALL); Btn ok = stick(put(p, new Btn(get("ok"), this::done), 316, 331, 75, 23), GO | DOWN); stick(put(p, new Btn(get("cancel"), d::dispose), 397, 331, 75, 23), GO | DOWN); ok.def(); d.getRootPane().setDefaultButton(ok);
        key(p, "ctrl Z", this::undo); key(p, "ctrl Y", this::redo); key(p, "SPACE", this::play); key(p, "F9", this::again); key(p, "F1", this::help); for (int k : new int[] {-1, 1}) key(p, k < 0 ? "LEFT" : "RIGHT", () -> walk(k)); for (String k : new String[] {"ctrl PLUS", "ctrl EQUALS", "ctrl ADD"}) key(p, k, () -> zoom(zoom + 1, -1, -1)); for (String k : new String[] {"ctrl MINUS", "ctrl SUBTRACT"}) key(p, k, () -> zoom(zoom - 1, -1, -1)); for (String k : new String[] {"ctrl 0", "ctrl NUMPAD0"}) key(p, k, () -> zoom(2, -1, -1));
        for (int o : new int[] {JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT, JComponent.WHEN_FOCUSED}) for (JComponent c : new JComponent[] {sp, hb, sp.getVerticalScrollBar()}) for (String k : new String[] {"LEFT", "RIGHT"}) c.getInputMap(o).put(KeyStroke.getKeyStroke(k), "nada");
        MouseWheelListener[] old = sp.getMouseWheelListeners(); for (MouseWheelListener l : old) sp.removeMouseWheelListener(l); // Ctrl + roda: zoom, no ponto do mouse
        sp.addMouseWheelListener(e -> { if (e.isControlDown()) { Point q = SwingUtilities.convertPoint(sp, e.getPoint(), roll); zoom(zoom - (int) Math.signum(e.getPreciseWheelRotation()), q.x, q.y); } else for (MouseWheelListener l : old) l.mouseWheelMoved(e); });
        sp.getViewport().addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { measure(); SwingUtilities.invokeLater(() -> face(all())); } }); new Sizer(d, "acordes").on(p, W, H); refresh(); d.pack();
        SwingUtilities.invokeLater(() -> { TreeSet<Integer> n = all(); if (n.isEmpty()) n.addAll(List.of(57, 69)); center(n); });
    }
    private TreeSet<Integer> all() { TreeSet<Integer> n = new TreeSet<>(); for (Block b : seq().blocks) n.addAll(b.notes); return n; }
    private void center(TreeSet<Integer> n) { sp.getVerticalScrollBar().setValue(((HIGH * 2 - n.first() - n.last() - 1) * rh * S - sp.getViewport().getHeight()) / 2); }
    /** Rola ate estas notas, se alguma esta fora da vista. */
    private void face(TreeSet<Integer> n) { Rectangle v = sp.getViewport().getViewRect(); if (!n.isEmpty() && ((HIGH - 1 - n.last()) * rh * S < v.y || (HIGH - n.first()) * rh * S > v.y + v.height)) center(n); }
    private static JComponent plate() { return new JComponent() { @Override protected void paintComponent(Graphics g) { rect(g, FACE, 0, 0, getWidth() / S + 1, getHeight() / S + 1); } }; }
    static void onOpen(JMenu m, Runnable r) { r.run(); m.addMenuListener(new javax.swing.event.MenuListener() { public void menuSelected(javax.swing.event.MenuEvent e) { r.run(); } public void menuDeselected(javax.swing.event.MenuEvent e) {} public void menuCanceled(javax.swing.event.MenuEvent e) {} }); }
    private void help() { Help.open(a, d, "acordes"); }

    Seq seq() { return seqs.get(cur); }
    String title(int i) { String t = seqs.get(i).title; return t == null || t.isEmpty() ? "" + (i + 1) : t; }
    private JMenuItem[] seqItems(int i) { Item del = item(get("deleteSeq"), "", () -> { choose(i); change(() -> { seqs.remove(cur); cur = Math.min(cur, seqs.size() - 1); }); }); del.setEnabled(seqs.size() > 1); return new JMenuItem[] {item(get("newSeq"), "", this::add), null, item(get("rename"), "", () -> rename(i)), item(get("copySeq"), "", () -> { choose(i); change(() -> { Seq s = seq().copy(); s.title = ""; seqs.add(cur + 1, s); cur++; }); }), item(get("clearSeq"), "", () -> { choose(i); clear(); }), null, del}; }
    private void add() { change(() -> { Seq s = new Seq(); s.touched = true; s.title = ""; seqs.add(s); cur = seqs.size() - 1; }); }
    private void clear() { if (!seq().blocks.isEmpty()) change(() -> { seq().blocks.clear(); seq().touched = true; }); }
    private void rename(int i) { choose(i); String s = Styler.ask(d, get("rename0"), title(i)); if (s != null) change(() -> seq().title = s.equals("" + (cur + 1)) ? "" : s); }
    void choose(int i) { if (i == cur) return; if (playing) a.pre.stop(); cur = i; head = 0; fresh = true; refresh(); }

    private List<Seq> snapshot() { List<Seq> l = new ArrayList<>(); for (Seq s : seqs) l.add(s.copy()); return l; }
    void change(Runnable r) { mark(); r.run(); refresh(); }
    private void mark() { undo.push(snapshot()); if (undo.size() > 100) undo.removeLast(); redo.clear(); }
    void undo() { back(undo, redo); }
    private void redo() { back(redo, undo); }
    private void back(Deque<List<Seq>> from, Deque<List<Seq>> to) { if (from.isEmpty()) return; to.push(snapshot()); seqs = from.pop(); cur = Math.min(cur, seqs.size() - 1); refresh(); }
    /** Depois de qualquer mudanca; se esta tocando, a musica acompanha. */
    void refresh() {
        roll.selected = null; bUndo.setEnabled(!undo.isEmpty()); bRedo.setEnabled(!redo.isEmpty()); if (on != null && !seq().blocks.contains(on)) on = null; measure(); d.p.repaint();
        if (playing) try { a.pre.swap(song()); } catch (InvalidMidiDataException e) { throw new IllegalStateException(e); }
    }
    /** O tamanho do piano roll: a sequencia e mais dois compassos, ou a janela inteira. */
    private void measure() {
        int bar = beats * tpb, w = Math.max(Math.max(398, sp.getViewport().getWidth() / S), (seq().end() / bar + 3) * beats * cw); roll.setPreferredSize(new Dimension(w * S, (HIGH - LOW) * rh * S)); ruler.setPreferredSize(new Dimension(w * S, 30 * S)); keys.setPreferredSize(new Dimension(KW * S, (HIGH - LOW) * rh * S)); roll.revalidate(); ruler.revalidate(); keys.revalidate(); tabs.sync();
    }
    /** Muda o zoom. O ponto (x, y) do piano roll fica parado na tela; sem ele, o meio da janela. */
    void zoom(int z, int x, int y) {
        z = Math.max(0, Math.min(ZOOM.length - 1, z)); if (z == zoom) return; Rectangle v = sp.getViewport().getViewRect(); if (x < 0) { x = v.x + v.width / 2; y = v.y + v.height / 2; } double beat = x / (double) (cw * S), row = y / (double) (rh * S);
        zoom = z; cw = base * ZOOM[z][0] / ZOOM[z][1]; rh = ZOOM[z][2]; roll.ghost = null; measure(); sp.getVerticalScrollBar().setUnitIncrement(rh * S); sp.getHorizontalScrollBar().setUnitIncrement(cw * S); sp.validate();
        Dimension q = roll.getPreferredSize(), e = sp.getViewport().getExtentSize(); sp.getViewport().setViewPosition(new Point(Math.max(0, Math.min(q.width - e.width, (int) Math.round(beat * cw * S) - x + v.x)), Math.max(0, Math.min(q.height - e.height, (int) Math.round(row * rh * S) - y + v.y)))); redraw();
    }
    private void redraw() { roll.repaint(); ruler.repaint(); keys.repaint(); }
    private void show(double beat) { int x = (int) (beat * cw * S); Rectangle v = sp.getViewport().getViewRect(); if (x < v.x || x > v.x + v.width - 8 * S) sp.getHorizontalScrollBar().setValue(Math.max(0, x - cw * S / 2)); }

    // ---------- som ----------
    private static final Engine.Style SOLO = new Engine.Style("Acordes", "Chords", "acordes", true, 1, 999, List.of(new Engine.Part("Piano", "Piano", 0, Set.of())), List.of(), "", 1, 999, 4, 4);
    Engine.Song song() throws InvalidMidiDataException {
        int R = 96, bpm = (doc.bpm()[0] + doc.bpm()[1]) / 2; Sequence q = new Sequence(Sequence.PPQ, R); q.createTrack().add(new MidiEvent(new MetaMessage(0x51, new byte[] {(byte) (60000000 / bpm >> 16), (byte) (60000000 / bpm >> 8), (byte) (60000000 / bpm)}, 3), 0)); Track t = q.createTrack(); t.add(new MidiEvent(new ShortMessage(ShortMessage.PROGRAM_CHANGE, 0, program(), 0), 0));
        int bar = beats * tpb, end = Math.max(1, (seq().end() + bar - 1) / bar) * bar; for (Block b : seq().blocks) for (int n : b.notes) { t.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_ON, 0, n, 84), (long) b.at * R / tpb)); t.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_OFF, 0, n, 0), (long) b.end() * R / tpb - 2)); }
        long last = (long) end * R / tpb; t.add(new MidiEvent(new ShortMessage(ShortMessage.CONTROL_CHANGE, 0, 11, 127), last)); return new Engine.Song(null, SOLO, q, bpm, 0, end / bar, end * 60.0 / tpb / bpm);
    }
    void play() {
        if (playing) { double h = a.pre.beat(); a.pre.stop(); head = h; redraw(); return; } if (seq().blocks.isEmpty()) return;
        try { Engine.Song s = song(); double from = head >= s.bars() * beats - .05 ? 0 : head; a.pre.play(s, Math.round(from * 96), looping(), () -> { playing = false; follow.stop(); head = 0; bPlay.set(plain(get("play")), Icons16.PLAY); redraw(); }); head = from; playing = true; bPlay.set(plain(get("pause")), Icons16.PAUSE); follow.start(); } catch (InvalidMidiDataException e) { throw new IllegalStateException(e); }
    }
    /** O acorde que soa enquanto o botao do mouse esta apertado. */
    Block on; private final Timer quiet = new Timer(450, e -> { on = null; redraw(); }); { quiet.setRepeats(false); }
    private void sound(Collection<Integer> n) { if (!playing) a.pre.hold(program(), 90, n.stream().mapToInt(i -> i).toArray()); }
    /** Toca o acorde inteiro e o destaca na regua e no teclado. Durante a sequencia, so ela soa. */
    private void hear(Block b) { quiet.stop(); on = b; sound(b.notes); redraw(); }
    /** O clique na grade: o som e uma opcao. */
    private void touch(Block b) { if (opt(CLICK)) hear(b); else { quiet.stop(); on = b; redraw(); } }
    private void hush() { a.pre.release(); if (on != null) quiet.restart(); }
    /** As setas vao de acorde em acorde: a linha verde anda e o acorde soa. */
    void walk(int dir) {
        Block to = null; double t = head * tpb; for (Block b : seq().blocks) if (dir > 0 ? b.at > t + .01 && (to == null || b.at < to.at) : b.at < t - .01 && (to == null || b.at > to.at)) to = b;
        if (at((int) Math.round(t)) instanceof Block b && (dir > 0 ? fresh && !playing && Math.abs(b.at - t) < .01 : to == null)) to = b; fresh = false; if (to != null) jump(to, false);
    }
    /** A linha verde acabou de mudar de lugar: a seta para a direita toca o acorde que esta nela, e nao o proximo. */
    private boolean fresh = true;
    private void jump(Block b, boolean mouse) { double h = b.at / (double) tpb; if (playing) { a.pre.stop(); head = h; play(); return; } head = h; fresh = false; hear(b); if (!mouse) hush(); show(h); face(b.notes); }
    /** Teclas que soam agora. */
    private Set<Integer> down() { if (playing) for (Block b : seq().blocks) if (head * tpb >= b.at && head * tpb < b.end()) return b.notes; return on != null ? on.notes : Set.of(); }
    /** O acorde aparece apertado na regua enquanto soa. */
    private boolean lit(Block b) { return playing ? head * tpb >= b.at && head * tpb < b.end() : b == on; }

    static boolean black(int n) { n %= 12; return n == 1 || n == 3 || n == 6 || n == 8 || n == 10; }
    static String note(int n) { return App.keys()[n % 12] + (n / 12 - 1); }
    static String name(Block b) {
        if (!b.full()) return b.notes.size() + "/3"; Iterator<Integer> i = b.notes.iterator(); int x = i.next(), y = i.next(), z = i.next(); String s = new Chord(x - 60, y - 60, z - 60).normalize().toString();
        if (s.indexOf(':') >= 0) return App.LETTERS[x % 12] + " " + App.LETTERS[y % 12] + " " + App.LETTERS[z % 12]; return b.raw != null ? s + "?" : s;
    }
    Block at(int t) { for (Block b : seq().blocks) if (t >= b.at && t < b.end()) return b; return null; }
    private int before(Block me) { int r = 0; for (Block b : seq().blocks) if (b != me && b.end() <= me.at) r = Math.max(r, b.end()); return r; }
    private int after(Block me) { int r = Integer.MAX_VALUE; for (Block b : seq().blocks) if (b != me && b.at >= me.end()) r = Math.min(r, b.at); return r; }
    /** O vizinho da direita (1) ou da esquerda (-1). */
    private Block near(Block me, int dir) { Block r = null; for (Block b : seq().blocks) if (b != me && (b.at - me.at) * dir > 0 && (r == null || (r.at - b.at) * dir > 0)) r = b; return r; }
    private void sort() { seq().blocks.sort(Comparator.comparingInt(b -> b.at)); seq().touched = true; }
    /** A posicao da tabela TABLE no estilo, ou a que ela tera. */
    private int table() { String[][] t = tables(); for (int i = 0; i < t.length; i++) if (String.join(",", t[i]).equals(TABLE)) return i; return t.length; }
    /** As notas do acorde escolhido no menu. O sorteado mostra um exemplo, diferente do acorde anterior. */
    private List<Integer> notes(int t, int pitch) {
        if (kind != AUTO) return List.of(pitch, pitch + KINDS[kind][0], pitch + KINDS[kind][1]); Block was = null; for (Block b : seq().blocks) if (b.end() <= t && (was == null || b.at > was.at)) was = b; Chord k = null, no = null; if (was != null && was.full()) { Iterator<Integer> i = was.notes.iterator(); no = new Chord(i.next() - 60, i.next() - 60, i.next() - 60); }
        Element e = seq().old; int cross = num(e == null ? "" : e.getAttribute("crossoverPitch"), num(Styles.text(doc.harmony(), "crossoverPitch", ""), 3)); for (String x : TABLE.split(",")) { k = Chord.parseChord(x, cross); if (no == null || !k.equalsNormalized(no)) break; } return List.of(60 + k.getLowPitch(), 60 + k.getMiddlePitch(), 60 + k.getHighPitch());
    }
    /** Poe uma nota ou um acorde. Devolve null se ali nao cabe. */
    Block add(int t, int pitch, boolean chord) {
        t = spot(t); Block b = at(t);
        if (chord) { List<Integer> k = notes(t, pitch); if (b != null || k.get(2) >= HIGH) return null; b = blockAt(t); if (b == null) return null; Block n = b; mark(); n.notes.addAll(k); if (kind == AUTO) n.raw = "" + table(); seq().blocks.add(n); sort(); return n; }
        if (b != null) { if (!b.fits(pitch)) return null; int i = seq().blocks.indexOf(b); mark(); b = seq().blocks.get(i); b.notes.add(pitch); b.raw = null; seq().touched = true; return b; }
        b = blockAt(t); if (b == null) return null; mark(); b.notes.add(pitch); seq().blocks.add(b); sort(); return b;
    }
    /** O ponto da grade onde o acorde entra, ou o comeco do espaco livre quando a grade cai em outro acorde. */
    private int spot(int t) { t = Math.max(0, t); if (at(t) != null) return t; int s = t / snap * snap; for (Block b : seq().blocks) if (b.end() <= t) s = Math.max(s, b.end()); return s; }
    private Block blockAt(int t) { Block b = new Block(t, snap); b.len = Math.min(lastLen, after(b) - t); return b.len < 1 ? null : b; }
    void erase(Block b, int pitch) { mark(); if (pitch >= 0) { b.notes.remove(pitch); b.raw = null; } if (pitch < 0 || b.notes.isEmpty()) { int i = seq().blocks.indexOf(b); if (b.section && i + 1 < seq().blocks.size()) seq().blocks.get(i + 1).section = true; seq().blocks.remove(b); } seq().touched = true; }

    // ---------- pecas ----------
    final class Roll extends JComponent implements Scrollable {
        Block selected, ghost; private Block drag; private int mode, grab, note, was, size; private boolean moved, whole, born; private static final int MOVE = 1, RIGHT = 2, LEFT = 3, WIPE = 4;
        Roll() {
            setOpaque(true); setAutoscrolls(true); MouseAdapter m = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { press(e.getX() / S, e.getY() / S, SwingUtilities.isRightMouseButton(e)); }
                @Override public void mouseDragged(MouseEvent e) { dragTo(e.getX() / S, e.getY() / S); }
                @Override public void mouseReleased(MouseEvent e) { hush(); if (drag != null || mode == WIPE) { if (drag != null && moved) sort(); mode = 0; drag = null; refresh(); } }
                @Override public void mouseMoved(MouseEvent e) { hover(e.getX() / S, e.getY() / S); }
                @Override public void mouseExited(MouseEvent e) { ghost = null; repaint(); }
            }; addMouseListener(m); addMouseMotionListener(m);
        }
        private int tick(int x) { return x * tpb / cw; }
        private int pitch(int y) { return Math.max(LOW, Math.min(HIGH - 1, HIGH - 1 - y / rh)); }
        private int px(int t) { return t * cw / tpb; }
        /** Perto da borda, o clique muda o tamanho. */
        private int side(Block b, int x) { int l = px(b.at), r = px(b.end()), z = Math.min(5, (r - l) / 4); return x >= r - z ? RIGHT : x < l + z ? LEFT : MOVE; }
        void press(int x, int y, boolean right) {
            int t = tick(x), p = pitch(y); Block b = at(t); ghost = null; boolean hit = b != null && b.notes.contains(p);
            if (right || tool == ERASE) { mode = WIPE; if (hit) { erase(b, p); refreshSoft(); } return; }
            whole = tool == CHORD || !hit; // fora das notas, o clique pega o acorde inteiro que esta ali
            if (hit || b != null && (tool == CHORD || b.full())) { lastLen = b.len; born = false; grab(b, x, p, hit ? side(b, x) : MOVE); moved = false; touch(b); return; }
            b = Chords.this.add(t, p, tool == CHORD); if (b == null) { Toolkit.getDefaultToolkit().beep(); return; } whole = tool == CHORD; born = b.raw != null; grab(b, x, p, MOVE); moved = true; touch(b); refresh(); // o mesmo clique ja arrasta, e um desfazer tira tudo
        }
        private void grab(Block b, int x, int p, int how) { drag = b; mode = how; grab = x; note = p; was = b.at; size = b.len; }
        private void refreshSoft() { bUndo.setEnabled(true); bRedo.setEnabled(false); repaint(); ruler.repaint(); }
        void dragTo(int x, int y) {
            if (mode == WIPE) { Block b = at(tick(x)); int p = pitch(y); if (b != null && b.notes.contains(p)) { erase(b, p); refreshSoft(); } return; }
            if (drag == null) return; scrollRectToVisible(new Rectangle(x * S, y * S, 1, 1)); int t = Math.round(x * tpb / (float) cw / snap) * snap, i = seq().blocks.indexOf(drag); if (mode != MOVE && !moved && Math.abs(x - grab) < 3) return;
            if (mode == RIGHT) { Block n = near(drag, 1); int len = Math.max(Math.min(snap, size), Math.min(n == null ? t : n.end() - Math.min(snap, n.len), t) - drag.at); if (len != drag.len) { first(i); if (n != null && drag.at + len > n.at) { n.len = n.end() - drag.at - len; n.at = drag.at + len; } drag.len = len; lastLen = len; } }
            else if (mode == LEFT) { Block n = near(drag, -1); int from = Math.max(n == null ? 0 : n.at + Math.min(snap, n.len), Math.min(drag.end() - Math.min(snap, size), t)); if (from != drag.at) { first(i); if (n != null && n.end() > from) n.len = from - n.at; drag.len = drag.end() - from; drag.at = from; lastLen = drag.len; } }
            else {
                int p = pitch(y), to = was + Math.round((x - grab) * tpb / (float) cw / snap) * snap; pass(i, to); int at = Math.max(before(drag), Math.min(after(drag) - drag.len, to));
                if (at != drag.at) { first(i); drag.at = at; }
                if (p != note && !born) { // o sorteado que acabou de entrar nao tem altura para escolher
                    if (whole) { int by = p - note; if (drag.notes.first() + by >= LOW && drag.notes.last() + by < HIGH) { first(i); List<Integer> n = new ArrayList<>(drag.notes); drag.notes.clear(); for (int k : n) drag.notes.add(k + by); drag.raw = null; note = p; touch(drag); } }
                    else { drag.notes.remove(note); boolean fits = drag.fits(p); drag.notes.add(note); if (fits) { first(i); drag.notes.remove(note); drag.notes.add(p); drag.raw = null; note = p; touch(drag); } }
                }
            }
            repaint(); ruler.repaint();
        }
        /** O acorde arrastado passa do meio do vizinho: os dois trocam de lugar. */
        private void pass(int i, int to) {
            for (Block n; (n = near(drag, 1)) != null && to + drag.len > n.at + n.len / 2; ) { first(i); int e = n.end(); swap(n); n.at = drag.at; drag.at = e - drag.len; }
            for (Block n; (n = near(drag, -1)) != null && to < n.at + n.len / 2; ) { first(i); int e = drag.end(); swap(n); drag.at = n.at; n.at = e - n.len; }
        }
        /** O comeco de uma parte da musica fica no lugar, nao no acorde. */
        private void swap(Block n) { boolean s = n.section; n.section = drag.section; drag.section = s; }
        /** So guarda para desfazer quando o arrasto muda algo. */
        private void first(int i) { if (!moved) { mark(); moved = true; bUndo.setEnabled(true); bRedo.setEnabled(false); } seq().touched = true; }
        private void hover(int x, int y) {
            int t = tick(x), p = pitch(y); Block b = at(t); boolean hit = b != null && b.notes.contains(p); setCursor(Cursor.getPredefinedCursor(hit && tool != ERASE && side(b, x) != MOVE ? side(b, x) == RIGHT ? Cursor.E_RESIZE_CURSOR : Cursor.W_RESIZE_CURSOR : b != null && (tool == CHORD || tool == NOTE && !hit && b.full()) ? Cursor.MOVE_CURSOR : Cursor.DEFAULT_CURSOR)); Block g = null;
            if (tool != ERASE && !hit) { int s = spot(t); if (b == null) { g = blockAt(s); if (g != null) { if (tool == CHORD) g.notes.addAll(notes(s, p)); else g.notes.add(p); } } else if (tool == NOTE && b.fits(p)) { g = new Block(b.at, b.len); g.notes.add(p); } }
            ghost = g; repaint();
        }
        private void bars(Graphics g, Block b, Color c, Color light, Color dark, Color ink) { for (int n : b.notes) { int x = px(b.at) + 1, y = (HIGH - 1 - n) * rh, w = Math.max(3, px(b.end()) - px(b.at) - 1); rect(g, c, x, y, w, rh - 1); edge(g, light, dark, x, y, w, rh - 1); if (w > 20) W98.text(g, note(n), x + 4, y + base(), false, ink); } }
        @Override protected void paintComponent(Graphics g) {
            Rectangle c = g.getClipBounds(); int w = getWidth() / S, x0 = c.x / S, x1 = (c.x + c.width) / S + 1;
            for (int n = LOW; n < HIGH; n++) { int y = (HIGH - 1 - n) * rh; if (y * S > c.y + c.height || (y + rh) * S < c.y) continue; rect(g, black(n) ? LIGHT : Color.WHITE, x0, y, x1 - x0, rh); rect(g, FACE, x0, y + rh - 1, x1 - x0, 1); }
            for (int k = Math.max(0, x0 * 2 / cw); k * cw / 2 < w && k * cw / 2 <= x1; k++) { int x = k * cw / 2; rect(g, k % (2 * beats) == 0 ? SHADOW : k % 2 == 0 ? new Color(0xA8A8A8) : FACE, x, 0, 1, getHeight() / S); }
            for (Block b : seq().blocks) if (px(b.end()) < x0 || px(b.at) > x1) continue; else if (!b.full()) bars(g, b, RED, new Color(0xF0A0A0), DARK, Color.WHITE); else if (b.raw != null) bars(g, b, GHOST, NAVY, NAVY, NAVY); else bars(g, b, NAVY, SKY, DARK, Color.WHITE);
            if (ghost != null) bars(g, ghost, GHOST, NAVY, NAVY, NAVY); rect(g, GREEN, (int) Math.round(head * cw), 0, 1, getHeight() / S);
        }
        @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
        @Override public int getScrollableUnitIncrement(Rectangle r, int o, int dir) { return (o == SwingConstants.VERTICAL ? rh : cw) * S; }
        @Override public int getScrollableBlockIncrement(Rectangle r, int o, int dir) { return o == SwingConstants.VERTICAL ? r.height : r.width; }
        @Override public boolean getScrollableTracksViewportWidth() { return false; }
        @Override public boolean getScrollableTracksViewportHeight() { return false; }
    }
    /** Os compassos em cima e os nomes dos acordes embaixo. */
    final class Ruler extends JComponent {
        private boolean names;
        Ruler() {
            MouseAdapter m = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { int x = e.getX() / S; if (e.getY() / S >= 14) { Block b = at(x * tpb / cw); if (b == null) return; if (tool == ERASE || SwingUtilities.isRightMouseButton(e)) { erase(b, -1); refresh(); } else { lastLen = b.len; names = true; jump(b, true); } } else { names = false; move(x); } }
                @Override public void mouseDragged(MouseEvent e) { if (!names) { move(e.getX() / S); return; } Block b = at(e.getX() / S * tpb / cw); if (b != null && !lit(b)) jump(b, true); }
                @Override public void mouseReleased(MouseEvent e) { names = false; hush(); }
                @Override public void mouseMoved(MouseEvent e) { setCursor(Cursor.getPredefinedCursor(e.getY() / S >= 14 && tool != ERASE && at(e.getX() / S * tpb / cw) != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR)); }
            }; addMouseListener(m); addMouseMotionListener(m);
        }
        private void move(int x) { fresh = true; head = Math.max(0, x / (double) cw); if (playing) { a.pre.stop(); head = Math.max(0, x / (double) cw); play(); } redraw(); }
        @Override protected void paintComponent(Graphics g) {
            int w = getWidth() / S; rect(g, FACE, 0, 0, w, 30); for (int k = 0; k * cw < w; k++) { int x = k * cw; if (k % beats == 0) { rect(g, SHADOW, x, 0, 1, 14); W98.text(g, "" + (k / beats + 1), x + 4, 11, false, Color.BLACK); } else rect(g, SHADOW, x, 9, 1, 5); } rect(g, SHADOW, 0, 29, w, 1);
            for (Block b : seq().blocks) { int x = b.at * cw / tpb + 1, z = Math.max(4, b.end() * cw / tpb - x); rect(g, FACE, x, 14, z, 15); boolean dn = lit(b); if (dn) { rect(g, LIGHT, x, 14, z, 15); sunken(g, x, 14, z, 15); } else raised(g, x, 14, z, 15); Graphics q = g.create(x * S, 14 * S, (z - 2) * S, 15 * S); W98.text(q, name(b), dn ? 6 : 5, dn ? 13 : 12, false, b.full() ? b.raw != null ? SHADOW : Color.BLACK : new Color(0xC00000)); q.dispose(); }
            int px = (int) Math.round(head * cw); rect(g, GREEN, px, 7, 1, 23); for (int k = 0; k < 5; k++) rect(g, GREEN, px - 4 + k, 1 + k, 9 - 2 * k, 1);
        }
    }
    /** O teclado da esquerda. A tecla que toca fica cinza e funda, como a pressionada das Propriedades. */
    final class Keys extends JComponent {
        private int press = -1;
        /** A borda de baixo (0) ou de cima (1) de uma branca. As brancas de Do a Mi dividem 5 linhas, e as de Fa a Si dividem 7: todas ficam quase iguais, como em um piano. */
        private int edge(int n, int up) { int k = n % 12, i = (k < 5 ? k / 2 : (k - 5) / 2) + up, base = (HIGH - (n - k) - (k < 5 ? 0 : 5)) * rh; return base - (k < 5 ? i * 5 * rh / 3 : i * 7 * rh / 4); }
        int at(int x, int y) { int n = HIGH - 1 - Math.floorDiv(y, rh); if (!black(n) || x < 20) return n; return y < edge(n - 1, 1) ? n + 1 : n - 1; }
        Keys() { MouseAdapter m = new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { mouseDragged(e); } @Override public void mouseDragged(MouseEvent e) { int n = at(e.getX() / S, e.getY() / S); if (n == press || n < LOW || n >= HIGH) return; press = n; sound(List.of(n)); repaint(); } @Override public void mouseReleased(MouseEvent e) { press = -1; hush(); repaint(); } }; addMouseListener(m); addMouseMotionListener(m); }
        @Override protected void paintComponent(Graphics g) {
            Set<Integer> dn = down(); rect(g, Color.WHITE, 0, 0, KW, (HIGH - LOW) * rh);
            for (int n = LOW; n < HIGH; n++) if (!black(n)) {
                int y = (HIGH - 1 - n) * rh, top = edge(n, 1), end = edge(n, 0) - 1; boolean at = n == press || dn.contains(n);
                if (at) { rect(g, FACE, 0, top, KW, end - top); rect(g, EDGE, 0, top, KW, 1); rect(g, EDGE, 0, top, 1, end - top); } rect(g, SHADOW, 0, end, KW, 1); if (n % 12 == 0) W98.text(g, "C" + (n / 12 - 1), 15, y + base(), false, at ? Color.BLACK : SHADOW);
            }
            for (int n = LOW; n < HIGH; n++) if (black(n)) {
                int y = (HIGH - 1 - n) * rh; if (n != press && !dn.contains(n)) { rect(g, DARK, 0, y, 20, rh - 1); continue; }
                rect(g, SHADOW, 0, y, 20, rh - 1); rect(g, new Color(0x606060), 0, y, 20, 1); rect(g, new Color(0x606060), 0, y, 1, rh - 1); rect(g, new Color(0xA8A8A8), 17, y + 1, 1, rh - 3);
            }
            rect(g, DARK, KW - 1, 0, 1, getHeight() / S);
        }
    }
    private int base() { return (rh - 12) / 2 + 10; }
    /** Uma aba; a escolhida fica maior e por cima das outras. */
    static void tab(Graphics g, String t, int at, int tw, boolean s, int in) {
        int x = s ? at - 2 : at, y = s ? 0 : 2, w = s ? tw + 4 : tw, h = s ? 20 : 16; rect(g, FACE, x + 1, y + 1, w - 2, h - (s ? 0 : 1)); rect(g, Color.WHITE, x, y + 2, 1, h - 2); rect(g, Color.WHITE, x + 1, y + 1, 1, 1); rect(g, Color.WHITE, x + 2, y, w - 4, 1); rect(g, SHADOW, x + w - 2, y + 2, 1, h - 2); rect(g, DARK, x + w - 1, y + 2, 1, h - 2 - (s ? 1 : 0)); rect(g, DARK, x + w - 2, y + 1, 1, 1); W98.text(g, t, at + in, s ? 13 : 14, false, Color.BLACK);
    }
    /** As abas, com a moldura embaixo. Quando nao cabem todas, as setas as deslocam. */
    final class Tab extends JComponent {
        private int first; private JComponent arrows;
        Tab() { setLayout(null); addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { int i = hit(e.getX() / S, e.getY() / S); if (i < 0) return; if (i == seqs.size()) { Chords.this.add(); return; } choose(i); if (SwingUtilities.isRightMouseButton(e)) popup(Tab.this, e.getX() / S, e.getY() / S, seqItems(i)); } @Override public void mouseClicked(MouseEvent e) { int i = hit(e.getX() / S, e.getY() / S); if (i >= 0 && i < seqs.size() && e.getClickCount() == 2) rename(i); } }); }
        private String label(int i) { return i == seqs.size() ? "+" : esc(Tools.fit(title(i), 90)); }
        private int w(int i) { return width(label(i), false) + 16; }
        private int span(int from) { int s = 4; for (int i = from; i <= seqs.size(); i++) s += w(i); return s; }
        /** Largura das abas quando ha setas. */
        private int room() { return getWidth() / S - 34; }
        void sync() {
            if (span(0) <= getWidth() / S) { first = 0; if (arrows != null) { remove(arrows); arrows = null; } return; }
            if (arrows == null) { arrows = new JComponent() { }; arrows.setLayout(null); for (int k = 0; k < 2; k++) { boolean left = k == 0; JButton b = new App.Scroll().arrow(left, SwingConstants.WEST); b.addActionListener(e -> { first = Math.max(0, Math.min(seqs.size(), first + (left ? -1 : span(first) > room() ? 1 : 0))); Tab.this.repaint(); }); W98.put(arrows, b, k * 16, 0, 16, 16); } W98.put(this, arrows, 0, 1, 32, 16); } arrows.setLocation((room() + 2) * S, S);
            if (cur < first) first = cur; while (first < cur) { int s = 4; for (int i = first; i <= cur; i++) s += w(i); if (s <= room()) break; first++; }
        }
        private int hit(int x, int y) { if (y > 19 || arrows != null && x >= room()) return -1; int at = 2; for (int i = first; i <= seqs.size(); i++) { at += w(i); if (x < at) return x < 2 ? -1 : i; } return -1; }
        @Override protected void paintComponent(Graphics g0) {
            int W = getWidth() / S, H = getHeight() / S; rect(g0, FACE, 0, 18, W, H - 18); raised(g0, 0, 18, W, H - 18); Graphics g = g0.create(0, 0, (arrows == null ? W : room()) * S, H * S);
            for (int pass = 0; pass < 2; pass++) { int at = 2; for (int i = first; i <= seqs.size(); i++) { int tw = w(i); boolean s = i == cur; if (s == (pass == 1)) tab(g, label(i), at, tw, s, 8); at += tw; } } g.dispose();
        }
    }
}
