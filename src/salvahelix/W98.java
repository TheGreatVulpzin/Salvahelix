package salvahelix;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.plaf.basic.*;

/** Pecas visuais do Windows 98 (medidas e cores conferidas com o 98.css). Tudo em pixels da epoca, vezes S. */
final class W98 {
    static int S = 2;
    static final Color FACE = new Color(0xC0C0C0), LIGHT = new Color(0xDFDFDF), SHADOW = new Color(0x808080), DARK = new Color(0x0A0A0A), NAVY = new Color(0x000080), SKY = new Color(0x1084D0);
    private static Font reg, bld;
    static {
        try {
            reg = Font.createFont(Font.TRUETYPE_FONT, W98.class.getResourceAsStream("/regular.ttf"));
            bld = Font.createFont(Font.TRUETYPE_FONT, W98.class.getResourceAsStream("/bold.ttf"));
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    private static final Font[] FONT = new Font[2]; private static final FontMetrics[] METRIC = new FontMetrics[2]; private static int size;
    /** Guarda a fonte do tamanho atual: criar uma por texto deixava as janelas lentas. */
    static Font font(boolean bold) { if (size != S) { size = S; for (int i = 0; i < 2; i++) { FONT[i] = (i == 1 ? bld : reg).deriveFont(13f * S); METRIC[i] = new Canvas().getFontMetrics(FONT[i]); } } return FONT[bold ? 1 : 0]; }

    static void rect(Graphics g, Color c, int x, int y, int w, int h) { g.setColor(c); g.fillRect(x * S, y * S, w * S, h * S); }
    /** Borda de um pixel: cima/esquerda e baixo/direita. */
    static void edge(Graphics g, Color tl, Color br, int x, int y, int w, int h) {
        rect(g, tl, x, y, w, 1); rect(g, tl, x, y, 1, h); rect(g, br, x, y + h - 1, w, 1); rect(g, br, x + w - 1, y, 1, h);
    }
    static void raised(Graphics g, int x, int y, int w, int h) { edge(g, Color.WHITE, DARK, x, y, w, h); edge(g, LIGHT, SHADOW, x + 1, y + 1, w - 2, h - 2); }
    static void windowEdge(Graphics g, int x, int y, int w, int h) { edge(g, LIGHT, DARK, x, y, w, h); edge(g, Color.WHITE, SHADOW, x + 1, y + 1, w - 2, h - 2); }
    static void sunken(Graphics g, int x, int y, int w, int h) { edge(g, SHADOW, Color.WHITE, x, y, w, h); edge(g, DARK, LIGHT, x + 1, y + 1, w - 2, h - 2); }

    static String plain(String s) { return s.replace("&", "").replace(AMP, '&'); }
    /** Um & que e texto mesmo, e nao a marca da letra sublinhada. */
    private static final char AMP = '\uE000';
    static String esc(String s) { return s.replace('&', AMP); }
    static int mnemonic(String s) { int i = s.indexOf('&'); return i < 0 ? 0 : Character.toUpperCase(s.charAt(i + 1)); }
    static int width(String s, boolean bold) { font(bold); return (METRIC[bold ? 1 : 0].stringWidth(plain(s)) + S - 1) / S; }
    static void text(Graphics g, String s, int x, int base, boolean bold, Color c) {
        Graphics2D q = (Graphics2D) g;
        q.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        q.setFont(font(bold)); q.setColor(c);
        String p = plain(s); int i = s.indexOf('&');
        q.drawString(p, x * S, base * S);
        if (i >= 0) { FontMetrics f = q.getFontMetrics(); int a = f.stringWidth(p.substring(0, i)); q.fillRect(x * S + a, (base + 1) * S, f.charWidth(p.charAt(i)) - S, S); }
    }
    static void label(Graphics g, String s, int x, int base, boolean on) {
        if (!on) text(g, s, x + 1, base + 1, false, Color.WHITE);
        text(g, s, x, base, false, on ? Color.BLACK : SHADOW);
    }
    static void focus(Graphics g, int x, int y, int w, int h) {
        g.setColor(Color.BLACK);
        for (int i = 0; i < w; i += 2) { g.fillRect((x + i) * S, y * S, S, S); g.fillRect((x + i) * S, (y + h - 1) * S, S, S); }
        for (int i = 0; i < h; i += 2) { g.fillRect(x * S, (y + i) * S, S, S); g.fillRect((x + w - 1) * S, (y + i) * S, S, S); }
    }
    static void arrow(Graphics g, int x, int y, Color c) { for (int i = 0; i < 4; i++) rect(g, c, x + i, y + i, 7 - 2 * i, 1); }

    /** Coloca uma peca na posicao, em pixels da epoca. */
    static <T extends JComponent> T put(Container p, T c, int x, int y, int w, int h) { place(c, x, y, w, h); p.add(c); return c; }
    /** Muda a posicao de base de uma peca. Se a janela esta maior, a peca se ajusta de novo. */
    static void place(JComponent c, int x, int y, int w, int h) { c.putClientProperty("base", null); c.setBounds(x * S, y * S, w * S, h * S); c.revalidate(); }

    /** O que a peca faz quando a janela cresce: anda para a direita, fica mais larga, desce ou fica mais alta. */
    static final int GO = 1, WIDE = 2, DOWN = 4, TALL = 8;
    static <T extends JComponent> T stick(T c, int how) { c.putClientProperty("stick", how); return c; }
    /** Ajusta as pecas marcadas com "stick". As outras ficam onde estao. */
    static final class Stick implements LayoutManager {
        private final int w, h; Stick(int cw, int ch) { w = cw; h = ch; }
        @Override public void layoutContainer(Container p) {
            int dx = (p.getWidth() / S - w) * S, dy = (p.getHeight() / S - h) * S;
            for (Component k : p.getComponents()) if (k instanceof JComponent c && c.getClientProperty("stick") instanceof Integer how) {
                if (!(c.getClientProperty("base") instanceof Rectangle)) c.putClientProperty("base", c.getBounds()); Rectangle b = (Rectangle) c.getClientProperty("base");
                c.setBounds(b.x + ((how & GO) != 0 ? dx : 0), b.y + ((how & DOWN) != 0 ? dy : 0), b.width + ((how & WIDE) != 0 ? dx : 0), b.height + ((how & TALL) != 0 ? dy : 0));
            }
        }
        @Override public Dimension preferredLayoutSize(Container p) { return new Dimension(w * S, h * S); }
        @Override public Dimension minimumLayoutSize(Container p) { return preferredLayoutSize(p); }
        @Override public void addLayoutComponent(String n, Component c) {} @Override public void removeLayoutComponent(Component c) {}
    }

    /** Faz uma janela mudar de tamanho: pelas bordas, pelo canto e pelo botao Maximizar. O tamanho fica guardado em "janela.nome". */
    static final class Sizer extends MouseAdapter {
        private final Window win; private final String key; private JPanel p; private Title title; private int cw, ch, more, taller, side; private Point from; private Rectangle was, normal; private JComponent grip;
        Sizer(Window w, String name) { win = w; key = "janela." + name; String[] v = App.cfg(key, "0,0").split(","); try { more = Math.max(0, Integer.parseInt(v[0])); taller = Math.max(0, Integer.parseInt(v[1])); } catch (RuntimeException e) { more = taller = 0; } }
        boolean full() { return normal != null; }
        private Rectangle area() { GraphicsConfiguration c = win.getGraphicsConfiguration(); Rectangle r = new Rectangle(c.getBounds()); Insets i = Toolkit.getDefaultToolkit().getScreenInsets(c); r.x += i.left; r.y += i.top; r.width -= i.left + i.right; r.height -= i.top + i.bottom; return r; }
        /** Chamar com o conteudo pronto, antes do pack. */
        Sizer on(JPanel panel, int w, int h) {
            p = panel; cw = w; ch = h; p.setLayout(new Stick(w, h)); for (Component c : p.getComponents()) if (c instanceof Title t) { title = t; t.sizer(this); }
            Rectangle a = area(); more = Math.max(0, Math.min(more, a.width / S - w)); taller = Math.max(0, Math.min(taller, a.height / S - h)); p.setPreferredSize(new Dimension((w + more) * S, (h + taller) * S)); p.addMouseListener(this); p.addMouseMotionListener(this);
            grip = put(p, new JComponent() {
                @Override public boolean contains(int x, int y) { return x + y >= 11 * S && x < getWidth() && y < getHeight(); }
                @Override protected void paintComponent(Graphics g) { for (int k = 0; k < 12; k += 4) for (int i = k; i < 12; i++) { rect(g, Color.WHITE, i, 11 + k - i, 1, 1); if (i > k) rect(g, SHADOW, i, 12 + k - i, 1, 1); if (i > k + 1) rect(g, SHADOW, i, 13 + k - i, 1, 1); } }
            }, w - 15, h - 15, 12, 12); stick(grip, GO | DOWN); grip.setCursor(Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR)); p.setComponentZOrder(grip, 0); grip.setVisible(!full());
            MouseAdapter m = new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { if (SwingUtilities.isLeftMouseButton(e)) start(e, WIDE | TALL); } @Override public void mouseDragged(MouseEvent e) { Sizer.this.mouseDragged(e); } @Override public void mouseReleased(MouseEvent e) { Sizer.this.mouseReleased(e); } };
            grip.addMouseListener(m); grip.addMouseMotionListener(m); return this;
        }
        /** Os lados perto do mouse: GO e a esquerda, DOWN e o topo. */
        private int near(MouseEvent e) {
            int x = e.getX(), y = e.getY(), w = p.getWidth(), h = p.getHeight(), b = 4 * S, k = 16 * S; if (full() || x >= b && y >= b && x < w - b && y < h - b) return 0;
            return (x < k && (x < b || y < k || y >= h - k) ? GO : x >= w - k && (x >= w - b || y < k || y >= h - k) ? WIDE : 0) | (y < k && (y < b || x < k || x >= w - k) ? DOWN : y >= h - k && (y >= h - b || x < k || x >= w - k) ? TALL : 0);
        }
        private void start(MouseEvent e, int how) { side = how; from = e.getLocationOnScreen(); was = win.getBounds(); }
        @Override public void mouseMoved(MouseEvent e) { int n = near(e); p.setCursor(n == 0 ? null : Cursor.getPredefinedCursor(switch (n) { case GO -> Cursor.W_RESIZE_CURSOR; case WIDE -> Cursor.E_RESIZE_CURSOR; case DOWN -> Cursor.N_RESIZE_CURSOR; case TALL -> Cursor.S_RESIZE_CURSOR; case GO | DOWN -> Cursor.NW_RESIZE_CURSOR; case GO | TALL -> Cursor.SW_RESIZE_CURSOR; case WIDE | DOWN -> Cursor.NE_RESIZE_CURSOR; default -> Cursor.SE_RESIZE_CURSOR; })); }
        @Override public void mouseExited(MouseEvent e) { if (from == null) p.setCursor(null); }
        @Override public void mousePressed(MouseEvent e) { int n = SwingUtilities.isLeftMouseButton(e) ? near(e) : 0; if (n != 0) start(e, n); }
        @Override public void mouseDragged(MouseEvent e) {
            if (from == null) return; Point q = e.getLocationOnScreen(); int dx = q.x - from.x, dy = q.y - from.y; Rectangle r = new Rectangle(was); if ((side & GO) != 0) dx = Magnet.edge(win, was, was.x + dx, true) - was.x; if ((side & WIDE) != 0) dx = Magnet.edge(win, was, was.x + was.width + dx, true) - was.x - was.width; if ((side & DOWN) != 0) dy = Magnet.edge(win, was, was.y + dy, false) - was.y; if ((side & TALL) != 0) dy = Magnet.edge(win, was, was.y + was.height + dy, false) - was.y - was.height;
            if ((side & (GO | WIDE)) != 0) r.width = Math.max(cw, (was.width + ((side & GO) != 0 ? -dx : dx)) / S) * S; if ((side & (DOWN | TALL)) != 0) r.height = Math.max(ch, (was.height + ((side & DOWN) != 0 ? -dy : dy)) / S) * S;
            if ((side & GO) != 0) r.x = was.x + was.width - r.width; if ((side & DOWN) != 0) r.y = was.y + was.height - r.height; if (!r.equals(win.getBounds())) size(r);
        }
        @Override public void mouseReleased(MouseEvent e) { if (from == null) return; from = null; keep(); }
        private void size(Rectangle r) { win.setBounds(r); win.validate(); win.repaint(); }
        private void keep() { more = p.getWidth() / S - cw; taller = p.getHeight() / S - ch; App.CFG.setProperty(key, more + "," + taller); App.store(); }
        void toggle() {
            if (full()) { Rectangle r = normal; normal = null; size(r); } else { normal = win.getBounds(); fill(); } grip.setVisible(!full()); title.full(full());
        }
        /** Ocupa a tela, sem cobrir a barra de tarefas. */
        void fill() { Rectangle a = area(); a.width = Math.max(cw, a.width / S) * S; a.height = Math.max(ch, a.height / S) * S; size(a); }
    }

