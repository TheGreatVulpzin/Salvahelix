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
    Slider pos;
    Status st, stBpm;
    Btn bGen, bPlay, bStop, bSave;
    Item mPlay, mRepeat;
    JMenu mHistory;
    static final int W = 352, H = 402;
    boolean busy, paused, filling;
    Engine.Song song;
    final Map<Integer, boolean[]> on = new HashMap<>();
    Sequencer seq;
    com.sun.media.sound.SoftSynthesizer syn;
    final ExecutorService work = Executors.newCachedThreadPool(r -> { Thread t = new Thread(r, "trabalho"); t.setDaemon(true); return t; });
    final Timer tick = new Timer(100, e -> progress());

    public static void main(String[] a) {
        System.setProperty("sun.java2d.uiScale", "1");
        String ap = System.getenv("APPDATA");
        cfgFile = new File(System.getProperty("salva.config", (ap == null ? System.getProperty("user.home") + "/.salvahelix" : ap + "/Salvahelix")), "config.properties");
        try (InputStream in = new FileInputStream(cfgFile)) { CFG.load(in); } catch (IOException e) { /* primeira vez */ }
        if (cfg("icone", "").equals("helice")) CFG.remove("icone"); // opcao da 1.1 que saiu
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

    /** Monta (ou remonta, ao trocar idioma ou tamanho) a janela. */
    void build(Point where) {
        String l = cfg("idioma", ""); Lang.pt = l.isEmpty() ? !Locale.getDefault().getLanguage().equals("en") : l.equals("pt");
        int size = num("tamanho", 0); Rectangle scr = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        S = size > 0 ? Math.min(size, 4) : Math.max(1, Math.min(4, scr.height / 480));
        while (S > 1 && H * S > scr.height) S--;
        String oldName = name == null ? Engine.randomName(Lang.pt) : name.getText(), oldBpm = bpm == null ? "137" : bpm.getText();
        int oldStyle = style == null ? 0 : style.getSelectedIndex(), oldKey = key == null ? num("tom", 8) : key.getSelectedIndex(); boolean oldMan = manual != null && manual.isSelected();
        double oldLen = len == null ? 0 : barsOr(0);
        JFrame old = f;
        f = new JFrame("Salvahelix"); f.setUndecorated(true); f.setResizable(false); f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE); f.setIconImages(List.of(small(), icon()));
        f.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { quit(); } });
        JPanel p = frame(f, "Salvahelix", small(), W, H, () -> f.setExtendedState(Frame.ICONIFIED), this::quit);
        f.setContentPane(p);

        JMenuBar mb = new JMenuBar(); mb.setBorder(null); mb.setOpaque(false); mb.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
        mb.add(menu(get("file"), item(get("save"), "Ctrl+S", this::save), null, item(get("exit"), "Alt+F4", this::quit)));
        mb.add(menu(get("music"), item(get("generate"), "F5", () -> generate(null)), item(get("random"), "F6", this::random), null, mPlay = item(get("play"), "F7", this::play), item(get("stop"), "F8", this::stop), null, mRepeat = item(get("repeat"), "F9", this::repeat).check(repeating())));
        mb.add(mHistory = menu(get("history")));
        mHistory.addMenuListener(new MenuListener() { public void menuSelected(MenuEvent e) { fillHistory(); } public void menuDeselected(MenuEvent e) {} public void menuCanceled(MenuEvent e) {} });
        mb.add(menu(get("tools"), item(get("settings"), "", this::settings)));
        mb.add(menu(get("help"), item(get("about"), "F1", this::about)));
        put(p, mb, 4, 22, 344, 18);

        Group m = put(p, new Group(get("gMusic")), 10, 90, 332, 78);
        name = new Fld(oldName); style = new Combo(Engine.STYLES.stream().map(s -> Lang.pt ? s.pt() : s.en()).toArray(String[]::new));
        put(m, lbl(get("name"), name), 11, 17, 42, 21); put(m, name, 54, 17, 175, 21); put(m, new Btn(get("random"), this::random), 236, 16, 85, 23);
        put(m, lbl(get("style"), style), 11, 46, 42, 21); put(m, style, 54, 46, 175, 21);

        Group a = put(p, new Group(get("gAdjust")), 10, 172, 190, 148);
        ButtonGroup bg = new ButtonGroup(); auto = put(a, new Rad(get("auto"), bg), 11, 15, 170, 17); manual = put(a, new Rad(get("manual"), bg), 11, 33, 170, 17);
        bpm = new Fld(oldBpm); key = new Combo(keys()); len = new Fld("");
        put(a, lbl("BPM:", bpm), 11, 56, 48, 21); put(a, bpm, 62, 56, 54, 21); spBpm = put(a, new Spin(() -> step(1), () -> step(-1)), 99, 58, 15, 17); a.setComponentZOrder(spBpm, 0);
        put(a, lbl(get("key"), key), 11, 84, 48, 21); put(a, key, 62, 84, 54, 21);
        put(a, lbl(get("length"), len), 11, 112, 50, 21); put(a, len, 62, 112, 54, 21); unit = put(a, new Lbl(get(inMinutes() ? "minutes" : "bars")), 122, 112, 62, 21);

        gParts = put(p, new Group(get("gParts")), 208, 172, 134, 148);

        Group r = put(p, new Group(get("gPlay")), 10, 324, 332, 48);
        now = put(r, new Lbl("0:00"), 11, 17, 26, 21); pos = put(r, new Slider(1000, 0), 38, 16, 158, 24); total = put(r, new Lbl("0:00"), 199, 17, 26, 21); total.setHorizontalAlignment(SwingConstants.RIGHT);
        pos.getAccessibleContext().setAccessibleName(get("position"));
        Slider vol = new Slider(100, Math.max(0, Math.min(100, num("volume", 100)))); vol.getAccessibleContext().setAccessibleName("Volume");
        put(r, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.rect(g, SHADOW, 0, 0, 1, 26); W98.rect(g, Color.WHITE, 1, 0, 1, 26); Icons16.paint(g, Icons16.VOLUME, 9, 5, true); } }, 234, 14, 25, 26);
        put(r, vol, 262, 16, 60, 24); javax.swing.Timer back = new javax.swing.Timer(1500, e -> { if (!busy) status(seq != null && seq.isRunning() ? get("playing", esc(song.params().name())) : paused ? get("paused") : null); }); back.setRepeats(false);
        vol.addChangeListener(e -> { if (!busy) st.set(get("volume", "" + vol.getValue())); back.restart(); CFG.setProperty("volume", "" + vol.getValue()); volume(); if (!vol.getValueIsAdjusting()) store(); });

        put(p, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.rect(g, SHADOW, 0, 0, 344, 1); W98.rect(g, Color.WHITE, 0, 1, 344, 1); W98.rect(g, SHADOW, 173, 6, 1, 33); W98.rect(g, Color.WHITE, 174, 6, 1, 33); W98.rect(g, SHADOW, 0, 43, 344, 1); W98.rect(g, Color.WHITE, 0, 44, 344, 1); } }, 4, 41, 344, 45);
        Object[][] tb = {{"generate", Icons16.NEW}, {"play", Icons16.PLAY}, {"stop", Icons16.STOP}, {"saveBtn", Icons16.SAVE}, {"optBtn", Icons16.OPTIONS}, {"helpBtn", Icons16.HELP}};
        Runnable[] ac = {() -> generate(null), this::play, this::stop, this::save, this::settings, this::about}; Btn[] bs = new Btn[6];
        for (int i = 0; i < 6; i++) bs[i] = put(p, new Tool(plain(get((String) tb[i][0])), (Integer) tb[i][1], ac[i]), 6 + i * 57 + (i > 2 ? 2 : 0), 45, 55, 37);
        for (int i = 0; i < 6; i++) p.setComponentZOrder(bs[i], 0);
        bGen = bs[0]; bPlay = bs[1]; bStop = bs[2]; bSave = bs[3];
        f.getRootPane().setDefaultButton(bGen);

        st = put(p, new Status(), 4, H - 23, 286, 19); stBpm = put(p, new Status(), 291, H - 23, 57, 19);

        style.setSelectedIndex(oldStyle); key.setSelectedIndex(oldKey); (oldMan ? manual : auto).setSelected(true);
        setLen(oldLen > 0 ? (int) oldLen : 128);
        style.addActionListener(e -> { buildParts(); sync(); }); auto.addActionListener(e -> sync()); manual.addActionListener(e -> sync());
        pos.addChangeListener(e -> { if (filling || song == null) return; now.setText(time(pos.getValue() / 1000.0 * song.seconds())); now.repaint(); if (!pos.getValueIsAdjusting() && seq != null && seq.isOpen()) seq.setMicrosecondPosition((long) (pos.getValue() / 1000.0 * song.seconds() * 1e6)); });
        key(p, "F5", () -> generate(null)); key(p, "F6", this::random); key(p, "F7", this::play); key(p, "F8", this::stop); key(p, "F9", this::repeat); key(p, "ctrl D", this::favorite); key(p, "ctrl H", this::history); key(p, "F1", this::about); key(p, "ctrl S", this::save); key(p, "alt F4", this::quit);
        buildParts(); sync(); if (song != null) showSong(); status(null);
        f.pack(); if (where == null) f.setLocationRelativeTo(null); else f.setLocation(where);
        f.setVisible(true); if (old != null) old.dispose();
        SwingUtilities.invokeLater(name::requestFocusInWindow);
    }

    Engine.Style cur() { return Engine.STYLES.get(style.getSelectedIndex()); }
    boolean[] mask() { return on.computeIfAbsent(style.getSelectedIndex(), i -> { boolean[] b = new boolean[Engine.STYLES.get(i).parts().size()]; Arrays.fill(b, true); return b; }); }

    void buildParts() {
        gParts.removeAll(); parts.clear(); boolean[] b = mask(); int y = 16;
        for (int i = 0; i < b.length; i++) {
            Engine.Part q = cur().parts().get(i); Chk c = new Chk(Lang.pt ? q.pt() : q.en()); c.setSelected(b[i]); int k = i;
            c.addActionListener(e -> { b[k] = c.isSelected(); mute(); }); parts.add(c); put(gParts, c, 11, y, 118, 17); y += 18;
        }
        gParts.revalidate(); gParts.repaint();
    }
    void sync() { boolean m = manual.isSelected(); bpm.setEnabled(m); spBpm.setEnabled(m); len.setEnabled(m); key.setEnabled(m && cur().hasKey()); f.repaint(); }

    void step(int d) { bpm.setText("" + Math.max(40, Math.min(240, bpmOr(120) + d))); }
    static String time(double s) { long t = Math.round(s); return t / 60 + ":" + (t % 60 < 10 ? "0" : "") + t % 60; }
    int bpmOr(int d) { try { return Integer.parseInt(bpm.getText().trim()); } catch (NumberFormatException e) { return d; } }
    void setLen(int bars) { len.setText(inMinutes() ? time(bars * 240.0 / Math.max(1, bpmOr(120))) : "" + bars); lastBars = bars; lastBpm = bpmOr(120); lastText = len.getText(); }
    int lastBars, lastBpm; String lastText = "";
    /** Duracao digitada, em compassos; aceita 3:44, 3,5 ou 3.5. */
    int barsOr(int d) {
        String s = len.getText().trim(); if (s.equals(lastText) && bpmOr(120) == lastBpm) return lastBars;
        try {
            if (!inMinutesShown()) return Integer.parseInt(s);
            double min = s.contains(":") ? Integer.parseInt(s.split(":")[0].trim()) + Integer.parseInt(s.split(":")[1].trim()) / 60.0 : Double.parseDouble(s.replace(',', '.'));
            return (int) Math.round(min * bpmOr(120) / 4);
        } catch (RuntimeException e) { return d; }
    }
    boolean inMinutesShown() { return unit == null || !unit.getText().equals("compassos") && !unit.getText().equals("bars"); }

    /** Le a tela; mostra a mensagem e devolve null se algo estiver errado. */
    Engine.Params params() {
        if (name.getText().isBlank()) { message(f, WARN, get("mName"), false); name.requestFocusInWindow(); return null; }
        int si = style.getSelectedIndex(); if (auto.isSelected()) return new Engine.Params(name.getText().trim(), si, false, 0, 0, 0);
        int b = bpmOr(-1); if (b < 40 || b > 240) { message(f, WARN, get("mBpm"), false); bpm.requestFocusInWindow(); return null; }
        int bars = barsOr(-1); Engine.Style s = cur();
        if (bars < s.minBars() || bars > s.maxBars()) {
            message(f, WARN, inMinutes() ? get("mLenMin", time(Math.ceil(s.minBars() * 240.0 / b)), time(Math.floor(s.maxBars() * 240.0 / b))) : get("mLenBars", s.minBars(), s.maxBars()), false);
            len.requestFocusInWindow(); return null;
        }
        return new Engine.Params(name.getText().trim(), si, true, b, s.hasKey() ? key.getSelectedIndex() : 0, bars);
    }

    void busy(boolean b) { busy = b; for (Btn x : new Btn[] {bGen, bPlay, bStop, bSave}) x.setEnabled(!b); f.setCursor(b ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : null); }

    void generate(Runnable then) {
        if (busy) return; Engine.Params q = params(); if (q == null) return;
        stop(); busy(true); st.set(get("generating"));
        work.submit(() -> {
            Future<Engine.Song> fu = work.submit(() -> Engine.generate(q)); Engine.Song s = null;
            try { s = fu.get(8, TimeUnit.SECONDS); } catch (Exception e) { fu.cancel(true); e.printStackTrace(); }
            Engine.Song r = s;
            SwingUtilities.invokeLater(() -> {
                busy(false);
                if (r == null) { status(null); message(f, ERROR, get("mGen"), false); return; }
                song = r; History.add(r.params()); showSong(); status(get("done")); if (then != null) then.run();
            });
        });
    }
    void showSong() {
        filling = true; pos.setValue(0); filling = false; now.setText("0:00"); total.setText(time(song.seconds())); stBpm.set(song.bpm() + " BPM"); titled(song.params().name());
        if (auto.isSelected() && song.params().style() == style.getSelectedIndex()) { bpm.setText("" + song.bpm()); key.setSelectedIndex(song.key()); setLen(song.bars()); }
        f.repaint();
    }
    void titled(String n) { String t = get("docTitle", n), shown = esc(t); f.setTitle(t); for (Component c : f.getContentPane().getComponents()) if (c instanceof Title x) { x.title = shown; x.repaint(); } }
    void status(String s) { st.set(s == null ? get("ready") : s); }

    /** Garante que a musica na memoria corresponde ao que esta na tela. */
    void withSong(Runnable r) {
        if (busy) return; Engine.Params q = params(); if (q == null) return;
        boolean any = false; for (boolean b : mask()) any |= b; if (!any) { message(f, WARN, get("mPart"), false); return; }
        if (song != null && song.params().equals(q)) r.run(); else generate(r);
    }

    void play() {
        if (busy) return;
        if (seq != null && seq.isRunning()) { pause(); return; }
        withSong(() -> {
            int at = pos.getValue(); boolean resume = paused;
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
    void pause() { tick.stop(); seq.stop(); quiet(); playing(false); paused = true; status(get("paused")); }
    void quiet() { if (syn != null && syn.isOpen()) for (var c : syn.getChannels()) if (c != null) c.allNotesOff(); }
    void volume() { if (syn != null && syn.isOpen()) try { Engine.volume(syn, num("volume", 100)); } catch (Exception e) { e.printStackTrace(); } }
    boolean repeating() { return cfg("repetir", "nao").equals("sim"); }
    void repeat() { CFG.setProperty("repetir", repeating() ? "nao" : "sim"); store(); mRepeat.check(repeating()); loop(); }
    /** O proprio sequenciador volta ao inicio, sem intervalo. */
    void loop() {
        if (seq == null || song == null || seq.getSequence() != song.seq()) return;
        long end = Math.round(song.seconds() * song.bpm() / 60 * song.seq().getResolution());
        seq.setLoopStartPoint(0); seq.setLoopEndPoint(Math.min(end, seq.getTickLength())); seq.setLoopCount(repeating() ? Sequencer.LOOP_CONTINUOUSLY : 0);
    }
    void openSound(Engine.Song s, int at, boolean resume) throws Exception {
        if (seq == null) {
            syn = Engine.synth(); if (Boolean.getBoolean("salva.mudo")) syn.openStream(null, null); else syn.open(); Engine.loadBank(syn);
            seq = MidiSystem.getSequencer(false); seq.open(); seq.getTransmitter().setReceiver(syn.getReceiver()); volume();
        }
        if (seq.getSequence() != s.seq()) { seq.setSequence(s.seq()); resume = false; }
        loop();
        if (!resume) seq.setMicrosecondPosition((long) (at / 1000.0 * s.seconds() * 1e6)); seq.start();
    }
    void closeSound() { try { if (seq != null) seq.close(); if (syn != null) syn.close(); } catch (RuntimeException e) { e.printStackTrace(); } seq = null; syn = null; }
    void mute() { if (seq == null || song == null || song.params().style() != style.getSelectedIndex()) return; boolean[] b = mask(); for (int i = 0; i < b.length; i++) seq.setTrackMute(i + 1, !b[i]); }

    void progress() {
        if (seq == null || !seq.isRunning()) { if (!busy) stop(); return; }
        double s = seq.getMicrosecondPosition() / 1e6; if (s >= song.seconds() && !repeating()) { stop(); return; }
        if (!pos.getValueIsAdjusting()) { filling = true; pos.setValue((int) (s / song.seconds() * 1000)); filling = false; now.setText(time(s)); now.repaint(); }
    }
    void stop() {
        tick.stop(); if (seq != null && seq.isRunning()) seq.stop();
        quiet(); playing(false);
        filling = true; pos.setValue(0); filling = false; now.setText("0:00"); now.repaint(); if (!busy) status(null);
    }

    void random() { if (!busy) { name.setText(Engine.randomName(Lang.pt)); name.setCaretPosition(0); } }
    void quit() { closeSound(); f.dispose(); System.exit(0); }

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
        String n = name.getText().trim(); int si = style.getSelectedIndex(), b = bpmOr(-1), bars = barsOr(-1); if (n.isEmpty()) return null;
        if (auto.isSelected()) return new Engine.Params(n, si, false, 0, 0, 0);
        return b < 40 || b > 240 || bars < cur().minBars() || bars > cur().maxBars() ? null : new Engine.Params(n, si, true, b, cur().hasKey() ? key.getSelectedIndex() : 0, bars);
    }
    void favorite() { Engine.Params q = params(); if (q != null) status(get(History.toggle(q) ? "favAdded" : "favRemoved")); }
    /** Poe na tela uma musica guardada e toca. */
    void open(Engine.Params q) {
        if (busy) return; stop(); name.setText(q.name()); name.setCaretPosition(0); style.setSelectedIndex(q.style()); (q.manual() ? manual : auto).setSelected(true);
        if (q.manual()) { bpm.setText("" + q.bpm()); if (cur().hasKey()) key.setSelectedIndex(q.key()); setLen(q.bars()); }
        sync(); play();
    }
    void history() {
        Dlg d = new Dlg(f, get("histTitle"), 360, 236, true); Combo show = new Combo(new String[] {get("histList"), get("favList")});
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
    static JScrollPane scroll(JList<?> li, int step) {
        JScrollPane sp = new JScrollPane(li, JScrollPane.VERTICAL_SCROLLBAR_ALWAYS, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER); li.setBackground(Color.WHITE); li.setSelectionMode(ListSelectionModel.SINGLE_SELECTION); sp.getViewport().setBackground(Color.WHITE);
        sp.setBorder(new Edge(2, 2, 2, 2)); sp.getVerticalScrollBar().setUI(new Scroll()); sp.getVerticalScrollBar().setPreferredSize(new Dimension(16 * S, 16)); sp.getVerticalScrollBar().setUnitIncrement(step * S); return sp;
    }

    // ---------- salvar ----------
    void save() { withSong(this::saveDialog); }
    void saveDialog() {
        Dlg d = new Dlg(f, get("saveTitle"), 400, 118, true);
        Fld dir = new Fld(cfg("pasta", new File(System.getProperty("user.home"), "Music" + File.separator + "Salvahelix").getPath()));
        Fld file = new Fld(song.params().name().replaceAll("[\\\\/:*?\"<>|]", "_") + " - " + (Lang.pt ? cur().pt() : cur().en())); Combo type = new Combo(new String[] {get("wav"), get("mid"), get("mp3")}); type.setSelectedIndex(Math.max(0, Math.min(2, num("tipo", 0))));
        put(d.p, lbl(get("saveIn"), dir), 12, 32, 88, 21); put(d.p, dir, 102, 32, 204, 21);
        put(d.p, lbl(get("fileName"), file), 12, 59, 88, 21); put(d.p, file, 102, 59, 204, 21);
        put(d.p, lbl(get("type"), type), 12, 86, 88, 21); put(d.p, type, 102, 86, 204, 21);
        put(d.p, new Btn(get("browse"), () -> {
            FileDialog fd = new FileDialog(d, get("saveTitle"), FileDialog.SAVE); fd.setDirectory(dir.getText()); fd.setFile(file.getText() + ext(type)); fd.setVisible(true);
            if (fd.getFile() != null) { dir.setText(new File(fd.getDirectory()).getPath()); file.setText(fd.getFile().replaceFirst("(?i)\\.(wav|mid|mp3)$", "")); }
        }), 314, 31, 75, 23);
        Btn go = put(d.p, new Btn(get("doSave"), () -> {
            String n = file.getText().trim().replaceFirst("(?i)\\.(wav|mid|mp3)$", "");
            if (n.isEmpty() || n.matches(".*[\\\\/:*?\"<>|].*")) { message(d, WARN, get("mFileName"), false); return; }
            File out = new File(dir.getText().trim(), n + ext(type));
            if (out.exists() && !message(d, WARN, get("mExists", out.getName()), true)) return;
            CFG.setProperty("pasta", dir.getText().trim()); CFG.setProperty("tipo", "" + type.getSelectedIndex()); store(); d.dispose(); write(out, type.getSelectedIndex());
        }), 314, 58, 75, 23);
        put(d.p, new Btn(get("cancel"), d::dispose), 314, 85, 75, 23); d.open(go);
    }
    private static String ext(Combo t) { return new String[] {".wav", ".mid", ".mp3"}[t.getSelectedIndex()]; }
    void write(File out, int type) {
        Dlg d = new Dlg(f, get("saving"), 300, 100, false); Progress bar = new Progress(); boolean[] stop = {false}; boolean[] b = mask().clone(); Engine.Song s = song;
        put(d.p, new Lbl(get("savingFile", out.getName())), 12, 26, 276, 18); put(d.p, bar, 12, 46, 276, 18); put(d.p, new Btn(get("cancel"), () -> stop[0] = true), 112, 70, 75, 23);
        Timer show = new Timer(100, e -> bar.repaint()); show.start();
        work.submit(() -> {
            Exception er = null;
            try { if (type == 1) Engine.saveMidi(s, b, out); else if (type == 2) Engine.saveMp3(s, b, out, v -> bar.v = v, () -> stop[0]); else Engine.saveWav(s, b, out, v -> bar.v = v, () -> stop[0]); } catch (Exception e) { er = e; }
            Exception x = er;
            SwingUtilities.invokeLater(() -> { show.stop(); d.dispose(); if (x == null) status(get("saved", out.getName())); else if (!stop[0]) { x.printStackTrace(); message(f, ERROR, get("mSave"), false); } });
        });
        d.open(null);
    }

    // ---------- sobre e configuracoes ----------
    void about() {
        Dlg d = new Dlg(f, get("aboutTitle"), 300, 166, true); BufferedImage ic = icon();
        put(d.p, new JComponent() { @Override protected void paintComponent(Graphics g) { ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR); g.drawImage(ic, 0, 0, 32 * S, 32 * S, null); } }, 16, 32, 32, 32);
        put(d.p, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.text(g, "Salvahelix", 0, 11, true, Color.BLACK); } }, 64, 28, 200, 15);
        put(d.p, new Lbl(get("version")), 64, 42, 220, 15); put(d.p, new Lbl(get("madeBy")), 64, 62, 220, 15); put(d.p, new Lbl(get("based")), 64, 82, 220, 28); put(d.p, new Lbl(get("license")), 64, 115, 226, 15);
        d.open(put(d.p, new Btn(get("ok"), d::dispose), 213, 134, 75, 23));
    }

    void settings() {
        Dlg d = new Dlg(f, get("setTitle"), 280, 232, true); String[] pick = {cfg("icone", "Salvahelix,0")};
        Combo lang = new Combo(new String[] {"Português", "English"}); lang.setSelectedIndex(Lang.pt ? 0 : 1);
        Combo notes = new Combo(new String[] {"C, D, E", "Dó, Ré, Mi"}); notes.setSelectedIndex(keys() == LETTERS ? 0 : 1);
        Combo dk = new Combo(keys()); dk.setSelectedIndex(num("tom", 8));
        Combo un = new Combo(new String[] {get("minutes"), get("bars")}); un.setSelectedIndex(inMinutes() ? 0 : 1);
        Combo sz = new Combo(new String[] {get("sizeAuto"), "1x", "2x", "3x", "4x"}); sz.setSelectedIndex(num("tamanho", 0));
        String[] ls = {"language", "notes", "defKey", "unit", "size"}; Combo[] cs = {lang, notes, dk, un, sz};
        for (int i = 0; i < 5; i++) { put(d.p, lbl(get(ls[i]), cs[i]), 14, 32 + i * 27, 96, 21); put(d.p, cs[i], 112, 32 + i * 27, 154, 21); }
        put(d.p, new Lbl(get("icon")), 14, 169, 96, 21);
        JComponent prev = put(d.p, new JComponent() { @Override protected void paintComponent(Graphics g) { String o = CFG.getProperty("icone"); CFG.setProperty("icone", pick[0]); g.drawImage(icon(), 0, 0, 32 * S, 32 * S, null); if (o == null) CFG.remove("icone"); else CFG.setProperty("icone", o); } }, 112, 164, 32, 32);
        put(d.p, new Btn(get("change"), () -> { String r = pickIcon(d, pick[0]); if (r != null) { pick[0] = r; prev.repaint(); } }), 154, 168, 75, 23);
        Btn ok = put(d.p, new Btn(get("ok"), () -> {
            int bars = barsOr(128); boolean min0 = inMinutes(); int keyOld = num("tom", 8);
            CFG.setProperty("idioma", lang.getSelectedIndex() == 0 ? "pt" : "en"); CFG.setProperty("notas", notes.getSelectedIndex() == 0 ? "letras" : "solfejo"); CFG.setProperty("tom", "" + dk.getSelectedIndex());
            CFG.setProperty("duracao", un.getSelectedIndex() == 0 ? "minutos" : "compassos"); CFG.setProperty("tamanho", "" + sz.getSelectedIndex()); CFG.setProperty("icone", pick[0]); store();
            if (keyOld != dk.getSelectedIndex() && (manual.isSelected() || song == null)) key.setSelectedIndex(dk.getSelectedIndex());
            if (min0 != inMinutes()) { unit.setText(get(inMinutes() ? "minutes" : "bars")); setLen(bars); }
            d.dispose(); boolean pl = seq != null && seq.isRunning(), pa = paused; int at = pos.getValue(); build(f.getLocation());
            if (pl || pa) { filling = true; pos.setValue(at); filling = false; now.setText(time(at / 1000.0 * song.seconds())); playing(pl); paused = pa; if (pa) status(get("paused")); }
        }), 110, 200, 75, 23);
        put(d.p, new Btn(get("cancel"), d::dispose), 191, 200, 75, 23); d.open(ok);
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
        private JButton arrow(boolean up) { JButton b = new JButton() { @Override protected void paintComponent(Graphics g) { rect(g, FACE, 0, 0, 16, 16); raised(g, 0, 0, 16, 16); for (int i = 0; i < 4; i++) rect(g, Color.BLACK, 4 + (up ? 3 - i : i), 6 + i, up ? 1 + 2 * i : 7 - 2 * i, 1); } }; b.setPreferredSize(new Dimension(16 * S, 16 * S)); b.setBorder(null); b.setFocusable(false); return b; }
        @Override protected JButton createDecreaseButton(int o) { return arrow(true); }
        @Override protected JButton createIncreaseButton(int o) { return arrow(false); }
        @Override protected void paintTrack(Graphics g, JComponent c, Rectangle r) { g.setColor(new Color(0xDFDFDF)); g.fillRect(r.x, r.y, r.width, r.height); }
        @Override protected void paintThumb(Graphics g, JComponent c, Rectangle r) { Graphics q = g.create(r.x, r.y, r.width, r.height); int h = r.height / S; rect(q, FACE, 0, 0, 16, h); raised(q, 0, 0, 16, h); q.dispose(); }
    }
}
