package salvahelix;

import java.util.Arrays;

/** Os visuais simples, de barras e de ondas. Desenha em pixels da epoca, no tamanho pedido. */
final class Scope {
    static final int SEGMENTS = 0, THIN = 1, FIRE = 2, REFLEX = 3, CENTER = 4, WHEEL = 5, PANEL = 6, STEREO = 7, MOUNTAINS = 8, HEAT = 9, NEEDLES = 10, NIGHT = 11;
    static final int LINE = 12, SOLID = 13, DOTS = 14, SCREEN = 15, CHANNELS = 16, RING = 17, RIBBON = 18, ECHO = 19, VECTOR = 20, RECORDER = 21, COUNT = 22;
    private static final int N = 2048; private static final double LOW = 45, HIGH = 14000;
    private static final float[] HANN = new float[N]; static { for (int i = 0; i < N; i++) HANN[i] = (float) (.5 - .5 * Math.cos(2 * Math.PI * i / (N - 1))); }

    final int kind, w, h; final int[] rgb; private final float[] re = new float[N], im = new float[N], mag = new float[N / 2], magR = new float[N / 2]; private float[] level = {}, peak = {}, hold = {}, other = {}, right = {};
    private float fps, turn, amp = 1, most = .6f; private Gauge gauge; private int frame; private float[] heat; private int[] back; private final java.util.ArrayDeque<float[]> past = new java.util.ArrayDeque<>();
    Scope(int kind, int w, int h) { this.kind = kind; this.w = w; this.h = h; rgb = new int[w * h]; }
    static int need() { return N; }

    /** As ultimas N amostras, esquerda e direita alternadas, de -1 a 1. */
    void step(float[] p, float rate) {
        fps = rate; frame++; turn += .25f / fps;
        if (kind < NEEDLES) spectrum(p); float[] q; boolean keep = kind == SCREEN || kind == RING || kind == VECTOR || kind == ECHO || kind == HEAT || kind == RECORDER; if (!keep) Arrays.fill(rgb, 0);
        if (kind >= LINE && kind < VECTOR) { float top = .02f; int z = start(p, 1000) * 2; for (int i = z; i < Math.min(p.length, z + 2000); i++) top = Math.max(top, Math.abs(p[i])); /* so o trecho que aparece */ amp += (Math.min(6, .9f / top) - amp) * (amp * top > 1 ? .8f : .3f); q = p.clone(); for (int i = 0; i < p.length; i++) q[i] = Math.max(-1, Math.min(1, p[i] * amp)); p = q; }
        switch (kind) {
            case SEGMENTS -> segments(); case THIN -> thin(); case FIRE -> fire(); case REFLEX -> reflex(); case CENTER -> center(); case WHEEL -> wheel(); case PANEL -> panel(); case STEREO -> stereo(); case MOUNTAINS -> mountains(); case HEAT -> heat(); case NEEDLES, NIGHT -> { if (gauge == null) gauge = new Gauge(kind == NIGHT, w, h); gauge.step(p, fps, rgb); }
            case LINE -> line(p, 0x00E000); case SOLID -> solid(p); case DOTS -> dots(p); case SCREEN -> screen(p); case CHANNELS -> channels(p); case RING -> ring(p); case RIBBON -> ribbon(p); case ECHO -> echo(p); case VECTOR -> vector(p); default -> recorder(p);
        }
    }

