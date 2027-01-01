package salvahelix;

import static salvahelix.Lang.get;
import static salvahelix.W98.*;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.util.function.*;
import javax.swing.*;
import javax.swing.Timer;

/** SalvaHelix Styler: o editor de estilos. Uma faixa por instrumento, com a luz, o volume, o nome e os passos. */
final class Styler {
    static final int W = 430, H = 345, ROW = 24, STEPS = 139, SW = 15; private static final Color GRP = new Color(0xA8A8A8);
    private static final int[][] METERS = {{2, 4}, {3, 4}, {4, 4}, {2, 6}, {4, 6}};
    private final App a; JFrame f; StyleDoc doc; /** O arquivo; null num estilo ainda nao salvo. */ String key; private String saved, song = "";
    private final Deque<String> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private Fld lo, hi; private Knob swing; private String swas; private Combo meter; private List<int[]> meters = new ArrayList<>(); private Tool bUndo, bPlay, bStop; private Status st, stBpm; final Rack rack = new Rack(); private JScrollPane sp; private JScrollBar across; private boolean filling, making, remaking, again; boolean playing;
    /** A previa ja pronta, com o XML dela: ela e gerada logo apos cada mudanca, antes de a pessoa pedir para ouvir. */
    private Engine.Song made; private String madeOf = "";
    private final Timer later = new Timer(250, e -> remake());
    void soon() { later.setInitialDelay(playing ? 60 : 400); later.restart(); }
    /** A proxima musica, feita enquanto a atual toca: assim o proximo Ouvir responde na hora. */
    private Engine.Song next; private String nextOf = "", nextSong = ""; private final Timer ahead = new Timer(1200, e -> ahead()); private boolean named;
    Styler(App app) { a = app; later.setRepeats(false); ahead.setRepeats(false); }
    /** As opcoes do Styler, todas ligadas no comeco. */
    static boolean opt(String k) { return App.cfg("styler." + k, k.equals(CLICK) || k.equals(START) ? "sim" : "nao").equals("sim"); }
    private static final String DRAW = "outra", BEGIN = "comeco", LOOP = "fim", CLICK = "clique", START = "inicio";

