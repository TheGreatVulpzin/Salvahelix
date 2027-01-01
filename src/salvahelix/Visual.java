package salvahelix;

import static salvahelix.Lang.get;
import static salvahelix.W98.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.*;

/** A janela Visualizador. Segue a musica que estiver tocando, a do programa ou a do Styler. Desenha em outra linha de execucao. */
final class Visual {
    /** Um item da lista: uma pasta, ou um visual. "n" e o numero do efeito; "file" e o do MilkDrop. */
    static final class Node {
        final String name; final Node up; final List<Node> kids = new ArrayList<>(); final int kind, n; final File file;
        Node(String name, Node up, int kind, int n, File file) { this.name = name; this.up = up; this.kind = kind; this.n = n; this.file = file; if (up != null) up.kids.add(this); }
        boolean leaf() { return n >= 0; }
        Node top() { Node x = this; while (x.up.up != null) x = x.up; return x; }
        void leaves(List<Node> l) { if (leaf()) l.add(this); else for (Node k : kids) k.leaves(l); }
        List<Node> leaves() { List<Node> l = new ArrayList<>(); leaves(l); return l; }
        /** O nome na configuracao, que nao muda com o idioma. */
        String id() { return kind + ":" + (file == null ? "" + n : file.getName()); }
    }
    static final int BARS = 0, WAVES = 1, GEISS = 2, MILK = 3, BAND = 4; private static final int W = 160, H = 120, FPS = 30;
    /** De quantos em quantos compassos o visual troca; negativo, em segundos; 0, so na mao. */
    static final int[] TURNS = {0, 1, 4, 8, 16, -30};
    private static final String[] CATS = {"bars", "waves", "geiss", "milk", "band"};
    private static Visual now;

    final App a; JFrame f, big; final Node root = new Node("", null, -1, -1, null); volatile Node cur; private final Deque<Node> back = new ArrayDeque<>(); private final Random random = new Random();
    private Sizer sizer; private JPanel p; private Title title; private JComponent bar, bigBar; private long tapped; private Screen in, out; private long touched; private Point mouse; private final javax.swing.Timer hover = new javax.swing.Timer(80, e -> hover());
    private volatile int vw = W, vh = H; volatile boolean over; volatile double ms; volatile int frames; volatile long broke; private boolean noMilk; private final Object lock = new Object(); private BufferedImage img, busy; private final BufferedImage[] pool = new BufferedImage[3]; private Thread draw; private volatile boolean soft; private static Thread last;

    /** Abre a janela, ou traz para a frente a que ja esta aberta. */
    static Visual open(App a, Window owner) { if (now == null) { now = new Visual(a); now.show(owner); } else { now.f.setExtendedState(Frame.NORMAL); now.f.toFront(); } return now; }
    /** O tamanho ou o idioma mudou. Com outro idioma, abre de novo, porque os nomes mudam. */
    static void resize(App a, boolean names) { if (now == null) return; if (now.big != null) now.full(); Point at = now.f.getLocation(); if (names) { now.close(); open(a, a.f); } else now.layout(); now.f.setLocation(at); }
    static void shut() { if (now != null) now.close(); }
    /** A tela cheia nao conta para as janelas que grudam. */
    static boolean covers(Window w) { return now != null && now.big == w; }