    // ---------- espectro ----------
    private void spectrum(float[] p) {
        boolean two = kind == STEREO; for (int i = 0; i < N; i++) { float a = p[i * 2], b = p[i * 2 + 1]; re[i] = (two ? a : (a + b) * .5f) * HANN[i]; im[i] = two ? b * HANN[i] : 0; } fft(re, im);
        for (int i = 1; i < N / 2; i++) { // dois canais em uma conta so: a parte par e a esquerda, a impar e a direita
            if (!two) { mag[i] = re[i] * re[i] + im[i] * im[i]; continue; } int j = N - i; float a = (re[i] + re[j]) / 2, b = (im[i] - im[j]) / 2, c = (im[i] + im[j]) / 2, d = (re[j] - re[i]) / 2; mag[i] = a * a + b * b; magR[i] = c * c + d * d;
        }
    }
    /** Enche "level" com n faixas, de 45 Hz a 14 kHz em passos iguais para o ouvido, com os picos que caem devagar. */
    private float[] bands(int n, float fall) {
        if (level.length != n) { level = new float[n]; peak = new float[n]; hold = new float[n]; other = new float[n]; right = new float[n]; }
        float top = 0; for (int b = 0; b < n; b++) top = Math.max(top, other[b] = band(mag, b, n)); most = Math.max(Math.max(.45f, top), most - .05f / fps); // o ponto mais alto chega perto do topo da janela
        for (int b = 0; b < n; b++) { level[b] = Math.max(Math.min(1, other[b] / most * .96f), level[b] - fall / fps); if (level[b] >= peak[b]) { peak[b] = level[b]; hold[b] = .5f; } else if ((hold[b] -= 1 / fps) < 0) peak[b] = Math.max(level[b], peak[b] - .6f / fps); }
        return level;
    }
    private static float band(float[] m, int b, int n) {
        double a = LOW * Math.pow(HIGH / LOW, b / (double) n) * N / 44100, z = LOW * Math.pow(HIGH / LOW, (b + 1) / (double) n) * N / 44100; float v = 0;
        if (z - a < 1.5) { double c = (a + z) / 2; int i = (int) c; float t = (float) (c - i); v = m[i] * (1 - t) + m[i + 1] * t; } else for (int i = Math.max(1, (int) a); i <= Math.min(N / 2 - 1, (int) z); i++) v = Math.max(v, m[i]);
        return clip((float) (10 * Math.log10(v / (N * N / 16f) + 1e-9) + b * 22. / n + 50) / 46);
    }
    private void segments() {
        int n = Math.max(8, Math.min(28, w / 15)), rows = (h - 3) / 3, base = h - 2; float[] v = bands(n, 1.6f);
        for (int b = 0; b < n; b++) { int x = 2 + b * (w - 2) / n, bw = 2 + (b + 1) * (w - 2) / n - x - 2, k = Math.round(v[b] * rows), q = Math.round(peak[b] * rows); for (int r = 0; r < k; r++) box(x, base - (r + 1) * 3 + 1, bw, 2, traffic(r / (float) rows)); if (q > 0) box(x, base - Math.min(q + 1, rows) * 3 + 1, bw, 2, 0xC0C0C0); }
    }
    private void thin() {
        int n = (w - 1) / 3, x0 = (w - n * 3 + 1) / 2, high = h - 3; float[] v = bands(n, 1.4f); for (int b = 0; b < n; b++) { int x = x0 + b * 3, k = Math.round(v[b] * high); for (int y = 0; y < k; y++) { int c = mix(0x1030A0, 0x40F0FF, y / (float) high); rgb[(h - 2 - y) * w + x] = c; rgb[(h - 2 - y) * w + x + 1] = c; } int q = Math.round(peak[b] * high); if (q > 0) box(x, h - 2 - q, 2, 1, 0xFFFFFF); }
    }
    private static final int[] FLAME = new int[256]; static { for (int i = 0; i < 256; i++) FLAME[i] = i < 64 ? mix(0, 0x701000, i / 64f) : i < 128 ? mix(0x701000, 0xF06000, (i - 64) / 64f) : i < 200 ? mix(0xF06000, 0xFFE040, (i - 128) / 72f) : mix(0xFFE040, 0xFFFFE0, (i - 200) / 55f); }
    private void fire() {
        if (heat == null) heat = new float[w * (h + 2)]; float[] v = bands(Math.max(8, w / 6), 2.2f); java.util.concurrent.ThreadLocalRandom r = java.util.concurrent.ThreadLocalRandom.current(); float cool = 150f / h;
        for (int s = 0; s < 2; s++) {
            for (int x = 0; x < w; x++) { float a = at(v, x / (float) w); heat[(h + 1) * w + x] = heat[h * w + x] = r.nextFloat() < .75f ? 40 + a * a * 330 : a * 120; }
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int i = (y + 1) * w + x; float a = (heat[i] + heat[x > 0 ? i - 1 : i] + heat[x < w - 1 ? i + 1 : i] + heat[i + (y < h ? w : 0)]) / 4 - cool * r.nextFloat() * 1.6f; heat[y * w + x] = a < 0 ? 0 : a; }
        }
        for (int i = 0; i < w * h; i++) rgb[i] = FLAME[Math.min(255, (int) heat[i])];
    }
    private void reflex() {
        int n = Math.max(12, Math.min(48, w / 8)), base = h * 7 / 10; float[] v = bands(n, 1.5f);
        for (int b = 0; b < n; b++) { int x = 2 + b * (w - 3) / n, bw = 2 + (b + 1) * (w - 3) / n - x - 1, k = Math.round(v[b] * (base - 2)), c = hue(b / (float) n * .85f, 1); box(x, base - k, bw, k, c); for (int y = 0; y < k * 2 / 5 && base + 2 + y < h; y++) box(x, base + 2 + y, bw, 1, mix(c, 0, Math.min(1, .5f + y / (float) (h - base) * .5f))); }
    }
    private void center() {
        int n = Math.max(10, w / 10), mid = h / 2; float[] v = bands(n, 1.5f);
        for (int b = 0; b < n; b++) { int k = Math.max(1, Math.round(v[b] * (mid - 2))), a = b * (w / 2) / n, z = (b + 1) * (w / 2) / n; for (int y = 0; y < k; y++) { int c = mix(0xF02080, 0x6030FF, y / (float) (mid - 2)); for (int s = 0; s < 2; s++) { int x = s == 0 ? w / 2 - z + 1 : w / 2 + a; box(x, mid - 1 - y, z - a - 1, 1, c); box(x, mid + y, z - a - 1, 1, c); } } }
    }
    private void wheel() {
        int n = 60; float[] v = bands(n / 2, 1.5f); float cx = w / 2f, cy = h / 2f, in = Math.min(w, h) * .2f, out = Math.min(w, h) * .3f - 2;
        for (int b = 0; b < n; b++) { float a = v[b < n / 2 ? b : n - 1 - b]; double t = (b + .5) * 2 * Math.PI / n - Math.PI / 2 + turn; int c = hue(b < n / 2 ? b * 1.6f / n : (n - 1 - b) * 1.6f / n, 1); float r1 = in + 2 + a * out; for (int k = -1; k < 2; k++) { double u = t + k * .016; draw(cx + in * Math.cos(u), cy + in * Math.sin(u), cx + r1 * Math.cos(u), cy + r1 * Math.sin(u), c); } }
    }
    private void panel() {
        int cell = Math.max(5, Math.min(w / 40, h / 20)), n = (w - 4) / cell, rows = (h - 4) / cell, x0 = (w - n * cell) / 2, y0 = (h - rows * cell) / 2; float[] v = bands(n, 1.8f);
        for (int b = 0; b < n; b++) { int k = Math.round(v[b] * rows), q = Math.round(peak[b] * rows); for (int r = 0; r < rows; r++) { boolean on = r < k || r == q - 1; disc(x0 + b * cell, y0 + (rows - 1 - r) * cell, cell - 1, on ? (r >= rows * 4 / 5 ? 0xFF3020 : 0xFF9000) : 0x281000); } }
    }
    private void stereo() {
        int n = Math.max(12, h / 7), mid = w / 2; float[] v = bands(n, 1.5f); for (int b = 0; b < n; b++) right[b] = Math.max(Math.min(1, band(magR, b, n) / most * .96f), right[b] - 1.5f / fps);
        for (int b = 0; b < n; b++) { int y = 1 + (n - 1 - b) * (h - 1) / n, bh = (n - b) * (h - 1) / n - (n - 1 - b) * (h - 1) / n - 1, a = Math.round(v[b] * (mid - 4)), c = Math.round(right[b] * (mid - 4)); for (int x = 0; x < a; x += 3) box(mid - 3 - x, y, 2, bh, mix(0x00A060, 0x80FFC0, x / (float) mid)); for (int x = 0; x < c; x += 3) box(mid + 1 + x, y, 2, bh, mix(0x2060D0, 0xA0D0FF, x / (float) mid)); }
    }
    private void mountains() {
        int n = Math.max(24, w / 6), rows = 22; float[] v = bands(n, 3); if (frame % 2 == 0 || past.isEmpty()) { past.addFirst(v.clone()); if (past.size() > rows) past.removeLast(); }
        float[][] l = past.toArray(new float[0][]); for (int k = l.length - 1; k >= 0; k--) { // de tras para a frente, cada linha tapa as outras
            float t = k / (float) rows; int x0 = (int) (w * .15f * t) + 1, ww = w - 2 * x0, base = (int) (h - 2 - (h * .66f) * t), c = mix(0xFFFFFF, 0x103050, t), was = base; float high = h * .52f * (1 - t * .5f);
            for (int x = 0; x < ww; x++) { float u = x / (float) ww, e = Math.min(1, Math.min(u, 1 - u) * 8); int y = Math.max(0, base - Math.round(at(l[k], u) * high * e)); for (int i = y; i <= base; i++) rgb[i * w + x0 + x] = 0; for (int i = Math.min(x == 0 ? y : was, y); i <= Math.max(x == 0 ? y : was, y); i++) rgb[i * w + x0 + x] = c; was = y; }
        }
    }
    private void heat() { int s = Math.max(1, Math.round(w / 5f / fps)); for (int y = 0; y < h; y++) System.arraycopy(rgb, y * w + s, rgb, y * w, w - s); float[] v = bands(h, 99); for (int y = 0; y < h; y++) { float a = v[h - 1 - y]; int c = a < .3f ? mix(0, 0x200080, a / .3f) : a < .6f ? mix(0x200080, 0xE02060, (a - .3f) / .3f) : a < .85f ? mix(0xE02060, 0xFFC020, (a - .6f) / .25f) : mix(0xFFC020, 0xFFFFFF, (a - .85f) / .15f); for (int x = w - s; x < w; x++) rgb[y * w + x] = c; } }
    // ---------- ondas ----------
    private static float mono(float[] p, int i) { return (p[i * 2] + p[i * 2 + 1]) * .5f; }
    /** A onda comeca sempre na subida, para nao tremer. */
    private static int start(float[] p, int len) { int best = 0; float high = 0; for (int i = 8; i < N - len; i++) if (mono(p, i - 1) < 0 && mono(p, i) >= 0) { float m = 0; for (int k = 0; k < 24 && i + k < N; k += 4) m += mono(p, i + k); if (m > high) { high = m; best = i; } } return best; }
    /** A altura da onda em cada coluna, com n amostras na largura. */
    private float[] wave(float[] p, int n, int side) { int s = start(p, n); float[] v = new float[w]; for (int x = 0; x < w; x++) { float c = s + x * (n - 2f) / w; int i = (int) c; float t = c - i, a = side < 0 ? mono(p, i) : p[i * 2 + side], b = side < 0 ? mono(p, i + 1) : p[i * 2 + 2 + side]; v[x] = Math.max(-1, Math.min(1, a * (1 - t) + b * t)); } return v; }
    private void trace(float[] v, int mid, float amp, int c, boolean add) { int was = mid - Math.round(v[0] * amp); for (int x = 0; x < w; x++) { int y = mid - Math.round(v[x] * amp); for (int k = Math.max(0, Math.min(was, y)); k <= Math.min(h - 1, Math.max(was, y)); k++) { int i = k * w + x; rgb[i] = add ? plus(rgb[i], c) : c; } was = y; } }
    private void line(float[] p, int c) { trace(wave(p, 1000, -1), h / 2, h * .47f, c, false); }
    private void solid(float[] p) { float[] v = wave(p, 1000, -1); int mid = h / 2; for (int x = 0; x < w; x++) { int k = Math.round(v[x] * h * .48f); for (int i = 0; i <= Math.abs(k); i++) rgb[(mid - (k < 0 ? -i : i)) * w + x] = mix(0x103080, 0x60C0FF, i / (h * .48f)); } }
    private void dots(float[] p) { float[] v = wave(p, 1200, -1); int s = Math.max(4, w / 64); for (int x = s / 2; x < w - 2; x += s) { int y = h / 2 - Math.round(v[x] * h * .46f); box(x, y, 2, 2, hue(.12f + Math.abs(v[x]) * .4f, 1)); box(x, h / 2, 1, 1, 0x404040); } }
    private void screen(float[] p) {
        fade(.55f); int g = Math.max(12, h / 8), cx = w / 2 % g, cy = h / 2 % g; for (int y = cy; y < h; y += g) for (int x = 0; x < w; x++) low(y * w + x, y == h / 2 ? 0x0C4C2C : 0x08301C); for (int x = cx; x < w; x += g) for (int y = 0; y < h; y++) low(y * w + x, x == w / 2 ? 0x0C4C2C : 0x08301C);
        float[] v = wave(p, 900, -1); trace(v, h / 2, h * .45f, 0x208050, true); trace(v, h / 2 + 1, h * .45f, 0x208050, true); trace(v, h / 2, h * .45f, 0x60FFB0, true);
    }
    private void channels(float[] p) { trace(wave(p, 1000, 0), h / 4, h * .22f, 0xFFC020, false); trace(wave(p, 1000, 1), h * 3 / 4, h * .22f, 0x40B0FF, false); box(0, h / 2, w, 1, 0x303030); }
    private void ring(float[] p) { fade(.8f); circle(p, Math.min(w, h) * .34f, Math.min(w, h) * .16f, hue(turn * .4f, 1)); }
    private void circle(float[] p, float r, float amp, int c) {
        int n = 180, s = start(p, 1000); double ox = 0, oy = 0; for (int i = 0; i <= n; i++) { float u = i / (float) n, v = mono(p, s + (int) (u * 900)), e = Math.min(1, (1 - u) * 6); v = v * e + mono(p, s) * (1 - e); double t = u * 2 * Math.PI - Math.PI / 2, q = r + v * amp, x = w / 2. + q * Math.cos(t), y = h / 2. + q * Math.sin(t); if (i > 0) draw(ox, oy, x, y, c); ox = x; oy = y; }
    }
    private void ribbon(float[] p) { past.addFirst(wave(p, 700, -1)); if (past.size() > 14) past.removeLast(); float[][] l = past.toArray(new float[0][]); for (int k = l.length - 1; k >= 0; k--) { float[] v = l[k]; int c = mix(hue(k / 14f * .8f, 1), 0, k / 22f), off = Math.round((k - 7) * h / 60f); trace(v, h / 2 + off, h * .36f * (1 - k / 28f), c, false); } }
    /** O quadro anterior cresce e escurece, e a onda nova entra no meio. */
    private void echo(float[] p) {
        if (back == null) back = new int[w * h]; System.arraycopy(rgb, 0, back, 0, rgb.length); float cx = w / 2f, cy = h / 2f, z = .945f, co = (float) Math.cos(.02) * z, si = (float) Math.sin(.02) * z;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { float dx = x - cx, dy = y - cy; float u = cx + dx * co - dy * si, v = cy + dx * si + dy * co; int i = (int) u, j = (int) v; if (u < 0 || v < 0 || i >= w - 1 || j >= h - 1) { rgb[y * w + x] = 0; continue; } int s = (int) ((u - i) * 256), t = (int) ((v - j) * 256), k = j * w + i, a = back[k], b = back[k + 1], c = back[k + w], d = back[k + w + 1], r = 0; for (int z8 = 0; z8 <= 16; z8 += 8) { int m = (a >> z8 & 255) * (256 - s) + (b >> z8 & 255) * s, n = (c >> z8 & 255) * (256 - s) + (d >> z8 & 255) * s; r |= Math.min(255, (int) (((long) m * (256 - t) + (long) n * t) * 252 >> 24)) << z8; } rgb[y * w + x] = r; }
        circle(p, Math.min(w, h) * .12f, Math.min(w, h) * .12f, hue(turn * .8f, 1));
    }
    private void vector(float[] p) { fade(.72f); float k = Math.min(w, h) * .46f; double ox = 0, oy = 0; for (int i = N - 1400; i < N; i += 2) { float a = p[i * 2], b = p[i * 2 + 1]; double x = w / 2. + (b - a) * 2.6 * k, y = h / 2. - (a + b) * .8 * k; if (i > N - 1400) glow(ox, oy, x, y, 0x184858); ox = x; oy = y; } }
    private void recorder(float[] p) { int s = Math.max(1, Math.round(w / 6f / fps)), n = Math.round(44100 / fps), mid = h / 2; for (int y = 0; y < h; y++) { System.arraycopy(rgb, y * w + s, rgb, y * w, w - s); for (int x = w - s; x < w; x++) rgb[y * w + x] = y == mid ? 0x00FF00 : 0; } for (int x = 0; x < s; x++) { float m = 0; for (int i = N - n + x * n / s; i < N - n + (x + 1) * n / s; i++) if (i >= 0) m = Math.max(m, Math.abs(mono(p, i))); int k = Math.round(Math.min(1, m) * h * .46f); for (int y = mid - k; y <= mid + k; y++) rgb[y * w + w - s + x] = 0x00FF00; } }

    // ---------- desenho ----------
    private static float clip(float v) { return Math.max(0, Math.min(1, v)); }
    private static float at(float[] v, float u) { float c = u * (v.length - 1); int i = Math.min(v.length - 2, (int) c); return v[i] + (v[i + 1] - v[i]) * (c - i); }
    private static int traffic(float v) { return v < .5f ? mix(0x00A000, 0xE0E000, v * 2) : mix(0xE0E000, 0xE00000, v * 2 - 1); }
    static int mix(int a, int b, float t) { int c = 0; for (int s = 0; s <= 16; s += 8) c |= Math.round((a >> s & 255) * (1 - t) + (b >> s & 255) * t) << s; return c; }
    private static int hue(float t, float v) { return java.awt.Color.HSBtoRGB(t, .85f, v) & 0xFFFFFF; }
    private static int plus(int a, int b) { return Math.min(255, (a >> 16 & 255) + (b >> 16 & 255)) << 16 | Math.min(255, (a >> 8 & 255) + (b >> 8 & 255)) << 8 | Math.min(255, (a & 255) + (b & 255)); }
    private static int dim(int c, int k) { return ((c >> 16 & 255) * k >> 8) << 16 | ((c >> 8 & 255) * k >> 8) << 8 | (c & 255) * k >> 8; }
    private void fade(float k) { int q = Math.round(k * 256); for (int i = 0; i < rgb.length; i++) rgb[i] = dim(rgb[i], q); }
    private void low(int i, int c) { if ((rgb[i] >> 8 & 255) < (c >> 8 & 255)) rgb[i] = c; }
    private void box(int x, int y, int bw, int bh, int c) { int a = Math.max(0, x), b = Math.min(w, x + bw); if (a < b) for (int j = Math.max(0, y); j < Math.min(h, y + bh); j++) Arrays.fill(rgb, j * w + a, j * w + b, c); }
    private void disc(int x, int y, int d, int c) { box(x + 1, y, d - 2, d, c); box(x, y + 1, d, d - 2, c); }
    private void dot(double x, double y, int c) { int i = (int) Math.round(x), j = (int) Math.round(y); if (i >= 0 && j >= 0 && i < w && j < h) rgb[j * w + i] = c; }
    private void draw(double x0, double y0, double x1, double y1, int c) { int n = (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0))); for (int i = 0; i <= n; i++) dot(x0 + (x1 - x0) * i / Math.max(1, n), y0 + (y1 - y0) * i / Math.max(1, n), c); }
    private void glow(double x0, double y0, double x1, double y1, int c) { int n = Math.max(1, (int) Math.ceil(Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)))); for (int i = 0; i < n; i++) { int x = (int) Math.round(x0 + (x1 - x0) * i / n), y = (int) Math.round(y0 + (y1 - y0) * i / n); if (x >= 0 && y >= 0 && x < w && y < h) rgb[y * w + x] = plus(rgb[y * w + x], c); } }
    static void fft(float[] re, float[] im) {
        int n = re.length; for (int i = 1, j = 0; i < n; i++) { int b = n >> 1; for (; (j & b) != 0; b >>= 1) j ^= b; j ^= b; if (i < j) { float t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; } }
        for (int len = 2; len <= n; len <<= 1) { double a = -2 * Math.PI / len; for (int k = 0; k < len / 2; k++) { float c = (float) Math.cos(a * k), s = (float) Math.sin(a * k); for (int i = k; i < n; i += len) { int j = i + len / 2; float x = re[j] * c - im[j] * s, y = re[j] * s + im[j] * c; re[j] = re[i] - x; im[j] = im[i] - y; re[i] += x; im[i] += y; } } }
    }
}