    /** Um menu dentro de outro, com a seta a direita. */
    static JMenu sub(String s, java.util.function.BooleanSupplier check, List<JMenuItem> items) {
        JMenu m = menu(s, items.toArray(new JMenuItem[0])), r = new JMenu(plain(s)) {
            /** O Java olha a tela inteira, e a lista cobriria a barra de tarefas. */
            @Override protected Point getPopupMenuOrigin() { Point o = super.getPopupMenuOrigin(), at = getLocationOnScreen(); Rectangle a = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds(); if (a.contains(at)) o.y = Math.max(a.y - at.y, Math.min(o.y, a.y + a.height - getPopupMenu().getPreferredSize().height - at.y)); return o; }
            @Override protected void paintComponent(Graphics g) {
            boolean on = isSelected(); int w = getWidth() / S, h = getHeight() / S; rect(g, on ? NAVY : FACE, 0, 0, w, h); Color c = on ? Color.WHITE : Color.BLACK; if (check.getAsBoolean()) for (int i = 0; i < 7; i++) rect(g, c, 6 + i, (h - 13) / 2 + new int[] {5, 6, 7, 6, 5, 4, 3}[i], 1, 3);
            text(g, s, 18, (h + 9) / 2, false, c); for (int i = 0; i < 4; i++) rect(g, c, w - 12 + i, h / 2 - 3 + i, 1, 7 - 2 * i); } };
        r.setMnemonic(mnemonic(s)); r.setBorder(null); r.setOpaque(false); r.setPreferredSize(new Dimension((width(s, false) + 42) * S, 19 * S)); r.getPopupMenu().setBackground(FACE); r.getPopupMenu().setBorder(m.getPopupMenu().getBorder()); fill(r, items.toArray(new JMenuItem[0]));
        int rows = Math.max(3, (GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height - 34 * S) / (19 * S)); if (items.size() > rows) new Roll(r.getPopupMenu(), rows); return r;
    }
    /** Uma lista maior que a tela: uma seta em cada ponta rola os itens, como no Windows 98. */
    private static final class Roll implements LayoutManager {
        private final JPopupMenu p; private final List<Item> all = new java.util.ArrayList<>(); private final int rows; private int top; private final JComponent[] ends = new JComponent[2];
        Roll(JPopupMenu menu, int rows) {
            p = menu; this.rows = rows; for (Component c : p.getComponents()) if (c instanceof Item i) { all.add(i); i.addChangeListener(e -> { int k = all.indexOf(i); if (i.isArmed() && (k < top || k >= top + rows)) to(k < top ? k : k - rows + 1); }); }
            for (int k = 0; k < 2; k++) { int way = k * 2 - 1; javax.swing.Timer t = new javax.swing.Timer(70, e -> { if (p.isShowing()) to(top + way); else ((javax.swing.Timer) e.getSource()).stop(); }); ends[k] = new JComponent() { @Override protected void paintComponent(Graphics g) { int w = getWidth() / S; rect(g, FACE, 0, 0, w, 12); boolean on = way < 0 ? top > 0 : top < all.size() - rows; for (int i = 0; i < 4; i++) rect(g, on ? Color.BLACK : SHADOW, w / 2 - i, way < 0 ? 4 + i : 7 - i, 1 + 2 * i, 1); } };
                ends[k].addMouseListener(new MouseAdapter() { @Override public void mouseEntered(MouseEvent e) { t.start(); } @Override public void mouseExited(MouseEvent e) { t.stop(); } }); p.add(ends[k]); }
            p.addMouseWheelListener(e -> to(top + e.getWheelRotation() * 3)); p.setLayout(this); for (int i = 0; i < all.size(); i++) if (all.get(i).checked()) top = Math.max(0, Math.min(all.size() - rows, i - rows / 2));
        }
        private void to(int t) { t = Math.max(0, Math.min(all.size() - rows, t)); if (t == top) return; top = t; layoutContainer(p); p.repaint(); }
        @Override public Dimension preferredLayoutSize(Container c) { int w = 0; for (Item i : all) w = Math.max(w, i.getPreferredSize().width); Insets s = c.getInsets(); return new Dimension(w + s.left + s.right, (rows * 19 + 24) * S + s.top + s.bottom); }
        @Override public Dimension minimumLayoutSize(Container c) { return preferredLayoutSize(c); }
        @Override public void layoutContainer(Container c) { Insets s = c.getInsets(); int w = c.getWidth() - s.left - s.right; for (int i = 0; i < all.size(); i++) { boolean in = i >= top && i < top + rows; all.get(i).setBounds(s.left, in ? s.top + (12 + (i - top) * 19) * S : -99 * S, w, 19 * S); } ends[0].setBounds(s.left, s.top, w, 12 * S); ends[1].setBounds(s.left, s.top + (12 + rows * 19) * S, w, 12 * S); }
        @Override public void addLayoutComponent(String n, Component c) { }
        @Override public void removeLayoutComponent(Component c) { }
    }

