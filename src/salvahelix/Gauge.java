package salvahelix;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.*;
import java.io.*;

/** Os medidores de ponteiro, um por canal. Os mostradores sao de gravadores de verdade dos anos 70, em vetor CC0 do Wikimedia Commons, sem o ponteiro. */
final class Gauge {
    /** Medidas em pixels da imagem: o centro, onde o ponteiro comeca a aparecer, o tamanho no meio da escala e quanto ele cresce nas pontas, porque o arco nao e redondo. "box" e a parte com desenho. */
    private record Face(String file, double px, double py, double from, double solid, double length, double grow, Color needle, Rectangle box, double[] db, double[] deg) {}
    private static final Face DAY = new Face("light", 528, 622, 78, 190, 482, 58, new Color(0xC41B1B), new Rectangle(18, 18, 1030, 568), new double[] {-40, -20, -10, -6, -3, -1, 0, 1, 2, 3, 5, 6}, new double[] {-41, -39, -32, -21.1, -6.2, 5.4, 11.4, 18.1, 23.5, 29, 39, 41});
    // o centro e os angulos saem dos tracos do vetor (ponteiros/tracos.py)
    private static final Face DARK = new Face("dark", 568.6, 667.9, 95, 150, 440, 20, new Color(0xFFF2DC), new Rectangle(28, 118, 1088, 440), new double[] {-60, -40, -30, -20, -10, -5, -1, 0, 3, 5, 8, 10}, new double[] {-42.5, -38.6, -31.3, -16.6, -1.8, 6.5, 13.8, 17, 26.2, 31.3, 41, 44});
    private final Face face; private final int w, h, sw, sh; private final double k; private final Point[] at = new Point[2]; private final Point2D[] zero = new Point2D[2]; private final BufferedImage back, out; private final double[] now = {-42, -42};