    private Visual(App a) {
        this.a = a; for (int i = 0; i < 5; i++) new Node(i == GEISS ? "Geiss" : i == MILK ? "MilkDrop" : get(i == BARS ? "vBars" : i == WAVES ? "vWaves" : "vBand"), root, i, -1, null);
        for (int i = 0; i < Scope.COUNT; i++) new Node(get("scope" + i), root.kids.get(i < Scope.LINE ? BARS : WAVES), i < Scope.LINE ? BARS : WAVES, i, null);
        for (int i = 0; i < 3; i++) new Node(get("cam" + i), root.kids.get(BAND), BAND, i, null);
        for (int i = 1; i <= Geiss.EFFECTS; i++) if (Lang.has("geiss" + i)) new Node(get("geiss" + i), root.kids.get(GEISS), GEISS, i, null);
        File[] d = new File(dir(), "milkdrop").listFiles(File::isDirectory); if (d != null) { Map<String, File> s = new TreeMap<>(java.text.Collator.getInstance()); for (File x : d) s.put(Lang.has("milk" + x.getName()) ? get("milk" + x.getName()) : x.getName(), x);
            s.forEach((name, x) -> { File[] l = x.listFiles((q, n) -> n.toLowerCase(Locale.ROOT).endsWith(".milk")); if (l == null || l.length == 0) return; Arrays.sort(l, Comparator.comparing(q -> q.getName().toLowerCase(Locale.ROOT))); Node k = new Node(name, root.kids.get(MILK), MILK, -1, null); for (File q : l) new Node(q.getName().substring(0, q.getName().length() - 5), k, MILK, 0, q); }); }
        root.kids.removeIf(k -> k.kids.isEmpty()); String id = App.cfg("visual.atual", "0:0"); for (Node x : root.leaves()) if (cur == null || x.id().equals(id)) cur = x; if (App.cfg("janela.visual", "").isEmpty()) App.CFG.setProperty("janela.visual", "160,120");
    }
    static File dir() { return new File(Engine.appDir(), "visual"); }

