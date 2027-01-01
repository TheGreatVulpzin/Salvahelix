package salvahelix;

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;

/** Faz as janelas do programa grudarem umas nas outras e nas bordas da tela, como no Winamp. */
final class Magnet {
    private static final int NEAR = 12;
    private Magnet() {}

    private static boolean ours(Window w) { return w.isShowing() && (w instanceof JFrame || w instanceof JDialog) && !(w instanceof Frame f && (f.getExtendedState() & Frame.ICONIFIED) != 0) && !Visual.covers(w); }
    /** Arrastar a janela principal leva as que estao grudadas nela. O Styler leva as outras, menos a principal. */
    private static int rank(Window w) { String s = w instanceof JFrame f ? f.getTitle() : ""; return s.equals("Salvahelix") ? 0 : s.endsWith("Styler") ? 1 : 2; }
    static List<Window> group(Window w) {
        List<Window> l = new ArrayList<>(List.of(w)); if (rank(w) == 2) return l; for (int i = 0; i < l.size(); i++) for (Window o : Window.getWindows()) if (o instanceof JFrame && ours(o) && !l.contains(o) && rank(o) > rank(w) && touch(l.get(i).getBounds(), o.getBounds())) l.add(o); return l;
    }
    private static boolean touch(Rectangle a, Rectangle b) {
        int s = W98.S; boolean x = a.x < b.x + b.width && b.x < a.x + a.width, y = a.y < b.y + b.height && b.y < a.y + a.height; return y && (Math.abs(a.x + a.width - b.x) < s || Math.abs(b.x + b.width - a.x) < s) || x && (Math.abs(a.y + a.height - b.y) < s || Math.abs(b.y + b.height - a.y) < s);
    }
    static void move(Window w, List<Window> group, int x, int y) {
        Rectangle r = w.getBounds(); r.setLocation(x, y); Point p = snap(r, group), was = w.getLocation(); int dx = p.x - was.x, dy = p.y - was.y; if (dx == 0 && dy == 0) return;
        for (Window o : group) if (o.isShowing()) { Point q = o.getLocation(); o.setLocation(q.x + dx, q.y + dy); }
    }
    private static Rectangle screen(Window w) { GraphicsConfiguration c = w.getGraphicsConfiguration(); Rectangle r = new Rectangle(c.getBounds()); Insets i = Toolkit.getDefaultToolkit().getScreenInsets(c); r.x += i.left; r.y += i.top; r.width -= i.left + i.right; r.height -= i.top + i.bottom; return r; }
    private static int near(int best, int d) { return Math.abs(d) <= NEAR && Math.abs(d) < Math.abs(best) ? d : best; }
    private static final int FAR = 1 << 20;
    private static Point snap(Rectangle r, List<Window> group) {
        int dx = FAR, dy = FAR; Rectangle s = screen(group.get(0)); dx = near(near(dx, s.x - r.x), s.x + s.width - r.x - r.width); dy = near(near(dy, s.y - r.y), s.y + s.height - r.y - r.height);
        for (Window w : Window.getWindows()) if (ours(w) && !group.contains(w)) {
            Rectangle o = w.getBounds(); boolean tall = r.y < o.y + o.height + NEAR && o.y < r.y + r.height + NEAR, wide = r.x < o.x + o.width + NEAR && o.x < r.x + r.width + NEAR;
            int a = tall ? near(near(FAR, o.x - r.x - r.width), o.x + o.width - r.x) : FAR, b = wide ? near(near(FAR, o.y - r.y - r.height), o.y + o.height - r.y) : FAR;
            dx = near(dx, a); dy = near(dy, b); if (a != FAR) dy = near(near(dy, o.y - r.y), o.y + o.height - r.y - r.height); if (b != FAR) dx = near(near(dx, o.x - r.x), o.x + o.width - r.x - r.width);
        }
        return new Point(r.x + (dx == FAR ? 0 : dx), r.y + (dy == FAR ? 0 : dy));
    }
    /** A borda que a pessoa arrasta para mudar o tamanho. */
    static int edge(Window w, Rectangle r, int at, boolean across) {
        Rectangle s = screen(w); int d = across ? near(near(FAR, s.x - at), s.x + s.width - at) : near(near(FAR, s.y - at), s.y + s.height - at);
        for (Window x : Window.getWindows()) if (x != w && ours(x)) { Rectangle o = x.getBounds(); if (across ? r.y <= o.y + o.height + NEAR && o.y <= r.y + r.height + NEAR : r.x <= o.x + o.width + NEAR && o.x <= r.x + r.width + NEAR) d = across ? near(near(d, o.x - at), o.x + o.width - at) : near(near(d, o.y - at), o.y + o.height - at); }
        return at + (d == FAR ? 0 : d);
    }
}