    Gauge(boolean night, int w, int h) {
        face = night ? DARK : DAY; this.w = w; this.h = h; BufferedImage f; try (InputStream in = new FileInputStream(new File(Visual.dir(), "meters/" + face.file + ".png"))) { f = javax.imageio.ImageIO.read(in); } catch (IOException e) { throw new UncheckedIOException(e); }
        Rectangle b = face.box; int m = Math.max(2, Math.min(w, h) / 60); double side = Math.min((w - 3 * m) / 2. / b.width, (h - 2. * m) / b.height), tall = Math.min((w - 2. * m) / b.width, (h - 3 * m) / 2. / b.height); boolean row = side > tall * 1.35; k = Math.max(.02, row ? side : tall);
        sw = row ? (w - 3 * m) / 2 : w - 2 * m; sh = row ? h - 2 * m : (h - 3 * m) / 2; for (int i = 0; i < 2; i++) { at[i] = row ? new Point(m + i * (sw + m), m) : new Point(m, m + i * (sh + m)); zero[i] = new Point2D.Double(at[i].x + sw / 2. - b.getCenterX() * k, night ? at[i].y + sh / 2. - b.getCenterY() * k : at[i].y + sh - (b.y + b.height) * k); }
        back = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB); Graphics2D g = back.createGraphics(); smooth(g); g.setPaint(new GradientPaint(0, 0, new Color(night ? 0 : 0x3E4247), 0, h, new Color(night ? 0 : 0x1A1C1F))); g.fillRect(0, 0, w, h);
        double d = 1; while (k * d < .5) { BufferedImage n = new BufferedImage(f.getWidth() / 2, f.getHeight() / 2, BufferedImage.TYPE_INT_ARGB); Graphics2D q = n.createGraphics(); smooth(q); q.drawImage(f, 0, 0, n.getWidth(), n.getHeight(), null); q.dispose(); f = n; d *= 2; }
        for (int i = 0; i < 2; i++) if (night) { AffineTransform t = AffineTransform.getTranslateInstance(zero[i].getX(), zero[i].getY()); t.scale(k * d, k * d); g.setClip(at[i].x, at[i].y, sw, sh); g.drawImage(f, t, null); g.setClip(null); g.setColor(new Color(0x24282B)); g.draw(new RoundRectangle2D.Double(at[i].x + .5, at[i].y + .5, sw - 1, sh - 1, 16 * k, 16 * k)); } else frame(g, f, d, at[i]);
        g.dispose();
    }
    /** A moldura vai ate a borda: so as faixas lisas esticam, e a escala fica com a forma certa. */
    private void frame(Graphics2D g, BufferedImage f, double d, Point p) {
        Rectangle b = face.box; int in = (int) Math.ceil(16 * k), r = b.x + b.width, low = b.y + b.height; g.setColor(new Color(0xF8FAFC)); g.fillRect(p.x + in, p.y + in, sw - 2 * in, sh - 2 * in);
        int[] sx = {b.x, 84, 88, r - 70, r - 66, r}, sy = {b.y, 76, 80, low}, dx = new int[6], dy = {0, (int) Math.round((76 - b.y) * k), sh - (int) Math.round((low - 80) * k), sh};
        dx[1] = (int) Math.round((84 - b.x) * k); dx[2] = Math.max(dx[1], (int) Math.round(sw / 2. + (88 - b.getCenterX()) * k)); dx[3] = dx[2] + (int) Math.round((sx[3] - sx[2]) * k); dx[4] = Math.max(dx[3], sw - (int) Math.round(66 * k)); dx[5] = sw;
        for (int y = 0; y < 3; y++) for (int x = 0; x < 5; x++) if (dx[x + 1] > dx[x] && dy[y + 1] > dy[y]) g.drawImage(f, p.x + dx[x], p.y + dy[y], p.x + dx[x + 1], p.y + dy[y + 1], (int) (sx[x] / d), (int) (sy[y] / d), (int) Math.max(sx[x] / d + 1, sx[x + 1] / d), (int) Math.max(sy[y] / d + 1, sy[y + 1] / d), null);
    }
    private static void smooth(Graphics2D g) { g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE); }
    private double angle(double db) { double[] x = face.db, y = face.deg; if (db <= x[0]) return y[0]; for (int i = 1; i < x.length; i++) if (db < x[i]) return y[i - 1] + (y[i] - y[i - 1]) * (db - x[i - 1]) / (x[i] - x[i - 1]); return y[y.length - 1]; }

    /** O zero da escala fica em -14 dB, a media de uma musica com os picos perto do maximo. O ponteiro leva uns 300 ms para chegar, como nos de verdade. */
    void step(float[] p, float fps, int[] rgb) { int n = Math.min(1600, p.length / 2), from = p.length / 2 - n; double e = 1 - Math.exp(-9 / fps); for (int c = 0; c < 2; c++) { double s = 0; for (int i = from; i < from + n; i++) s += p[i * 2 + c] * p[i * 2 + c]; now[c] += (angle(10 * Math.log10(s / n + 1e-9) + 14) - now[c]) * e; } draw(rgb); }
    /** Para os testes: os dois ponteiros num valor da escala. */
    void show(double left, double right, int[] rgb) { now[0] = angle(left); now[1] = angle(right); draw(rgb); }
    private void draw(int[] rgb) {
        Graphics2D g = out.createGraphics(); g.drawImage(back, 0, 0, null); smooth(g); Color q = face.needle, none = new Color(q.getRed(), q.getGreen(), q.getBlue(), 0);
        for (int c = 0; c < 2; c++) {
            double t = Math.toRadians(now[c]), sx = Math.sin(t) * k, sy = -Math.cos(t) * k, x = zero[c].getX() + face.px * k, y = zero[c].getY() + face.py * k, far = face.length + face.grow * Math.pow(now[c] / 40, 2), s = 7 * k; Point2D a = new Point2D.Double(x + face.from * sx, y + face.from * sy), b = new Point2D.Double(x + far * sx, y + far * sy);
            int edge = (int) Math.ceil((face == DAY ? 36 : 2) * k); g.setClip(at[c].x, at[c].y, sw, sh - edge); g.setStroke(new BasicStroke((float) Math.max(1.1, 7 * k), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER)); float solid = (float) ((face.solid - face.from) / (far - face.from));
            if (face == DAY) { g.setPaint(new LinearGradientPaint(new Point2D.Double(a.getX() + s, a.getY() + s), new Point2D.Double(b.getX() + s, b.getY() + s), new float[] {0, solid, 1}, new Color[] {new Color(0, 0, 0, 0), new Color(0, 0, 0, 40), new Color(0, 0, 0, 40)})); g.draw(new Line2D.Double(a.getX() + s, a.getY() + s, b.getX() + s, b.getY() + s)); }
            g.setPaint(new LinearGradientPaint(a, b, new float[] {0, solid, 1}, new Color[] {none, q, q})); g.draw(new Line2D.Double(a, b));
        }
        g.dispose(); System.arraycopy(((DataBufferInt) out.getRaster().getDataBuffer()).getData(), 0, rgb, 0, rgb.length);
    }
}