    static class Lbl extends JLabel {
        final String raw;
        Lbl(String s) { super(plain(s)); raw = s; }
        @Override protected void paintComponent(Graphics g) {
            String[] l = getText().split("\n"); int h = getHeight() / S, y = (h - 14 * l.length) / 2 + 11;
            for (String s : l) { int x = getHorizontalAlignment() == RIGHT ? getWidth() / S - width(s, false) : 0; label(g, s, x, y, isEnabled()); y += 14; }
        }
    }
    static Lbl lbl(String s, JComponent f) { Lbl l = new Lbl(s); l.setLabelFor(f); return l; }

    static class Btn extends JButton {
        String raw; boolean def;
        Btn(String s, Runnable r) {
            super(plain(s)); raw = s; int m = mnemonic(s); if (m > 0) setMnemonic(m);
            setBorder(null); setContentAreaFilled(false); setFocusPainted(false); setOpaque(true); addActionListener(e -> r.run());
        }
        Btn def() { def = true; return this; }
        @Override protected void paintComponent(Graphics g) {
            int w = getWidth() / S, h = getHeight() / S; boolean dn = getModel().isArmed() && getModel().isPressed(); int o = dn ? 1 : 0;
            rect(g, FACE, 0, 0, w, h);
            boolean d = def && isEnabled() || isFocusOwner();
            if (d) { edge(g, DARK, DARK, 0, 0, w, h); if (dn) edge(g, SHADOW, SHADOW, 1, 1, w - 2, h - 2); else raised(g, 1, 1, w - 2, h - 2); }
            else if (dn) { edge(g, DARK, Color.WHITE, 0, 0, w, h); edge(g, SHADOW, LIGHT, 1, 1, w - 2, h - 2); } else raised(g, 0, 0, w, h);
            label(g, raw, (w - width(raw, false)) / 2 + o, (h + 9) / 2 + o, isEnabled());
            if (isFocusOwner()) focus(g, 4, 4, w - 8, h - 8);
        }
    }

