package salvahelix;

import static salvahelix.Lang.get;
import static salvahelix.W98.*;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import javax.swing.*;

/** Gerenciador de Estilos: mostrar, ouvir, criar, copiar, excluir, importar e exportar. */
final class StyleManager {
    /** As colunas; o espaco a mais vai para o nome e o autor. */
    private static int[] cols(int w) { int more = Math.max(0, w - 368); return new int[] {106 + more / 2, 68, 60, 134 + more - more / 2}; }
    private static final int ROW = 17;
    private final App a; Dlg d; final Tool[] b = new Tool[7]; private boolean busy, playing;
    final DefaultListModel<Integer> md = new DefaultListModel<>();
    final JList<Integer> li = new JList<>(md) { // fora das linhas nao ha estilo
        @Override public int locationToIndex(Point p) { int i = super.locationToIndex(p); return i < 0 || !getCellBounds(i, i).contains(p) ? -1 : i; }
    };
    StyleManager(App app) { a = app; }

    static JComponent line(boolean up) { return new JComponent() { @Override protected void paintComponent(Graphics g) { int w = getWidth() / S, h = getHeight() / S; if (up) { rect(g, SHADOW, 0, 0, 1, h); rect(g, Color.WHITE, 1, 0, 1, h); } else { rect(g, SHADOW, 0, 0, w, 1); rect(g, Color.WHITE, 0, 1, w, 1); } } }; }

