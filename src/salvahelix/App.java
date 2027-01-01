package salvahelix;

import static salvahelix.Lang.get;
import static salvahelix.W98.*;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.sound.midi.*;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.event.*;

/** Janela principal do Salvahelix. */
final class App {
    static final String[] LETTERS = {"C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"};
    static final String[] SOLFEGE = {"Dó", "Dó#", "Ré", "Ré#", "Mi", "Fá", "Fá#", "Sol", "Sol#", "Lá", "Lá#", "Si"};
    static final Properties CFG = new Properties();
    static File cfgFile;

    JFrame f;
    Fld name, bpm, len;
    Combo style, key;
    Rad auto, manual;
    Spin spBpm;
    Lbl unit, now, total;
    List<Chk> parts = new ArrayList<>();
    Group gParts;
    Slider pos, vol;
    Tool speaker;
    boolean silent;
    Mix.Live live;
    final Tools tools = new Tools(this);
    final Preview pre = new Preview(this);
    StyleManager manager;
    Styler styler;
    Status st, stBpm;
    Btn bGen, bPlay, bStop, bSave;
    Item mPlay, mRepeat;
    JMenu mHistory;
    /** LOW: a altura em uma tela baixa, sem a barra de status e com os grupos mais juntos. */
    static final int W = 352, H = 402, LOW = 364;
    boolean busy, paused, filling;
    Engine.Song song;
    final Map<Integer, Mix> mixes = new HashMap<>();
    Sequencer seq;
    com.sun.media.sound.SoftSynthesizer syn; Speaker out; // sem placa nos testes mudos
    final ExecutorService work = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "trabalho"); t.setDaemon(true); return t; });
    final Timer tick = new Timer(100, e -> progress());

    public static void main(String[] a) {
        System.setProperty("sun.java2d.uiScale", "1");
        String ap = System.getenv("APPDATA");
        cfgFile = new File(System.getProperty("salva.config", (ap == null ? System.getProperty("user.home") + "/.salvahelix" : ap + "/Salvahelix")), "config.properties");
        try (InputStream in = new FileInputStream(cfgFile)) { CFG.load(in); } catch (IOException e) { /* primeira vez */ }
        if (cfg("icone", "").equals("helice")) CFG.remove("icone"); // opcao da 1.1 que saiu
        if (!cfg("banco", "").isEmpty()) { Engine.bank = Banks.from(cfg("banco", "")); Banks.link(Engine.bank); }
        Banks.dir().mkdirs();
        Styles.dir().mkdirs(); Styles.scan();
        SwingUtilities.invokeLater(() -> new App().build(null));
    }

    static String cfg(String k, String d) { return CFG.getProperty(k, d); }
    static int num(String k, int d) { try { return Integer.parseInt(cfg(k, "" + d)); } catch (NumberFormatException e) { return d; } }
    static void store() { cfgFile.getParentFile().mkdirs(); try (OutputStream o = new FileOutputStream(cfgFile)) { CFG.store(o, "Salvahelix"); } catch (IOException e) { e.printStackTrace(); } }
    static String[] keys() { return cfg("notas", "letras").equals("letras") ? LETTERS : SOLFEGE; }
    static boolean inMinutes() { return !cfg("duracao", "minutos").equals("compassos"); }
    /** Icone de 16 x 16 da barra de titulo; so vale para o icone padrao. */
    static BufferedImage small() { BufferedImage t = WinIcons.pack("titulo"); return t != null && cfg("icone", "Salvahelix,0").equals("Salvahelix,0") ? t : icon(); }
    static BufferedImage icon() {
        String[] c = cfg("icone", "Salvahelix,0").split(",");
        if (c.length == 2) try { List<BufferedImage> l = WinIcons.load(c[0]); int i = Integer.parseInt(c[1]); if (i >= 0 && i < l.size()) return l.get(i); } catch (NumberFormatException e) { /* usa o primeiro */ }
        return WinIcons.load("Salvahelix").get(0);
    }

    /** O maior tamanho que cabe na tela. */
    static int largest() { Rectangle r = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds(); return Math.max(1, Math.min(4, Math.min(r.height / LOW, r.width / W))); }

    /** Monta (ou remonta, ao trocar idioma ou tamanho) a janela. */
    void build(Point where) {
        Help.shut(); int oldS = S; boolean oldPt = Lang.pt;
        String l = cfg("idioma", ""); Lang.pt = l.isEmpty() ? windowsPt() : l.equals("pt");
        int size = num("tamanho", 0); Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        S = size > 0 ? Math.min(size, largest()) : Math.max(1, Math.min(4, scr.height / 480));
        if (size == 0) while (S > 1 && H * S > scr.height) S--; boolean low = S > 1 && H * S > scr.height; int h = low ? LOW : H;
        String oldName = name == null ? Engine.randomName(names()) : name.getText(), oldBpm = bpm == null ? "137" : bpm.getText();
        int oldStyle = style == null ? first() : style(), oldKey = key == null ? num("tom", 8) : key.getSelectedIndex(); boolean oldMan = manual != null && manual.isSelected();
        double oldLen = len == null ? 0 : barsOr(0);
        JFrame old = f;
        f = new JFrame("Salvahelix"); f.setUndecorated(true); f.setResizable(false); f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE); f.setIconImages(List.of(small(), icon()));
        f.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { quit(); } });
        JPanel p = frame(f, "Salvahelix", small(), W, h, () -> f.setExtendedState(Frame.ICONIFIED), this::quit);
        f.setContentPane(p);

        JMenuBar mb = new JMenuBar(); mb.setBorder(null); mb.setOpaque(false); mb.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
        mb.add(menu(get("file"), item(get("save"), "Ctrl+S", this::save), null, item(get("exit"), "Alt+F4", this::quit)));
        mb.add(menu(get("music"), item(get("generate"), "F5", () -> generate(null)), item(get("random"), "F6", this::random), null, mPlay = item(get("play"), "F7", this::play), item(get("stop"), "F8", this::stop), null, mRepeat = item(get("repeat"), "F9", this::repeat).check(repeating())));
        mb.add(mHistory = menu(get("history")));
        mHistory.addMenuListener(new MenuListener() { public void menuSelected(MenuEvent e) { fillHistory(); } public void menuDeselected(MenuEvent e) {} public void menuCanceled(MenuEvent e) {} });
        mb.add(menu(get("tools"), item(get("mixer"), "Ctrl+M", tools::mixer), item(get("batch"), "Ctrl+G", tools::batch), item(get("game"), "Ctrl+E", () -> withSong(tools::game)), null, item(get("styles"), "Ctrl+T", this::styles), item("SalvaHelix &Styler...", "Ctrl+Y", () -> styler(null)), item(get("visual"), "Ctrl+U", () -> Visual.open(this, f)), null, item(get("settings"), "", this::settings)));
        mb.add(menu(get("help"), item(get("howTo"), "F1", this::help), null, item(get("about"), "", this::about)));
        put(p, mb, 4, 22, 344, 18);

        Group m = put(p, new Group(get("gMusic")), 10, low ? 88 : 90, 332, low ? 75 : 78);
        name = new Fld(oldName); style = new Combo(new String[0]); fillStyles(oldStyle);
        put(m, lbl(get("name"), name), 11, 17, 42, 21); put(m, name, 54, 17, 175, 21); put(m, new Btn(get("random"), this::random), 236, 16, 85, 23);
        put(m, lbl(get("style"), style), 11, 46, 42, 21); put(m, style, 54, 46, 175, 21);

        Group a = put(p, new Group(get("gAdjust")), 10, low ? 165 : 172, 190, low ? 146 : 148);
        ButtonGroup bg = new ButtonGroup(); auto = put(a, new Rad(get("auto"), bg), 11, 15, 170, 17); manual = put(a, new Rad(get("manual"), bg), 11, 33, 170, 17);
        bpm = new Fld(oldBpm); key = new Combo(keys()); len = new Fld("");
        put(a, lbl("BPM:", bpm), 11, 56, 48, 21); put(a, bpm, 62, 56, 54, 21); spBpm = put(a, new Spin(() -> step(1), () -> step(-1)), 99, 58, 15, 17); a.setComponentZOrder(spBpm, 0);
        put(a, lbl(get("key"), key), 11, 84, 48, 21); put(a, key, 62, 84, 54, 21);
        put(a, lbl(get("length"), len), 11, 112, 50, 21); put(a, len, 62, 112, 54, 21); unit = put(a, new Lbl(get(inMinutes() ? "minutes" : "bars")), 122, 112, 62, 21);

        gParts = put(p, new Group(get("gParts")), 208, low ? 165 : 172, 134, low ? 146 : 148);

        Group r = put(p, new Group(get("gPlay")), 10, low ? 313 : 324, 332, low ? 46 : 48);
        now = put(r, new Lbl("0:00"), 11, 17, 26, 21); pos = put(r, new Slider(1000, 0), 38, 16, 158, 24); total = put(r, new Lbl("0:00"), 199, 17, 26, 21); total.setHorizontalAlignment(SwingConstants.RIGHT);
        pos.getAccessibleContext().setAccessibleName(get("position"));
        vol = new Slider(100, Math.max(0, Math.min(100, num("volume", 100)))); vol.getAccessibleContext().setAccessibleName("Volume");
        put(r, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.rect(g, SHADOW, 0, 0, 1, 26); W98.rect(g, Color.WHITE, 1, 0, 1, 26); } }, 232, 14, 2, 26);
        speaker = put(r, new Tool("", silent ? Icons16.MUTE : Icons16.VOLUME, () -> silence(!silent)), 237, 16, 22, 22); speaker.getAccessibleContext().setAccessibleName(get("mute"));
        put(r, vol, 262, 16, 60, 24); javax.swing.Timer back = new javax.swing.Timer(1500, e -> { if (!busy) status(seq != null && seq.isRunning() ? get("playing", esc(song.params().name())) : paused ? get("paused") : null); }); back.setRepeats(false);
        vol.addChangeListener(e -> { if (!busy) st.set(get("volume", "" + vol.getValue())); back.restart(); CFG.setProperty("volume", "" + vol.getValue()); silence(false); if (!vol.getValueIsAdjusting()) store(); });

        put(p, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.rect(g, SHADOW, 0, 0, 344, 1); W98.rect(g, Color.WHITE, 0, 1, 344, 1); W98.rect(g, SHADOW, 173, 6, 1, 33); W98.rect(g, Color.WHITE, 174, 6, 1, 33); W98.rect(g, SHADOW, 0, 43, 344, 1); W98.rect(g, Color.WHITE, 0, 44, 344, 1); } }, 4, 41, 344, 45);
        Object[][] tb = {{"generate", Icons16.NEW}, {"play", Icons16.PLAY}, {"stop", Icons16.STOP}, {"saveBtn", Icons16.SAVE}, {"optBtn", Icons16.OPTIONS}, {"helpBtn", Icons16.HELP}};
        Runnable[] ac = {() -> generate(null), this::play, this::stop, this::save, this::settings, this::help}; Btn[] bs = new Btn[6];
        for (int i = 0; i < 6; i++) bs[i] = put(p, new Tool(plain(get((String) tb[i][0])), (Integer) tb[i][1], ac[i]), 6 + i * 57 + (i > 2 ? 2 : 0), 45, 55, 37);
        for (int i = 0; i < 6; i++) p.setComponentZOrder(bs[i], 0);
        bGen = bs[0]; bPlay = bs[1]; bStop = bs[2]; bSave = bs[3];
        f.getRootPane().setDefaultButton(bGen);

        st = put(p, new Status(), 4, H - 23, 286, 19); stBpm = put(p, new Status(), 291, H - 23, 57, 19); if (low) { st.setVisible(false); stBpm.setVisible(false); }

        key.setSelectedIndex(oldKey); (oldMan ? manual : auto).setSelected(true);
        setLen(oldLen > 0 ? (int) oldLen : 128);
        style.addActionListener(e -> { if (filling) return; buildParts(); sync(); tools.rebuild(); }); auto.addActionListener(e -> sync()); manual.addActionListener(e -> sync());
        pos.addChangeListener(e -> { if (filling || song == null) return; now.setText(time(pos.getValue() / 1000.0 * song.seconds())); now.repaint(); if (!pos.getValueIsAdjusting() && seq != null && seq.isOpen()) { if (paused) hush(); seq.setMicrosecondPosition((long) (pos.getValue() / 1000.0 * song.seconds() * 1e6)); } });
        key(p, "ctrl U", () -> Visual.open(this, f)); key(p, "F5", () -> generate(null)); key(p, "F6", this::random); key(p, "F7", this::play); key(p, "F8", this::stop); key(p, "F9", this::repeat); key(p, "ctrl D", this::favorite); key(p, "ctrl H", this::history); key(p, "F1", this::help); key(p, "ctrl S", this::save); key(p, "ctrl M", tools::mixer); key(p, "ctrl G", tools::batch); key(p, "ctrl E", () -> withSong(tools::game)); key(p, "ctrl T", this::styles); key(p, "ctrl Y", () -> styler(null)); key(p, "alt F4", this::quit);
        buildParts(); sync(); if (song != null) showSong(); status(null);
        f.pack(); if (where == null) f.setLocationRelativeTo(null); else f.setLocation(where.x, low ? Math.max(scr.y, Math.min(where.y, scr.y + scr.height - f.getHeight())) : where.y);
        f.setVisible(true); tools.rebuild(); if (old != null) { old.dispose(); if (S != oldS || Lang.pt != oldPt) { if (styler != null) styler.resize(); Visual.resize(this, Lang.pt != oldPt); } }
        SwingUtilities.invokeLater(name::requestFocusInWindow);
    }

    /** A posicao em Engine.STYLES de cada linha da lista. */
    private List<Integer> shown = new ArrayList<>();
    /** Os estilos marcados no gerenciador, mais o escolhido. */
    void fillStyles(int pick) {
        boolean old = filling; filling = true; shown = Styles.sorted(i -> i == pick || !Styles.hidden(i)); style.setModel(new DefaultComboBoxModel<>(shown.stream().map(i -> esc(Tools.fit(Engine.STYLES.get(i).name(), 145))).toArray(String[]::new))); style.setSelectedIndex(Math.max(0, shown.indexOf(pick))); filling = old;
    }
    int style() { return shown.get(Math.max(0, style.getSelectedIndex())); }
    /** Escolhe um estilo, mesmo que ele esteja escondido da lista. */
    void style(int i) { if (i == style() && !Styles.gone(i)) return; fillStyles(i); buildParts(); sync(); tools.rebuild(); }
    /** O Piano, ou o primeiro da lista se ele esta escondido. */
    private static int first() { return Styles.hidden(0) ? Styles.sorted(i -> !Styles.hidden(i)).stream().findFirst().orElse(0) : 0; }
    /** A lista de estilos mudou. O estilo "from" agora esta na posicao "to", ou -1 se foi excluido. */
    void restyle(int from, int to) {
        int was = style(), now = was == from ? to : was; if (now < 0 || Styles.gone(now) || Styles.hidden(now)) now = first(); if (was == from) stop(); fillStyles(now); if (now != was) { buildParts(); sync(); tools.rebuild(); }
    }
    void styles() { if (!busy && manager == null) new StyleManager(this).open(); }
    /** Abre o Styler com este estilo, ou com um novo. Ha so uma janela dele. */
    void styler(String file) {
        if (styler == null) { styler = new Styler(this); styler.open(file); return; }
        styler.f.setExtendedState(Frame.NORMAL); styler.f.toFront(); if (file == null) styler.fresh(); else styler.keep(() -> styler.load(file));
    }
    /** O estilo gera musica com nomes diferentes? Nao chamar na linha da tela. */
    boolean works(StyleDoc x) { try { String s = x.xml(); Engine.Style st = x.style(); for (String n : new String[] {"Salvahelix", "Vulpzin", "Feliperia"}) if (make(new Engine.Params(n, 0, false, 0, 0, 0), st, s) == null) return false; return true; } catch (Exception e) { e.printStackTrace(); return false; } }
    Engine.Style cur() { return Engine.STYLES.get(style()); }
    Mix mix() { return mix(style()); }
    /** Os tres primeiros estilos guardam o mixer pela posicao, como na 1.3. */
    private static String mixKey(int i) { return "mixer." + (i < 3 ? "" + i : Engine.STYLES.get(i).file()); }
    /** Instrumentos ligados e volumes do estilo. So os volumes ficam guardados ao fechar. */
    Mix mix(int st) {
        return mixes.computeIfAbsent(st, i -> {
            Mix m = Mix.all(Engine.STYLES.get(i).parts().size()); String[] v = cfg(mixKey(i), "").split(",");
            if (v.length == m.vol().length) try { for (int k = 0; k < v.length; k++) m.vol()[k] = Math.max(0, Math.min(100, Integer.parseInt(v[k]))); } catch (NumberFormatException e) { Arrays.fill(m.vol(), 100); }
            return m;
        });
    }
    /** O mixer mudou: vale na hora para a musica que esta tocando. */
    void mixed(boolean keep) { if (live != null) live.changed(); if (keep) { CFG.setProperty(mixKey(style()), Arrays.stream(mix().vol()).mapToObj(String::valueOf).collect(java.util.stream.Collectors.joining(","))); store(); } }
    void part(int i, boolean b) { parts.get(i).setSelected(b); mix().on()[i] = b; mute(); }
    void volume(int v, boolean keep) { vol.setValueIsAdjusting(!keep); vol.setValue(v); }
    void silence(boolean b) { silent = b; volume(); speaker.set("", b ? Icons16.MUTE : Icons16.VOLUME); tools.sync(); }

    void buildParts() {
        gParts.removeAll(); parts.clear(); boolean[] b = mix().on(); int n = b.length, y = n > 7 ? 0 : 16; JPanel box = new JPanel(null);
        for (int i = 0; i < b.length; i++) {
            Engine.Part q = cur().parts().get(i); Chk c = new Chk(Lang.pt ? q.pt() : q.en()); c.setText(Tools.fit(c.getText(), n > 7 ? 90 : 98)); c.setSelected(b[i]); int k = i;
            c.addActionListener(e -> { b[k] = c.isSelected(); mute(); tools.sync(); }); parts.add(c); if (n > 7) put(box, c, 1, y, 107, 17); else put(gParts, c, 11, y, 118, 17); y += 18;
        }
        if (n > 7) { box.setPreferredSize(new Dimension(90 * S, y * S)); JScrollPane sp = put(gParts, scroll(box, 18), 10, 16, 124, 126); sp.setBorder(null); box.setBackground(FACE); sp.getViewport().setBackground(FACE); }
        gParts.revalidate(); gParts.repaint();
    }
    void sync() { boolean m = manual.isSelected(); bpm.setEnabled(m); spBpm.setEnabled(m); len.setEnabled(m); key.setEnabled(m && cur().hasKey()); f.repaint(); }

    void step(int d) { bpm.setText("" + Math.max(40, Math.min(240, bpmOr(120) + d))); }
    static String time(double s) { long t = Math.round(s); return t / 60 + ":" + (t % 60 < 10 ? "0" : "") + t % 60; }
    int bpmOr(int d) { try { return Integer.parseInt(bpm.getText().trim()); } catch (NumberFormatException e) { return d; } }
    void setLen(int bars) { len.setText(inMinutes() ? time(bars * 60.0 * cur().beats() / Math.max(1, bpmOr(120))) : "" + bars); lastBars = bars; lastBpm = bpmOr(120); lastBeats = cur().beats(); lastText = len.getText(); }
    int lastBars, lastBpm, lastBeats; String lastText = "";
    /** Duracao digitada, em compassos; aceita 3:44, 3,5 ou 3.5. */
    int barsOr(int d) {
        String s = len.getText().trim(); if (s.equals(lastText) && bpmOr(120) == lastBpm && (cur().beats() == lastBeats || !inMinutesShown())) return lastBars;
        try {
            if (!inMinutesShown()) return Integer.parseInt(s);
            double min = s.contains(":") ? Integer.parseInt(s.split(":")[0].trim()) + Integer.parseInt(s.split(":")[1].trim()) / 60.0 : Double.parseDouble(s.replace(',', '.'));
            return (int) Math.round(min * bpmOr(120) / cur().beats());
        } catch (RuntimeException e) { return d; }
    }
    boolean inMinutesShown() { return unit == null || !unit.getText().equals("compassos") && !unit.getText().equals("bars"); }

    /** Le a tela; mostra a mensagem e devolve null se algo estiver errado. */
    Engine.Params params() {
        if (name.getText().isBlank()) { message(f, WARN, get("mName"), false); name.requestFocusInWindow(); return null; }
        return params(name.getText().trim());
    }
    /** Os ajustes da tela com outro nome. */
    Engine.Params params(String n) {
        int si = style(); if (auto.isSelected()) return new Engine.Params(n, si, false, 0, 0, 0);
        int b = bpmOr(-1); if (b < 40 || b > 240) { message(f, WARN, get("mBpm"), false); bpm.requestFocusInWindow(); return null; }
        int bars = barsOr(-1); Engine.Style s = cur();
        if (bars < s.minBars() || bars > s.maxBars()) {
            message(f, WARN, inMinutes() ? get("mLenMin", time(Math.ceil(s.minBars() * 60.0 * s.beats() / b)), time(Math.floor(s.maxBars() * 60.0 * s.beats() / b))) : get("mLenBars", s.minBars(), s.maxBars()), false);
            len.requestFocusInWindow(); return null;
        }
        return new Engine.Params(n, si, true, b, s.hasKey() ? key.getSelectedIndex() : 0, bars);
    }

    void busy(boolean b) { busy = b; for (Btn x : new Btn[] {bGen, bPlay, bStop, bSave}) x.setEnabled(!b); f.setCursor(b ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : null); }

    /** Gera com limite de 8 s; null se nao deu. Nao chamar na linha da tela. */
    Engine.Song make(Engine.Params q) {
        return within(() -> Engine.generate(q));
    }
    Engine.Song make(Engine.Params q, Engine.Style s, String xml) { return within(() -> Engine.generate(q, s, xml)); }
    private Engine.Song within(Callable<Engine.Song> job) {
        Future<Engine.Song> fu = work.submit(job);
        try { return fu.get(8, TimeUnit.SECONDS); } catch (Exception e) { fu.cancel(true); e.printStackTrace(); return null; }
    }

    void generate(Runnable then) {
        if (busy) return; Engine.Params q = params(); if (q == null) return;
        stop(); busy(true); st.set(get("generating"));
        work.submit(() -> {
            Engine.Song r = make(q);
            SwingUtilities.invokeLater(() -> {
                busy(false);
                if (r == null) { status(null); message(f, ERROR, get("mGen"), false); return; }
                song = r; History.add(r.params()); showSong(); status(get("done")); if (then != null) then.run();
            });
        });
    }
    void showSong() {
        filling = true; pos.setValue(0); filling = false; now.setText("0:00"); total.setText(time(song.seconds())); stBpm.set(song.bpm() + " BPM"); titled(song.params().name());
        if (auto.isSelected() && song.params().style() == style()) { bpm.setText("" + song.bpm()); key.setSelectedIndex(song.key()); setLen(song.bars()); }
        f.repaint();
    }
    void titled(String n) { String t = get("docTitle", n), shown = esc(t); f.setTitle(t); for (Component c : f.getContentPane().getComponents()) if (c instanceof Title x) { x.title = shown; x.repaint(); } }
    void status(String s) { st.set(s == null ? get("ready") : s); }

    /** Garante que a musica na memoria corresponde ao que esta na tela. */
    void withSong(Runnable r) {
        if (busy) return; Engine.Params q = params(); if (q == null) return;
        if (!mix().any()) { message(f, WARN, get("mPart"), false); return; }
        if (song != null && song.params().equals(q)) r.run(); else generate(r);
    }

    void play() {
        if (busy) return;
        if (seq != null && seq.isRunning()) { pause(); return; }
        withSong(() -> {
            int at = pos.getValue(); boolean resume = paused; if (resume && seq != null && seq.getSequence() == song.seq()) { mute(); loop(); seq.start(); if (out != null) out.resume(); playing(true); tick.start(); return; }
            busy(true);
            Engine.Song s = song;
            work.submit(() -> {
                boolean ok = true;
                try { openSound(s, at, resume); } catch (Exception | LinkageError e) { e.printStackTrace(); ok = false; closeSound(); }
                boolean k = ok;
                SwingUtilities.invokeLater(() -> { busy(false); if (k) { mute(); playing(true); tick.start(); } else { status(null); message(f, ERROR, get("mSound"), false); } });
            });
        });
    }
    /** Troca o botao Tocar por Pausar, e o texto do menu tambem. */
    void playing(boolean on) {
        paused = false; ((Tool) bPlay).set(plain(get(on ? "pause" : "play")), on ? Icons16.PAUSE : Icons16.PLAY); mPlay.set(get(on ? "pause" : "play"));
        if (on) status(get("playing", esc(song.params().name())));
    }
    void pause() { tick.stop(); if (out != null) out.pause(); seq.stop(); if (out == null) quiet(); playing(false); paused = true; status(get("paused")); }
    /** Corta o som na hora. */
    void hush() { if (out != null) out.stop(); quiet(); }
    void quiet() { if (syn != null && syn.isOpen()) for (var c : syn.getChannels()) if (c != null) c.allNotesOff(); }
    void volume() { if (syn != null && syn.isOpen()) try { Engine.volume(syn, silent ? 0 : num("volume", 100)); } catch (Exception e) { e.printStackTrace(); } }
    boolean repeating() { return cfg("repetir", "nao").equals("sim"); }
    void repeat() { CFG.setProperty("repetir", repeating() ? "nao" : "sim"); store(); mRepeat.check(repeating()); loop(); }
    /** O proprio sequenciador volta ao inicio, sem intervalo. */
    void loop() {
        if (seq == null || song == null || seq.getSequence() != song.seq()) return;
        long end = Math.round(song.seconds() * song.bpm() / 60 * song.seq().getResolution());
        seq.setLoopStartPoint(0); seq.setLoopEndPoint(Math.min(end, seq.getTickLength())); seq.setLoopCount(repeating() ? Sequencer.LOOP_CONTINUOUSLY : 0);
    }
    /** Toca um trecho em loop, para ouvir antes de exportar. */
    void preview(Loop.Part p, java.util.function.Consumer<Boolean> then) {
        stop(); Engine.Song s = song; double tb = Loop.barTicks(s); long a = Math.round(p.from() * tb), b = Math.round((p.from() + p.bars()) * tb);
        work.submit(() -> {
            boolean ok = true;
            try { ready(s); seq.setLoopEndPoint(-1); seq.setLoopStartPoint(a); seq.setLoopEndPoint(Math.min(b, seq.getTickLength())); seq.setLoopCount(Sequencer.LOOP_CONTINUOUSLY); seq.setTickPosition(a); seq.start(); if (out != null) out.play(); } catch (Exception | LinkageError e) { e.printStackTrace(); ok = false; closeSound(); }
            boolean k = ok; SwingUtilities.invokeLater(() -> { mute(); then.accept(k); });
        });
    }
    void openSound(Engine.Song s, int at, boolean resume) throws Exception {
        if (ready(s)) resume = false;
        loop();
        if (!resume) seq.setMicrosecondPosition((long) (at / 1000.0 * s.seconds() * 1e6)); seq.start(); if (out != null) out.play();
    }
    /** Abre a saida de som e poe a musica no sequenciador. Diz se a musica mudou. */
    private boolean ready(Engine.Song s) throws Exception {
        if (seq == null) {
            syn = Engine.synth(); if (Boolean.getBoolean("salva.mudo")) syn.openStream(null, Engine.EMPTY); else { out = new Speaker(); syn.open(out.line(), Speaker.HOW); }
            seq = MidiSystem.getSequencer(false); seq.open(); live = new Mix.Live(syn.getReceiver()); seq.getTransmitter().setReceiver(live); volume();
        }
        if (seq.getSequence() == s.seq()) return false;
        Engine.loadBank(syn, s.seq()); seq.setSequence(s.seq()); live.song(s.style(), mix(s.params().style())); return true;
    }
    void closeSound() { try { if (out != null) out.close(); if (seq != null) seq.close(); if (syn != null) syn.close(); } catch (RuntimeException e) { e.printStackTrace(); } seq = null; syn = null; live = null; out = null; }
    void mute() { if (seq == null || song == null || song.params().style() != style()) return; boolean[] b = mix().on(); for (int i = 0; i < b.length; i++) seq.setTrackMute(i + 1, !b[i]); }

    void progress() {
        if (seq == null || !seq.isRunning()) { if (!busy) end(); return; }
        double s = seq.getMicrosecondPosition() / 1e6; if (s >= song.seconds() && !repeating()) { end(); return; }
        if (!pos.getValueIsAdjusting()) { filling = true; pos.setValue((int) (s / song.seconds() * 1000)); filling = false; now.setText(time(s)); now.repaint(); }
    }
    void stop() { if (out != null) out.stop(); end(); }
    /** O fim da musica: as ultimas notas terminam sozinhas. */
    private void end() {
        tick.stop(); if (seq != null && seq.isRunning()) seq.stop();
        quiet(); playing(false);
        filling = true; pos.setValue(0); filling = false; now.setText("0:00"); now.repaint(); if (!busy) status(null);
    }

    void random() { if (!busy) { name.setText(Engine.randomName(names())); name.setCaretPosition(0); } }
    void quit() { Runnable r = () -> { closeSound(); f.dispose(); System.exit(0); }; if (styler == null) r.run(); else styler.keep(r); }

    // ---------- historico ----------
    static final int IN_MENU = 8;
    void fillHistory() {
        List<JMenuItem> l = new ArrayList<>(); Engine.Params q = peek();
        l.add(item(get(q != null && History.favorites.contains(q) ? "favDel" : "favAdd"), "Ctrl+D", this::favorite)); l.add(item(get("histAll"), "Ctrl+H", this::history));
        if (!History.recent.isEmpty()) l.add(null);
        for (Engine.Params r : History.recent.subList(0, Math.min(IN_MENU, History.recent.size()))) { String t = History.title(r); l.add(item(esc(t.length() > 44 ? t.substring(0, 42) + "..." : t), "", () -> open(r))); }
        fill(mHistory, l.toArray(JMenuItem[]::new));
    }
    /** O que esta na tela, sem mostrar mensagens; null se algo estiver errado. */
    Engine.Params peek() {
        String n = name.getText().trim(); int si = style(), b = bpmOr(-1), bars = barsOr(-1); if (n.isEmpty()) return null;
        if (auto.isSelected()) return new Engine.Params(n, si, false, 0, 0, 0);
        return b < 40 || b > 240 || bars < cur().minBars() || bars > cur().maxBars() ? null : new Engine.Params(n, si, true, b, cur().hasKey() ? key.getSelectedIndex() : 0, bars);
    }
    void favorite() { Engine.Params q = params(); if (q != null) status(get(History.toggle(q) ? "favAdded" : "favRemoved")); }
    /** Poe na tela uma musica guardada e toca. */
    void open(Engine.Params q) {
        if (busy) return; stop(); name.setText(q.name()); name.setCaretPosition(0); style(q.style()); (q.manual() ? manual : auto).setSelected(true);
        if (q.manual()) { bpm.setText("" + q.bpm()); if (cur().hasKey()) key.setSelectedIndex(q.key()); setLen(q.bars()); }
        sync(); play();
    }
    void history() {
        Dlg d = new Dlg(f, get("histTitle"), 360, 236, true).help(this, "historico"); Combo show = new Combo(new String[] {get("histList"), get("favList")});
        DefaultListModel<Engine.Params> md = new DefaultListModel<>(); JList<Engine.Params> li = new JList<>(md) { // fora das linhas nao ha musica
            @Override public int locationToIndex(Point p) { int i = super.locationToIndex(p); return i < 0 || !getCellBounds(i, i).contains(p) ? -1 : i; }
        }; JScrollPane sp = scroll(li, 18); Lbl none = new Lbl(get("histNone"));
        li.setFixedCellHeight(18 * S); li.setFixedCellWidth(10);
        li.setCellRenderer((l, v, i, sel, foc) -> new JComponent() { @Override protected void paintComponent(Graphics g) { W98.rect(g, sel ? NAVY : Color.WHITE, 0, 0, getWidth() / S + 1, 18); W98.text(g, esc(History.title(v)), 4, 13, false, sel ? Color.WHITE : Color.BLACK); } });
        Btn[] b = new Btn[4]; Runnable[] fill = new Runnable[1];
        java.util.function.Supplier<List<Engine.Params>> src = () -> show.getSelectedIndex() == 0 ? History.recent : History.favorites;
        Runnable buttons = () -> { Engine.Params q = li.getSelectedValue(); for (int i = 0; i < 3; i++) b[i].setEnabled(q != null); b[1].setEnabled(q != null && !History.favorites.contains(q)); b[3].setEnabled(show.getSelectedIndex() == 0 && !md.isEmpty()); };
        Runnable go = () -> { Engine.Params q = li.getSelectedValue(); if (q != null) { d.dispose(); open(q); } };
        Runnable del = () -> { Engine.Params q = li.getSelectedValue(); if (q != null) { int i = li.getSelectedIndex(); src.get().remove(q); History.save(); fill[0].run(); li.setSelectedIndex(Math.min(i, md.size() - 1)); } };
        fill[0] = () -> { md.clear(); src.get().forEach(md::addElement); none.setVisible(md.isEmpty()); if (!md.isEmpty()) li.setSelectedIndex(0); buttons.run(); };
        b[0] = put(d.p, new Btn(get("play"), go), 274, 57, 75, 23);
        b[1] = put(d.p, new Btn(get("favorite"), () -> { History.toggle(li.getSelectedValue()); buttons.run(); }), 274, 84, 75, 23);
        b[2] = put(d.p, new Btn(get("remove"), del), 274, 111, 75, 23);
        b[3] = put(d.p, new Btn(get("clear"), () -> { if (message(d, WARN, get("mClear"), true)) { History.recent.clear(); History.save(); fill[0].run(); } }), 274, 138, 75, 23);
        put(d.p, new Btn(get("closeBtn"), d::dispose), 274, 201, 75, 23);
        put(d.p, lbl(get("show"), show), 12, 29, 48, 21); put(d.p, show, 62, 29, 120, 21); put(d.p, none, 20, 64, 200, 18); put(d.p, sp, 12, 57, 254, 167); d.p.setComponentZOrder(none, 0);
        show.addActionListener(e -> fill[0].run()); li.addListSelectionListener(e -> buttons.run()); key(li, "DELETE", del);
        li.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { if (li.locationToIndex(e.getPoint()) < 0) li.clearSelection(); }
            @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) go.run(); }
        });
        fill[0].run(); d.open(b[0]);
    }
    static JScrollPane scroll(JComponent li, int step) {
        JScrollPane sp = new JScrollPane(li, JScrollPane.VERTICAL_SCROLLBAR_ALWAYS, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER); li.setBackground(Color.WHITE); if (li instanceof JList<?> l) l.setSelectionMode(ListSelectionModel.SINGLE_SELECTION); sp.getViewport().setBackground(Color.WHITE);
        sp.setBorder(new Edge(2, 2, 2, 2)); sp.getVerticalScrollBar().setUI(new Scroll()); sp.getVerticalScrollBar().setPreferredSize(new Dimension(16 * S, 16)); sp.getVerticalScrollBar().setUnitIncrement(step * S); return sp;
    }

    // ---------- salvar ----------
    void save() { withSong(this::saveDialog); }
    void saveDialog() {
        Dlg d = new Dlg(f, get("saveTitle"), 400, 138, true).help(this, "salvar");
        Fld dir = new Fld(Tools.folder());
        Fld file = new Fld(Tools.safe(song.params().name()) + " - " + cur().name()); Combo type = new Combo(new String[] {get("wav"), get("mid"), get("mp3")}); type.setSelectedIndex(Math.max(0, Math.min(2, num("tipo", 0))));
        put(d.p, lbl(get("saveIn"), dir), 12, 32, 88, 21); put(d.p, dir, 102, 32, 204, 21);
        put(d.p, lbl(get("fileName"), file), 12, 59, 88, 21); put(d.p, file, 102, 59, 204, 21);
        put(d.p, lbl(get("type"), type), 12, 86, 88, 21); put(d.p, type, 102, 86, 204, 21);
        put(d.p, new Btn(get("browse"), () -> {
            Win.Pick q = pickFile(d, true, get("saveTitle"), new File(dir.getText().trim()), file.getText().isBlank() ? "" : Tools.safe(file.getText()), List.of(new Win.Type(get("wav"), "*.wav"), new Win.Type(get("mid"), "*.mid"), new Win.Type(get("mp3"), "*.mp3")), type.getSelectedIndex());
            if (q == null) return; String n = q.file().getName(); int k = q.type(); if (k == type.getSelectedIndex()) for (int i = 0; i < 3; i++) if (n.toLowerCase(Locale.ROOT).endsWith(EXT[i])) k = i; // a extensao digitada tambem vale
            dir.setText(q.file().getParent()); file.setText(n.replaceFirst("(?i)\\.(wav|mid|mp3)$", "")); type.setSelectedIndex(k);
        }), 314, 31, 75, 23);
        Chk show = put(d.p, showChk(), 102, 113, 204, 17);
        Btn go = put(d.p, new Btn(get("doSave"), () -> {
            String n = file.getText().trim().replaceFirst("(?i)\\.(wav|mid|mp3)$", "");
            if (n.isEmpty() || n.matches(".*[\\\\/:*?\"<>|].*")) { message(d, WARN, get("mFileName"), false); return; }
            File out = new File(dir.getText().trim(), n + ext(type));
            if (out.exists() && !message(d, WARN, get("mExists", out.getName()), true)) return;
            CFG.setProperty("pasta", dir.getText().trim()); CFG.setProperty("tipo", "" + type.getSelectedIndex()); showing(show); store(); d.dispose(); write(out, type.getSelectedIndex());
        }), 314, 58, 75, 23);
        put(d.p, new Btn(get("cancel"), d::dispose), 314, 85, 75, 23); d.open(go);
    }
    static final String[] EXT = {".wav", ".mid", ".mp3"};
    private static String ext(Combo t) { return EXT[t.getSelectedIndex()]; }
    /** A janela de arquivo do Windows; onde ela nao existe, a do Java. */
    static Win.Pick pickFile(Window o, boolean saving, String title, File dir, String name, List<Win.Type> types, int type) {
        if (Win.OK) return Win.file(o, saving, title, dir, name, types, type);
        int how = saving ? FileDialog.SAVE : FileDialog.LOAD; FileDialog fd = o instanceof Dialog x ? new FileDialog(x, title, how) : new FileDialog((Frame) o, title, how); if (dir != null) fd.setDirectory(dir.getPath()); if (saving) fd.setFile(name + types.get(type).mask().substring(1)); fd.setVisible(true);
        return fd.getFile() == null ? null : new Win.Pick(new File(fd.getDirectory(), fd.getFile()), type);
    }

    /** "Abrir pasta quando salvar": a mesma escolha vale para as tres janelas que salvam. */
    static Chk showChk() { Chk c = new Chk(get("showDir")); c.setSelected(cfg("abrir.pasta", "nao").equals("sim")); return c; }
    static void showing(Chk c) { CFG.setProperty("abrir.pasta", c.isSelected() ? "sim" : "nao"); }
    /** Abre a pasta se a opcao esta ligada; um arquivo aparece selecionado. */
    void reveal(File x) {
        if (!cfg("abrir.pasta", "nao").equals("sim")) return;
        work.submit(() -> {
            try {
                if (Win.OK && x.isFile()) Win.select(x); else Desktop.getDesktop().open(x.isFile() ? x.getParentFile() : x);
            } catch (Throwable e) { e.printStackTrace(); }
        });
    }
    void write(File out, int type) {
        Dlg d = new Dlg(f, get("saving"), 300, 100, false); Progress bar = new Progress(); boolean[] stop = {false}; Mix b = mix().copy(); Engine.Song s = song;
        put(d.p, new Lbl(get("savingFile", out.getName())), 12, 26, 276, 18); put(d.p, bar, 12, 46, 276, 18); put(d.p, new Btn(get("cancel"), () -> stop[0] = true), 112, 70, 75, 23);
        Timer show = new Timer(100, e -> bar.repaint()); show.start();
        work.submit(() -> {
            Exception er = null;
            try { if (type == 1) Engine.saveMidi(s, b, out); else if (type == 2) Engine.saveMp3(s, b, out, v -> bar.v = v, () -> stop[0]); else Engine.saveWav(s, b, out, v -> bar.v = v, () -> stop[0]); } catch (Exception e) { er = e; }
            Exception x = er;
            SwingUtilities.invokeLater(() -> { show.stop(); d.dispose(); if (x == null) { status(get("saved", out.getName())); reveal(out); } else if (!stop[0]) { x.printStackTrace(); message(f, ERROR, get("mSave"), false); } });
        });
        d.open(null);
    }

    // ---------- sobre e configuracoes ----------
    void help() { Help.open(this, f, null); }
    void about() { about(f); }
    void about(Window o) {
        Dlg d = new Dlg(o, get("aboutTitle"), 300, 166, true); BufferedImage ic = icon();
        put(d.p, new JComponent() { @Override protected void paintComponent(Graphics g) { ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR); g.drawImage(ic, 0, 0, 32 * S, 32 * S, null); } }, 16, 32, 32, 32);
        put(d.p, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.text(g, "Salvahelix", 0, 11, true, Color.BLACK); } }, 64, 28, 200, 15);
        put(d.p, new Lbl(get("version")), 64, 42, 220, 15); put(d.p, new Lbl(get("madeBy")), 64, 62, 220, 15); put(d.p, new Lbl(get("based")), 64, 82, 220, 28); put(d.p, new Lbl(get("license")), 64, 115, 226, 15);
        d.open(put(d.p, new Btn(get("ok"), d::dispose), 213, 134, 75, 23));
    }

    /** Antes da primeira escolha, vale o idioma do Windows: portugues, ou ingles para todos os outros. */
    static boolean windowsPt() { return Locale.getDefault(Locale.Category.DISPLAY).getLanguage().equals("pt"); }
    /** Os nomes sorteados em portugues? Sem escolha da pessoa, seguem o idioma do programa. */
    static boolean names() { String s = cfg("nomes", ""); return s.isEmpty() ? Lang.pt : s.equals("pt"); }
    void settings() {
        Dlg d = new Dlg(f, get("setTitle"), 300, 318, true).help(this, "opcoes"); String[] pick = {cfg("icone", "Salvahelix,0")}; File[] bank = {Engine.bank};
        Combo lang = new Combo(new String[] {"Português", "English"}); lang.setSelectedIndex(Lang.pt ? 0 : 1);
        Combo dic = new Combo(new String[] {get("sizeAuto"), "Português", "English"}); dic.setSelectedIndex(cfg("nomes", "").isEmpty() ? 0 : names() ? 1 : 2);
        Combo notes = new Combo(new String[] {"C, D, E", "Dó, Ré, Mi"}); notes.setSelectedIndex(keys() == LETTERS ? 0 : 1);
        Combo dk = new Combo(keys()); dk.setSelectedIndex(num("tom", 8));
        Combo un = new Combo(new String[] {get("minutes"), get("bars")}); un.setSelectedIndex(inMinutes() ? 0 : 1);
        Combo sz = new Combo(Arrays.copyOf(new String[] {get("sizeAuto"), "1x", "2x", "3x", "4x"}, largest() + 1)); sz.setSelectedIndex(Math.min(num("tamanho", 0), largest()));
        String[] ls = {"language", "names", "notes", "defKey", "unit", "size"}; Combo[] cs = {lang, dic, notes, dk, un, sz};
        for (int i = 0; i < 6; i++) { put(d.p, lbl(get(ls[i]), cs[i]), 14, 32 + i * 27, 116, 21); put(d.p, cs[i], 132, 32 + i * 27, 154, 21); }
        List<File> banks = new ArrayList<>(); Combo bk = new Combo(new String[0]); Btn[] del = new Btn[1]; // a posicao 0 (null) e o banco que vem com o programa
        Runnable fill = () -> {
            List<File> l = Banks.all(); l.add(0, null); if (l.equals(banks)) return; File on = bank[0]; banks.clear(); banks.addAll(l);
            bk.setModel(new DefaultComboBoxModel<>(l.stream().map(x -> x == null ? get("bankDef") : esc(Tools.fit(x.getName(), 126))).toArray(String[]::new))); bk.setSelectedIndex(Math.max(0, l.indexOf(on)));
        };
        bk.addActionListener(e -> { bank[0] = banks.get(Math.max(0, bk.getSelectedIndex())); del[0].setEnabled(Banks.linked(bank[0])); });
        java.util.function.Predicate<File> good = b -> { d.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR)); String bad = Engine.badBank(b); d.setCursor(null); if (bad != null) message(d, ERROR, get(bad), false); return bad == null; };
        put(d.p, lbl(get("bank"), bk), 14, 194, 116, 21); put(d.p, bk, 132, 194, 154, 21);
        put(d.p, new Btn(get("browse"), () -> {
            Win.Pick q = pickFile(d, false, get("bankTitle"), bank[0] == null ? Banks.dir() : bank[0].getParentFile(), "", List.of(new Win.Type(get("bankType"), "*.sf2;*.dls"), new Win.Type(get("allFiles"), "*.*")), 0);
            if (q == null || !good.test(q.file())) return; Banks.link(q.file()); fill.run(); bk.setSelectedIndex(Math.max(0, banks.indexOf(q.file())));
        }), 132, 221, 75, 23);
        del[0] = put(d.p, new Btn(get("remove"), () -> { Banks.unlink(bank[0]); bank[0] = null; fill.run(); bk.requestFocusInWindow(); }), 211, 221, 75, 23); fill.run();
        Timer look = new Timer(1000, e -> { if (!bk.isPopupVisible()) fill.run(); }); look.start(); // um arquivo posto na pasta aparece na lista sozinho
        d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { look.stop(); } });
        put(d.p, new Lbl(get("icon")), 14, 256, 116, 21);
        JComponent prev = put(d.p, new JComponent() { @Override protected void paintComponent(Graphics g) { String o = CFG.getProperty("icone"); CFG.setProperty("icone", pick[0]); g.drawImage(icon(), 0, 0, 32 * S, 32 * S, null); if (o == null) CFG.remove("icone"); else CFG.setProperty("icone", o); } }, 132, 250, 32, 32);
        put(d.p, new Btn(get("change"), () -> { String r = pickIcon(d, pick[0]); if (r != null) { pick[0] = r; prev.repaint(); } }), 174, 254, 75, 23);
        Btn ok = put(d.p, new Btn(get("ok"), () -> {
            if (bank[0] != null && !bank[0].equals(Engine.bank) && !good.test(bank[0])) return;
            int bars = barsOr(128); boolean min0 = inMinutes(); int keyOld = num("tom", 8);
            if (dic.getSelectedIndex() == 0) CFG.remove("nomes"); else CFG.setProperty("nomes", dic.getSelectedIndex() == 1 ? "pt" : "en"); CFG.setProperty("idioma", lang.getSelectedIndex() == 0 ? "pt" : "en"); CFG.setProperty("notas", notes.getSelectedIndex() == 0 ? "letras" : "solfejo"); CFG.setProperty("tom", "" + dk.getSelectedIndex());
            CFG.setProperty("duracao", un.getSelectedIndex() == 0 ? "minutos" : "compassos"); CFG.setProperty("tamanho", "" + sz.getSelectedIndex()); CFG.setProperty("icone", pick[0]); if (bank[0] == null) CFG.remove("banco"); else CFG.setProperty("banco", Banks.key(bank[0])); store();
            boolean other = !Objects.equals(bank[0], Engine.bank); Engine.bank = bank[0];
            if (keyOld != dk.getSelectedIndex() && (manual.isSelected() || song == null)) key.setSelectedIndex(dk.getSelectedIndex());
            if (min0 != inMinutes()) { unit.setText(get(inMinutes() ? "minutes" : "bars")); setLen(bars); }
            d.dispose(); boolean pl = seq != null && seq.isRunning(), pa = paused; int at = pos.getValue(); build(f.getLocation());
            if (pl || pa) { filling = true; pos.setValue(at); filling = false; now.setText(time(at / 1000.0 * song.seconds())); playing(pl); paused = pa; if (pa) status(get("paused")); }
            if (other) { stop(); closeSound(); if (pl) { pos.setValue(at); play(); } } // o banco novo entra ao abrir o som de novo
        }), 130, 286, 75, 23);
        put(d.p, new Btn(get("cancel"), d::dispose), 211, 286, 75, 23); d.open(ok);
    }

    String pickIcon(Window o, String cur) {
        Dlg d = new Dlg(o, get("iconTitle"), 330, 206, true); String[] res = {null}; String file0 = Arrays.asList(WinIcons.FILES).contains(cur.split(",")[0]) ? cur.split(",")[0] : WinIcons.FILES[0];
        Combo file = new Combo(WinIcons.FILES); file.setSelectedItem(file0); DefaultListModel<BufferedImage> md = new DefaultListModel<>(); JList<BufferedImage> li = new JList<>(md);
        li.setLayoutOrientation(JList.HORIZONTAL_WRAP); li.setVisibleRowCount(-1); li.setFixedCellWidth(41 * S); li.setFixedCellHeight(40 * S);
        li.setCellRenderer((l, v, i, sel, foc) -> new JComponent() { @Override protected void paintComponent(Graphics g) { if (sel) W98.rect(g, NAVY, 0, 0, 41, 40); g.drawImage(v, 4 * S, 4 * S, 32 * S, 32 * S, null); } });
        JScrollPane sp = scroll(li, 40);
        Lbl none = new Lbl(get("iconNone"));
        Runnable fill = () -> { md.clear(); WinIcons.load((String) file.getSelectedItem()).forEach(md::addElement); none.setVisible(md.isEmpty()); if (!md.isEmpty()) li.setSelectedIndex(0); };
        put(d.p, lbl(get("iconFile"), file), 12, 30, 54, 21); put(d.p, file, 68, 30, 160, 21); put(d.p, lbl(get("iconPick"), li), 12, 55, 200, 16); put(d.p, none, 24, 80, 200, 18); put(d.p, sp, 12, 73, 306, 94);
        file.addActionListener(e -> fill.run()); fill.run(); try { if (cur.startsWith(file0 + ",")) li.setSelectedIndex(Integer.parseInt(cur.split(",")[1])); } catch (NumberFormatException e) { /* fica no primeiro */ }
        Btn ok = put(d.p, new Btn(get("ok"), () -> { if (li.getSelectedIndex() >= 0) res[0] = file.getSelectedItem() + "," + li.getSelectedIndex(); d.dispose(); }), 162, 174, 75, 23);
        put(d.p, new Btn(get("cancel"), d::dispose), 243, 174, 75, 23); d.open(ok); return res[0];
    }

    static class Scroll extends javax.swing.plaf.basic.BasicScrollBarUI {
        JButton arrow(boolean up, int o) { boolean side = o == SwingConstants.WEST || o == SwingConstants.EAST; JButton b = new JButton() { @Override protected void paintComponent(Graphics g) { rect(g, FACE, 0, 0, 16, 16); raised(g, 0, 0, 16, 16); for (int i = 0; i < 4; i++) if (side) rect(g, Color.BLACK, 6 + i, 4 + (up ? 3 - i : i), 1, up ? 1 + 2 * i : 7 - 2 * i); else rect(g, Color.BLACK, 4 + (up ? 3 - i : i), 6 + i, up ? 1 + 2 * i : 7 - 2 * i, 1); } }; b.setPreferredSize(new Dimension(16 * S, 16 * S)); b.setBorder(null); b.setFocusable(false); return b; }
        @Override protected JButton createDecreaseButton(int o) { return arrow(true, o); }
        @Override protected JButton createIncreaseButton(int o) { return arrow(false, o); }
        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) { g.setColor(new Color(0xDFDFDF)); g.fillRect(r.x, r.y, r.width, r.height); }
        @Override protected void paintThumb(Graphics g, JComponent c, Rectangle r) { Graphics q = g.create(r.x, r.y, r.width, r.height); int w = r.width / S, h = r.height / S; rect(q, FACE, 0, 0, w, h); raised(q, 0, 0, w, h); q.dispose(); }
    }
}