    /** Botao da barra de ferramentas: icone em cima, texto embaixo, relevo so com o mouse (como no Windows 98). */
    static class Tool extends Btn {
        int icon;
        Tool(String s, int ic, Runnable r) { super(s, r); icon = ic; setFocusable(false); setRolloverEnabled(true); }
        void set(String s, int ic) { raw = s; icon = ic; setText(plain(s)); repaint(); }
        @Override protected void paintComponent(Graphics g) {
            int w = getWidth() / S, h = getHeight() / S; boolean dn = getModel().isArmed() && getModel().isPressed(); int o = dn ? 1 : 0;
            rect(g, FACE, 0, 0, w, h);
            if (dn) edge(g, SHADOW, Color.WHITE, 0, 0, w, h); else if (getModel().isRollover() && isEnabled()) edge(g, Color.WHITE, SHADOW, 0, 0, w, h);
            Icons16.paint(g, icon, (w - 16) / 2 + o, (raw.isEmpty() ? (h - 16) / 2 : 4) + o, isEnabled()); if (raw.isEmpty()) return;
            label(g, raw, (w - width(raw, false)) / 2 + o, 33 + o, isEnabled());
        }
    }

    /** Setinhas de aumentar e diminuir ao lado de um campo. */
    static class Spin extends JComponent {
        Spin(Runnable up, Runnable down) { setLayout(null); one(true, up); one(false, down); }
        private void one(boolean up, Runnable r) {
            JButton b = new JButton() { @Override protected void paintComponent(Graphics g) {
                boolean dn = getModel().isArmed() && getModel().isPressed(); int h = getHeight() / S, o = dn ? 1 : 0; rect(g, FACE, 0, 0, 15, h); if (dn) edge(g, DARK, Color.WHITE, 0, 0, 15, h); else raised(g, 0, 0, 15, h);
                for (int i = 0; i < 3; i++) label1(g, 5 + (up ? 2 - i : i) + o, h / 2 - 1 + i + o, up ? 1 + 2 * i : 5 - 2 * i, isEnabled()); } };
            b.setBorder(null); b.setContentAreaFilled(false); b.setFocusable(false); b.addActionListener(e -> r.run()); put(this, b, 0, up ? 0 : 9, 15, up ? 9 : 8);
        }
        private static void label1(Graphics g, int x, int y, int w, boolean on) { rect(g, on ? Color.BLACK : SHADOW, x, y, w, 1); }
        @Override public void setEnabled(boolean b) { super.setEnabled(b); for (Component c : getComponents()) c.setEnabled(b); }
    }

    static class Chk extends JCheckBox {
        Chk(String s) { super(s, true); setBorder(null); setOpaque(false); }
        @Override protected void paintComponent(Graphics g) {
            int h = getHeight() / S, y = (h - 13) / 2; rect(g, isEnabled() && !getModel().isPressed() ? Color.WHITE : FACE, 0, y, 13, 13); sunken(g, 0, y, 13, 13);
            if (isSelected()) { int[] t = {5, 6, 7, 6, 5, 4, 3}; for (int i = 0; i < 7; i++) rect(g, isEnabled() ? Color.BLACK : SHADOW, 3 + i, y + t[i], 1, 3); }
            label(g, getText(), 19, y + 11, isEnabled()); if (isFocusOwner()) focus(g, 17, y - 1, width(getText(), false) + 4, 15);
        }
    }