    // ---------- janela ----------
    private void show(Window owner) {
        f = new JFrame(get("visT")); f.setUndecorated(true); f.setResizable(false); f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE); f.setModalExclusionType(Dialog.ModalExclusionType.APPLICATION_EXCLUDE); f.setIconImages(a.f.getIconImages());
        f.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { close(); } }); layout(); Rectangle s = owner.getGraphicsConfiguration().getBounds(), o = owner.getBounds(); int w = f.getWidth(), x = o.x + o.width + w <= s.x + s.width ? o.x + o.width : o.x - w >= s.x ? o.x - w : s.x + s.width - w; f.setLocation(Math.max(s.x, x), Math.max(s.y, Math.min(o.y, s.y + s.height - f.getHeight() - 40))); f.setVisible(true);
        before = last; draw = last = new Thread(this::run, "visual"); draw.setDaemon(true); draw.start(); hover.start(); if (turns() != 0 && on(root.kids.get(MILK))) warm(); Thread t = new Thread(() -> { if (Jam.find() != null) lacks = false; }, "midis2jam2"); t.setDaemon(true); t.start(); // sem ele, a troca pula a banda
    }
    private MouseAdapter focus() { return new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { ((Component) e.getSource()).requestFocusInWindow(); } }; }
    /** A imagem ocupa a janela inteira. A barra de titulo fica por cima dela, e so aparece com o mouse ali. */
    private void layout() {
        int w = W + 6, h = H + 6; p = new JPanel(null) { @Override public boolean isOptimizedDrawingEnabled() { return false; } @Override protected void paintComponent(Graphics g) { int w = getWidth() / S, h = getHeight() / S; rect(g, FACE, 0, 0, w, h); windowEdge(g, 0, 0, w, h); } }; f.setContentPane(p);
        title = put(p, new Title(f, get("visT"), a.small(), () -> f.setExtendedState(Frame.ICONIFIED), this::close, W), 3, 3, W, 18); bar = stick(put(p, strip(), 3, 21, W, 18), WIDE); in = stick(put(p, new Screen(), 3, 3, W, H), WIDE | TALL); keys(p); key(p, "alt F4", this::close);
        sizer = new Sizer(f, "visual"); sizer.on(p, w, h); p.remove(0); /* o canto riscado taparia a imagem */ f.pack(); f.validate(); bars(false);
    }
    private void bars(boolean on) { title.setVisible(on); bar.setVisible(on); }
    /** A barra de menus. Ela aparece junto com a barra de titulo, e sozinha na tela cheia. */
    private JComponent strip() {
        JMenu m = W98.menu(get("viewMenu")); m.addMenuListener(new MenuListener() { public void menuSelected(MenuEvent e) { m.removeAll(); W98.fill(m, items()); } public void menuDeselected(MenuEvent e) { } public void menuCanceled(MenuEvent e) { } });
        JMenuBar b = new JMenuBar(); b.setBorder(null); b.setOpaque(false); b.setLayout(new FlowLayout(FlowLayout.LEFT, 0, 0)); b.add(m); JPanel q = new JPanel(new BorderLayout()); q.setBackground(FACE); q.add(b); q.addMouseListener(focus()); return q;
    }
    /** Um toque na imagem mostra as barras por uns segundos, para quem usa o celular. */
    private void tap() { tapped = System.nanoTime(); if (big != null) bigBar.setVisible(true); else bars(true); }
    /** Mostra a barra com o mouse no alto da janela. No modo de tela cheia, esconde o mouse parado. */
    private void hover() {
        PointerInfo i = MouseInfo.getPointerInfo(); if (i == null) return; Point m = i.getLocation(); long z = System.nanoTime(); boolean moved = !m.equals(mouse), menu = MenuSelectionManager.defaultManager().getSelectedPath().length > 0, tap = z - tapped < 3_000_000_000L; mouse = m;
        if (big != null) { if (moved) { touched = z; big.setCursor(null); } else if (z - touched > 2_000_000_000L) big.setCursor(NONE); Rectangle r = big.getBounds(); r.height = (bigBar.isVisible() ? 26 : 8) * S; if (r.contains(m) && !menu) bigBar.setVisible(true); else if (!menu && !tap) bigBar.setVisible(false); return; }
        if (!f.isShowing()) return; Rectangle r = f.getBounds(); r.height = (bar.isVisible() ? 44 : 26) * S;
        if (r.contains(m) && !menu) { touched = z; if (!title.isVisible()) bars(true); } else if (title.isVisible() && !menu && !tap && z - touched > 400_000_000L && title.from == null) bars(false);
    }
    private static final Cursor NONE = Toolkit.getDefaultToolkit().createCustomCursor(new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), new Point(), "");

    /** O menu do botao direito: as categorias com os visuais, a troca e a janela. */
    JPopupMenu menu() { return W98.menu("", items()).getPopupMenu(); }
    private JMenuItem[] items() {
        warm(); List<JMenuItem> l = new ArrayList<>(); for (Node k : root.kids) l.add(branch(k)); l.add(null); l.add(item(get("visNext"), Lang.pt ? "Espaço" : "Space", () -> { next(false); last(); }).stay(() -> false)); prev = item(get("visPrev"), "Backspace", () -> { previous(); last(); }).stay(() -> false); last(); l.add(prev);
        List<JMenuItem> t = new ArrayList<>(); for (int n : TURNS) t.add(item(n == 0 ? get("visStay") : n < 0 ? get("visSecs", -n) : n == 1 ? get("visBar") : get("visBars", n), "", () -> set("visual.troca", "" + n)).stay(() -> turns() == n)); t.add(null); t.add(item(get("visMix"), "", () -> set("visual.ordem", mixed() ? "lista" : "aleatoria")).stay(Visual::mixed)); t.add(null);
        for (Node k : root.kids) t.add(item(k.name, "", () -> set("visual.sem." + CATS[k.kind], on(k) ? "sim" : "nao")).stay(() -> on(k))); l.add(sub(get("visTurn"), () -> false, t)); l.add(null); l.add(item(get("visFull"), "F11", this::full).check(big != null)); l.add(item(get("mixClose"), "Alt+F4", this::close));
        return l.toArray(new JMenuItem[0]);
    }
    private JMenuItem prev;
    private void last() { prev.setEnabled(!back.isEmpty()); }
    private boolean inside(Node k) { for (Node x = cur; x != null; x = x.up) if (x == k) return true; return false; }
    private JMenu branch(Node k) { List<JMenuItem> l = new ArrayList<>(); for (Node x : k.kids) l.add(x.leaf() ? item(esc(Tools.fit(x.name, 260)), "", () -> { pick(x, false); last(); }).stay(() -> x == cur) : branch(x)); return sub(esc(k.name), () -> inside(k), l); }
    private void keys(JComponent p) { key(p, "SPACE", () -> next(false)); key(p, "BACK_SPACE", this::previous); key(p, "F11", this::full); key(p, "ESCAPE", () -> { if (big != null) full(); }); key(p, "F7", a::play); key(p, "F8", a::stop); key(p, "F1", () -> Help.open(a, f, null)); }
    void full() {
        if (big != null) { big.dispose(); big = null; out = null; return; } big = new JFrame(get("visT")); big.setUndecorated(true); big.setModalExclusionType(Dialog.ModalExclusionType.APPLICATION_EXCLUDE); out = new Screen(); bigBar = strip(); bigBar.setVisible(false); JPanel q = new JPanel(null) { @Override public boolean isOptimizedDrawingEnabled() { return false; } @Override public void doLayout() { bigBar.setBounds(0, 0, getWidth(), 18 * S); out.setBounds(0, 0, getWidth(), getHeight()); } }; q.add(bigBar); q.add(out); big.setContentPane(q); keys(q); big.setBounds(f.getGraphicsConfiguration().getBounds()); big.setAlwaysOnTop(true);
        touched = 0; big.setCursor(NONE); big.addWindowListener(new WindowAdapter() { @Override public void windowClosing(WindowEvent e) { full(); } }); big.setVisible(true);
    }
    void close() { over = true; hover.stop(); if (big != null) full(); now = null; f.dispose(); try { if (draw != null) draw.join(200); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } App.store(); }
    private final class Screen extends JComponent {
        Screen() { setOpaque(true); addMouseListener(new MouseAdapter() { @Override public void mousePressed(MouseEvent e) { if (!SwingUtilities.isLeftMouseButton(e)) return; if (e.getClickCount() == 2) full(); tap(); } @Override public void mouseReleased(MouseEvent e) { if (SwingUtilities.isRightMouseButton(e)) menu().show(Screen.this, e.getX(), e.getY()); } }); addMouseListener(focus()); }
        @Override protected void paintComponent(Graphics g) {
            vw = Math.max(1, getWidth()); vh = Math.max(1, getHeight()); BufferedImage i; synchronized (lock) { i = busy = img; } if (i == null) { g.setColor(Color.BLACK); g.fillRect(0, 0, vw, vh); return; } boolean exact = vw % i.getWidth() == 0 || i.getWidth() == vw / S;
                ((Graphics2D) g).setRenderingHint(RenderingHints.KEY_INTERPOLATION, exact ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR); g.drawImage(i, 0, 0, vw, vh, null); synchronized (lock) { busy = null; }
        }
    }

    // ---------- troca ----------
    private static void set(String k, String v) { App.CFG.setProperty(k, v); App.store(); }
    static int turns() { return App.num("visual.troca", 0); }
    static boolean mixed() { return App.cfg("visual.ordem", "aleatoria").equals("aleatoria"); }
    /** As categorias marcadas entram na troca. */
    private static boolean on(Node k) { return !App.cfg("visual.sem." + CATS[k.kind], "nao").equals("sim"); }

    void pick(Node x, boolean smooth) { if (x == cur) return; if (cur != null) { back.push(cur); if (back.size() > 100) back.removeLast(); } go(x, smooth); }
    private void go(Node x, boolean smooth) { soft = smooth; cur = x; App.CFG.setProperty("visual.atual", x.id()); }
    void previous() { if (!back.isEmpty()) go(back.pop(), false); }
    /** Na ordem aleatoria, sorteia antes a categoria: o MilkDrop tem muito mais efeitos que as outras. */
    void next(boolean smooth) {
        List<Node> cats = root.kids.stream().filter(k -> on(k) && !(noMilk && k.kind == MILK) && !((noBand || lacks) && k.kind == BAND)).toList(); if (cats.isEmpty()) cats = List.of(cur.top());
        if (mixed()) { Node x = cur; for (int i = 0; i < 20 && x == cur; i++) { List<Node> l = cats.get(random.nextInt(cats.size())).leaves(); x = l.get(random.nextInt(l.size())); } pick(x, smooth); return; }
        List<Node> l = new ArrayList<>(); for (Node k : root.kids) if (cats.contains(k) || k == cur.top()) k.leaves(l); int i = l.indexOf(cur); for (int n = 1; n <= l.size(); n++) { Node x = l.get((i + n) % l.size()); if (cats.contains(x.top())) { pick(x, smooth); return; } }
    }

    // ---------- tempo ----------
    /** O compasso que a pessoa ouve agora, com a fracao, ou -1 sem musica. O som sai um pouco depois do sequenciador. */
    private double bar() {
        try { Engine.Song s = a.pre.song(); long t; if (s != null) t = a.pre.at(); else { s = a.song; var q = a.seq; if (s == null || q == null || !q.isRunning()) return -1; t = q.getTickPosition(); }
            long z = System.nanoTime(); if (t != seen || s != heard) { seen = t; heard = s; seenAt = z; } double late = LATE * s.bpm() / 60 * s.seq().getResolution(); double run = Math.min(.4, (z - seenAt) / 1e9) * s.bpm() / 60 * s.seq().getResolution(); return Math.max(0, t + run - late) / Loop.barTicks(s); } catch (RuntimeException e) { return -1; } // a musica fechou no meio da conta
    }
    private long seen = -1, seenAt; private Engine.Song heard; // o sequenciador so avisa a posicao a cada nota
    static final double LATE = .25;

    // ---------- desenho ----------
    /** Os visuais pesados tem um limite de pixels; a tela estica o resto. */
    private static Dimension fit(int w, int h) { double k = Math.min(1, Math.sqrt(300_000. / ((double) w * h))); w = Math.max(160, (int) (w * k)); h = Math.max(120, (int) (h * k)); return new Dimension(w / 4 * 4, h / 2 * 2); }
    /** O MilkDrop leva uns segundos para abrir. Ele tem uma linha de execucao propria, e o visual anterior segue na tela ate ele ficar pronto. */
    private java.util.concurrent.ExecutorService side; private volatile java.util.concurrent.Future<Milk> ready;
    private synchronized void warm() {
        if (ready != null || over || noMilk || root.kids.get(MILK).kids.isEmpty()) return; side = java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "milkdrop"); t.setDaemon(true); return t; }); Dimension d = fit(vw, vh); Thread before = this.before, b = opening;
        ready = side.submit(() -> { if (before != null) before.join(); if (b != null) b.join(); return new Milk(new File(dir(), "dll"), new File(dir(), "textures"), d.width, d.height); }); // o OpenGL da janela anterior tem de acabar antes
    }
    private Thread before;
    // ---------- banda 3D ----------
    private volatile Band band; private volatile Thread opening; private volatile boolean noBand, noJam, lacks = true; private Engine.Song played; private int camera = -1; private boolean[] on; private long tick = -1, tickAt; private Engine.Song timed; private double told;
    /** Abre a banda na primeira vez, e troca a banda quando muda a musica, a camera ou o mixer. */
    private void stage(int cam) throws Exception {
        if (noJam) return; if (band == null) { raise(); return; }
        if (band.failure != null) { noBand = true; return; } if (band.loading && camera >= 0) return;
        Engine.Song s = a.pre.song(); Mix m = null; if (s == null && (s = a.song) != null) m = a.mixes.get(s.params().style()); boolean[] b = m == null ? null : m.on().clone(); if (camera == cam && s == played && Arrays.equals(b, on)) return;
        var o = new java.io.ByteArrayOutputStream(); javax.sound.midi.Sequence q; if (s != null) q = Engine.filtered(s, m == null ? Mix.all(s.style().parts().size()) : m.copy()); else { q = new javax.sound.midi.Sequence(javax.sound.midi.Sequence.PPQ, 24); q.createTrack(); }
        javax.sound.midi.MidiSystem.write(q, 1, o); played = s; camera = cam; on = b; band.song(o.toByteArray(), s == null ? "" : s.params().name(), cam);
    }
    /** O MilkDrop e a banda nao podem abrir ao mesmo tempo: quem chega depois espera o outro. */
    private synchronized void raise() { if (opening != null) return; Dimension d = wide(vw, vh); var milk = ready; Thread old = before; opening = new Thread(() -> { try { if (old != null) old.join(); if (milk != null) try { milk.get(); } catch (java.util.concurrent.ExecutionException e) { } java.io.File j = Jam.find(); if (j == null) { synchronized (this) { noJam = lacks = true; opening = null; } return; } lacks = false; Band b = new Band(d.width, d.height, j, this::clock); b.open(); band = b; } catch (Throwable e) { e.printStackTrace(); noBand = true; } }, "band"); opening.setDaemon(true); opening.start(); }
    /** O segundo da musica que a pessoa ouve agora. So a linha de execucao da banda chama. */
    private double clock() {
        try { Engine.Song s = a.pre.song(); long t; boolean run = true; if (s != null) t = a.pre.at(); else { s = a.song; var q = a.seq; if (s == null || q == null) return 0; t = q.getTickPosition(); run = q.isRunning(); if (!run && !a.paused) return told = -1; }
            long z = System.nanoTime(); if (t != tick || s != timed) { tick = t; timed = s; tickAt = z; } double v = t / (s.bpm() / 60. * s.seq().getResolution()) + (run ? Math.min(.4, (z - tickAt) / 1e9) : 0) - LATE; if (v < told && told - v < .15) v = told; return told = v; } catch (RuntimeException e) { return told; } // a musica fechou no meio da conta
    }
    private static Dimension wide(int w, int h) { double k = Math.min(1, Math.sqrt(700_000. / ((double) w * h))); return new Dimension(Math.max(160, (int) (w * k)) / 4 * 4, Math.max(120, (int) (h * k)) / 2 * 2); }
    private void run() {
        Scope scope = null; Geiss geiss = null; Milk milk = null; Node shown = null; int lw = 0, lh = 0; long moved = 0, next = System.nanoTime(), was = next, since = next; double at = -1; float gain = 1; int slow = 0; boolean fresh = true;
        try { while (!over) {
            boolean seen = f.isShowing() && (f.getExtendedState() & Frame.ICONIFIED) == 0 || big != null; if (!seen) { if (band != null) band.idle = true; Thread.sleep(200); next = was = System.nanoTime(); continue; }
            long z = System.nanoTime(), gap = z - was; Node x = cur; if (x.kind == MILK && milk == null) { warm(); if (ready == null) { Thread.sleep(50); continue; } if (ready.isDone()) try { milk = ready.get(); } catch (java.util.concurrent.ExecutionException e) { e.printStackTrace(); SwingUtilities.invokeLater(() -> failed("mVisual")); while (cur == x && !over) Thread.sleep(50); continue; } else if (shown == null) { Thread.sleep(50); was = z; continue; } else x = shown; }
            if (x.kind == BAND) { stage(x.n); if (noJam) { SwingUtilities.invokeLater(this::ask); while (cur == x && !over) Thread.sleep(50); continue; } if (noBand) { SwingUtilities.invokeLater(() -> failed("mBand")); while (cur == x && !over) Thread.sleep(50); continue; } if (band != null) band.idle = false; if (band == null || band.frame == null) { if (shown == null) { Thread.sleep(50); was = z; continue; } x = shown; } } else if (band != null) band.idle = true;
            int w = vw, h = vh; if (w != lw || h != lh) { moved = z; lw = w; lh = h; } boolean still = z - moved > 250_000_000L; // espera a pessoa parar de arrastar a borda
            float[] q = Speaker.last(x.kind == MILK ? (int) Math.max(1, Math.min(4410, (z - was) * 44100 / 1_000_000_000L)) : x.kind == GEISS ? Math.max(2048, geiss == null ? 0 : geiss.need() + 64) : Scope.need()); was = z;
            float top = .0001f; for (float v : q) top = Math.max(top, Math.abs(v)); if (top > .004f) gain += (Math.min(8, .8f / top) - gain) * (gain * top > .9f ? .5f : .004f); for (int i = 0; i < q.length; i++) q[i] = Math.max(-1, Math.min(1, q[i] * gain));
            int[] rgb; int iw, ih; float[] p = q;
            if (x.kind <= WAVES) { boolean fine = x.n == Scope.NEEDLES || x.n == Scope.NIGHT; int sw = Math.max(80, fine ? w : w / S), sh = Math.max(60, fine ? h : h / S); if (scope == null || scope.kind != x.n || still && (scope.w != sw || scope.h != sh)) scope = new Scope(x.n, sw, sh); scope.step(p, FPS); rgb = scope.rgb; iw = scope.w; ih = scope.h; }
            else if (x.kind == BAND) { Dimension d = wide(w, h); if (still) band.size(d.width, d.height); Band.Frame v = band.frame; rgb = v.rgb; iw = v.w; ih = v.h; }
            else { Dimension d = fit(w, h);
                if (x.kind == GEISS) { if (geiss == null || still && (geiss.w != d.width || geiss.h != d.height)) { geiss = new Geiss(d.width, d.height, System.nanoTime(), x.n); p = Speaker.last(geiss.need() + 64); } else if (x != shown) geiss.show(x.n); geiss.step(p, FPS); rgb = geiss.rgb; iw = geiss.w; ih = geiss.h; }
                else { Milk m = milk; Node v = x, old = shown; side.submit(() -> { if (still) m.size(d.width, d.height); if (v != old) m.preset(v.file, soft && old != null && old.kind == MILK); m.step(q); m.read(); return null; }).get(); rgb = m.rgb; iw = m.w; ih = m.h; }
            }
            if (x != shown) { shown = x; since = z; slow = 0; fresh = true; }
            BufferedImage b; synchronized (lock) { int k = 0; while (pool[k] != null && (pool[k] == img || pool[k] == busy)) k++; b = pool[k]; if (b == null || b.getWidth() != iw || b.getHeight() != ih) b = pool[k] = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_RGB); } // uma na tela, uma pronta e uma em obra
            int[] px = ((java.awt.image.DataBufferInt) b.getRaster().getDataBuffer()).getData(); System.arraycopy(rgb, 0, px, 0, px.length); synchronized (lock) { img = b; } frames++; Screen s = out != null ? out : in; s.repaint();
            double t = (System.nanoTime() - z) / 1e6, bar = bar(); ms = fresh ? 0 : ms == 0 ? t : ms * .95 + t * .05; fresh = false; int n = turns(); boolean turn = false;
            if (n > 0) turn = bar >= 0 && at >= 0 && Math.floor(bar / n) != Math.floor(at / n) && gap < 300_000_000L; /* depois de uma parada, espera o compasso seguinte */ else if (n < 0) turn = bar >= 0 && z - since > -n * 1_000_000_000L; if (bar >= 0 || at < 0 || a.seq == null) at = bar;
            if (n != 0 && x.kind == MILK && z - since > 1_500_000_000L && ms > 1000. / FPS && ++slow > 30) turn = true; // um efeito pesado demais para este computador
            if (turn) { boolean smooth = n < 0; since = z; slow = 0; SwingUtilities.invokeLater(() -> { if (!over) next(smooth); }); }
            next += 1_000_000_000L / FPS; long left = next - System.nanoTime(); if (left > 0) Thread.sleep(left / 1_000_000, (int) (left % 1_000_000)); else { if (left < -100_000_000L) next = System.nanoTime(); Thread.sleep(2); }
        } } catch (InterruptedException e) { Thread.currentThread().interrupt(); } catch (Throwable e) { e.printStackTrace(); } finally { synchronized (this) { if (ready != null) { var r = ready; side.submit(() -> { r.get().close(opening == null); return null; }); side.shutdown(); } } try { if (side != null) side.awaitTermination(20, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } try { if (opening != null) opening.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } if (band != null) band.close(); }
    }
    /** Sem o midis2jam2, volta ao visual anterior e deixa a pessoa mostrar a pasta. */
    private void ask() {
        if (over) return; MenuSelectionManager.defaultManager().clearSelectedPath(); Node x = cur; if (back.isEmpty()) go(root.kids.get(0).leaves().get(0), false); else previous(); noJam = false; // da proxima vez, procura de novo
        while (choose(big != null ? big : f, ERROR, get("mJam"), 0, "browse", "cancel") == 0) { if (big != null) full(); /* ela taparia a janela do Windows */ String d = Tools.pickFolder(f, App.cfg("banda.pasta", System.getenv("ProgramFiles") + ""), "dirJam"); if (d == null) return; if (Jam.in(new File(d)) == null) continue; set("banda.pasta", d); if (!over) pick(x, false); return; }
    }
    private void failed(String m) { MenuSelectionManager.defaultManager().clearSelectedPath(); if (m.equals("mVisual")) noMilk = true; Node x = root.kids.get(0).leaves().get(0); go(x, false); message(f, ERROR, get(m), false); }
}
