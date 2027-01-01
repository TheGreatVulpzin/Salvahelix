package salvahelix;

import static salvahelix.Lang.get;
import static salvahelix.W98.*;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.*;
import javax.swing.Timer;
import javax.swing.event.*;

/** As janelas do menu Ferramentas: mixer, gerar varias e exportar para jogos. */
final class Tools {
    private final App a;
    Tools(App app) { a = app; }

    static String safe(String s) {
        String r = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim().replaceAll("[. ]+$", "");
        return r.isEmpty() ? "_" : r.length() > 100 ? r.substring(0, 100).trim() : r;
    }
    /** Nome simples para jogos: minusculas, sem acento nem espaco. */
    static String slug(String s) {
        String r = java.text.Normalizer.normalize(s.replace("#", "-sus"), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return r.isEmpty() ? "musica" : r.length() > 60 ? r.substring(0, 60).replaceAll("-$", "") : r;
    }
    static String folder() { return App.cfg("pasta", new File(System.getProperty("user.home"), "Music" + File.separator + "Salvahelix").getPath()); }
    static String part(Engine.Part p) { return Lang.pt ? p.pt() : p.en(); }
    static String size(long b) { double mb = b / 1048576.0; String s = mb < 1000 ? String.format(Locale.ROOT, "%.1f MB", mb) : String.format(Locale.ROOT, "%.1f GB", mb / 1024); return Lang.pt ? s.replace('.', ',') : s; }
    static boolean room(File dir, long bytes) { File d = dir.getAbsoluteFile(); while (d != null && !d.exists()) d = d.getParentFile(); return d == null || d.getUsableSpace() > bytes + (50 << 20); }
    /** Corta com reticencias o que nao cabe. */
    static String fit(String s, int w) { if (width(esc(s), false) <= w) return s; while (s.length() > 1 && width(esc(s + "..."), false) > w) s = s.substring(0, s.length() - 1); return s.trim() + "..."; }

    // ---------- mixer ----------
    private Dlg mixer; private int mixerSize; private Runnable refresh = () -> { };
    void sync() { refresh.run(); }
    boolean mixerOpen() { return mixer != null; }
    /** Fecha e abre de novo quando a janela principal muda de estilo, idioma ou tamanho. */
    void rebuild() { if (mixer == null) return; Point p = mixer.getLocation(); int s = mixerSize; mixer.dispose(); mixer(s == S ? p : null); }
    void mixer() { if (mixer != null) { mixer.toFront(); return; } mixer(null); }

    private static String wrap(String s) { int i = s.lastIndexOf(' '); return i < 0 || width(s, false) < 52 ? s : s.substring(0, i) + "\n" + s.substring(i + 1); }

    /** Como o Controle de volume do Windows: uma coluna geral e uma por instrumento. Nao trava a janela principal. */
    private void mixer(Point at) {
        Engine.Style st = a.cur(); Mix m = a.mix(); int n = st.parts().size(), w = 8; int[] ws = new int[n + 1]; String[] ls = new String[n + 1];
        for (int i = 0; i <= n; i++) { ls[i] = wrap(i == 0 ? get("mixAll") : part(st.parts().get(i - 1))); int tw = 0; for (String l : ls[i].split("\n")) tw = Math.max(tw, width(l, false)); ws[i] = Math.max(62, tw + 14); w += ws[i]; }
        boolean wide = n > 8; int top = 44, h = wide ? 233 : 215, all = w; if (wide) w = 8 + ws[0] + 540; int total = w; // com muitos instrumentos, o volume geral fica parado e os outros rolam
        JPanel box = new JPanel(null); box.setBackground(FACE);
        // sem dono: a janela principal pode passar para a frente do mixer com um clique
        Dlg d = new Dlg(null, get("mixTitle"), w, h, true); d.setModalityType(Dialog.ModalityType.MODELESS); d.setIconImages(a.f.getIconImages()); mixerSize = S;
        Slider[] sl = new Slider[n + 1]; Chk[] mu = new Chk[n + 1]; boolean[] filling = {false};
        for (int i = 0, x = 4; i <= n; x += ws[i++]) {
            int k = i, left = wide && i > 0 ? x - 4 - ws[0] : x, ty = wide && i > 0 ? 0 : top; JComponent in = wide && i > 0 ? box : d.p; String full = i == 0 ? get("mixAll") : part(st.parts().get(i - 1));
            put(in, new Lbl(ls[i]), left + 7, ty, ws[i] - 8, 28); put(in, new Lbl("Volume:"), left + 7, ty + 32, ws[i] - 8, 14);
            sl[i] = put(in, new Slider(100, 100, true), left + (ws[i] - 42) / 2, ty + 48, 42, 94); sl[i].getAccessibleContext().setAccessibleName("Volume: " + full);
            mu[i] = put(in, new Chk(get(i == 0 ? "muteAll" : "mute")), left + 7, ty + 146, ws[i] - 8, 17); mu[i].getAccessibleContext().setAccessibleName(get("mute") + ": " + full);
            sl[i].addChangeListener(e -> {
                if (filling[0]) return; int v = sl[k].getValue();
                if (k == 0) a.volume(v, !sl[k].getValueIsAdjusting()); else { m.vol()[k - 1] = v; a.mixed(!sl[k].getValueIsAdjusting()); }
            });
            mu[i].addActionListener(e -> { if (k == 0) a.silence(mu[0].isSelected()); else a.part(k - 1, !mu[k].isSelected()); });
            if (i > 0) put(in, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.rect(g, SHADOW, 0, 0, 1, getHeight() / S); W98.rect(g, Color.WHITE, 1, 0, 1, getHeight() / S); } }, left, ty, 2, 163);
        }
        if (wide) {
            box.setPreferredSize(new Dimension((all - 8 - ws[0]) * S, 163 * S)); JScrollPane sp = put(d.p, App.scroll(box, 20), 4 + ws[0], top, w - 8 - ws[0], 181); sp.setBorder(null); sp.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_NEVER); sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_ALWAYS);
            JScrollBar hb = sp.getHorizontalScrollBar(); hb.setUI(new App.Scroll()); hb.setPreferredSize(new Dimension(16, 16 * S)); hb.setUnitIncrement(30 * S); box.setBackground(FACE); sp.getViewport().setBackground(FACE);
        }
        put(d.p, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.rect(g, SHADOW, 0, 0, total - 8, 1); W98.rect(g, Color.WHITE, 0, 1, total - 8, 1); } }, 4, 40, w - 8, 2);
        JMenuBar mb = new JMenuBar(); mb.setBorder(null); mb.setOpaque(false); mb.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0));
        mb.add(menu(get("mixMenu"), item(get("mixReset"), "", () -> { Arrays.fill(m.vol(), 100); for (int i = 0; i < n; i++) a.part(i, true); a.mixed(true); sync(); }), null, item(get("mixClose"), "Esc", d::dispose)));
        put(d.p, mb, 4, 22, w - 8, 18);
        refresh = () -> {
            filling[0] = true; sl[0].setValue(App.num("volume", 100)); mu[0].setSelected(a.silent);
            for (int i = 0; i < n; i++) { sl[i + 1].setValue(m.vol()[i]); mu[i + 1].setSelected(!m.on()[i]); }
            filling[0] = false; d.repaint();
        };
        refresh.run(); key(d.p, "ctrl M", d::dispose); d.help(a, "mixer"); mixer = d;
        d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { if (mixer == d) { mixer = null; refresh = () -> { }; } } });
        d.pack();
        if (at != null) d.setLocation(at); else { // ao lado da janela principal, no lado com mais espaco, sem sair da tela
            Rectangle s = a.f.getGraphicsConfiguration().getBounds(), f = a.f.getBounds(); int mw = d.getWidth(); boolean right = s.x + s.width - f.x - f.width >= f.x - s.x;
            d.setLocation(right ? Math.max(s.x, Math.min(f.x + f.width + 8, s.x + s.width - mw)) : Math.min(s.x + s.width - mw, Math.max(f.x - 8 - mw, s.x)), f.y);
        }
        d.setVisible(true);
    }

    // ---------- gerar varias ----------
    private String list = "";
    /** Nomes da lista: um por linha, sem linhas vazias e sem repetir. */
    static List<String> names(String text) { return text.lines().map(String::trim).filter(s -> !s.isEmpty()).distinct().toList(); }

    void batch() {
        if (a.busy) return; Engine.Params q = a.params("-"); if (q == null) return;
        if (!a.mix().any()) { message(a.f, WARN, get("mPart"), false); return; }
        Dlg d = new Dlg(a.f, get("batTitle"), 372, 284, true).help(a, "lote");
        Group g = put(d.p, new Group(get("batNames")), 10, 26, 352, 158); ButtonGroup bg = new ButtonGroup();
        Rad draw = put(g, new Rad(get("batDraw"), bg), 11, 17, 84, 17), mine = put(g, new Rad(get("batList"), bg), 11, 42, 300, 17);
        Fld count = new Fld(App.cfg("lote", "10")); java.util.function.IntConsumer st = v -> count.setText("" + Math.max(1, Math.min(999, number(count, 1) + v)));
        Spin sp = put(g, new Spin(() -> st.accept(1), () -> st.accept(-1)), 135, 18, 15, 17); put(g, count, 98, 16, 54, 21); count.getAccessibleContext().setAccessibleName(get("batHow"));
        JTextArea area = new JTextArea(list) { // nomes de exemplo em cinza, so enquanto a lista esta vazia
            @Override protected void paintComponent(Graphics g) { super.paintComponent(g); if (isEnabled() && getDocument().getLength() == 0) { int y = 12; for (String s : get("batHint").split("\n")) { W98.text(g, s, 3, y, false, SHADOW); y += 13; } } }
        }; area.setFont(font(false)); area.setForeground(Color.BLACK); area.setCaretColor(Color.BLACK); area.setSelectionColor(NAVY); area.setSelectedTextColor(Color.WHITE); area.setDisabledTextColor(SHADOW);
        area.putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF); area.setBorder(BorderFactory.createEmptyBorder(S, 2 * S, S, 2 * S)); area.getAccessibleContext().setAccessibleName(get("batList"));
        area.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() { // o exemplo ocupa mais que a linha digitada
            public void insertUpdate(javax.swing.event.DocumentEvent e) { area.repaint(); } public void removeUpdate(javax.swing.event.DocumentEvent e) { area.repaint(); } public void changedUpdate(javax.swing.event.DocumentEvent e) { }
        });
        area.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null); area.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        JScrollPane box = put(g, App.scroll(area, 14), 28, 62, 312, 86);
        Fld dir = new Fld(folder()); Combo type = new Combo(new String[] {get("wav"), get("mid"), get("mp3")}); type.setSelectedIndex(Math.max(0, Math.min(2, App.num("tipo", 0))));
        put(d.p, lbl(get("saveIn"), dir), 12, 192, 62, 21); put(d.p, dir, 76, 192, 204, 21); put(d.p, new Btn(get("browse"), () -> { String r = pickFolder(d, dir.getText()); if (r != null) dir.setText(r); }), 287, 191, 75, 23);
        put(d.p, lbl(get("type"), type), 12, 219, 62, 21); put(d.p, type, 76, 219, 204, 21);
        Runnable en = () -> { boolean r = draw.isSelected(); count.setEnabled(r); sp.setEnabled(r); area.setEnabled(!r); area.setBackground(r ? FACE : Color.WHITE); box.getViewport().setBackground(area.getBackground()); if (!r) area.requestFocusInWindow(); d.repaint(); };
        draw.addActionListener(e -> en.run()); mine.addActionListener(e -> en.run()); (App.cfg("lote.nomes", "sortear").equals("lista") ? mine : draw).setSelected(true); en.run();
        d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { list = area.getText(); } });
        Chk open = put(d.p, App.showChk(), 12, 253, 188, 17);
        Btn go = put(d.p, new Btn(get("batGo"), () -> {
            List<String> l = mine.isSelected() ? names(area.getText()) : null; int n = l == null ? number(count, 0) : l.size();
            if (l != null && n == 0) { message(d, WARN, get("mList"), false); area.requestFocusInWindow(); return; }
            if (n < 1 || n > 999) { message(d, WARN, get("mCount"), false); count.requestFocusInWindow(); return; }
            if (dir.getText().isBlank()) { message(d, WARN, get("mFolder"), false); return; }
            App.CFG.setProperty("pasta", dir.getText().trim()); App.CFG.setProperty("tipo", "" + type.getSelectedIndex()); App.CFG.setProperty("lote.nomes", l == null ? "sortear" : "lista"); if (l == null) App.CFG.setProperty("lote", "" + n); App.showing(open); App.store();
            d.dispose(); runBatch(q, l, n, new File(dir.getText().trim()), type.getSelectedIndex());
        }), 206, 250, 75, 23);
        put(d.p, new Btn(get("cancel"), d::dispose), 287, 250, 75, 23); g.setComponentZOrder(sp, 0); d.open(go);
    }
    private static int number(Fld f, int d) { try { return Integer.parseInt(f.getText().trim()); } catch (NumberFormatException e) { return d; } }

    /** Janela de progresso: roda o trabalho em outra linha e avisa no fim. O erro e null se deu certo ou se foi cancelado. */
    private interface Job { void run(Step s) throws Exception; }
    final class Step {
        final Progress bar = new Progress(); final AtomicBoolean stop = new AtomicBoolean(); private volatile String text = "";
        void say(String s) { text = s; }
        void at(double v) { bar.v = v; }
        boolean stopped() { return stop.get(); }
    }
    private void run(String title, Job job, java.util.function.Consumer<Exception> end) {
        Dlg d = new Dlg(a.f, title, 300, 100, false); Step s = new Step(); Lbl l = put(d.p, new Lbl(""), 12, 26, 276, 18); put(d.p, s.bar, 12, 46, 276, 18); put(d.p, new Btn(get("cancel"), () -> s.stop.set(true)), 112, 70, 75, 23);
        Timer show = new Timer(100, e -> { l.setText(esc(fit(s.text, 274))); l.repaint(); s.bar.repaint(); }); show.start();
        a.work.submit(() -> {
            Exception er = null; try { job.run(s); } catch (Engine.Cancelled e) { /* o usuario cancelou */ } catch (Exception e) { er = e; } catch (OutOfMemoryError e) { er = new IOException("falta memoria", e); }
            Exception x = s.stopped() ? null : er; if (x != null) x.printStackTrace();
            SwingUtilities.invokeLater(() -> { show.stop(); d.dispose(); end.accept(x); });
        });
        d.open(null);
    }

    static File free(File dir, String name, String ext) { File f = new File(dir, name + ext); for (int i = 2; f.exists(); i++) f = new File(dir, name + " (" + i + ")" + ext); return f; }

    /** Gera e salva uma por vez. Um nome sorteado que falha da lugar a outro; um nome da lista que falha e contado no fim. */
    void runBatch(Engine.Params q, List<String> list, int n, File dir, int type) {
        a.stop(); Mix m = a.mix().copy(); boolean pt = Lang.pt; Engine.Style st = Engine.STYLES.get(q.style()); String ext = App.EXT[type]; int[] saved = {0}, bad = {0};
        run(get("batTitle"), s -> {
            Set<String> used = new HashSet<>();
            for (int i = 0; i < n && !s.stopped(); i++) {
                Engine.Song song = null; String name = "";
                for (int t = 0; song == null && t < (list == null ? 3 : 1) && !s.stopped(); t++) {
                    if (list != null) name = list.get(i); else do name = Engine.randomName(App.names()); while (!used.add(name) && used.size() < 500);
                    s.say(get("batStep", i + 1, n, name)); song = a.make(new Engine.Params(name, q.style(), q.manual(), q.bpm(), q.key(), q.bars()));
                }
                if (s.stopped()) break; if (song == null) { bad[0]++; continue; }
                if (type != 1 && !room(dir, (long) (song.seconds() + 3) * (type == 0 ? 176400 : 24000))) throw new IOException("pouco espaco em " + dir);
                File out = free(dir, safe(name) + " - " + (pt ? st.pt() : st.en()), ext); int k = i; java.util.function.DoubleConsumer v = x -> s.at((k + x) / n);
                if (type == 1) Engine.saveMidi(song, m, out); else if (type == 2) Engine.saveMp3(song, m, out, v, s::stopped); else Engine.saveWav(song, m, out, v, s::stopped);
                saved[0]++; v.accept(1);
            }
        }, er -> {
            String done = saved[0] == 1 ? get("batOne") : get("batDone", saved[0]); a.status(done); if (er == null && saved[0] > 0 && saved[0] + bad[0] == n) a.reveal(dir);
            if (er != null) message(a.f, ERROR, get("mSave"), false); else if (bad[0] > 0) message(a.f, WARN, done + "\n" + get("batBad", bad[0]), false);
        });
    }

    // ---------- exportar para jogos ----------
    void game() {
        Engine.Song s = a.song; Mix m = a.mix().copy(); Engine.Style st = a.cur(); Dlg d = new Dlg(a.f, get("gameTitle"), 372, 279, true).help(a, "loop"); List<Integer> lens = new ArrayList<>(List.of(0)); for (int b : new int[] {8, 16, 32, 64}) if (b < s.bars()) lens.add(b);
        Group g = put(d.p, new Group(get("gameWhat")), 10, 26, 352, 74); Chk full = put(g, new Chk(get("gameFull")), 11, 15, 330, 17), each = put(g, new Chk(get("gameEach")), 11, 33, 330, 17), note = put(g, new Chk(get("gameNoteOn")), 11, 51, 330, 17); note.setSelected(App.cfg("jogo.leiame", "sim").equals("sim"));
        full.setSelected(!App.cfg("jogo.arquivos", "ambos").equals("partes")); each.setSelected(!App.cfg("jogo.arquivos", "ambos").equals("musica"));
        Group r = put(d.p, new Group(get("gameLoop")), 10, 106, 352, 74);
        Combo len = new Combo(lens.stream().map(b -> b == 0 ? get("gameSong") : b + " " + get("bars")).toArray(String[]::new)); len.setSelectedIndex(Math.max(0, lens.indexOf(App.num("jogo.compassos", 32))));
        put(r, lbl(get("length"), len), 11, 18, 84, 21); put(r, len, 98, 18, 130, 21); Fld from = new Fld("1"); put(r, lbl(get("gameFrom"), from), 11, 45, 86, 21);
        java.util.function.IntSupplier bars = () -> { int b = lens.get(len.getSelectedIndex()); return b == 0 ? s.bars() : b; }; java.util.function.IntSupplier last = () -> s.bars() - bars.getAsInt() + 1;
        Spin sp = put(r, new Spin(() -> from.setText("" + Math.min(last.getAsInt(), (number(from, 1) + 3) / 4 * 4 + 1)), () -> from.setText("" + Math.max(1, (number(from, 1) - 2) / 4 * 4 + 1))), 135, 47, 15, 17); put(r, from, 98, 45, 54, 21); r.setComponentZOrder(sp, 0);
        Status time = put(d.p, new Status(), 10, 217, 116, 19), count = put(d.p, new Status(), 128, 217, 116, 19), sizes = put(d.p, new Status(), 246, 217, 116, 19); boolean[] playing = {false}; Btn[] hear = new Btn[1];
        Fld dir = new Fld(folder()); String sub = slug(s.params().name() + " " + (st.name()));
        java.util.function.Supplier<Loop.Part> pick = () -> { int f = number(from, 0); return f < 1 || f > last.getAsInt() ? null : new Loop.Part(f - 1, bars.getAsInt()); };
        Runnable quiet = () -> { if (playing[0]) { playing[0] = false; a.stop(); } hear[0].raw = get("gameHear"); hear[0].setText(plain(get("gameHear"))); hear[0].repaint(); };
        Runnable show = () -> {
            Loop.Part p = pick.get(); int files = (full.isSelected() ? 1 : 0); if (each.isSelected()) for (boolean b : m.on()) if (b) files++;
            time.set(get("gameTime", p == null ? "-" : App.time(p.bars() * s.seconds() / s.bars())));
            count.set(get("gameCount", files + (note.isSelected() ? 1 : 0))); sizes.set(get("gameSize", size(Loop.size(s, bars.getAsInt(), files))));
        };
        hear[0] = put(r, new Btn(get("gameHear"), () -> {
            if (playing[0]) { quiet.run(); return; } Loop.Part p = pick.get(); if (p == null) { message(d, WARN, get("gameBad", last.getAsInt()), false); return; }
            hear[0].setEnabled(false); a.preview(p, ok -> { hear[0].setEnabled(true); if (!d.isShowing()) { a.stop(); return; } if (!ok) { message(d, ERROR, get("mSound"), false); return; } playing[0] = true; hear[0].raw = get("gameHush"); hear[0].setText(plain(get("gameHush"))); hear[0].repaint(); });
        }), 265, 17, 75, 23);
        Runnable best = () -> { from.setText("" + (Loop.pick(s, m.on(), bars.getAsInt()).from() + 1)); from.setEnabled(last.getAsInt() > 1); sp.setEnabled(last.getAsInt() > 1); };
        len.addActionListener(e -> { quiet.run(); best.run(); show.run(); }); full.addActionListener(e -> show.run()); each.addActionListener(e -> show.run()); note.addActionListener(e -> show.run());
        from.getDocument().addDocumentListener(new DocumentListener() { void go() { quiet.run(); show.run(); } public void insertUpdate(DocumentEvent e) { go(); } public void removeUpdate(DocumentEvent e) { go(); } public void changedUpdate(DocumentEvent e) { } });
        put(d.p, lbl(get("saveIn"), dir), 12, 188, 62, 21); put(d.p, dir, 76, 188, 204, 21); put(d.p, new Btn(get("browse"), () -> { String x = pickFolder(d, dir.getText()); if (x != null) dir.setText(x); }), 287, 187, 75, 23);
        d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { quiet.run(); } });
        Chk open = put(d.p, App.showChk(), 12, 249, 188, 17);
        Btn go = put(d.p, new Btn(get("gameGo"), () -> {
            Loop.Part p = pick.get(); if (p == null) { message(d, WARN, get("gameBad", last.getAsInt()), false); from.requestFocusInWindow(); return; }
            if (!full.isSelected() && !each.isSelected()) { message(d, WARN, get("mWhat"), false); return; } if (dir.getText().isBlank()) { message(d, WARN, get("mFolder"), false); return; }
            File out = new File(dir.getText().trim(), sub); if (out.exists() && !message(d, WARN, get("mExists", sub), true)) return;
            App.CFG.setProperty("pasta", dir.getText().trim()); App.CFG.setProperty("jogo.arquivos", full.isSelected() ? each.isSelected() ? "ambos" : "musica" : "partes"); App.CFG.setProperty("jogo.compassos", "" + lens.get(len.getSelectedIndex())); App.CFG.setProperty("jogo.leiame", note.isSelected() ? "sim" : "nao"); App.showing(open); App.store();
            boolean f = full.isSelected(), e = each.isSelected(), t = note.isSelected(); d.dispose(); runGame(s, m, p, f, e, t, out);
        }), 206, 246, 75, 23);
        put(d.p, new Btn(get("cancel"), d::dispose), 287, 246, 75, 23); best.run(); show.run(); d.open(go);
    }

    void runGame(Engine.Song s, Mix m, Loop.Part p, boolean full, boolean each, boolean note, File out) {
        Engine.Style st = s.style(); List<String> names = new ArrayList<>(); for (Engine.Part x : st.parts()) names.add(slug(part(x))); String all = get("gameFile"), info = info(s, m, p, st, full, each, names); List<File> done = new ArrayList<>();
        run(get("gameTitle"), step -> {
            step.say(get("gameStep")); int n = full ? 1 : 0; if (each) for (boolean b : m.on()) if (b) n++; if (!room(out, Loop.size(s, p.bars(), n))) throw new IOException("pouco espaco em " + out);
            done.addAll(Loop.export(s, m, p, full, each, out, all, names, step::at, step::stopped)); if (note) Files.writeString(new File(out, get("gameNote")).toPath(), info.replace("\n", System.lineSeparator()));
        }, er -> { if (er != null) { a.status(null); message(a.f, ERROR, get("mSave"), false); } else if (done.isEmpty()) a.status(null); else { a.status(get("gameDone", out.getName())); a.reveal(out); } });
    }
    /** O leia-me: dados da musica e lista de arquivos. */
    static String info(Engine.Song s, Mix m, Loop.Part p, Engine.Style st, boolean full, boolean each, List<String> names) {
        List<String[]> data = new ArrayList<>(), files = new ArrayList<>(); java.util.function.BiConsumer<String, String> add = (k, v) -> data.add(new String[] {plain(get(k)).replace(":", ""), v});
        add.accept("style", st.name()); data.add(new String[] {"BPM", "" + s.bpm()}); if (st.hasKey()) add.accept("key", App.keys()[s.key()]); add.accept("length", App.time(p.bars() * s.seconds() / s.bars()) + " (" + p.bars() + " " + get("bars") + ")");
        if (full) files.add(new String[] {get("gameFile") + ".wav", get("gameFull")}); if (each) for (int i = 0; i < names.size(); i++) if (m.on()[i]) files.add(new String[] {names.get(i) + ".wav", part(st.parts().get(i))});
        StringBuilder r = new StringBuilder(s.params().name() + "\n" + "=".repeat(s.params().name().length()) + "\n\n"); int w = files.stream().mapToInt(f -> f[0].length()).max().orElse(0) + 3;
        for (String[] d : data) r.append(d[0]).append(".".repeat(12 - d[0].length())).append(": ").append(d[1]).append('\n');
        r.append('\n').append(get("gameWhat")).append('\n'); for (String[] f : files) r.append("  ").append(f[0]).append(" ".repeat(w - f[0].length())).append(f[1]).append('\n');
        return r.append('\n').append(get("gameBy")).append('\n').toString();
    }

    // ---------- procurar pasta ----------
    private static final class Dir extends javax.swing.tree.DefaultMutableTreeNode {
        final File f; private boolean read;
        Dir(File x) { super(x); f = x; }
        @Override public boolean isLeaf() { return read && getChildCount() == 0; }
        void read() { if (read) return; read = true; File[] l = f.listFiles(x -> x.isDirectory() && !x.isHidden()); if (l == null) return; Arrays.sort(l, (x, y) -> x.getName().compareToIgnoreCase(y.getName())); for (File x : l) add(new Dir(x)); }
        String label() { return f.getName().isEmpty() ? f.getPath() : f.getName(); }
    }
    /** A escolha de pasta do Windows; onde ela nao existe, a do Windows 98 desenhada aqui. Devolve null se cancelar. */
    static String pickFolder(Window o, String now) { return pickFolder(o, now, "dirWin"); }
    /** O titulo da janela do Windows e o texto da chave. */
    static String pickFolder(Window o, String now, String text) {
        if (Win.OK) { File x = Win.folder(o, get(text), new File(now.trim())); return x == null ? null : x.getPath(); }
        Dlg d = new Dlg(o, get("dirTitle"), 300, 290, true); String[] res = {null}; var root = new javax.swing.tree.DefaultMutableTreeNode();
        for (File r : Optional.ofNullable(File.listRoots()).orElse(new File[0])) root.add(new Dir(r));
        var md = new javax.swing.tree.DefaultTreeModel(root); JTree t = new JTree(md); t.setRootVisible(false); t.setShowsRootHandles(true); t.setRowHeight(17 * S); t.setBackground(Color.WHITE); t.setBorder(BorderFactory.createEmptyBorder(2 * S, 2 * S, 2 * S, 2 * S)); t.setToggleClickCount(2);
        t.setUI(new javax.swing.plaf.basic.BasicTreeUI() {
            @Override protected void installDefaults() { super.installDefaults(); setExpandedIcon(sign(false)); setCollapsedIcon(sign(true)); setLeftChildIndent(9 * S); setRightChildIndent(10 * S); }
            @Override protected Color getHashColor() { return SHADOW; }
        });
        t.setCellRenderer((x, v, sel, open, leaf, row, foc) -> { String s = v instanceof Dir k ? k.label() : ""; boolean drive = v instanceof Dir k && k.f.getParentFile() == null; int w = width(esc(s), false);
            JComponent c = new JComponent() { @Override protected void paintComponent(Graphics g) { Icons16.paint(g, drive ? Icons16.DRIVE : Icons16.FOLDER, 1, 0, true); if (sel) W98.rect(g, NAVY, 20, 1, w + 5, 15); W98.text(g, esc(s), 22, 12, false, sel ? Color.WHITE : Color.BLACK); } }; c.setPreferredSize(new Dimension((w + 28) * S, 17 * S)); return c; });
        t.addTreeWillExpandListener(new TreeWillExpandListener() { public void treeWillExpand(TreeExpansionEvent e) { if (e.getPath().getLastPathComponent() instanceof Dir k && !k.read) { k.read(); md.nodeStructureChanged(k); } } public void treeWillCollapse(TreeExpansionEvent e) { } });
        t.getSelectionModel().setSelectionMode(javax.swing.tree.TreeSelectionModel.SINGLE_TREE_SELECTION);
        // abre na pasta atual, ou na mais proxima que existir
        Deque<File> way = new ArrayDeque<>(); for (File f = new File(now.trim()).getAbsoluteFile(); f != null; f = f.getParentFile()) way.push(f);
        javax.swing.tree.DefaultMutableTreeNode at = root;
        for (File f : way) { if (at instanceof Dir k) k.read(); Dir next = null; for (int i = 0; i < at.getChildCount(); i++) if (at.getChildAt(i) instanceof Dir k && k.f.equals(f)) next = k; if (next == null) break; at = next; }
        md.nodeStructureChanged(root); var path = new javax.swing.tree.TreePath(at.getPath()); if (at != root) { t.setSelectionPath(path); t.expandPath(path.getParentPath()); }
        put(d.p, lbl(get("dirPick"), t), 12, 28, 276, 16); JScrollPane sp = put(d.p, App.scroll(t, 17), 12, 48, 276, 200); JScrollBar hb = sp.getHorizontalScrollBar();
        sp.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED); hb.setUI(new App.Scroll()); hb.setPreferredSize(new Dimension(16, 16 * S)); hb.setUnitIncrement(17 * S);
        sp.setCorner(JScrollPane.LOWER_RIGHT_CORNER, new JComponent() { @Override protected void paintComponent(Graphics g) { W98.rect(g, FACE, 0, 0, 16, 16); } });
        Btn ok = put(d.p, new Btn(get("ok"), () -> { if (t.getLastSelectedPathComponent() instanceof Dir k) res[0] = k.f.getPath(); d.dispose(); }), 132, 257, 75, 23); put(d.p, new Btn(get("cancel"), d::dispose), 213, 257, 75, 23);
        SwingUtilities.invokeLater(() -> { Rectangle b = t.getPathBounds(path); if (b != null) { b.x = Math.max(0, b.x - 60 * S); b.width = 240 * S; b.y = Math.max(0, b.y - 60 * S); b.height = 140 * S; t.scrollRectToVisible(b); } });
        d.open(ok); return res[0];
    }
    private static Icon sign(boolean plus) {
        return new Icon() {
            public int getIconWidth() { return 9 * S; } public int getIconHeight() { return 9 * S; }
            public void paintIcon(Component c, Graphics g, int x, int y) { Graphics q = g.create(); q.translate(x, y); W98.rect(q, SHADOW, 0, 0, 9, 9); W98.rect(q, Color.WHITE, 1, 1, 7, 7); W98.rect(q, Color.BLACK, 2, 4, 5, 1); if (plus) W98.rect(q, Color.BLACK, 4, 2, 1, 5); q.dispose(); }
        };
    }
}
