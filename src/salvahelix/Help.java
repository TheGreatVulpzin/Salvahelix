package salvahelix;

import static salvahelix.Lang.get;
import static salvahelix.W98.*;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.*;

/** A ajuda, como a do Windows 98: a arvore de livros, o indice e a pesquisa a esquerda, e o topico a direita. */
final class Help {
    record Topic(String id, String title, List<String> words, List<String> lines) { @Override public String toString() { return title; } }
    static final class Book { final String title; final Book parent; final List<Topic> topics = new ArrayList<>(); boolean open; Book(String t, Book p) { title = t; parent = p; } }
    private record Word(String s, Topic to) { @Override public String toString() { return s; } }
    static final int W = 588, H = 340, SIDE = 272, ROW = 17; private static Help now;
    JFrame f; List<Book> books; private final Deque<Topic> back = new ArrayDeque<>(), next = new ArrayDeque<>(); Topic cur; final Page page = new Page(); final JPanel[] panes = new JPanel[3];
    int tab; boolean hidden; Sizer sizer; private JPanel p, right; private JScrollPane text; private Tabs tabs; private Tool bHide, bBack, bNext; private Title title; private boolean filling;
    final DefaultListModel<Object> tree = new DefaultListModel<>(), found = new DefaultListModel<>(); final JList<Object> contents = new JList<>(tree), index = new JList<>(), hits = new JList<>(found); Fld find;

    /** Abre a ajuda neste topico, ou traz para a frente a que ja esta aberta. Sem topico, ela fica onde estava. */
    static Help open(App a, Window owner, String id) {
        if (now == null) { Help h = new Help(); if (!h.load()) { message(owner, ERROR, get("mHelp", file().getName()), false); return null; } now = h; h.build(a, owner); } else { now.f.setExtendedState(Frame.NORMAL); now.f.toFront(); }
        if (id != null || now.cur == null) now.show(now.topic(id == null ? "bemvindo" : id), true); return now;
    }
    static void shut() { if (now != null) now.f.dispose(); now = null; }

    /** O texto fica em app/help, para qualquer pessoa editar. Na pasta do codigo, vale o arquivo original, e nao a copia de build/app. */
    static File file() { File d = Engine.appDir().getAbsoluteFile(), src = new File(d.getParentFile().getParentFile(), "app"), up = d.getParentFile(); return new File(up.getName().equals("build") && new File(src, "help").isDirectory() ? src : d, "help/help." + (Lang.pt ? "pt" : "en") + ".txt"); }
    private long stamp;
    private boolean load() { try { File x = file(); stamp = x.lastModified(); books = read(decode(Files.readAllBytes(x.toPath()))); return !all().isEmpty(); } catch (IOException e) { e.printStackTrace(); return false; } }
    /** O Bloco de Notas pode salvar em UTF-8, com ou sem marca, ou em ANSI. */
    static String decode(byte[] b) { String t; try { t = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString(); } catch (CharacterCodingException e) { t = new String(b, Charset.forName("windows-1252")); } return t.startsWith("\uFEFF") ? t.substring(1) : t; }
    /** O arquivo mudou: a janela abre de novo, no mesmo topico e no mesmo lugar. */
    private void changed(App a) {
        long t = file().lastModified(); if (t == 0 || t == stamp || cur == null) return; Help h = new Help(); if (!h.load()) { stamp = t; return; }
        Point at = f.getLocation(); h.tab = tab; h.hidden = hidden; now = h; h.build(a, f); h.f.setLocation(at); h.show(h.topic(cur.id), false); f.dispose();
    }
    /** ";" e um comentario. Uma linha fora do formato vira texto comum. */
    static List<Book> read(String s) {
        List<Book> l = new ArrayList<>(); Deque<Book> path = new ArrayDeque<>(); Topic t = null;
        for (String line : s.split("\r?\n")) {
            String x = line.strip(); if (x.isEmpty() || x.startsWith(";")) continue;
            if (x.startsWith("=")) { int n = 0; while (n < x.length() && x.charAt(n) == '=') n++; String b = x.substring(n).strip(); while (path.size() >= n) path.pop(); Book k = new Book(b.isEmpty() ? null : b, path.peek()); l.add(k); if (k.title != null) path.push(k); t = null; }
            else if (x.startsWith("#")) { String[] c = x.substring(1).split("\\|"); if (l.isEmpty()) l.add(new Book(null, null)); String id = c[0].strip(); l.get(l.size() - 1).topics.add(t = new Topic(id, c.length > 1 && !c[1].isBlank() ? c[1].strip() : id, c.length > 2 ? Arrays.stream(c[2].split(";")).map(String::strip).filter(w -> !w.isEmpty()).toList() : List.of(), new ArrayList<>())); }
            else if (t != null) t.lines.add(x);
        }
        return l;
    }
    private List<Topic> all() { return books.stream().flatMap(b -> b.topics.stream()).toList(); }
    Topic topic(String id) { return all().stream().filter(t -> t.id.equals(id)).findFirst().orElse(all().get(0)); }
    /** Sem maiusculas nem acentos, para procurar. */
    private static String flat(String s) { return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}|\\*", "").toLowerCase(Locale.ROOT); }