    static class Rad extends JRadioButton {
        Rad(String s, ButtonGroup bg) { super(s); bg.add(this); setBorder(null); setOpaque(false); }
        private static final int[] A = {4, 2, 1, 1, 0, 0};
        @Override protected void paintComponent(Graphics g) {
            int h = getHeight() / S, y = (h - 12) / 2; int[] o = {4, 2, 1, 1, 0, 0, 0, 0, 1, 1, 2, 4};
            for (int r = 0; r < 12; r++) for (int c = o[r]; c < 12 - o[r]; c++) {
                boolean tl = c + r < 11, rim = c == o[r] || c == 11 - o[r] || r == 0 || r == 11 || c < o[Math.max(0, r - 1)] || c < o[Math.min(11, r + 1)] || c > 11 - o[Math.max(0, r - 1)] || c > 11 - o[Math.min(11, r + 1)];
                boolean in = !rim && (c == o[r] + 1 || c == 10 - o[r] || r == 1 || r == 10);
                rect(g, rim ? tl ? SHADOW : Color.WHITE : in ? tl ? DARK : LIGHT : Color.WHITE, c, y + r, 1, 1);
            }
            if (isSelected()) { rect(g, Color.BLACK, 5, y + 4, 2, 4); rect(g, Color.BLACK, 4, y + 5, 4, 2); }
            label(g, getText(), 18, y + 10, isEnabled()); if (isFocusOwner()) focus(g, 16, y - 1, width(getText(), false) + 4, 14);
        }
    }