    void open() {
        d = new Dlg(a.f, get("mgrTitle"), 412, 300, true);
        String[] t = {"listen", "new", "edit", "copy", "delete", "import", "export"}; int[] ic = {Icons16.PLAY, Icons16.FRESH, Icons16.EDIT, Icons16.COPY, Icons16.DELETE, Icons16.IMPORT, Icons16.EXPORT};
        Runnable[] r = {this::listen, () -> a.styler(null), this::edit, this::copy, this::delete, this::load, this::export};
        for (int i = 0; i < 7; i++) b[i] = put(d.p, new Tool(get(t[i]), ic[i], r[i]), 6 + i * 55 + (i > 0 ? 8 : 0) + (i > 4 ? 8 : 0), 24, 54, 37);
        put(d.p, line(true), 64, 27, 2, 32); put(d.p, line(true), 292, 27, 2, 32); stick(put(d.p, line(false), 4, 63, 404, 2), WIDE);
        JPanel box = stick(put(d.p, new JPanel(new Stick(388, 188)) { @Override protected void paintComponent(Graphics g) {
            int W = getWidth() / S, H = getHeight() / S; int[] COLS = cols(W - 20); rect(g, Color.WHITE, 0, 0, W, H); sunken(g, 0, 0, W, H); String[] h = {"nameCol", "bpmCol", "meterCol", "authorCol"}; int x = 2;
            for (int i = 0; i < 5; i++) { int w = i < 4 ? COLS[i] : 16; rect(g, FACE, x, 2, w, 17); raised(g, x, 2, w, 17); if (i < 4) W98.text(g, get(h[i]), x + 6, 14, false, Color.BLACK); x += w; }
        } }, 12, 72, 388, 188), WIDE | TALL);
        JScrollPane sp = stick(put(box, App.scroll(li, ROW), 2, 19, 384, 167), WIDE | TALL); sp.setBorder(null); li.setFixedCellHeight(ROW * S); li.setFixedCellWidth(10); li.getAccessibleContext().setAccessibleName(get("mgrTitle"));
        li.setCellRenderer((l, v, i, sel, foc) -> new JComponent() { @Override protected void paintComponent(Graphics g) {
            Engine.Style s = Engine.STYLES.get(v); rect(g, Color.WHITE, 0, 0, getWidth() / S + 1, ROW); if (sel) rect(g, NAVY, 18, 0, getWidth() / S - 17, ROW);
            rect(g, Color.WHITE, 3, 2, 13, 13); sunken(g, 3, 2, 13, 13); int[] c = {5, 6, 7, 6, 5, 4, 3}; if (!Styles.hidden(v)) for (int k = 0; k < 7; k++) rect(g, Color.BLACK, 6 + k, 2 + c[k], 1, 3);
            String[] x = {s.name(), s.bpmMin() == s.bpmMax() ? "" + s.bpmMin() : get("range", s.bpmMin(), s.bpmMax()), s.meter(), s.author()}; int at = 0; int[] COLS = cols(getWidth() / S);
            for (int k = 0; k < 4; k++) { int o = k == 0 ? 22 : 6; W98.text(g, esc(Tools.fit(x[k], COLS[k] - o - 4)), at + o, 13, false, sel ? Color.WHITE : Color.BLACK); at += COLS[k]; }
        } });
        li.addListSelectionListener(e -> buttons());
        li.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { int i = li.locationToIndex(e.getPoint()); if (i < 0) li.clearSelection(); else if (e.getX() < 18 * S && SwingUtilities.isLeftMouseButton(e)) toggle(i); }
            @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2 && e.getX() >= 18 * S && li.locationToIndex(e.getPoint()) >= 0) { if (b[2].isEnabled()) edit(); else listen(); } }
        });
        key(li, "SPACE", () -> { if (li.getSelectedIndex() >= 0) toggle(li.getSelectedIndex()); }); key(li, "DELETE", () -> { if (b[4].isEnabled()) delete(); });
        key(d.p, "F1", () -> Help.open(a, d, "gerenciador"));
        Btn c = stick(put(d.p, new Btn(get("closeBtn"), d::dispose), 325, 268, 75, 23), GO | DOWN); new Sizer(d, "gerenciador").on(d.p, 412, 300);
        d.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { if (playing) a.pre.stop(); a.manager = null; } });
        a.pre.warm(List.of(0)); a.manager = this; fill(Engine.STYLES.get(a.style()).file()); d.pack(); SwingUtilities.invokeLater(li::requestFocusInWindow); d.open(c);
    }

    /** Refaz a lista e escolhe este arquivo. */
    void fill(String key) {
        md.clear(); Styles.sorted(i -> true).forEach(md::addElement); int k = Math.max(0, md.indexOf(Styles.find(key))); li.setSelectedIndex(k); li.ensureIndexIsVisible(k); buttons();
    }
    private int sel() { Integer i = li.getSelectedValue(); return i == null ? -1 : i; }
    private void buttons() { int i = sel(); boolean on = i >= 0 && !busy, own = on && Styles.own(Engine.STYLES.get(i)); b[0].setEnabled(!busy && (on || playing)); b[1].setEnabled(!busy); b[2].setEnabled(own); b[3].setEnabled(on); b[4].setEnabled(own); b[5].setEnabled(!busy); b[6].setEnabled(on); }
    private void busy(boolean x) { busy = x; d.setCursor(x ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : null); buttons(); }
    private void toggle(int row) { int i = md.get(row); Styles.hide(i, !Styles.hidden(i)); li.repaint(); a.restyle(-1, -1); }

    void listen() {
        if (playing) { a.pre.stop(); return; } int i = sel(); if (i < 0 || busy) return; busy(true);
        a.work.submit(() -> { Engine.Song s = a.make(new Engine.Params(Engine.randomName(App.names()), i, false, 0, 0, 0)); SwingUtilities.invokeLater(() -> {
            busy(false); if (!d.isShowing()) return; if (s == null) { message(d, ERROR, get("mStyleFail"), false); return; }
            playing = true; b[0].set(get("halt"), Icons16.STOP); a.pre.play(s, 0, () -> { playing = false; b[0].set(get("listen"), Icons16.PLAY); buttons(); });
        }); });
    }
    private void edit() { a.styler(Engine.STYLES.get(sel()).file()); }
    void copy() {
        Engine.Style s = Engine.STYLES.get(sel());
        try { StyleDoc x = StyleDoc.of(s); String n = Styles.unique(get("copyOf", s.name())); x.name(n); done(Styles.save(x.xml(), null, n)); } catch (Exception e) { e.printStackTrace(); message(d, ERROR, get("mSave"), false); }
    }
    private void done(int i) { a.restyle(-1, -1); fill(Engine.STYLES.get(i).file()); }
    void delete() {
        int i = sel(); Engine.Style s = Engine.STYLES.get(i); if (!message(d, WARN, get("mDelStyle", s.name()), true)) return; int row = li.getSelectedIndex();
        if (!Styles.remove(i)) { message(d, ERROR, get("mDelFail"), false); return; } a.restyle(i, -1); fill(""); li.setSelectedIndex(Math.min(row, md.size() - 1)); li.ensureIndexIsVisible(li.getSelectedIndex());
    }
    private static List<Win.Type> types() { return List.of(new Win.Type(get("xmlType"), "*.xml")); }
    private void load() { Win.Pick q = App.pickFile(d, false, get("impTitle"), new File(App.cfg("estilos.pasta", Tools.folder())), "", types(), 0); if (q != null) { App.CFG.setProperty("estilos.pasta", q.file().getAbsoluteFile().getParent()); App.store(); load(q.file()); } }
    /** So entra um estilo que gera musica de verdade. */
    void load(File f) {
        busy(true);
        a.work.submit(() -> {
            String[] bad = {null}, name = {null}; StyleDoc[] x = {null};
            try { if (f.length() > 4 << 20) throw new IOException("arquivo grande demais"); x[0] = StyleDoc.read(Files.readAllBytes(f.toPath()), f.getName()); if (!a.works(x[0])) bad[0] = "mStyleFail"; } catch (Exception e) { e.printStackTrace(); bad[0] = "mStyleBad"; }
            SwingUtilities.invokeLater(() -> {
                busy(false); if (bad[0] != null) { message(d, ERROR, get(bad[0]), false); return; }
                try { name[0] = Styles.unique(x[0].name()); if (!name[0].equals(x[0].name())) x[0].name(name[0]); done(Styles.save(x[0].xml(), null, name[0])); } catch (Exception e) { e.printStackTrace(); message(d, ERROR, get("mSave"), false); }
            });
        });
    }
    private void export() {
        Engine.Style s = Engine.STYLES.get(sel()); Win.Pick q = App.pickFile(d, true, get("expTitle"), new File(App.cfg("estilos.pasta", Tools.folder())), Tools.safe(s.name()), types(), 0); if (q == null) return;
        File f = q.file().getName().toLowerCase(java.util.Locale.ROOT).endsWith(".xml") ? q.file() : new File(q.file().getPath() + ".xml"); if (f.exists() && !message(d, WARN, get("mExists", f.getName()), true)) return;
        App.CFG.setProperty("estilos.pasta", f.getAbsoluteFile().getParent()); App.store(); export(s, f);
    }
    void export(Engine.Style s, File f) { try { Files.writeString(f.toPath(), StyleDoc.of(s).xml(), StandardCharsets.UTF_8); } catch (Exception e) { e.printStackTrace(); message(d, ERROR, get("mSave"), false); } }
}