    // ---------- janela ----------
    private void build(App a, Window owner) {
        f = new JFrame(get("helpTitle")); f.setUndecorated(true); f.setResizable(false); f.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE); f.setModalExclusionType(Dialog.ModalExclusionType.APPLICATION_EXCLUDE); var icon = WinIcons.pack("help"); if (icon != null) f.setIconImage(icon);
        f.addWindowListener(new WindowAdapter() { @Override public void windowClosed(WindowEvent e) { if (now == Help.this) now = null; } @Override public void windowActivated(WindowEvent e) { if (now == Help.this) changed(a); } }); layout(icon);
        Rectangle s = owner.getGraphicsConfiguration().getBounds(), o = owner.getBounds(); int w = f.getWidth(), x = o.x + o.width + w <= s.x + s.width ? o.x + o.width : o.x - w >= s.x ? o.x - w : s.x + s.width - w; f.setLocation(Math.max(s.x, x), Math.max(s.y, Math.min(o.y, s.y + s.height - f.getHeight() - 40))); f.setVisible(true);
    }
    /** "Ocultar" tira o lado esquerdo e deixa a janela menor. */
    private void layout(Image icon) {
        int left = hidden ? 0 : SIDE, w = W - SIDE + left; p = frame(f, get("helpTitle"), icon, w, H, () -> f.setExtendedState(Frame.ICONIFIED), f::dispose); f.setContentPane(p);
        bHide = put(p, new Tool(get(hidden ? "showSide" : "hideSide"), hidden ? Icons16.SHOW : Icons16.HIDE, () -> { hidden = !hidden; Point q = f.getLocation(); layout(icon); f.setLocation(q); }), 6, 23, 54, 37); bBack = put(p, new Tool(get("back"), Icons16.BACK, () -> go(back, next)), 62, 23, 54, 37); bNext = put(p, new Tool(get("forward"), Icons16.NEXT, () -> go(next, back)), 118, 23, 54, 37); stick(put(p, StyleManager.line(false), 4, 62, w - 8, 2), WIDE);
        if (!hidden) side();
        right = stick(put(p, new JPanel(new Stick(W - SIDE - 12, H - 75)) { @Override protected void paintComponent(Graphics g) { rect(g, Color.WHITE, 0, 0, getWidth() / S, getHeight() / S); sunken(g, 0, 0, getWidth() / S, getHeight() / S); } }, left + 6, 68, W - SIDE - 12, H - 75), WIDE | TALL);
        text = stick(put(right, App.scroll(page, ROW), 2, 2, W - SIDE - 16, H - 79), WIDE | TALL); text.setBorder(null); JViewport v = text.getViewport(); v.addComponentListener(new ComponentAdapter() { @Override public void componentResized(ComponentEvent e) { if (v.getWidth() / S != page.width) { page.width = v.getWidth() / S; page.lay(); } } });
        key(p, "ESCAPE", f::dispose); key(p, "alt F4", f::dispose); key(p, "alt LEFT", () -> go(back, next)); key(p, "alt RIGHT", () -> go(next, back)); buttons(); if (sizer == null) sizer = new Sizer(f, "ajuda"); sizer.on(p, w, H); if (sizer.full()) sizer.fill(); else f.pack(); f.validate(); page.width = v.getWidth() / S; page.reset(); p.repaint();
    }
    private void side() {
        tabs = new Tabs(); for (int i = 0; i < 3; i++) if (panes[i] == null) { panes[i] = new JPanel(new Stick(SIDE - 20, H - 108)); panes[i].setOpaque(false); fill(i); }
        for (int i = 0; i < 3; i++) { stick(put(p, panes[i], 14, 94, SIDE - 20, H - 108), TALL); panes[i].setVisible(i == tab); } stick(put(p, tabs, 6, 68, SIDE - 4, H - 75), TALL);
    }
    private void fill(int i) {
        int w = SIDE - 20, h = H - 108; JPanel q = panes[i];
        if (i == 0) {
            box(q, contents, 0, 0, w, h, get("contents")); contents.setCellRenderer(this::row); rows();
            contents.addListSelectionListener(e -> { if (!filling && contents.getSelectedValue() instanceof Topic t) show(t, true); });
            contents.addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { int k = contents.locationToIndex(e.getPoint()); if (k >= 0 && contents.getCellBounds(k, k).contains(e.getPoint()) && tree.get(k) instanceof Book b && (e.getX() / S >= STEP * depth(b) && e.getX() / S < STEP * depth(b) + 15 || e.getClickCount() == 2)) toggle(b, !b.open); } });
            key(contents, "RIGHT", () -> { if (contents.getSelectedValue() instanceof Book b) toggle(b, true); }); key(contents, "LEFT", () -> { Object v = contents.getSelectedValue(); if (v instanceof Book b && b.open) toggle(b, false); else if (v != null && up(v) != null) contents.setSelectedValue(up(v), true); }); key(contents, "ENTER", () -> { if (contents.getSelectedValue() instanceof Book b) toggle(b, !b.open); });
        } else if (i == 1) {
            List<Word> l = new ArrayList<>(); for (Topic t : all()) for (String x : t.words) l.add(new Word(x, t)); l.sort(Comparator.comparing(x -> flat(x.s))); index.setListData(l.toArray());
            Fld x = new Fld(""); put(q, lbl(get("indexL"), x), 0, 0, w, 28); put(q, x, 0, 30, w, 21); box(q, index, 0, 55, w, h - 85, get("index")); index.setCellRenderer(this::plainRow); index.setSelectedIndex(0); Runnable r = () -> { if (index.getSelectedValue() instanceof Word y) show(y.to, true); }; stick(put(q, new Btn(get("showTopic"), r), w - 75, h - 23, 75, 23), DOWN);
            typed(x, () -> { String s = flat(x.getText().trim()); for (int k = 0; k < l.size(); k++) if (flat(l.get(k).s).startsWith(s)) { index.setSelectedIndex(k); index.ensureIndexIsVisible(k); return; } }); x.addActionListener(e -> r.run()); twice(index, r); key(index, "ENTER", r);
        } else {
            find = new Fld(""); Runnable r = this::search, s = () -> { if (hits.getSelectedValue() instanceof Topic t) show(t, true); }; put(q, lbl(get("findL"), find), 0, 0, w, 28); put(q, find, 0, 30, w, 21); put(q, new Btn(get("listTopics"), r), w - 95, 56, 95, 23); find.addActionListener(e -> r.run()); put(q, lbl(get("pickTopic"), hits), 0, 83, w, 14);
            box(q, hits, 0, 99, w, h - 129, get("pickTopic")); hits.setCellRenderer(this::plainRow); stick(put(q, new Btn(get("showTopic"), s), w - 75, h - 23, 75, 23), DOWN); twice(hits, s); key(hits, "ENTER", s);
        }
    }
    private static void typed(Fld x, Runnable r) { x.getDocument().addDocumentListener(new DocumentListener() { public void insertUpdate(DocumentEvent e) { r.run(); } public void removeUpdate(DocumentEvent e) { r.run(); } public void changedUpdate(DocumentEvent e) {} }); }
    private static void twice(JList<?> l, Runnable r) { l.addMouseListener(new MouseAdapter() { @Override public void mouseClicked(MouseEvent e) { if (e.getClickCount() == 2) r.run(); } }); }
    private static void box(JPanel q, JList<Object> l, int x, int y, int w, int h, String name) { l.setFixedCellHeight(ROW * S); l.setFixedCellWidth(10); l.getAccessibleContext().setAccessibleName(plain(name)); stick(put(q, App.scroll(l, ROW), x, y, w, h), TALL); }
    /** Todas as palavras tem de estar no topico. */
    void search() { String[] k = flat(find.getText().trim()).split("\\s+"); found.clear(); if (k[0].isEmpty()) return; for (Topic t : all()) { String s = flat(t.title + " " + String.join(" ", t.words) + " " + String.join(" ", t.lines)); if (Arrays.stream(k).allMatch(s::contains)) found.addElement(t); } if (found.isEmpty()) message(f, WARN, get("noTopic"), false); else hits.setSelectedIndex(0); }

    // ---------- arvore ----------
    Tool p() { return bHide; }
    private static final int STEP = 19;
    /** O que aparece dentro de um livro: primeiro os topicos, depois os livros. Os topicos de um "=" sozinho ficam soltos. */
    private List<Object> kids(Book p) { List<Object> l = new ArrayList<>(); if (p != null) l.addAll(p.topics); for (Book b : books) if (b.parent == p) { if (b.title == null) l.addAll(b.topics); else l.add(b); } return l; }
    /** O livro que contem um topico ou outro livro. */
    private Book up(Object v) { if (v instanceof Book b) return b.parent; for (Book b : books) if (b.topics.contains(v)) return b.title == null ? b.parent : b; return null; }
    private int depth(Object v) { int d = 0; for (Book b = up(v); b != null; b = b.parent) d++; return d; }
    private boolean last(Object v) { List<Object> l = kids(up(v)); return l.get(l.size() - 1) == v; }
    private void rows() { filling = true; tree.clear(); rows(null); filling = false; }
    private void rows(Book p) { for (Object v : kids(p)) { tree.addElement(v); if (v instanceof Book b && b.open) rows(b); } }
    void toggle(Book b, boolean open) { if (b.open == open) return; b.open = open; rows(); filling = true; contents.setSelectedValue(b, true); filling = false; }
    private Component row(JList<?> l, Object v, int i, boolean sel, boolean foc) {
        return new JComponent() { @Override protected void paintComponent(Graphics g) {
            rect(g, Color.WHITE, 0, 0, getWidth() / S + 1, ROW); int mid = ROW / 2, x = 8 + STEP * depth(v), top = i == 0 ? mid : 0; for (Book b = up(v); b != null; b = b.parent) if (!last(b)) dots(g, i, 8 + STEP * depth(b), 0, 1, ROW);
            dots(g, i, x, top, 1, last(v) ? mid - top + 1 : ROW - top); dots(g, i, x, mid, 10, 1);
            if (v instanceof Book b) { rect(g, Color.WHITE, x - 4, mid - 4, 9, 9); edge(g, SHADOW, SHADOW, x - 4, mid - 4, 9, 9); rect(g, Color.BLACK, x - 2, mid, 5, 1); if (!b.open) rect(g, Color.BLACK, x, mid - 2, 1, 5); else dots(g, i, x + STEP, ROW - 1, 1, 1); }
            Icons16.paint(g, v instanceof Book ? Icons16.BOOK : Icons16.PAGE, x + 11, 0, true); name(g, v instanceof Book b ? b.title : v.toString(), x + 29, sel);
        }
        private void name(Graphics g, String s, int x, boolean on) { String t = Tools.fit(s, getWidth() / S - x - 4); if (on) rect(g, NAVY, x - 2, 1, width(esc(t), false) + 4, ROW - 2); W98.text(g, esc(t), x, 13, false, on ? Color.WHITE : Color.BLACK); } };
    }
    /** A linha da arvore tem altura impar: a conta usa a altura na lista inteira, para o pontilhado nao falhar entre as linhas. */
    private static void dots(Graphics g, int row, int x, int y, int w, int h) { for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) if ((x + i + row * ROW + y + j) % 2 == 0) rect(g, SHADOW, x + i, y + j, 1, 1); }
    private Component plainRow(JList<?> l, Object v, int i, boolean sel, boolean foc) { return new JComponent() { @Override protected void paintComponent(Graphics g) { int w = getWidth() / S; rect(g, sel ? NAVY : Color.WHITE, 0, 0, w + 1, ROW); W98.text(g, esc(Tools.fit(v.toString(), w - 6)), 3, 13, false, sel ? Color.WHITE : Color.BLACK); } }; }

    // ---------- topico ----------
    void show(Topic t, boolean mark) {
        if (t != cur) { if (mark && cur != null) { back.push(cur); next.clear(); } cur = t; page.reset(); } buttons();
        boolean shut = false; for (Book b = up(t); b != null; b = b.parent) if (!b.open) { b.open = true; shut = true; } if (shut) rows(); filling = true; contents.setSelectedValue(t, true); filling = false;
    }
    private void go(Deque<Topic> from, Deque<Topic> to) { if (from.isEmpty()) return; to.push(cur); show(from.pop(), false); }
    private void buttons() { bBack.setEnabled(!back.isEmpty()); bNext.setEnabled(!next.isEmpty()); }

    /** O texto do topico, com as quebras de linha feitas aqui. */
    final class Page extends JComponent {
        private record Bit(String s, int x, int y, boolean bold, Topic link) {}
        private final List<Bit> bits = new ArrayList<>(); private final List<Integer> dots = new ArrayList<>(); int width, high;
        Page() {
            setOpaque(true); setFocusable(true); accessibleContext = new AccessibleJComponent() { @Override public javax.accessibility.AccessibleRole getAccessibleRole() { return javax.accessibility.AccessibleRole.TEXT; } }; MouseAdapter m = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) { requestFocusInWindow(); Topic t = link(e); if (t != null) Help.this.show(t, true); }
                @Override public void mouseMoved(MouseEvent e) { setCursor(Cursor.getPredefinedCursor(link(e) != null ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR)); }
            }; addMouseListener(m); addMouseMotionListener(m);
        }
        private Topic link(MouseEvent e) { int x = e.getX() / S, y = e.getY() / S; for (Bit b : bits) if (b.link != null && x >= b.x && x < b.x + width(b.s, false) && y >= b.y - 11 && y < b.y + 4) return b.link; return null; }
        void reset() { lay(); scrollRectToVisible(new Rectangle(0, 0, 1, 1)); }
        private static String rest(String l) { return l.substring(1).strip(); }
        /** Um topico com passos comeca com "Para...", como na ajuda do Windows. */
        private String head() { return cur.lines.stream().anyMatch(l -> l.startsWith("1.")) ? get("helpTo", Character.toLowerCase(cur.title.charAt(0)) + cur.title.substring(1)) : cur.title; }
        void lay() {
            bits.clear(); dots.clear(); if (cur == null || width < 50) return; int y = flow(head(), 10, 20, true, null) + 9; boolean related = false, note = false; int more = cur.lines.stream().anyMatch(l -> l.startsWith("10.")) ? W98.width("0", false) : 0; // com dez passos, o texto anda um algarismo
            for (String l : cur.lines) {
                char c = l.charAt(0); if (c == '>') { String id = l.substring(1).strip(); if (all().stream().noneMatch(k -> k.id.equals(id))) continue; if (!related) { y = flow(get("related"), 10, y + 6, true, null) + 3; related = true; } Topic t = topic(l.substring(1).strip()); y = flow(t.title, 10, y, false, t) + 3; }
                else if (c == '!') { if (!note) { y = flow(get(cur.lines.stream().filter(k -> k.startsWith("!")).count() > 1 ? "helpNotes" : "helpNote"), 10, y + 6, true, null) + 3; note = true; } dots.add(y); y = flow(rest(l), 24, y, false, null) + 4; } else if (c == '-') { dots.add(y); y = flow(rest(l), 24, y, false, null) + 4; }
                else if (l.matches("\\d\\d?\\..*")) { int d = l.indexOf('.') + 1; bits.add(new Bit(l.substring(0, d), d > 2 ? 10 : 10 + more, y, false, null)); y = flow(l.substring(d).strip(), 24 + more, y, false, null) + 4; } else y = flow(l, 10, y, false, null) + 6;
            }
            high = y; setPreferredSize(new Dimension(50 * S, high * S)); getAccessibleContext().setAccessibleName(cur.title); getAccessibleContext().setAccessibleDescription(String.join(" ", cur.lines).replace("*", "")); revalidate(); repaint();
        }
        /** Poe as palavras a partir de "y" e devolve a linha seguinte. */
        private int flow(String s, int x0, int y, boolean bold, Topic link) {
            int x = x0, gap = W98.width("a a", false) - W98.width("aa", false); if (link != null) { int w = W98.width(esc(s), false); if (x + w < width) { bits.add(new Bit(esc(s), x, y, false, link)); return y + 14; } } boolean b = bold;
            for (String word : s.split(" ")) { int w = 0; List<Bit> l = new ArrayList<>(); String[] part = word.split("\\*", -1); boolean was = b; for (int k = 0; k < part.length; k++) { if (k > 0) was = !was; w += W98.width(esc(part[k]), was); } if (x > x0 && x + w > width - 8) { x = x0; y += 14; }
                for (int k = 0; k < part.length; k++) { if (k > 0) b = !b; if (!part[k].isEmpty()) { l.add(new Bit(esc(part[k]), x, y, b, link)); x += W98.width(esc(part[k]), b); } } bits.addAll(l); x += gap; }
            return y + 14;
        }
        @Override protected void paintComponent(Graphics g) {
            Rectangle c = g.getClipBounds(); g.setColor(Color.WHITE); g.fillRect(c.x, c.y, c.width, c.height); for (int y : dots) { rect(g, Color.BLACK, 14, y - 6, 4, 2); rect(g, Color.BLACK, 15, y - 7, 2, 4); }
            for (Bit b : bits) { W98.text(g, b.s, b.x, b.y, b.bold, b.link != null ? Color.BLUE : Color.BLACK); if (b.link != null) rect(g, Color.BLUE, b.x, b.y + 1, W98.width(b.s, false), 1); }
        }
    }

    /** As tres abas e a moldura delas. */
    final class Tabs extends JComponent {
        private final String[] n = {get("contents"), get("index"), get("search")};
        Tabs() { addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { int at = 2; for (int i = 0; i < 3 && e.getY() < 20 * S; i++) { int w = w(i); if (e.getX() / S >= at && e.getX() / S < at + w) { pick(i); return; } at += w; } } }); }
        private int w(int i) { return width(n[i], false) + 14; }
        @Override protected void paintComponent(Graphics g) { int W = getWidth() / S, H = getHeight() / S; rect(g, FACE, 0, 18, W, H - 18); raised(g, 0, 18, W, H - 18); for (int pass = 0; pass < 2; pass++) { int at = 2; for (int i = 0; i < 3; i++) { if ((i == tab) == (pass == 1)) Chords.tab(g, n[i], at, w(i), i == tab, 7); at += w(i); } } }
    }
    void pick(int i) { tab = i; for (int k = 0; k < 3; k++) panes[k].setVisible(k == i); tabs.repaint(); if (i == 2) find.requestFocusInWindow(); }
}
