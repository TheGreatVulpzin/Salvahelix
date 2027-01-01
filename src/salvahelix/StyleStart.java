package salvahelix;

import static salvahelix.Lang.get;
import static salvahelix.W98.*;

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** A janela de inicio do Styler: um estilo em branco, um modelo ou um estilo da pessoa. */
final class StyleStart {
    static final int W = 404, H = 296, COLS = 3, CW = 80, CH = 54;
    private final App a; private final Styler y; Dlg d; final Grid grid = new Grid(); private JScrollPane sp; private Group box; private Btn go, play; private boolean busy, playing; int tab;
    /** Os estilos da aba, pela posicao na lista. O -1 e o estilo em branco. */
    final List<Integer> items = new ArrayList<>(); int at;
    StyleStart(App app, Styler s) { a = app; y = s; }

    void open() { build(); SwingUtilities.invokeLater(() -> SwingUtilities.invokeLater(grid::requestFocusInWindow)); d.open(null); }
    void build() {
        d = new Dlg(y.f, "SalvaHelix Styler", W, H, true).help(a, "styler"); JPanel p = d.p; JPanel well = put(p, new JPanel(null) { @Override protected void paintComponent(Graphics g) { rect(g, Color.WHITE, 0, 0, getWidth() / S, getHeight() / S); sunken(g, 0, 0, getWidth() / S, getHeight() / S); } }, 20, 56, 262, 192);
        sp = put(well, App.scroll(grid, CH), 2, 2, 258, 188); sp.setBorder(null); sp.getViewport().setBackground(Color.WHITE); box = put(p, new Group(""), 290, 51, 94, 197);
        put(box, new JComponent() { @Override protected void paintComponent(Graphics g) { info(g); } }, 10, 18, 78, 142);
        play = put(box, new Btn("", this::listen) { @Override protected void paintComponent(Graphics g) { super.paintComponent(g); int o = getModel().isArmed() && getModel().isPressed() ? 1 : 0; Icons16.paint(g, playing ? Icons16.STOP : Icons16.PLAY, (getWidth() / S - 16) / 2 + o, (getHeight() / S - 16) / 2 + o, isEnabled()); } }, 10, 164, 26, 23); play.setFocusable(false); play.getAccessibleContext().setAccessibleName(get("listen"));
        put(p, new Tabs(), 10, 28, W - 20, 230); go = put(p, new Btn(get("openGo"), this::go), W - 166, H - 32, 75, 23); put(p, new Btn(get("cancel"), d::dispose), W - 85, H - 32, 75, 23); go.def(); d.getRootPane().setDefaultButton(go);
        d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { if (playing) a.pre.stop(); } });
        key(p, "ctrl TAB", () -> pick(1 - tab)); pick(0); d.pack();
    }
    void pick(int t) {
        tab = t; items.clear(); if (t == 0) items.add(-1); items.addAll(Styles.sorted(i -> Styles.own(Engine.STYLES.get(i)) == (tab == 1))); box.title = get(t == 0 ? "model" : "styleBox"); grid.setPreferredSize(new Dimension(COLS * CW * S, ((items.size() + COLS - 1) / COLS * CH + 8) * S)); grid.revalidate(); sp.getVerticalScrollBar().setValue(0); at = -2; select(0); d.repaint(); grid.requestFocusInWindow();
    }
    void select(int i) {
        i = Math.max(0, Math.min(items.size() - 1, i)); if (i == at) return; at = i; if (playing) a.pre.stop(); grid.scrollRectToVisible(new Rectangle(0, i / COLS * CH * S, 1, (CH + 4) * S)); buttons(); d.repaint();
    }
    private Engine.Style now() { return items.isEmpty() || items.get(at) < 0 ? null : Engine.STYLES.get(items.get(at)); }
    private void buttons() { go.setEnabled(!items.isEmpty()); play.setEnabled(!busy && now() != null); play.repaint(); }
    private static String line(String s) { return esc(Tools.fit(s, 76)); }
    private void info(Graphics g) {
        if (items.isEmpty()) return; Engine.Style s = now(); if (s == null) { W98.text(g, line(get("blank")), 0, 11, true, Color.BLACK); return; }
        String n = s.name(); while (n.length() > 1 && width(esc(n), true) > 76) n = n.substring(0, n.length() - 1); W98.text(g, esc(n.equals(s.name()) ? n : n.substring(0, n.length() - 2).trim() + "..."), 0, 11, true, Color.BLACK);
        String[] t = {get("bpmL"), s.bpmMin() == s.bpmMax() ? "" + s.bpmMin() : get("range", s.bpmMin(), s.bpmMax()), get("meterL"), s.meter(), get("authorL"), s.author()}; int h = 33;
        for (int i = 0; i < 6; i += 2) if (!t[i + 1].isBlank()) { W98.text(g, t[i], 0, h, false, Color.BLACK); W98.text(g, line(t[i + 1]), 0, h + 14, false, Color.BLACK); h += 36; }
    }
    void go() {
        if (items.isEmpty()) return; Engine.Style s = now(); d.dispose(); if (s == null) y.load((String) null); else if (tab == 1) y.load(s.file()); else y.template(s.file());
    }
    void listen() {
        if (playing) { a.pre.stop(); return; } if (busy || now() == null) return; int i = items.get(at), k = at; busy = true; d.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR)); buttons();
        a.work.submit(() -> { Engine.Song s = a.make(new Engine.Params(Engine.randomName(App.names()), i, false, 0, 0, 0)); SwingUtilities.invokeLater(() -> {
            busy = false; d.setCursor(null); buttons(); if (!d.isShowing()) return; if (s == null) { message(d, ERROR, get("mStyleFail"), false); return; } if (at != k || items.get(at) != i) return; // a pessoa ja escolheu outro
            playing = true; a.pre.play(s, Styler.start(s), () -> { playing = false; buttons(); }); buttons();
        }); });
    }

    private final class Tabs extends JComponent {
        private final String[] n = {get("startNew"), get("startOwn")};
        Tabs() { addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { int x = 2; for (int i = 0; i < 2 && e.getY() < 20 * S; i++) { int w = w(i); if (e.getX() / S >= x && e.getX() / S < x + w) { if (i != tab) pick(i); return; } x += w; } } }); }
        private int w(int i) { return width(n[i], false) + 14; }
        @Override protected void paintComponent(Graphics g) { int w = getWidth() / S, h = getHeight() / S; rect(g, FACE, 0, 18, w, h - 18); raised(g, 0, 18, w, h - 18); for (int pass = 0; pass < 2; pass++) { int x = 2; for (int i = 0; i < 2; i++) { if ((i == tab) == (pass == 1)) Chords.tab(g, n[i], x, w(i), i == tab, 7); x += w(i); } } }
    }

    /** Os icones, em tres colunas. As setas andam, Espaco ouve e dois cliques abrem. */
    final class Grid extends JComponent {
        Grid() {
            setFocusable(true); addMouseListener(new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { requestFocusInWindow(); int i = hit(e); if (i >= 0) select(i); }
                @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2 && hit(e) == at && !items.isEmpty()) go(); }
            }); addFocusListener(new FocusAdapter() { @Override public void focusGained(FocusEvent e) { repaint(); } @Override public void focusLost(FocusEvent e) { repaint(); } });
            Object[][] k = {{"LEFT", -1}, {"RIGHT", 1}, {"UP", -COLS}, {"DOWN", COLS}, {"HOME", -9999}, {"END", 9999}}; for (Object[] x : k) bind((String) x[0], () -> { int to = at + (int) x[1]; if (Math.abs((int) x[1]) == COLS && (to < 0 || to >= items.size())) return; select(to); }); bind("SPACE", StyleStart.this::listen);
        }
        private void bind(String k, Runnable r) { getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(k), k); getActionMap().put(k, new AbstractAction() { @Override public void actionPerformed(ActionEvent e) { r.run(); } }); }
        private int hit(MouseEvent e) { int c = (e.getX() / S - 2) / CW, i = (e.getY() / S - 6) / CH * COLS + c; return c >= COLS || i < 0 || i >= items.size() ? -1 : i; }
        @Override protected void paintComponent(Graphics g) {
            rect(g, Color.WHITE, 0, 0, getWidth() / S + 1, getHeight() / S + 1);
            for (int i = 0; i < items.size(); i++) {
                int k = items.get(i), x = i % COLS * CW + 2, y = i / COLS * CH + 6; Image im = WinIcons.pack(k < 0 ? "blank" : tab == 0 ? "template" : "style"); if (im != null) g.drawImage(im, (x + CW / 2 - 16) * S, y * S, 32 * S, 32 * S, null);
                String s = esc(Tools.fit(k < 0 ? get("blank") : Engine.STYLES.get(k).name(), CW - 4)); int w = width(s, false), t = x + (CW - w) / 2; if (i == at) rect(g, NAVY, t - 2, y + 34, w + 4, 14); W98.text(g, s, t, y + 45, false, i == at ? Color.WHITE : Color.BLACK); if (i == at && isFocusOwner()) focus(g, t - 2, y + 34, w + 4, 14);
            }
        }
    }
}