    static class Edge extends AbstractBorder {
        final Insets in;
        Edge(int t, int l, int b, int r) { in = new Insets(t * S, l * S, b * S, r * S); }
        @Override public Insets getBorderInsets(Component c, Insets i) { i.set(in.top, in.left, in.bottom, in.right); return i; }
        @Override public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) { Graphics q = g.create(); q.translate(x, y); sunken(q, 0, 0, w / S, h / S); q.dispose(); }
    }

    static class Fld extends JTextField {
        Fld(String s) {
            super(s); setBorder(new Edge(3, 4, 3, 4)); setFont(font(false)); setBackground(Color.WHITE); setForeground(Color.BLACK); setCaretColor(Color.BLACK);
            setSelectionColor(NAVY); setSelectedTextColor(Color.WHITE); setDisabledTextColor(SHADOW); putClientProperty(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            addFocusListener(new FocusAdapter() { @Override public void focusGained(FocusEvent e) { selectAll(); } });
        }
        @Override public void setEnabled(boolean b) { super.setEnabled(b); setBackground(b ? Color.WHITE : FACE); }
    }

    static class Combo extends JComboBox<String> {
        Combo(String[] items) { super(items); setFont(font(false)); setBorder(new Edge(2, 2, 2, 2)); setBackground(Color.WHITE); setMaximumRowCount(12); setUI(new UI()); setRenderer(new Row()); setFocusable(true); }
        @Override public void updateUI() { setUI(new UI()); }
        static class Row implements ListCellRenderer<String> {
            @Override public Component getListCellRendererComponent(JList<? extends String> l, String v, int i, boolean sel, boolean foc) {
                JComponent c = new JComponent() { @Override protected void paintComponent(Graphics g) {
                    int w = getWidth() / S, h = getHeight() / S; rect(g, sel ? NAVY : Color.WHITE, 0, 0, w + 1, h + 1); text(g, v == null ? "" : v, 3, (h + 9) / 2, false, sel ? Color.WHITE : Color.BLACK); } };
                c.setPreferredSize(new Dimension((width(v == null ? "" : v, false) + 8) * S, 14 * S)); return c;
            }
        }
        static class UI extends BasicComboBoxUI {
            @Override protected JButton createArrowButton() {
                JButton b = new JButton() { @Override protected void paintComponent(Graphics g) {
                    int w = getWidth() / S, h = getHeight() / S; rect(g, FACE, 0, 0, w, h); if (getModel().isPressed()) edge(g, SHADOW, SHADOW, 0, 0, w, h); else raised(g, 0, 0, w, h);
                    arrow(g, (w - 7) / 2, (h - 4) / 2, comboBox.isEnabled() ? Color.BLACK : SHADOW); } };
                b.setBorder(null); b.setContentAreaFilled(false); b.setFocusable(false); return b;
            }
            @Override protected LayoutManager createLayoutManager() {
                return new BasicComboBoxUI.ComboBoxLayoutManager() { @Override public void layoutContainer(Container p) { if (arrowButton != null) arrowButton.setBounds(p.getWidth() - 18 * S, 2 * S, 16 * S, p.getHeight() - 4 * S); } };
            }
            @Override public void paint(Graphics g, JComponent c) {
                int w = c.getWidth() / S, h = c.getHeight() / S; boolean on = c.isEnabled(), f = c.hasFocus() && !comboBox.isPopupVisible();
                rect(g, on ? Color.WHITE : FACE, 2, 2, w - 20, h - 4); if (f) rect(g, NAVY, 3, 3, w - 22, h - 6);
                Object v = comboBox.getSelectedItem(); Graphics q = g.create(0, 0, (w - 19) * S, h * S); text(q, v == null ? "" : v.toString(), 5, (h + 9) / 2, false, !on ? SHADOW : f ? Color.WHITE : Color.BLACK); q.dispose();
            }
            @Override protected ComboPopup createPopup() { BasicComboPopup p = new BasicComboPopup(comboBox) { @Override protected JScrollPane createScroller() { JScrollPane sp = super.createScroller(); JScrollBar b = sp.getVerticalScrollBar(); b.setUI(new App.Scroll()); b.setPreferredSize(new Dimension(16 * S, 16)); return sp; } }; p.setBorder(BorderFactory.createLineBorder(Color.BLACK, S)); return p; }
        }
    }

    static class Group extends JPanel {
        String title;
        Group(String t) { super(null); title = t; setOpaque(false); }
        /** As setas do BPM ficam sobre o campo: sem isto, ele se redesenha por cima delas. */
        @Override public boolean isOptimizedDrawingEnabled() { return false; }
        @Override protected void paintComponent(Graphics g) {
            int w = getWidth() / S, h = getHeight() / S; edge(g, SHADOW, Color.WHITE, 0, 5, w, h - 5); edge(g, Color.WHITE, SHADOW, 1, 6, w - 2, h - 7);
            rect(g, FACE, 8, 5, width(title, false) + 5, 2); text(g, title, 11, 10, false, Color.BLACK);
        }
    }

    static class Status extends JComponent {
        private String s = "";
        void set(String t) { s = t; repaint(); }
        @Override protected void paintComponent(Graphics g) { int w = getWidth() / S, h = getHeight() / S; edge(g, SHADOW, Color.WHITE, 0, 0, w, h); Graphics q = g.create(0, 0, getWidth() - 3 * S, getHeight()); text(q, s, 4, (h + 9) / 2, false, Color.BLACK); q.dispose(); }
    }

    static class Slider extends JSlider {
        Slider(int max, int v) { this(max, v, false); }
        /** De pe, com marcas dos dois lados, como no Controle de volume. */
        Slider(int max, int v, boolean vertical) { super(vertical ? VERTICAL : HORIZONTAL, 0, max, v); setOpaque(false); setUI(new UI(this)); }
        @Override public void updateUI() { setUI(new UI(this)); }
        static class UI extends BasicSliderUI {
            UI(JSlider s) { super(s); }
            @Override protected void installDefaults(JSlider s) { super.installDefaults(s); focusInsets = new Insets(0, 0, 0, 0); }
            private boolean up() { return slider.getOrientation() == VERTICAL; }
            @Override protected Dimension getThumbSize() { return up() ? new Dimension(22 * S, 11 * S) : new Dimension(11 * S, 21 * S); }
            @Override public void paintFocus(Graphics g) {}
            @Override public void paintTrack(Graphics g) {
                if (up()) {
                    int w = slider.getWidth() / S, h = slider.getHeight() / S, x = w / 2 - 2; edge(g, SHADOW, Color.WHITE, x, 0, 4, h); rect(g, Color.BLACK, x + 1, 1, 1, h - 2);
                    for (int i = 0; i <= 6; i++) { int y = 5 + Math.round(i * (h - 11) / 6f), n = i % 6 == 0 ? 5 : 4; rect(g, Color.BLACK, w / 2 - 13 - n, y, n, 1); rect(g, Color.BLACK, w / 2 + 13, y, n, 1); }
                    return;
                }
                int y = slider.getHeight() / S / 2 - 1; edge(g, SHADOW, Color.WHITE, 0, y - 1, slider.getWidth() / S, 4); rect(g, Color.BLACK, 1, y, slider.getWidth() / S - 2, 1);
            }
            @Override public void paintThumb(Graphics g) {
                Graphics q = g.create(); q.translate(thumbRect.x, thumbRect.y);
                if (up()) { rect(q, FACE, 0, 0, 22, 11); raised(q, 0, 0, 22, 11); if (slider.isFocusOwner()) focus(q, 3, 3, 16, 5); q.dispose(); return; }
                rect(q, FACE, 0, 0, 11, 16); for (int i = 0; i < 5; i++) rect(q, FACE, i + 1, 16 + i, 9 - 2 * i, 1);
                rect(q, Color.WHITE, 0, 0, 10, 1); rect(q, Color.WHITE, 0, 0, 1, 16); rect(q, DARK, 10, 0, 1, 16); rect(q, SHADOW, 9, 1, 1, 15);
                for (int i = 0; i < 5; i++) { rect(q, Color.WHITE, i, 16 + i, 1, 1); rect(q, DARK, 10 - i, 16 + i, 1, 1); rect(q, SHADOW, 9 - i, 16 + i, 1, 1); }
                rect(q, DARK, 5, 20, 1, 1); q.dispose();
            }
            @Override protected void scrollDueToClickInTrack(int dir) { Point p = slider.getMousePosition(); if (p != null) slider.setValue(up() ? valueForYPosition(p.y) : valueForXPosition(p.x)); }
        }
    }

    static class Progress extends JComponent {
        double v;
        @Override protected void paintComponent(Graphics g) { int w = getWidth() / S, h = getHeight() / S; edge(g, SHADOW, Color.WHITE, 0, 0, w, h); int n = (int) (v * (w - 4) / 10 + .001); for (int i = 0; i < n; i++) rect(g, NAVY, 2 + i * 10, 2, Math.min(8, w - 4 - i * 10), h - 4); }
    }

    /** Faixa azul do titulo, com arrastar, minimizar e fechar. */
    static class Title extends JComponent {
        Point from; private List<Window> group = List.of(); final Window win; String title; final Image icon; private Sizer sizer; private JButton max; private final int base;
        Title(Window w, String t, Image ic, Runnable min, Runnable close, int width) {
            win = w; title = t; icon = ic; base = width; setLayout(new Stick(width, 18));
            if (close != null) tool(width - 18, 0, Lang.get("close"), close);
            if (min != null) { max = tool(width - 34, 2, Lang.get("max"), () -> sizer.toggle()); max.setEnabled(false); tool(width - 50, 1, Lang.get("min"), min); }
            MouseAdapter m = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { from = SwingUtilities.isLeftMouseButton(e) ? e.getPoint() : null; if (from != null) group = Magnet.group(win); }
                @Override public void mouseClicked(MouseEvent e) { if (sizer != null && e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e)) sizer.toggle(); }
                @Override public void mouseDragged(MouseEvent e) { if (from != null && (sizer == null || !sizer.full())) { Point p = e.getLocationOnScreen(); Magnet.move(win, group, p.x - from.x - getX(), p.y - from.y - getY()); } }
            };
            addMouseListener(m); addMouseMotionListener(m);
        }
        /** Liga o botao Maximizar. Numa caixa de dialogo ele aparece ao lado do Minimizar apagado, como no Windows. */
        void sizer(Sizer z) { sizer = z; stick(this, WIDE); if (max == null) { max = tool(base - 34, 2, Lang.get("max"), () -> sizer.toggle()); tool(base - 50, 1, Lang.get("min"), () -> {}).setEnabled(false); } max.setEnabled(true); full(z.full()); }
        void full(boolean b) { max.getAccessibleContext().setAccessibleName(Lang.get(b ? "restore" : "max")); repaint(); }
        private JButton tool(int x, int kind, String name, Runnable r) {
            JButton b = new JButton() { @Override protected void paintComponent(Graphics g) {
                boolean dn = getModel().isArmed() && getModel().isPressed(); int o = dn ? 1 : 0; rect(g, FACE, 0, 0, 16, 14); if (dn) { edge(g, DARK, Color.WHITE, 0, 0, 16, 14); edge(g, SHADOW, LIGHT, 1, 1, 14, 12); } else raised(g, 0, 0, 16, 14);
                if (kind == 1) { if (!isEnabled()) rect(g, Color.WHITE, 5, 10, 6, 2); rect(g, isEnabled() ? Color.BLACK : SHADOW, 4 + o, 9 + o, 6, 2); } else if (kind == 2 && isEnabled() && sizer != null && sizer.full()) { box(g, 5 + o, 2 + o, 6, 6); rect(g, FACE, 3 + o, 5 + o, 6, 6); box(g, 3 + o, 5 + o, 6, 6); }
                else if (kind == 2 && isEnabled()) box(g, 3 + o, 2 + o, 9, 9); else if (kind == 2) { edge(g, Color.WHITE, Color.WHITE, 4, 3, 9, 9); edge(g, SHADOW, SHADOW, 3, 2, 9, 9); rect(g, SHADOW, 3, 3, 9, 1); } else for (int i = 0; i < 7; i++) { rect(g, Color.BLACK, 4 + i + o, 3 + i + o, 2, 1); rect(g, Color.BLACK, 10 - i + o, 3 + i + o, 2, 1); } } };
            b.setBorder(null); b.setContentAreaFilled(false); b.setFocusable(false); b.getAccessibleContext().setAccessibleName(name); b.addActionListener(e -> r.run()); return stick(put(this, b, x, 2, 16, 14), GO);
        }
        private static void box(Graphics g, int x, int y, int w, int h) { edge(g, Color.BLACK, Color.BLACK, x, y, w, h); rect(g, Color.BLACK, x, y + 1, w, 1); }
        @Override protected void paintComponent(Graphics g) {
            boolean on = win.isActive() || win.getOwnedWindows().length == 0 && win.isFocused();
            ((Graphics2D) g).setPaint(new GradientPaint(0, 0, on ? NAVY : SHADOW, getWidth(), 0, on ? SKY : new Color(0xB5B5B5))); g.fillRect(0, 0, getWidth(), getHeight());
            int x = 3; if (icon != null) { ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_INTERPOLATION, S == 2 ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(icon, 2 * S, S, 16 * S, 16 * S, null); x = 21; }
            text(g, title, x, 13, true, Color.WHITE);
        }
    }

    /** Moldura cinza com relevo; o conteudo usa posicoes fixas. */
    static JPanel frame(Window w, String title, Image icon, int cw, int ch, Runnable min, Runnable close) {
        JPanel p = new JPanel(null) { @Override protected void paintComponent(Graphics g) { int w = getWidth() / S, h = getHeight() / S; rect(g, FACE, 0, 0, w, h); windowEdge(g, 0, 0, w, h); } };
        p.setPreferredSize(new Dimension(cw * S, ch * S));
        Title t = put(p, new Title(w, title, icon, min, close, cw - 6), 3, 3, cw - 6, 18);
        w.addWindowListener(new WindowAdapter() { @Override public void windowActivated(WindowEvent e) { t.repaint(); } @Override public void windowDeactivated(WindowEvent e) { t.repaint(); } });
        return p;
    }

    static class Dlg extends JDialog {
        final JPanel p;
        Dlg(Window o, String title, int w, int h, boolean canClose) {
            super(o, title, free(o) ? ModalityType.DOCUMENT_MODAL : ModalityType.APPLICATION_MODAL); setUndecorated(true); setDefaultCloseOperation(canClose ? DISPOSE_ON_CLOSE : DO_NOTHING_ON_CLOSE);
            p = frame(this, title, null, w, h, null, canClose ? this::dispose : null); setContentPane(p);
            if (canClose) key(p, "ESCAPE", this::dispose);
        }
        /** O Styler fica fora das janelas que travam o programa; as janelas dele travam so ele. */
        private static boolean free(Window o) { for (; o != null; o = o.getOwner()) if (o.getModalExclusionType() != ModalExclusionType.NO_EXCLUDE) return true; return false; }
        /** F1 abre a ajuda desta janela. */
        Dlg help(App a, String topic) { key(p, "F1", () -> Help.open(a, this, topic)); return this; }
        void open(Btn def) { if (def != null) { def.def(); getRootPane().setDefaultButton(def); } pack(); setLocationRelativeTo(getOwner()); if (def != null) SwingUtilities.invokeLater(def::requestFocusInWindow); setVisible(true); }
    }

    static void key(JComponent c, String k, Runnable r) {
        c.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(k), k);
        c.getActionMap().put(k, new AbstractAction() { @Override public void actionPerformed(ActionEvent e) { r.run(); } });
    }

    // ---------- menus ----------
    static JMenu menu(String s, JMenuItem... items) {
        JMenu m = new JMenu(plain(s)) { @Override protected void paintComponent(Graphics g) { boolean on = isSelected(); int w = getWidth() / S, h = getHeight() / S; rect(g, on ? NAVY : FACE, 0, 0, w, h); text(g, s, 6, (h + 9) / 2, false, on ? Color.WHITE : Color.BLACK); } };
        m.setMnemonic(mnemonic(s)); m.setBorder(null); m.setOpaque(false); m.setPreferredSize(new Dimension((width(s, false) + 12) * S, 18 * S));
        JPopupMenu p = m.getPopupMenu(); p.setBackground(FACE);
        p.setBorder(new AbstractBorder() { @Override public Insets getBorderInsets(Component c, Insets i) { i.set(3 * S, 3 * S, 3 * S, 3 * S); return i; } @Override public void paintBorder(Component c, Graphics g, int x, int y, int w, int h) { windowEdge(g, 0, 0, w / S, h / S); } });
        fill(m, items); return m;
    }
    static void fill(JMenu m, JMenuItem... items) {
        m.removeAll(); JPopupMenu p = m.getPopupMenu();
        for (JMenuItem i : items) if (i == null) { JComponent l = new JComponent() { @Override protected void paintComponent(Graphics g) { rect(g, SHADOW, 1, 3, getWidth() / S - 2, 1); rect(g, Color.WHITE, 1, 4, getWidth() / S - 2, 1); } }; l.setPreferredSize(new Dimension(S, 8 * S)); p.add(l); } else m.add(i);
    }
    static class Item extends JMenuItem {
        private String raw; private final String key; private boolean check;
        Item(String s, String k, Runnable r) {
            key = k; setBorder(null); set(s); addActionListener(e -> r.run());
        }
        Item set(String s) { raw = s; setText(plain(s)); setMnemonic(mnemonic(s)); setPreferredSize(new Dimension((width(s, false) + 18 + (key.isEmpty() ? 14 : 34 + width(key, false))) * S, 19 * S)); return this; }
        Item check(boolean b) { check = b; repaint(); return this; }
        /** O clique nao fecha o menu, e a marca acompanha o que a pessoa escolhe. */
        Item stay(java.util.function.BooleanSupplier b) { stay = true; when = b; return this; }
        private boolean stay; private java.util.function.BooleanSupplier when;
        boolean checked() { return when != null ? when.getAsBoolean() : check; }
        @Override protected void processMouseEvent(MouseEvent e) {
            if (!stay || e.getID() != MouseEvent.MOUSE_RELEASED || !isEnabled() || !contains(e.getPoint())) { super.processMouseEvent(e); return; }
            fireActionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, getActionCommand())); for (MenuElement x : MenuSelectionManager.defaultManager().getSelectedPath()) x.getComponent().repaint();
        }
        @Override protected void paintComponent(Graphics g) {
            boolean on = isArmed(); int w = getWidth() / S, h = getHeight() / S; rect(g, on ? NAVY : FACE, 0, 0, w, h); Color c = !isEnabled() ? SHADOW : on ? Color.WHITE : Color.BLACK;
            if (checked()) for (int i = 0; i < 7; i++) rect(g, c, 6 + i, (h - 13) / 2 + new int[] {5, 6, 7, 6, 5, 4, 3}[i], 1, 3);
            text(g, raw, 18, (h + 9) / 2, false, c); text(g, key, w - 14 - width(key, false), (h + 9) / 2, false, c);
        }
    }
    static Item item(String s, String key, Runnable r) { return new Item(s, key, r); }

    // ---------- mensagens ----------
    static final int WARN = 0, ERROR = 1;
    static boolean message(Window o, int kind, String msg, boolean ask) { return ask ? choose(o, kind, msg, 1, "yes", "no") == 0 : choose(o, kind, msg, 0, "ok") == 0; }
    /** Devolve o numero do botao clicado, ou -1 se a pessoa fechou a janela. */
    static int choose(Window o, int kind, String msg, int def, String... keys) {
        int tw = 0; String[] l = msg.split("\n"); for (String s : l) tw = Math.max(tw, width(s, false));
        int row = keys.length * 81 - 6, w = Math.max(Math.max(200, tw + 72), row + 28), h = 98; int[] r = {-1};
        Dlg d = new Dlg(o, "Salvahelix", w, h, true);
        put(d.p, new JComponent() { @Override protected void paintComponent(Graphics g) { symbol((Graphics2D) g, kind); } }, 14, 29, 32, 32);
        put(d.p, new Lbl(msg) { }, 58, 29, tw + 2, 32);
        Btn[] b = new Btn[keys.length]; for (int i = 0; i < b.length; i++) { int k = i; b[i] = put(d.p, new Btn(Lang.get(keys[i]), () -> { r[0] = k; d.dispose(); }), (w - row) / 2 + i * 81, 67, 75, 23); }
        d.getAccessibleContext().setAccessibleDescription(msg);
        d.open(b[def]); return r[0];
    }
    private static void symbol(Graphics2D g, int kind) {
        BufferedImage im = WinIcons.pack(kind == WARN ? "aviso" : "erro"); if (im != null) { g.drawImage(im, 0, 0, 32 * S, 32 * S, null); return; }
        for (int y = 0; y < 32; y++) for (int x = 0; x < 32; x++) {
            double cx = x + .5, cy = y + .5; Color c = null;
            if (kind == WARN) {
                double half = (cy - 1) * 15.5 / 28; boolean in = cy > 1 && cy < 30 && Math.abs(cx - 16) < half;
                boolean rim = in && (Math.abs(cx - 16) > half - 1.1 || cy > 28.9 || cy < 3);
                if (in) c = rim ? Color.BLACK : Color.YELLOW;
                if (x >= 14 && x < 18 && (y >= 10 && y < 20 || y >= 23 && y < 27) && !(y > 16 && y < 20 && (x == 14 || x == 17))) c = Color.BLACK;
            } else {
                double r = Math.hypot(cx - 16, cy - 16); if (r < 15.5) c = r > 14.3 ? Color.BLACK : Color.RED;
                if (r < 14 && Math.abs(cx - 16) < 6.5 && Math.abs(cy - 16) < 6.5 && (Math.abs(cx - cy) < 2.5 || Math.abs(cx + cy - 32) < 2.5)) c = Color.WHITE;
            }
            if (c != null) rect(g, c, x, y, 1, 1);
        }
    }
}