    // ---------- janela ----------
    void open(String file) {
        window(() -> load(file)); f.setLocationRelativeTo(a.manager != null ? a.manager.d : a.f); f.setVisible(true); SwingUtilities.invokeLater(() -> { rack.requestFocusInWindow(); if (file == null && opt(START)) new StyleStart(a, this).open(); });
    }
    /** O tamanho ou o idioma mudou: monta a janela de novo, com o mesmo estilo e o mesmo historico. */
    void resize() { JFrame old = f; commitAll(); window(this::refresh); f.setLocation(old.getLocation()); f.setVisible(true); old.dispose(); }
    private final ComponentListener fit = new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { rack.sync(); } };
    private void window(Runnable fill) {
        f = new JFrame("Styler"); f.setUndecorated(true); f.setResizable(false); f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE); f.setIconImages(a.f.getIconImages()); f.setModalExclusionType(Dialog.ModalExclusionType.APPLICATION_EXCLUDE);
        f.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { close(); } });
        JPanel p = frame(f, "SalvaHelix Styler", a.small(), W, H, () -> f.setExtendedState(Frame.ICONIFIED), this::close); f.setContentPane(p); JMenuBar mb = new JMenuBar(); mb.setBorder(null); mb.setOpaque(false); mb.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
        mb.add(menu(get("file"), item(get("newM"), "Ctrl+N", this::fresh), item(get("openM"), "Ctrl+O", this::browse), item(get("saveM"), "Ctrl+S", this::save), null, item(get("infoM"), "", this::info), null, item(get("mixClose"), "Alt+F4", this::close)));
        mb.add(menu(get("editMenu"), item(get("undo"), "Ctrl+Z", this::undo), item(get("redo"), "Ctrl+Y", this::redo), null, item(get("chordsM"), "Ctrl+K", this::chords), null, item(get("optM"), "", this::options)));
        JMenu mi = menu(get("instMenu")); Chords.onOpen(mi, () -> { Item[] m = modes(rack.sel); Item q = item(get("propsM"), "Enter", () -> props(rack.sel)), x = item(get("deleteM"), "Del", () -> remove(rack.sel)), c = item(get("copyM"), "Ctrl+D", () -> copy(rack.sel)); boolean on = doc != null && rack.sel < doc.rows.size(); q.setEnabled(on); x.setEnabled(on); c.setEnabled(on); Item[] v = moves(rack.sel); fill(mi, item(get("addInst"), "", () -> add(false)), item(get("addDrum"), "", () -> add(true)), null, m[0], m[1], m[2], null, v[0], v[1], null, q, c, x); }); mb.add(mi);
        mb.add(menu(get("viewMenu"), item(get("visual"), "Ctrl+U", () -> Visual.open(a, f))));
        mb.add(menu(get("help"), item(get("howTo"), "F1", () -> Help.open(a, f, "styler")), item(get("about"), "", () -> a.about(f)))); put(p, mb, 4, 22, 422, 18); stick(put(p, StyleManager.line(false), 4, 42, 422, 2), WIDE);
        String[] t = {"new", "openBtn", "saveBtn", "undo", "listen", "halt", "chords"}; int[] ic = {Icons16.FRESH, Icons16.OPEN, Icons16.SAVE, Icons16.UNDO, Icons16.PLAY, Icons16.STOP, Icons16.KEYS}, gx = {0, 0, 0, 8, 16, 16, 24}; Tool[] b = new Tool[7];
        Runnable[] r = {this::fresh, this::browse, this::save, this::undo, this::play, () -> a.pre.stop(), this::chords}; for (int i = 0; i < 7; i++) b[i] = put(p, new Tool(plain(get(t[i])), ic[i], r[i]), 7 + i * 56 + gx[i], 45, 56, 37); for (int k : new int[] {3, 4, 6}) put(p, StyleManager.line(true), 7 + k * 56 + gx[k] - 5, 47, 2, 33); stick(put(p, StyleManager.line(false), 4, 84, 422, 2), WIDE);
        bUndo = b[3]; bPlay = b[4]; bStop = b[5]; lo = new Fld(""); hi = new Fld(""); meter = new Combo(new String[0]);
        put(p, lbl("BPM:", lo), 12, 92, 30, 21); put(p, lo, 44, 92, 32, 21); put(p, lbl(get("to"), hi), 82, 92, 10, 21); put(p, hi, 95, 92, 32, 21); put(p, lbl(get("meterL"), meter), 150, 92, 58, 21); put(p, meter, 210, 92, 58, 21);
        swing = new Knob(get("swing"), 0, 0, v -> { if (swas == null) swas = doc.xml(); doc.swing(v); soon(); }, () -> { String w = swas; swas = null; if (w != null && !w.equals(doc.xml())) push(w); refresh(); }); put(p, lbl(get("swing") + ":", swing), 292, 92, 36, 21); put(p, swing, 330, 91, 23, 23);
        hi.getAccessibleContext().setAccessibleName(get("bpmMax"));
        JPanel well = stick(put(p, new JPanel(new Stick(406, 198)) { @Override protected void paintComponent(Graphics g) { int w = getWidth() / S, h = getHeight() / S; rect(g, FACE, 0, 0, w, h); sunken(g, 0, 0, w, h); } }, 12, 119, 406, 198), WIDE | TALL);
        sp = stick(put(well, App.scroll(rack, ROW), 2, 2, 402, 194), WIDE | TALL); sp.setBorder(null); rack.setBackground(FACE); sp.getViewport().setBackground(FACE); across = stick(put(well, new JScrollBar(SwingConstants.HORIZONTAL), 2, 180, 386, 16), WIDE | DOWN); across.setUI(new App.Scroll()); across.addAdjustmentListener(e -> rack.repaint()); across.setVisible(false);
        st = stick(put(p, new Status(), 4, 322, 328, 19), WIDE | DOWN); stBpm = stick(put(p, new Status(), 333, 322, 93, 19), GO | DOWN);
        field(lo, this::bpm); field(hi, this::bpm);
        meter.addActionListener(e -> { if (!filling && meter.getSelectedIndex() >= 0) { int[] m = meters.get(meter.getSelectedIndex()); change(() -> doc.meter(m[0], m[1])); } });
        key(p, "ctrl U", () -> Visual.open(a, f)); key(p, "ctrl N", r[0]); key(p, "ctrl O", this::browse); key(p, "ctrl S", this::save); key(p, "ctrl Z", this::undo); key(p, "ctrl Y", this::redo); key(p, "ctrl K", this::chords); key(p, "ctrl D", () -> copy(rack.sel)); key(p, "F1", () -> Help.open(a, f, "styler")); key(p, "F7", this::play); key(p, "F8", () -> a.pre.stop()); key(p, "alt F4", this::close);
        fill.run(); new Sizer(f, "styler").on(p, W, H); rack.removeComponentListener(fit); rack.addComponentListener(fit); f.pack();
    }
    /** O texto do campo vale quando a pessoa sai dele ou aperta Enter. */
    private void field(Fld x, Runnable r) { x.addActionListener(e -> commit(r)); x.addFocusListener(new FocusAdapter() { @Override public void focusLost(FocusEvent e) { if (!e.isTemporary()) commit(r); } }); }
    private void commit(Runnable r) { if (!filling && doc != null) change(r); }
    private void commitAll() { commit(this::bpm); }
    private void bpm() { int[] o = doc.bpm(); try { int x = Integer.parseInt(lo.getText().trim()), y = Integer.parseInt(hi.getText().trim()); if (x < 40 || y > 240 || x > 240 || y < 40) return; doc.bpm(Math.min(x, y), Math.max(x, y)); } catch (NumberFormatException e) { doc.bpm(o[0], o[1]); } }

    // ---------- arquivo ----------
    /** Pergunta de onde o estilo novo parte: em branco, de um modelo ou de um estilo da pessoa. */
    void fresh() { keep(() -> new StyleStart(a, this).open()); }
    /** Um estilo novo, com tudo o que o modelo tem. */
    void template(String file) { load(file); if (key != null) return; doc.name(Styles.unique(doc.name())); saved = doc.xml(); refresh(); made = null; madeOf = ""; soon(); }
    void load(String file) {
        if (making) return; if (playing) a.pre.stop();
        try { doc = file == null ? StyleDoc.blank(Styles.unique(get("newStyle")), App.cfg("autor", "")) : StyleDoc.of(Engine.STYLES.get(Styles.find(file))); } catch (Exception e) { e.printStackTrace(); message(f, ERROR, get("mStyleBad"), false); if (doc != null) return; load((String) null); return; }
        key = file != null && file.startsWith(Styles.OWN) ? file : null; song = first(); next = null; nextSong = ""; named = key != null; swas = null; undo.clear(); redo.clear(); saved = doc.xml(); rack.sel = 0; st.set(get("ready")); across.setValue(0); refresh(); sp.getVerticalScrollBar().setValue(0); made = null; madeOf = ""; a.pre.warm(doc.rows.stream().filter(r -> !r.isDrum()).map(StyleDoc.Row::program).toList()); soon();
    }
    private void browse() { keep(this::pick); }
    private void pick() {
        Styles.dir().mkdirs(); Win.Pick q = App.pickFile(f, false, get("openTitle"), Styles.dir(), "", List.of(new Win.Type(get("xmlType"), "*.xml")), 0); if (q != null) load(q.file());
    }
    /** Um arquivo da pasta dos estilos abre no lugar; outro arquivo entra como estilo novo. */
    void load(File x) {
        String k = x.getAbsoluteFile().getParentFile().equals(Styles.dir().getAbsoluteFile()) ? Styles.OWN + x.getName() : null; Styles.scan(); if (k != null && Styles.find(k) >= 0) { load(k); return; }
        try { if (x.length() > 4 << 20) throw new IOException("arquivo grande demais"); StyleDoc n = StyleDoc.read(Files.readAllBytes(x.toPath()), x.getName()); load((String) null); doc = n; doc.name(Styles.unique(doc.name())); saved = ""; named = true; refresh(); made = null; madeOf = ""; soon(); } catch (Exception e) { e.printStackTrace(); message(f, ERROR, get("mStyleBad"), false); }
    }
    boolean dirty() { return doc != null && !doc.xml().equals(saved); }
    /** O que fazer quando o estilo estiver salvo. */
    private Runnable then;
    /** Pergunta antes de perder mudancas: Sim salva e segue, Nao segue sem salvar, Cancelar fica. */
    void keep(Runnable r) {
        commitAll(); if (making) { then = r; return; }
        int k = dirty() ? choose(f, WARN, get("mLose", doc.name()), 0, "yes", "no", "cancel") : 1; if (k == 0) { then = r; save(); if (!making) then = null; } else if (k == 1) r.run();
    }
    void close() { keep(this::shut); }
    private void shut() { if (playing) a.pre.stop(); later.stop(); ahead.stop(); a.styler = null; f.dispose(); }
    /** Avisa o que falta para o estilo tocar. */
    private boolean silent() { if (doc.sounds()) return false; message(f, WARN, get(doc.rows.isEmpty() ? "mNoInst" : doc.rows.stream().noneMatch(StyleDoc.Row::on) ? "mAllOff" : "mNoSteps"), false); return true; }
    void save() {
        commitAll(); if (making) return; if (silent()) return; if (!named && !info()) return; wait(true); StyleDoc x = doc; String s = x.xml(), k = key;
        a.work.submit(() -> { boolean ok = a.works(x); SwingUtilities.invokeLater(() -> {
            wait(false); Runnable r = then; then = null; if (!ok && !message(f, WARN, get("mSaveAnyway"), true)) return;
            try { int old = k == null ? -1 : Styles.find(k), now = Styles.save(s, k, x.name()); String to = Engine.STYLES.get(now).file(); if (x == doc) { key = to; saved = s; } App.CFG.setProperty("autor", x.author()); App.store(); a.restyle(old, now); if (a.manager != null) a.manager.fill(to); st.set(get("saved", esc(x.name()))); } catch (Exception e) { e.printStackTrace(); message(f, ERROR, get("mSave"), false); return; }
            if (r != null) keep(r);
        }); });
    }
    private void wait(boolean b) { making = b; f.setCursor(b ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : null); }

    // ---------- mudancas ----------
    void change(Runnable r) { String was = doc.xml(); r.run(); if (!doc.xml().equals(was)) push(was); refresh(); }
    private void push(String was) { undo.push(was); if (undo.size() > 100) undo.removeLast(); redo.clear(); soon(); }
    void undo() { commitAll(); back(undo, redo); }
    void redo() { back(redo, undo); }
    private void back(Deque<String> from, Deque<String> to) { if (from.isEmpty()) return; to.push(doc.xml()); doc.load(from.pop()); soon(); refresh(); }
    void refresh() {
        filling = true; swing.v = doc.swing(); swing.setEnabled(doc.swings()); swing.repaint(); int[] b = doc.bpm(); lo.setText("" + b[0]); hi.setText("" + b[1]);
        meters = new ArrayList<>(List.of(METERS)); int at = -1; for (int i = 0; i < meters.size(); i++) if (meters.get(i)[0] == doc.beats() && meters.get(i)[1] == doc.ticks()) at = i; if (at < 0) { meters.add(new int[] {doc.beats(), doc.ticks()}); at = meters.size() - 1; }
        meter.setModel(new DefaultComboBoxModel<>(meters.stream().map(m -> m[1] % 3 == 0 && m[1] % 4 != 0 ? m[0] * 3 + "/8" : m[0] + "/4").toArray(String[]::new))); meter.setSelectedIndex(at); filling = false;
        for (Component c : f.getContentPane().getComponents()) if (c instanceof Title x) { x.title = esc(doc.name()) + " - SalvaHelix Styler"; x.repaint(); } f.setTitle(doc.name() + " - SalvaHelix Styler"); bUndo.setEnabled(!undo.isEmpty()); bStop.setEnabled(playing); if (!playing) stBpm.set((b[0] == b[1] ? "" + b[0] : get("range", b[0], b[1])) + " BPM"); rack.sync();
    }

    // ---------- som ----------
    /** Gera com todas as faixas do estilo aberto. O mesmo nome mantem a mesma musica enquanto a pessoa edita. */
    private Engine.Song song(Engine.Style st, String s, String name) throws Exception { String k = name + "\0" + s; if (k.equals(lastOf)) return last; Engine.Song g = a.make(new Engine.Params(name, 0, false, 0, 0, 0), st, s); last = g; lastOf = k; return g; }
    /** A ultima musica gerada. So a fila de trabalho usa. */
    private Engine.Song last; private String lastOf = "";
    private Engine.Style style() { try { return doc.style(); } catch (Exception e) { throw new IllegalStateException(e); } }
    void play() {
        if (making) return; if (playing) { a.pre.stop(); return; } commitAll(); if (silent()) return; String s = doc.xml(); if (made != null && madeOf.equals(s)) { sing(made); return; } later.stop();
        wait(true); st.set(get("generating")); Engine.Style x = style(); String n = song;
        a.work.submit(() -> { Engine.Song g = null; try { g = song(x, s, n); } catch (Exception e) { e.printStackTrace(); } Engine.Song r = g; SwingUtilities.invokeLater(() -> {
            wait(false); if (!f.isShowing()) return; if (r == null) { st.set(get("ready")); message(f, ERROR, get("mStyleFail"), false); return; }
            if (n.equals(song)) { made = r; madeOf = s; } sing(r);
        }); });
    }
    private void sing(Engine.Song r) {
            ahead.restart(); playing = true; a.pre.play(r, opt(BEGIN) ? 0 : start(r), opt(LOOP), () -> { playing = false; ahead.stop(); if (opt(DRAW)) turn(); bStop.setEnabled(false); bPlay.setEnabled(true); st.set(get("ready")); refresh(); }); bPlay.setEnabled(false); bStop.setEnabled(true); st.set(get("playing", esc(doc.name()))); stBpm.set(r.bpm() + " BPM");
    }
    /** O comeco de quase toda musica e vazio: a prova comeca onde mais instrumentos tocam. */
    static long start(Engine.Song s) {
        int bar = (int) Loop.barTicks(s), n = s.bars() / 8; long best = 0; int top = -1; if (n < 2) return 0;
        for (int b = 0; b < n * 3 / 4; b++) { int c = 0; javax.sound.midi.Track[] t = s.seq().getTracks(); for (int i = 1; i < t.length; i++) for (int k = 0; k < t[i].size(); k++) { long at = t[i].get(k).getTick(); if (at < (long) b * 8 * bar) continue; if (at >= (long) (b + 1) * 8 * bar) break; if (t[i].get(k).getMessage() instanceof javax.sound.midi.ShortMessage m && m.getCommand() == 0x90) { c++; break; } } if (c > top) { top = c; best = (long) b * 8 * bar; } }
        return best;
    }
    /** Passa para a proxima musica. */
    private void turn() { song = nextSong.isEmpty() ? Engine.randomName(App.names()) : nextSong; made = next; madeOf = next == null ? "" : nextOf; next = null; nextSong = ""; soon(); }
    private void ahead() {
        if (!playing || !opt(DRAW) || !f.isShowing()) return; if (remaking || making || later.isRunning()) { ahead.restart(); return; } if (!doc.sounds()) return; String s = doc.xml(); if (next != null && nextOf.equals(s)) return; if (nextSong.isEmpty()) nextSong = Engine.randomName(App.names()); String n = nextSong; remaking = true; Engine.Style x = style();
        a.work.submit(() -> { Engine.Song g = null; try { g = song(x, s, n); } catch (Exception e) { e.printStackTrace(); } Engine.Song r = g; SwingUtilities.invokeLater(() -> { remaking = false; if (r != null && n.equals(nextSong)) { next = r; nextOf = s; } else if (r != null && n.equals(song)) { made = r; madeOf = s; } if (again) { again = false; soon(); } }); });
    }
    /** Refaz a previa depois de uma mudanca. Se a pessoa esta ouvindo, troca a musica sem parar. */
    private void remake() {
        if (making || !f.isShowing()) return; if (remaking) { again = true; return; } if (!doc.sounds()) return; String s = doc.xml(), n = song; if (made != null && madeOf.equals(s)) return; remaking = true; Engine.Style x = style();
        a.work.submit(() -> { Engine.Song g = null; try { g = song(x, s, n); } catch (Exception e) { e.printStackTrace(); } Engine.Song r = g; SwingUtilities.invokeLater(() -> { remaking = false; if (r != null && n.equals(song)) { made = r; madeOf = s; if (playing) { a.pre.swap(r); ahead.restart(); } } if (again) { again = false; soon(); } }); });
    }

    // ---------- instrumentos ----------
    void add(boolean drum) {
        if (drum && doc.freeDrum() < 0 || !drum && doc.freeChannel() < 0) { message(f, WARN, get(drum ? "mNoDrum" : "mNoChannel"), false); return; }
        change(() -> { StyleDoc.Row r = drum ? doc.addDrum(doc.freeDrum()) : doc.addInstrument(0, StyleDoc.CHORD); rack.sel = doc.rows.indexOf(r); }); SwingUtilities.invokeLater(() -> rack.scrollRectToVisible(new Rectangle(0, rack.sel * ROW * S, 1, 2 * ROW * S))); if (!drum) props(rack.sel);
    }
    void remove(int i) { if (i >= doc.rows.size()) return; change(() -> doc.remove(doc.rows.get(i))); rack.sel = Math.max(0, Math.min(rack.sel, doc.rows.size() - 1)); rack.repaint(); }
    /** Outra faixa igual, para mudar a root, o som ou os knobs dela. */
    void copy(int i) {
        if (i >= doc.rows.size()) return; boolean drum = doc.rows.get(i).isDrum(); if (drum && doc.freeDrum() < 0 || !drum && doc.freeChannel() < 0) { message(f, WARN, get(drum ? "mNoDrum" : "mNoChannel"), false); return; }
        change(() -> { StyleDoc.Row n = doc.copy(doc.rows.get(i)); rack.sel = doc.rows.indexOf(n); }); rack.view();
    }
    /** Muda a ordem das faixas. */
    void move(int from, int to) { if (from >= doc.rows.size() || to < 0 || to >= doc.rows.size() || from == to) return; StyleDoc.Row r = doc.rows.get(from); change(() -> doc.move(from, to)); for (int i = 0; i < doc.rows.size(); i++) if (doc.rows.get(i).track == r.track && doc.rows.get(i).drum == r.drum) rack.sel = i; rack.view(); }
    private Item[] moves(int i) { Item u = item(get("moveUp"), get("altUp"), () -> move(i, i - 1)), w = item(get("moveDown"), get("altDown"), () -> move(i, i + 1)); int n = doc == null ? 0 : doc.rows.size(); u.setEnabled(i > 0 && i < n); w.setEnabled(i + 1 < n); return new Item[] {u, w}; }
    /** Toca o som do instrumento: um acorde maior, ou uma nota, a partir da root. */
    void hear(StyleDoc.Row r) { int v = Math.max(1, Math.min(127, Math.round(90 * r.get("force", 100) / 100f))); if (r.isDrum()) { a.pre.notes(true, 0, v, r.sound()); return; } int c = doc.root(r); if (doc.kind(r) == StyleDoc.CHORD) a.pre.notes(false, r.program(), v, c, c + 4, c + 7); else a.pre.notes(false, r.program(), v, c); }
    /** Um passo acabou de ligar. Durante uma musica, o som dela ja basta. */
    private void click(StyleDoc.Row r) { if (opt(CLICK) && r.on() && !playing && (a.seq == null || !a.seq.isRunning())) hear(r); }

    /** O nome e o autor. Devolve false se a pessoa cancelar. */
    boolean info() {
        Dlg d = new Dlg(f, get("infoT"), 270, 118, true).help(a, "styler"); Fld n = new Fld(doc.name()), t = new Fld(doc.author()); boolean[] ok = {false}; put(d.p, lbl(get("nameM"), n), 12, 32, 40, 21); put(d.p, n, 54, 32, 204, 21); put(d.p, lbl(get("authorM"), t), 12, 58, 40, 21); put(d.p, t, 54, 58, 204, 21);
        Btn b = put(d.p, new Btn(get("ok"), () -> { if (n.getText().isBlank()) { Toolkit.getDefaultToolkit().beep(); n.requestFocusInWindow(); return; } ok[0] = named = true; change(() -> { doc.name(n.getText().trim()); doc.author(t.getText().trim()); }); d.dispose(); }), 102, 86, 75, 23); put(d.p, new Btn(get("cancel"), d::dispose), 183, 86, 75, 23); SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(n::requestFocusInWindow)); d.open(b); return ok[0];
    }
    void options() {
        Dlg d = new Dlg(f, get("stylerOpt"), 260, 251, true).help(a, "opstyler"); ButtonGroup g = new ButtonGroup(); Group q = put(d.p, new Group(get("optHear")), 12, 28, 236, 108), r = put(d.p, new Group(get("optMore")), 12, 144, 236, 62);
        Rad y = put(q, new Rad(plain(get("optSame")), g), 12, 17, 56, 18), x = put(q, new Rad(plain(get("optDraw")), g), 12, 40, 212, 18); (opt(DRAW) ? x : y).setSelected(true);
        Fld n = new Fld(App.cfg("styler.nome", "Salvahelix")); n.getAccessibleContext().setAccessibleName(plain(get("optSame"))); put(q, n, 70, 15, 154, 21); Runnable on = () -> { n.setEnabled(y.isSelected()); n.repaint(); }; x.addItemListener(e -> on.run()); y.addItemListener(e -> on.run()); on.run();
        String[] k = {BEGIN, LOOP, CLICK, START}, l = {"optBegin", "optLoop", "optClick", "optStart"}; Chk[] c = new Chk[4]; for (int i = 0; i < 4; i++) { c[i] = put(i < 2 ? q : r, new Chk(plain(get(l[i]))), 12, (i < 2 ? 63 : 17) + i % 2 * 20, 212, 18); c[i].setSelected(opt(k[i])); }
        Btn b = put(d.p, new Btn(get("ok"), () -> {
            if (y.isSelected() && n.getText().isBlank()) { message(d, WARN, get("mName"), false); n.requestFocusInWindow(); return; }
            for (int i = 0; i < 4; i++) App.CFG.setProperty("styler." + k[i], c[i].isSelected() ? "sim" : "nao"); App.CFG.setProperty("styler." + DRAW, x.isSelected() ? "sim" : "nao"); if (!n.getText().isBlank()) App.CFG.setProperty("styler.nome", n.getText().trim()); App.store(); d.dispose();
            a.pre.loop(playing && opt(LOOP)); if (!opt(DRAW) && !song.equals(first())) { song = first(); made = null; madeOf = ""; next = null; nextSong = ""; soon(); } if (playing) ahead.restart();
        }), 92, 218, 75, 23); put(d.p, new Btn(get("cancel"), d::dispose), 173, 218, 75, 23); d.open(b);
    }
    /** O nome da musica que o Ouvir gera: o mesmo sempre, ou um sorteado. */
    private static String first() { return opt(DRAW) ? Engine.randomName(App.names()) : App.cfg("styler.nome", "Salvahelix"); }
    void chords() { commitAll(); String was = doc.xml(); new Chords(a, f, doc, () -> { if (!doc.xml().equals(was)) push(was); refresh(); }).open(); }
    /** Quem faz o ritmo do instrumento: a pessoa, o SoundHelix ou o acorde. */
    Item[] modes(int i) {
        boolean on = doc != null && i < doc.rows.size(); int now = on ? doc.mode(doc.rows.get(i)) : -1; String[] t = {"modeSteps", "modeAuto", "modeHeld"}; Item[] r = new Item[3];
        for (int k = 0; k < 3; k++) { int m = k; r[k] = item(get(t[k]), "", () -> change(() -> doc.mode(doc.rows.get(i), m))).check(k == now); r[k].setEnabled(on && (k < 2 || !doc.rows.get(i).isDrum())); } return r;
    }
    void props(int i) { if (i < doc.rows.size()) new Props(i).open(); }

    static void led(Graphics g, int x, int y, boolean on) { rect(g, DARK, x + 1, y, 6, 8); rect(g, DARK, x, y + 1, 8, 6); rect(g, on ? new Color(0x00E000) : new Color(0x406040), x + 1, y + 1, 6, 6); if (on) rect(g, new Color(0xC0FFC0), x + 2, y + 2, 2, 2); }
    static void knob(Graphics g, int x0, int y0, int n, int v, boolean on) {
        double m = (n - 1) / 2.0; for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) { double dx = x - m, dy = y - m, r = Math.sqrt(dx * dx + dy * dy); if (r <= m + .3) rect(g, r > m - .8 ? on ? DARK : SHADOW : r > m - 1.9 ? dx + dy < 0 ? Color.WHITE : on ? SHADOW : GRP : FACE, x0 + x, y0 + y, 1, 1); }
        double t = Math.toRadians(-135 + 270 * v / 100.0); for (double r = m * .25; r < m - 2; r += .4) rect(g, on ? DARK : SHADOW, x0 + (int) Math.round(m + r * Math.sin(t)), y0 + (int) Math.round(m - r * Math.cos(t)), 1, 1);
    }

    /** As faixas. O volume muda ao arrastar para cima e para baixo; os passos, com um clique ou arrastando. */
    final class Rack extends JComponent {
        int sel; private int part, row, from, y0; private boolean paint; private String was; private List<StyleDoc.Rhythm> cache = new ArrayList<>(); private static final int KNOB = 1, STEP = 2, NAME = 3, MOVE = 4; private boolean down; /** Onde a faixa arrastada vai cair. */ private int drop;
        Rack() {
            setFocusable(true); MouseAdapter m = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { requestFocusInWindow(); press(e); }
                @Override public void mouseDragged(MouseEvent e) { drag(e.getX() / S, e.getY() / S); }
                @Override public void mouseReleased(MouseEvent e) { int p = part; part = 0; down = false; setCursor(null); repaint(); if (p == MOVE) { Styler.this.move(row, drop > row ? drop - 1 : drop); return; } if (was != null) { if (!doc.xml().equals(was)) push(was); was = null; refresh(); } if (p == NAME && e.getY() / S / ROW == row && e.getX() / S >= 46 && e.getX() / S < 132) SwingUtilities.invokeLater(() -> props(row)); }
                @Override public void mouseWheelMoved(MouseWheelEvent e) { int r = e.getY() / S / ROW, x = e.getX() / S; if (r < doc.rows.size() && x >= 20 && x < 42) { change(() -> volume(r, get(r) - (int) Math.signum(e.getPreciseWheelRotation()) * 4)); } else sp.dispatchEvent(SwingUtilities.convertMouseEvent(Rack.this, e, sp)); }
                @Override public void mouseClicked(MouseEvent e) { int r = e.getY() / S / ROW, x = e.getX() / S; if (e.getClickCount() == 2 && r < doc.rows.size() && x >= 20 && x < 42) change(() -> volume(r, Styles.VOLUME)); }
            }; addMouseListener(m); addMouseMotionListener(m); addMouseWheelListener(m);
            for (int d : new int[] {-1, 1}) key(this, d < 0 ? "UP" : "DOWN", () -> { sel = Math.max(0, Math.min(doc.rows.size() - 1, sel + d)); view(); repaint(); });
            getInputMap(WHEN_IN_FOCUSED_WINDOW).clear(); for (String k : new String[] {"UP", "DOWN"}) getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(k), k); bind("ENTER", () -> props(sel)); bind("DELETE", () -> Styler.this.remove(sel)); bind("SPACE", () -> toggle(sel)); bind("alt UP", () -> Styler.this.move(sel, sel - 1)); bind("alt DOWN", () -> Styler.this.move(sel, sel + 1));
        }
        void view() { scrollRectToVisible(new Rectangle(0, sel * ROW * S, 1, ROW * S)); }
        private void bind(String k, Runnable r) { getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(k), k); getActionMap().put(k, new AbstractAction() { @Override public void actionPerformed(ActionEvent e) { r.run(); } }); }
        private int get(int r) { return doc.rows.get(r).get("volume", Styles.VOLUME); }
        private void volume(int r, int v) { doc.rows.get(r).set("volume", Math.max(0, Math.min(100, v)), Styles.VOLUME); }
        void toggle(int r) { if (r < doc.rows.size()) change(() -> doc.rows.get(r).on(!doc.rows.get(r).on())); }
        void sync() {
            cache = new ArrayList<>(); int most = 0; for (StyleDoc.Row r : doc.rows) { StyleDoc.Rhythm q = doc.rhythm(r); cache.add(q); most = Math.max(most, q.len); } if (doc.rows.isEmpty()) most = doc.barTicks(); int ROOM = room(); cols = most; most = most * SW - ROOM; boolean need = most > 0;
            if (need != across.isVisible()) { across.setVisible(need); place(sp, 2, 2, 402, need ? 178 : 194); } across.setValues(need ? Math.min(across.getValue(), most) : 0, ROOM, 0, need ? most + ROOM : ROOM); across.setUnitIncrement(4 * SW); across.setBlockIncrement(ROOM / 2);
            setPreferredSize(new Dimension(386 * S, (doc.rows.size() + 1) * ROW * S)); revalidate(); repaint();
        }
        /** Todas as faixas tem os mesmos passos e rolam juntas. Um ritmo mais curto se repete ate o fim, como na musica. */
        private int cols; /** A largura dos passos na janela. */ private int room() { return Math.max(240, getWidth() / S - 146); } private int shift() { return across.isVisible() ? across.getValue() : 0; }
        private int stepAt(int r, int x) { if (x < STEPS || x >= STEPS + room() + 4) return -1; int k = (x - STEPS + shift()) / SW; return k < cols ? k % cache.get(r).len : -1; }
        private void press(MouseEvent e) {
            int x = e.getX() / S, y = e.getY() / S, r = y / ROW; if (r == doc.rows.size()) { Chords.popup(this, 46, r * ROW + 21, item(Lang.get("instrument"), "", () -> Styler.this.add(false)), item(Lang.get("drum"), "", () -> Styler.this.add(true))); return; } if (r > doc.rows.size()) return; sel = row = r; repaint();
            if (SwingUtilities.isRightMouseButton(e) && (x < STEPS || cache.get(r).free || cache.get(r).pad)) { Item[] m = modes(r), v = moves(r); Chords.popup(this, x, y, item(Lang.get("propsM"), "", () -> props(r)), item(Lang.get("clearSteps"), "", () -> change(() -> doc.rhythm(doc.rows.get(r), StyleDoc.empty(cache.get(r).len)))), null, m[0], m[1], m[2], null, v[0], v[1], null, item(Lang.get("copyM"), "", () -> copy(r)), item(Lang.get("deleteM"), "", () -> Styler.this.remove(r))); return; }
            if (x >= 5 && x < 19) toggle(r); else if (x >= 20 && x < 42) { part = KNOB; from = get(r); y0 = y; was = doc.xml(); } else if (x >= 46 && x < 132) { part = NAME; down = true; }
            else { int k = stepAt(r, x); if (k < 0) return; part = STEP; was = doc.xml(); paint = !SwingUtilities.isRightMouseButton(e) && (cache.get(r).free || cache.get(r).pad || !cache.get(r).on(k)); put(k); }
        }
        private void put(int k) { StyleDoc.Row r = doc.rows.get(row); if (cache.get(row).free || cache.get(row).pad || cache.get(row).on(k) != paint) { doc.set(r, k, paint); cache.set(row, doc.rhythm(r)); repaint(); soon(); if (paint) click(r); } }
        private void drag(int x, int y) {
            if (part == KNOB) { volume(row, from + (y0 - y)); repaint(); soon(); } else if (part == STEP) { int k = stepAt(row, Math.max(STEPS, Math.min(STEPS + room() - 1, x))); if (k >= 0) put(k); }
            if (part == NAME && y / ROW != row || part == NAME && y < 0) { part = MOVE; down = false; setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR)); }
            if (part == MOVE) { drop = Math.max(0, Math.min(doc.rows.size(), (y + ROW / 2) / ROW)); scrollRectToVisible(new Rectangle(0, (y - ROW / 2) * S, 1, ROW * S)); repaint(); }
            else if (part == NAME) { boolean in = y / ROW == row && x >= 46 && x < 132; if (in != down) { down = in; repaint(); } }
        }
        @Override protected void paintComponent(Graphics g0) {
            rect(g0, FACE, 0, 0, getWidth() / S + 1, getHeight() / S + 1); int beat = doc.ticks(), wide = getWidth() / S, ROOM = room(); Rectangle clip = g0.getClipBounds();
            for (int i = 0; i <= doc.rows.size() && i < cache.size() + 1; i++) {
                if ((i + 1) * ROW * S < clip.y || i * ROW * S > clip.y + clip.height) continue; Graphics g = g0.create(0, i * ROW * S, wide * S, ROW * S); raised(g, 0, 0, wide, ROW); if (i == doc.rows.size()) { plus(g); continue; }
                StyleDoc.Row r = doc.rows.get(i); boolean on = r.on(); led(g, 8, 8, on); knob(g, 23, 3, 17, get(i), true); boolean dn = down && row == i; if (dn) { edge(g, DARK, Color.WHITE, 46, 3, 86, 18); edge(g, SHADOW, LIGHT, 47, 4, 84, 16); } else raised(g, 46, 3, 86, 18);
                String n = esc(shorten(r.name())); label(g, n, 46 + (86 - width(n, false)) / 2 + (dn ? 1 : 0), 16 + (dn ? 1 : 0), on); if (i == sel && isFocusOwner()) focus(g, 49, 6, 80, 12);
                StyleDoc.Rhythm q = cache.get(i); int sh = shift(), z = SW - 2; Graphics s = g.create(STEPS * S, 0, (ROOM - 1) * S, ROW * S);
                if (q.free || q.pad) { // sem passos: o SoundHelix sorteia o ritmo, ou a nota dura o acorde inteiro
                    int w = Math.min(ROOM - 2, cols * SW - 2); String t = Lang.get(q.free ? "auto" : "held"); edge(s, SHADOW, Color.WHITE, 0, 3, w, 18); label(s, t, (w - width(t, false)) / 2, 16, on); s.dispose(); g.dispose(); continue;
                }
                for (int k = sh / SW; k < cols && k * SW - sh <= ROOM; k++) {
                    int x = k * SW - sh; boolean hit = q.on(k % q.len); Color c = hit ? on ? NAVY : SHADOW : !on ? FACE : k / beat % 2 == 1 ? GRP : LIGHT; rect(s, c, x, 3, z, 18);
                    if (hit) { edge(s, DARK, Color.WHITE, x, 3, z, 18); rect(s, on ? SKY : LIGHT, x + 2, 5, z - 5, 1); } else edge(s, SHADOW, Color.WHITE, x, 3, z, 18);
                }
                s.dispose(); g.dispose();
            }
            if (part == MOVE) { int y = Math.max(0, drop * ROW - 1); rect(g0, Color.BLACK, 0, y, wide, 2); for (int i = 0; i < 4; i++) { rect(g0, Color.BLACK, i, y - 3 + i, 1, 8 - 2 * i); rect(g0, Color.BLACK, wide - 1 - i, y - 3 + i, 1, 8 - 2 * i); } }
        }
        /** Um nome comprido perde letras, mas o numero da copia continua a vista. */
        private static String shorten(String n) { int i = n.lastIndexOf(" ("); String t = i > 0 && n.matches(".* \\(\\d+\\)") ? n.substring(i) : ""; return Tools.fit(n.substring(0, n.length() - t.length()), 78 - width(esc(t), false)) + t; }
        /** A ultima faixa, apagada: um clique acrescenta um instrumento. */
        private void plus(Graphics g) {
            edge(g, GRP, GRP, 9, 8, 6, 8); edge(g, GRP, GRP, 8, 9, 8, 6); rect(g, FACE, 9, 9, 6, 6); for (int y = 0; y < 17; y++) for (int x = 0; x < 17; x++) { double q = Math.hypot(x - 8, y - 8); if (q <= 8.3 && q > 7.2) rect(g, GRP, 23 + x, 3 + y, 1, 1); } rect(g, GRP, 31, 6, 1, 5);
            raised(g, 46, 3, 86, 18); rect(g, Color.BLACK, 86, 11, 7, 1); rect(g, Color.BLACK, 89, 8, 1, 7); for (int i = 0; i < Math.min(16, cols); i++) edge(g, GRP, LIGHT, STEPS + i * SW, 3, SW - 2, 18); g.dispose();
        }
    }

    // ---------- pecas ----------
    /** Botao de girar: arraste para cima ou para baixo; clique duplo volta ao normal. */
    static final class Knob extends JComponent {
        int v; private final int base; private int from, y0; private final IntConsumer to; private final Runnable end;
        Knob(String n, int value, int normal, IntConsumer change, Runnable done) {
            v = value; base = normal; to = change; end = done; setFocusable(true); accessibleContext = new AccessibleJComponent() { @Override public javax.accessibility.AccessibleRole getAccessibleRole() { return javax.accessibility.AccessibleRole.SLIDER; } }; accessibleContext.setAccessibleName(n);
            MouseAdapter m = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { if (!isEnabled()) return; requestFocusInWindow(); from = v; y0 = e.getY(); if (e.getClickCount() == 2) { set(base); from = v; } }
                @Override public void mouseDragged(MouseEvent e) { if (isEnabled()) set(from + (y0 - e.getY()) / S); }
                @Override public void mouseReleased(MouseEvent e) { if (isEnabled()) end.run(); }
                @Override public void mouseWheelMoved(MouseWheelEvent e) { if (isEnabled()) { set(v - (int) Math.signum(e.getPreciseWheelRotation()) * 4); end.run(); } }
            }; addMouseListener(m); addMouseMotionListener(m); addMouseWheelListener(m); addFocusListener(new FocusAdapter() { @Override public void focusGained(FocusEvent e) { repaint(); } @Override public void focusLost(FocusEvent e) { repaint(); } });
            for (String[] k : new String[][] {{"UP", "1"}, {"RIGHT", "1"}, {"DOWN", "-1"}, {"LEFT", "-1"}, {"PAGE_UP", "10"}, {"PAGE_DOWN", "-10"}}) { getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(k[0]), k[0]); int by = Integer.parseInt(k[1]); getActionMap().put(k[0], new AbstractAction() { @Override public void actionPerformed(ActionEvent e) { if (isEnabled()) { set(v + by); end.run(); } } }); }
        }
        void set(int x) { x = Math.max(0, Math.min(100, x)); if (x != v) { v = x; to.accept(v); repaint(); } }
        @Override protected void paintComponent(Graphics g) { int n = Math.min(getWidth(), getHeight()) / S - 2; rect(g, FACE, 0, 0, n + 2, n + 2); knob(g, 1, 1, n, v, isEnabled()); if (isFocusOwner()) focus(g, 0, 0, n + 2, n + 2); }
    }
    /** Pede um texto curto; null se a pessoa cancelar. */
    static String ask(Window o, String title, String now) {
        Dlg d = new Dlg(o, title, 240, 90, true); Fld x = new Fld(now); String[] r = {null}; put(d.p, lbl(get("name"), x), 12, 30, 40, 21); put(d.p, x, 54, 30, 174, 21); Btn ok = put(d.p, new Btn(get("ok"), () -> { r[0] = x.getText().trim(); d.dispose(); }), 72, 58, 75, 23); put(d.p, new Btn(get("cancel"), d::dispose), 153, 58, 75, 23); SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(x::requestFocusInWindow)); d.open(ok); return r[0];
    }

    // ---------- propriedades ----------
    /** Propriedades de um instrumento. Tudo vale na hora; Cancelar volta ao que era. */
    final class Props {
        final int i; private final String was = doc.xml(); Dlg d; private boolean good; private Combo sound, notes, octave; private final List<Integer> drums = new ArrayList<>(); private final Piano piano = new Piano(); Fld nm; private final Knob[] kn = new Knob[5];
        Props(int row) { i = row; }
        StyleDoc.Row r() { return doc.rows.get(i); }
        void open() { build(); d.open(null); }
        void build() {
            StyleDoc.Row r = r(); boolean drum = r.isDrum(); d = new Dlg(f, get("propsOf", esc(r.name())), 300, 266, true); JPanel p = d.p; JMenuBar mb = new JMenuBar(); mb.setBorder(null); mb.setOpaque(false); mb.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
            mb.add(menu(get("instMenu"), item(get("listenM"), "F7", this::listen), null, item(get("deleteM"), "", this::delete))); mb.add(menu(get("editMenu"), item(get("knobReset"), "", this::reset), item(get("clearSteps"), "", () -> { doc.rhythm(r(), StyleDoc.empty(doc.rhythm(r()).len)); live(); }))); mb.add(menu(get("help"), item(get("howTo"), "F1", () -> Help.open(a, d, "propriedades")))); put(p, mb, 4, 22, 290, 18); put(p, StyleManager.line(false), 4, 42, 292, 2);
            nm = new Fld(r.name()); put(p, lbl(get("name"), nm), 12, 49, 36, 21); put(p, nm, 50, 49, 238, 21); if (drum) for (int k = Sounds.FIRST; k <= Sounds.LAST; k++) if (!doc.taken(r, k)) drums.add(k); if (drum && !drums.contains(r.sound())) drums.add(0, r.sound());
            sound = new Combo(drum ? drums.stream().map(Sounds::drum).toArray(String[]::new) : Sounds.names()); sound.setSelectedIndex(drum ? drums.indexOf(r.sound()) : r.sound()); put(p, lbl(get("sound"), sound), 12, 76, 36, 21); put(p, sound, 50, 76, 157, 21); put(p, new Btn(get("listenM"), this::listen), 213, 75, 75, 23);
            sound.addActionListener(e -> { String old = nm.getText().trim(); boolean same = old.equals(r().name()); if (!same && !old.isEmpty()) r().name(old); doc.sound(r(), drum ? drums.get(sound.getSelectedIndex()) : sound.getSelectedIndex()); nm.setText(r().name()); nm.setCaretPosition(0); listen(); live(); });
            String[] n = {"kVolume", "kPan", "kVelocity", "kGate", "kPresence"}; int[] v = {r.get("volume", 78), r.get("pan", 50), Math.min(100, Math.round(r.get("force", 100) * .78f)), r.get("gate", 100), doc.presence(r)}, base = {78, 50, 78, 100, v[4]};
            IntConsumer[] set = {x -> r().set("volume", x, 78), x -> r().set("pan", x, 50), x -> r().set("force", x == 78 ? 100 : Math.max(1, Math.round(x / .78f)), 100), x -> r().set("gate", Math.max(5, x), 100), x -> doc.presence(r(), x)};
            for (int k = 0; k < 5; k++) { kn[k] = put(p, new Knob(get(n[k]), v[k], base[k], set[k], this::live), 6 + k * 57 + 17, 107, 27, 27); String s = get(n[k]); boolean on = !drum || k != 1 && k != 3; kn[k].setEnabled(on); put(p, new JComponent() { @Override protected void paintComponent(Graphics g) { label(g, s, (61 - width(s, false)) / 2, 11, on); } }, 6 + k * 57, 135, 61, 14); }
            notes = new Combo(get("noteKinds").split(",")); octave = new Combo(new String[] {"1", "2", "3", "4", "5", "6", "7"}); if (!drum) { notes.setSelectedIndex(doc.kind(r)); octave.setSelectedIndex(Math.max(0, Math.min(6, doc.octave(r) - 1))); } notes.setEnabled(!drum); octave.setEnabled(!drum);
            Lbl l1 = lbl(get("notesL"), notes), l2 = lbl(get("octaveL"), octave); l1.setEnabled(!drum); l2.setEnabled(!drum); put(p, l1, 12, 158, 36, 21); put(p, notes, 50, 158, 136, 21); put(p, l2, 200, 158, 38, 21); put(p, octave, 240, 158, 48, 21);
            notes.addActionListener(e -> { doc.kind(r(), notes.getSelectedIndex()); live(); }); octave.addActionListener(e -> { if (rooting) return; doc.octave(r(), octave.getSelectedIndex() + 1); piano.show(doc.root(r())); listen(); live(); });
            put(p, piano, 13, 186, 274, 42); piano.show(drum ? 60 : doc.root(r)); put(p, new Btn(get("delete"), this::delete), 12, 235, 75, 23); Btn ok = put(p, new Btn(get("ok"), this::ok), 132, 235, 75, 23); put(p, new Btn(get("cancel"), () -> d.dispose()), 213, 235, 75, 23); ok.def(); d.getRootPane().setDefaultButton(ok); key(p, "F7", this::listen); key(p, "F1", () -> Help.open(a, d, "propriedades"));
            d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { if (!good && !doc.xml().equals(was)) { doc.load(was); live(); } else if (good && !doc.xml().equals(was)) push(was); refresh(); } }); d.pack();
        }
        void ok() { String s = nm.getText().trim(); if (!s.isEmpty()) r().name(s); good = true; d.dispose(); }
        private void live() { soon(); }
        private void reset() { int[] v = {78, 50, 78, 100}; for (int k = 0; k < 4; k++) if (kn[k].isEnabled()) kn[k].set(v[k]); live(); }
        private void delete() { good = true; doc.remove(r()); rack.sel = Math.max(0, i - 1); d.dispose(); }
        private int force() { return Math.max(1, Math.min(127, Math.round(90 * r().get("force", 100) / 100f))); }
        private boolean rooting;
        /** O botao direito numa tecla escolhe a root do instrumento, como no FL Studio. A caixa da oitava acompanha. */
        private void root(int n) { int o = n / 12 - 1; if (r().isDrum() || o < 1 || o > 7) { Toolkit.getDefaultToolkit().beep(); return; } doc.root(r(), n); rooting = true; octave.setSelectedIndex(o - 1); rooting = false; piano.home = n; piano.repaint(); listen(); live(); }
        /** Um acorde maior, ou uma nota, a partir da root. */
        void listen() { hear(r()); }

        /** Tres oitavas. O botao esquerdo toca a tecla, que fica cinza enquanto ele segura. A root fica azul, e o botao direito a muda. */
        final class Piano extends JComponent {
            private int low = 48, down = -1, home = 60; private static final int[] WHITE = {0, 2, 4, 5, 7, 9, 11}; private static final int KEYS = 21;
            Piano() { addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { int n = at(e.getX() / S, e.getY() / S); if (n < 0 || n > 127) return; if (SwingUtilities.isRightMouseButton(e)) { root(n); return; } down = n; repaint(); StyleDoc.Row r = r(); if (r.isDrum()) a.pre.notes(true, 0, force(), r.sound()); else a.pre.notes(false, r.program(), force(), n); } @Override public void mouseReleased(MouseEvent e) { down = -1; repaint(); } }); }
            void show(int root) { home = root; low = Math.max(0, Math.min(96 - 12, root / 12 * 12 - 12)); repaint(); }
            private boolean lit(int n) { return n == home && n != down && !r().isDrum(); }
            private int white(int i, int up) { return low + i / 7 * 12 + WHITE[i % 7] + up; }
            private Color white(int i) { int n = white(i, 0); return n == down ? FACE : lit(n) ? SKY : Color.WHITE; }
            /** A cor na sombra, em oitavos: a branca, a azul e a cinza escurecem na mesma proporcao. */
            private static Color dim(Color c, int k) { return new Color(c.getRed() * k / 8, c.getGreen() * k / 8, c.getBlue() * k / 8); }
            private int at(int x, int y) { int h = 42, bh = h * 3 / 5; if (y < bh) for (int i = 0; i < KEYS - 1; i++) if (Chords.black(WHITE[i % 7] + 1) && x >= i * 13 + 9 && x < i * 13 + 18) return low + i / 7 * 12 + WHITE[i % 7] + 1; int i = (x - 1) / 13; return i < 0 || i >= KEYS ? -1 : low + i / 7 * 12 + WHITE[i % 7]; }
            @Override protected void paintComponent(Graphics g) {
                int w = 13, h = 42, bh = h * 3 / 5, W = 274; rect(g, Color.WHITE, 0, 0, W, h);
                for (int i = 0; i < KEYS; i++) {
                    int x = 1 + i * w, kw = i == KEYS - 1 ? W - 1 - x : w - 1; Color c = white(i); rect(g, c, x, 1, kw, h - 2);
                    if (white(i, 0) == down) { rect(g, dim(c, 6), x, 1, 1, h - 2); rect(g, dim(c, 6), x, 1, kw, 1); } else rect(g, dim(c, 6), x, h - 3, kw, 2);
                    if (i < KEYS - 1) rect(g, SHADOW, x + w - 1, 0, 1, h);
                }
                for (int i = 0; i < KEYS - 1; i++) if (Chords.black(WHITE[i % 7] + 1)) {
                    int x = i * w + 9, n = white(i, 1); Color l = white(i), r = white(i + 1);
                    rect(g, dim(l, 7), x + 1, bh, 3, 1); rect(g, l == r ? dim(l, 7) : SHADOW, x + 4, bh, 1, 1); rect(g, dim(r, 7), x + 5, bh, 5, 1); rect(g, dim(r, 7), x + 9, 1, 1, bh);
                    Color c = n == down ? SHADOW : lit(n) ? SKY : DARK; rect(g, c, x, 0, 9, bh); if (n == down) { rect(g, dim(c, 6), x, 1, 1, bh - 1); rect(g, dim(c, 6), x, 1, 9, 1); } rect(g, n == down ? new Color(0xA8A8A8) : lit(n) ? new Color(0x68B4E4) : new Color(0x505050), x + 1, bh - 3, 7, 1);
                }
                edge(g, DARK, DARK, 0, 0, W, h);
            }
        }
    }
}
