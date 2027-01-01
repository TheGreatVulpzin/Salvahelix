package salvahelix;

import java.util.Random;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

/**
 * O visual Geiss, em Java. Cada quadro passa por um mapa que puxa os pixels para outro lugar e
 * escurece um pouco. A onda do som entra por cima, e uma paleta sorteada da as cores.
 *
 * Copyright (c) 1998-2022 Ryan Geiss: Geiss original (licenca BSD de 3 clausulas).
 * Copyright (c) 2026 Nicolas Jalibert: GeissOxide, o port em Rust que serviu de base (BSD de 3 clausulas).
 */
final class Geiss {
    private static final int[] MODE = {0, 3, 3, 3, 3, 5, 5, 5, 5, 5, 3, 3, 1, 3, 3, 2, 3, 4, 3, 3, 3, 3, 3, 3, 3, 3};
    private static final float[] DWINDLE = {1, 1, 1, .99f, .98f, .99f, 1, .985f, .96f, .985f, 1, 1, .915f, .98f, .98f, 1, .98f, 1, 1, 1, .98f, .98f, .98f, .98f, 1, 1};
    private static final int CUT = 4, SWITCH = 400, BLEND = 18, WAVES = 5, PAST = 30;
    private static final float TAU = (float) (Math.PI * 2);

    final int w, h; final int[] rgb; private final Random r;
    private byte[] now, old; private Map map; private Future<Map> next;
    private int waveform, blends; private int[] pal, palFrom, palTo;
    private float floatframe, modeFrames, autoSwitch = SWITCH * 2, fps = 30; private int frame;

    Geiss(int w, int h, long seed) {
        this.w = w; this.h = h; r = new Random(seed); rgb = new int[w * h]; now = new byte[w * h]; old = new byte[w * h];
        buf = Math.max(w * 2, (314 + 50) * 2 + 20); raw = new float[buf]; wave = new float[buf + w * 4];
        map = new Map(draw(), false); map.build(); pal = palFrom = palTo = palette(false); pick(map.mode, false); waveform = waveform(map.mode); prepare();
    }
    /** Quantos pares de amostras o quadro usa. */
    int need() { return buf / 2 + w / 2; }
    String about() { return "modo " + map.mode + ", onda " + waveform; }
    /** Quem usa a classe escolhe o efeito, de 1 a 25; a musica nao troca sozinha. */
    private int want = -1; private boolean go;
    static final int EFFECTS = 25;
    Geiss(int w, int h, long seed, int mode) { this(w, h, seed); show(mode); }
    void show(int mode) { want = mode; go = true; prepare(); }
    int mode() { return map.mode; }

    /** Desenha um quadro com as ultimas amostras, esquerda e direita alternadas, de -1 a 1. */
    void step(float[] pcm, float rate) {
        fps = fps * .95f + rate * .05f; modeFrames++; floatframe += 1.6f * Math.min(47 / fps, 1); frame++;
        before(); dwindle(DWINDLE[map.mode]);
        byte[] a = now, b = old; int[] o = map.at, k = map.weight; for (int i = CUT * w, e = (h - CUT) * w; i < e; i++) { int p = o[i], q = k[i]; b[i] = (byte) ((q >>> 24) * (a[p] & 255) + (q >> 16 & 255) * (a[p + 1] & 255) + (q >> 8 & 255) * (a[p + w] & 255) + (q & 255) * (a[p + w + 1] & 255) >> 8); }
        now = b; old = a; listen(pcm); after(); wave(base()); schedule();
        if (blends > 0) { blends--; pal = blend(palFrom, palTo, 1 - blends / (float) BLEND); }
        byte[] n = now; for (int i = CUT * w, e = (h - CUT) * w; i < e; i++) rgb[i] = pal[n[i] & 255];
    }

    // ---------- sorteios ----------
    private float rnd(double lo, double range) { return (float) (lo + range * r.nextInt(1000) * .001); }
    private int draw() { int sum = 0; for (int m : MODE) sum += m; int a = r.nextInt(sum); for (int i = 1; i < MODE.length; i++) { if (a < MODE[i]) return i; a -= MODE[i]; } return 25; }
    private int waveform(int mode) {
        int n; do n = r.nextInt(WAVES * 3 - 1) / 3 + 1; while (mode == 6 && n == 5 || mode == 12 && n == 4 || mode == 14 && (n == 3 || n == 4));
        return on[NUCLIDE] && r.nextInt(7) > 2 ? 0 : mode == 10 ? 1 : mode == 15 && r.nextInt(5) == 0 ? 5 : n;
    }
    /** O proximo mapa fica pronto em outra linha de execucao. */
    private void prepare() { Map m = new Map(want > 0 ? want : draw(), on[NUCLIDE]); FutureTask<Map> t = new FutureTask<>(m::build, m); Thread q = new Thread(t, "geiss"); q.setDaemon(true); q.start(); next = t; bigBeat0 = 1.1f; }
    private void schedule() {
        if (!next.isDone() || want > 0 ? !go || !next.isDone() : modeFrames < autoSwitch) return; if (want < 0 && beatMode && !bigBeat) { bigBeat0 -= .2f / autoSwitch; return; } go = false;
        try { map = next.get(); } catch (Exception e) { prepare(); return; }
        pick(map.mode, !silent); waveform = waveform(map.mode); modeFrames = 0; autoSwitch = SWITCH * Math.max(10, Math.min(120, fps)) / 30;
        if (map.mode == 1 && r.nextInt(2) == 0) solar(500); palFrom = pal; palTo = palette(silent); blends = BLEND; if (want < 0) prepare();
    }

    // ---------- mapas ----------
    /** De onde vem cada pixel (canto de cima, a esquerda) e o peso dos quatro vizinhos. */
    private final class Map {
        final int mode, cx, cy; final int[] at = new int[w * h], weight = new int[w * h]; private final boolean nuclide; private final Random q = new Random(r.nextLong());
        private float s1 = 1, s2 = 1, t1, t2, f1, f2, f3, damp; private int sum = 253; private final float[][] charge = new float[5][5];
        Map(int m, boolean nuc) {
            mode = m; nuclide = nuc; float total = 253, prot = w > 640 ? 640f / w : 1;
            switch (m) {
                case 1 -> { s1 = s2 = .985f - .12f * (float) Math.pow(r.nextInt(1000) * .001, 2); t1 = t2 = rnd(.01, .01); if (s1 > .97 && r.nextInt(3) == 1) t1 = -t1; }
                case 2 -> { s1 = rnd(1, .02); t1 = rnd(.02, .07); } case 3 -> { s1 = s2 = rnd(.85, .1); t1 = t2 = rnd(.01, .015); }
                case 5 -> t1 = t2 = rnd(.01, .03);
                case 6 -> { for (float[] c : charge) { float d = r.nextInt(628) * .01f, f = 1 + r.nextInt(80) * .01f; c[0] = r.nextInt(w * 10) * .1f; c[1] = CUT + r.nextInt((h - CUT * 2) * 10) * .1f; c[2] = (float) Math.cos(d) * f; c[3] = (float) Math.sin(d) * f; c[4] = r.nextInt(3); } }
                case 7 -> t1 = t2 = rnd(.01, .01); case 8 -> t1 = t2 = rnd(0, .05); case 9 -> { s1 = s2 = (rnd(.8, .25) - 1) * prot + 1; t1 = t2 = rnd(.01, .03); }
                case 11 -> { s1 = s2 = rnd(1.008, .008); t1 = t2 = rnd(.12, .06); t1 *= -.6f; t2 *= .1f; s1 *= .99f; s2 *= 1.01f; }
                case 12 -> total *= .98f; case 15 -> t1 = t2 = rnd(0, .04) + rnd(0, .045); default -> t1 = t2 = rnd(.007, .02);
            }
            if (r.nextInt(2) == 1) { t1 = -t1; t2 = -t2; }
            switch (m) {
                case 5 -> { f1 = rnd(.05, .05) + rnd(0, .07); f2 = .99f - rnd(0, .01) - rnd(0, .02); } case 7 -> { f1 = rnd(.92, .01); f2 = rnd(.0006, .0005); }
                case 8 -> f1 = (float) Math.pow(rnd(0, 1), 4) * 8 + 1.5f; case 9 -> { f1 = rnd(.98, .01); f2 = rnd(.0009, .0012); } case 13 -> f1 = rnd(.92, .16);
                case 15 -> { f3 = rnd(.05, .05); f1 = 2 + r.nextInt(5); f2 = rnd(.92, .06); } default -> { f1 = rnd(.92, .05); f2 = rnd(.0009, .0012); }
            }
            t1 *= .6f; t2 *= .6f; int px = w * h; float res = px <= 320 * 240 ? 250 : px <= 400 * 300 ? 251 : px <= 512 * 384 ? 252 : px <= 800 * 600 ? 253 : px <= 1280 * 960 ? 254 : 255;
            damp = m == 3 || m == 6 || m > 16 ? 1 : .5f; if (fps >= 10 && fps <= 120) damp *= 30 / fps; sum = (int) (total * res / 256); cx = w / 2 - 1 + r.nextInt(60) - 30; cy = h / 2 - 1 + r.nextInt(30) - 15;
        }
        void build() {
            float mult = 640f / w, prot = w > 640 ? 640f / w : 1, half = mode <= 16 ? 1 : .5f * w, ca = (float) Math.cos(t1), sa = (float) Math.sin(t1), cb = (float) Math.cos(t2), sb = (float) Math.sin(t2); int lo = w * 2, hi = w * (h - 3) - 1; boolean dither = mode == 1 || mode == 9 || mode == 11;
            if (mode == 24) { ca = (float) Math.cos(.05); sa = (float) Math.sin(.05); }
            for (int y = CUT; y < h - CUT; y++) for (int x = 0; x < w; x++) {
                float dx = x - cx, dy = y - cy, rad = (float) Math.sqrt(dx * dx + dy * dy), z = s1;
                if (mode <= 16) { float k = rad * mult; switch (mode) {
                    case 3 -> z = .95f - dy * (480f / h) * .0005f; case 4 -> z = .9f + k * .0025f * .14f; case 5 -> { float v = k / 200; v = nuclide ? v * 1.7f : (float) Math.sqrt(v); z = (f2 - f1 * v - 1) * prot + 1; }
                    case 7 -> z = (f1 - rad * f2 * mult - 1) * prot + 1 + q.nextInt(100) * .0005f; case 8 -> z = .85f + .1f * (float) Math.sin(Math.sqrt(k) * f1); case 9 -> z = (f1 - rad * f2 * mult - 1) * prot + 1;
                    case 13 -> z = (1.04f - k * (float) Math.sqrt(k) * .00025f * .14f - 1) * f1 + 1; case 14 -> z = .9f + .2f * (float) Math.cos(dy * 12 / (h + q.nextInt(1024) / 1024f)); case 15 -> z = f2 + f3 * (float) Math.sin(Math.atan2(dy, dx) * f1); case 16 -> z = Math.max(-1.5f, 1.05f - k * k * .00025f * .09f); default -> { } } }
                else { dx *= 2f / w; dy *= 2f / w; float k = (float) Math.sqrt(dx * dx + dy * dy); z = switch (mode) {
                    case 17 -> .97f - dy * dy * .4f; case 18 -> .97f - dx * dx * .4f; case 19 -> 1.04f - .25f * k; case 20 -> 1.15f - (float) Math.sqrt(dy + 1.4f) * .2f; case 21 -> .95f - (float) Math.floor(Math.abs(dx) * 10) * .03f - (float) Math.floor(Math.abs(dy) * 10) * .03f;
                    case 22 -> .95f - (float) Math.floor(k * 10) * .04f; case 23 -> .95f - (int) (k * 20) % 4 * .12f; case 24 -> .96f; default -> 3 / (3 + k); }; }
                float nx, ny;
                if (mode == 6) {
                    float tx = 0, ty = 0, f = 0; for (float[] c : charge) { float ex = c[0] - x, ey = c[1] - y, d2 = ex * ex + ey * ey, d = 1 / (d2 + .1f); f += d; if (c[4] == 0) { tx += c[2] * d; ty += c[3] * d; } else { float v = d * 2 / ((float) Math.sqrt(d2) + .01f) * (c[4] == 1 ? 1 : -1); tx -= v * ey; ty += v * ex; } }
                    f = f > .000001f ? 1.9f / f : 0; nx = x + tx * f - .1f; ny = y + ty * f + .6f;
                } else if (mode == 10) { nx = dx * (1.03f + .03f * y / h) + cx; ny = y * 1.04f; }
                else if (mode == 12) { nx = dx < -.5f ? cx + .9f - (float) Math.sqrt(-dx) : dx > .5f ? cx - .9f + (float) Math.sqrt(dx) : cx; ny = y; }
                else { boolean t = dither && (x + y) % 2 != 0; float c = t ? cb : ca, s = t ? sb : sa, v = (t ? s2 : z) * half; nx = (dx * c - dy * s) * v + cx; ny = (dx * s + dy * c) * v + cy; }
                nx = x * (1 - damp) + nx * damp; ny = y * (1 - damp) + ny * damp; nx %= w - 1; if (nx < 0) nx += w - 1; ny = Math.max(0, Math.min(h - 1, ny));
                int a = (int) nx, b = (int) ny, i = y * w + x; float fx = nx - a, fy = ny - b; at[i] = Math.max(lo, Math.min(hi, b * w + a));
                weight[i] = (int) ((1 - fx) * (1 - fy) * sum) << 24 | (int) (fx * (1 - fy) * sum) << 16 | (int) ((1 - fx) * fy * sum) << 8 | (int) (fx * fy * sum);
            }
        }
    }

    // ---------- cores ----------
    private static float curve(int c, float x) { return (float) switch (c) { case 1 -> Math.sqrt(x) * 22.6; case 2 -> x * 2; case 3 -> x * x / 64; case 4 -> 255 * Math.sin(x / 256 * .5 * Math.PI); case 5 -> x * 3.5; case 6 -> Math.pow(1.5, x / 20) - 1; default -> x * 1.5 + 32 + 32 * Math.sin(x * .3); }; }
    private static int c8(float v) { return Math.max(0, Math.min(255, (int) v)); }
    private int[] palette(boolean quiet) {
        int[] p = new int[256];
        if (r.nextInt(6) == 0) { int[][] order = {{3, 2, 1}, {3, 1, 2}, {1, 2, 3}, {2, 3, 1}}; int[] o = order[r.nextInt(4)]; for (int n = 0; n < 256; n++) { float a = Math.min(n, 127); p[n] = c8(curve(o[0], a)) << 16 | c8(curve(o[2], a)) << 8 | c8(curve(o[1], a)); } return p; }
        int max = r.nextInt(5) < 2 ? 7 : 6, x, y, z; do { x = 1 + r.nextInt(max); y = 1 + r.nextInt(max); z = 1 + r.nextInt(max); } while ((x == 6 ? 1 : 0) + (y == 6 ? 1 : 0) + (z == 6 ? 1 : 0) > 1);
        int lo = -1, hi = -1; if (r.nextInt(10) < 3) { lo = 7 + r.nextInt(6); hi = 17 + r.nextInt(6); } float g = quiet ? 1.3f : 1;
        for (int n = 0; n < 256; n++) { float b = g * (n > lo && n < hi ? 2 : 1); p[n] = c8(curve(x, n) * b) << 16 | c8(curve(z, n) * b) << 8 | c8(curve(y, n) * b); } return p;
    }
    private static int[] blend(int[] a, int[] b, float t) { int[] p = new int[256]; for (int i = 0; i < 256; i++) for (int s = 0; s <= 16; s += 8) p[i] |= (int) ((a[i] >> s & 255) * (1 - t) + (b[i] >> s & 255) * t) << s; return p; }

    // ---------- som ----------
    private final int buf; private final float[] raw, wave, past = new float[PAST]; private int pastAt, quiet; private float lastV, lastSlope, vol, avg, narrow, bigBeat0 = 1.1f; private boolean beatMode, bigBeat, silent;
    private void listen(float[] pcm) {
        int half = w / 2, shift = 0; boolean found = false; half -= half % 2; for (int i = 8; i < half; i += 2) { float was = pcm[i + half - 8] * 32767, v = pcm[i + half] * 32767; if (Math.abs(v - lastV) <= 256 && lastSlope * (v - was) >= 0) { lastV = v; lastSlope = v - was; shift = i; found = true; break; } }
        if (!found) { float was = pcm[half] * 32767; lastV = pcm[half + 8] * 32767; lastSlope = lastV - was; }
        for (int i = 0; i < buf; i++) raw[i] = pcm[i + shift] * 32767; float k = .2f / (64 * (640f / w)) * 4; for (int i = 0; i < buf - 2; i++) wave[i] = (.8f * raw[i] + .2f * raw[i + 2]) * k;
        for (int c = 0; c < 2; c++) { float m = 0; int n = 0; for (int i = c; i < buf; i += 8) { m += wave[i]; n++; } m /= n; for (int i = c; i < buf; i += 2) wave[i] -= m; }
        float low = raw[0], high = raw[0]; for (int i = buf - 4; i > 0; i -= 4) { low = Math.min(low, raw[i]); high = Math.max(high, raw[i]); } vol = (high - low) / 256;
        float a = rate(.3f), b = rate(.85f); narrow = narrow * a + vol * (1 - a); avg = avg * b + vol * (1 - b); pastAt = (pastAt + 1) % PAST; past[pastAt] = narrow;
        float mean = 0, beat = 0, max = 0; for (float v : past) mean += v / PAST; for (int i = 1; i < PAST; i++) beat += Math.max(0, Math.abs(past[i] - past[i - 1]) - mean * .15f); beat = mean < 10 ? 0 : beat / mean * 10; if (beat > 109) beatMode = true; else if (beat < 71) beatMode = false;
        for (int i = 0; i < PAST / 3; i++) max = Math.max(max, past[i]); bigBeat = narrow > max * bigBeat0; if (base() == 0) silent = ++quiet > autoSwitch * 2 || silent; else { quiet = 0; silent = false; }
    }
    private float rate(float v) { return (float) Math.pow(v, 30 / fps); }
    private int base() { return (int) Math.max(0, Math.min(155, (vol * 6 - avg * 3.5f) * 10 - 40)); }

    // ---------- desenho ----------
    private boolean in(int x, int y) { return x >= 0 && x < w && y >= 0 && y < h; }
    private void max(int x, int y, int c) { if (in(x, y) && (now[y * w + x] & 255) < c) now[y * w + x] = (byte) c; }
    private void add(int x, int y, int v, int limit) { if (in(x, y)) { int p = now[y * w + x] & 255; if (p < limit) now[y * w + x] = (byte) Math.min(255, p + v); } }
    private void dim(int x, int y, float f) { if (in(x, y)) { int p = now[y * w + x] & 255; if (p > 1) now[y * w + x] = (byte) (p * f); } }
    private void dwindle(float f) { if (f >= .999f) return; int x = map.cx, y = map.cy; if (map.mode == 12) { for (int i = CUT; i < h - CUT; i++) for (int k = -1; k <= 1; k++) dim(x + k, i, f); } else { dim(x, y, f); dim(x - 1, y, f); dim(x + 1, y, f); dim(x, y + 1, f); dim(x, y - 1, f); } }
    private void wave(int c) {
        int lo = CUT, hi = h - CUT, cx = map.cx, cy = map.cy, pass = waveform == 1 || waveform == 2 ? w >= 1920 ? 2 : w > 1024 ? 1 : 0 : w >= 1440 ? 1 : 0;
        for (; pass > 0; pass--) { float[] s = wave.clone(); float l = s[0], q = s[1]; for (int i = 0; i < w * 2 && i * 2 + 3 < wave.length; i += 2) { float a = s[i + 2] * 1.14f, b = s[i + 3] * 1.14f; wave[i * 2] = l; wave[i * 2 + 1] = q; wave[i * 2 + 2] = (l + a) / 2; wave[i * 2 + 3] = (q + b) / 2; l = a; q = b; } }
        switch (waveform) {
            case 1 -> { int a = 0, b = w, y0 = cy; if (map.mode == 10) { y0 = (hi + h / 2) / 2; a = w >= 640 ? 15 : 10; b = w - a; } float z = wave[a & ~1] + y0; for (int i = a; i < b; i++) { z = z * .9f + (wave[i & ~1] + y0) * .1f; if ((int) z >= lo && (int) z < hi) max(i, (int) z, c); } }
            case 2 -> { float a = cy - h * .12f, b = cy + h * .12f, l = wave[0] * .7f + a, q = wave[1] * .7f + b; for (int i = 0; i < w; i++) { l = l * .9f + (wave[i & ~1] * .7f + a) * .1f; q = q * .9f + (wave[i | 1] * .7f + b) * .1f; if (l > lo && l < hi) max(i, (int) l, c); if (q > lo && q < hi) max(i, (int) q, c); } }
            case 3 -> { float z = wave[lo & ~1] + cx; for (int i = lo; i < hi; i++) { z = z * .9f + (wave[i & ~1] + cx) * .1f; max((int) z, i, c); } }
            case 4 -> { float l = wave[lo & ~1] * .9f, q = wave[lo | 1] * .9f; for (int i = lo; i < hi; i++) { l = l * .9f + wave[i & ~1] * .09f; q = q * .9f + wave[i | 1] * .09f; max((int) l + i, i, c); max((int) q + i + w - h, i, c); } }
            case 5 -> { for (int i = 0; i < 50; i++) { float a = i / 50f; wave[i & ~1] = wave[i & ~1] * a + (1 - a) * wave[i + 314 & ~1]; } float b = w == 320 ? 40 : w / 640f * 60, q = b + wave[0] * .7f; for (int i = 0; i < 314; i++) { q = q * .5f + .5f * (b + wave[i & ~1] * .7f); if (q >= 5) { int y = (int) (cy + q * Math.sin(i * .02)); if (y >= lo && y < hi) max((int) (cx + q * Math.cos(i * .02)), y, c); } } }
            default -> { }
        }
    }

    // ---------- efeitos ----------
    private static final int CHASERS = 0, BAR = 1, DOTS = 2, SOLAR = 3, GRID = 4, NUCLIDE = 5, SHADE = 6;
    private boolean[] on = new boolean[7]; private int chasers, solarMax, gridDir, trailAt; private float offset; private float[] bob; private int[][] trail;
    private void pick(int mode, boolean sound) {
        int[] i = switch (mode) { // a chance de cada efeito em mil, as particulas, o minimo e o maximo de efeitos
            case 1 -> new int[] {220, 150, 10, 680, 4, 170, 400, 400, 1, 2}; case 2 -> new int[] {750, 500, 750, 750, 0, 0, 0, 35, 1, 5}; case 3 -> new int[] {100, 100, 100, 500, 10, 0, 300, 60, 1, 2}; case 4, 16 -> new int[] {500, 100, 100, 100, 30, 0, 0, 34, 1, 2};
            case 5 -> new int[] {100, 350, 100, 500, 15, 180, 500, 60, 1, 2}; case 6 -> new int[] {400, 120, 200, 0, 0, 0, 0, 60, 1, 2}; case 7 -> new int[] {50, 200, 0, 300, 0, 600, 350, 65, 1, 2}; case 8 -> new int[] {150, 150, 150, 150, 25, 0, 0, 60, 1, 2};
            case 9 -> new int[] {450, 200, 50, 200, 0, 100, 200, 50, 1, 2}; case 10 -> new int[] {150, 20, 80, 0, 0, 80, 0, 0, 0, 2}; case 11 -> new int[] {360, 200, 230, 550, 10, 330, 150, 750, 0, 4}; case 12 -> new int[] {360, 200, 230, 0, 0, 330, 0, 500, 0, 2};
            case 13, 14 -> new int[] {500, 0, 100, 0, 30, 0, 0, 34, 1, 2}; case 15 -> new int[] {0, 0, 0, 0, 0, 200, 0, 60, 0, 1}; default -> new int[] {125, 150, 150, 150, 12, 125, 50, 600, 1, 3}; };
        on = new boolean[7]; for (int k = 0; k < 7; k++) on[k] = r.nextInt(1000) < (sound ? i[k] * 7 / 10 : i[k]); if (!sound) while (count() < i[8]) { int k = r.nextInt(7); if (r.nextInt(1000) < i[k]) on[k] = true; } while (count() > i[9]) on[r.nextInt(7)] = false; if (on[GRID]) on[BAR] = false;
        bob = new float[11]; for (int k = 0; k < 11; k++) bob[k] = k < 3 ? rnd(.08, .09) : k < 7 ? rnd(.1, .05) : rnd(2, 2.8); chasers = 1 + r.nextInt(2); solarMax = i[7]; gridDir = r.nextInt(2) * 2 - 1; offset = r.nextInt(40000); trail = new int[20][3]; trailAt = 0;
    }
    private int count() { int n = 0; for (boolean b : on) if (b) n++; return n; }
    private static float cos(double v) { return (float) Math.cos(v); }
    private void before() {
        float ts = fps >= 10 && fps < 120 ? 30 / fps : 1, s = w / 640f; int cx = map.cx, cy = map.cy;
        if (on[SHADE]) { float[] b = bob; float f = floatframe; int a = cx + (int) (b[7] * cos(f * b[3]) + b[9] * cos(f * b[4])), y = cy + (int) (b[8] * cos(f * b[5]) + b[10] * cos(f * b[6])); for (int i = 0; i < 4; i++) { y += r.nextInt(5) - 2; a += r.nextInt(5) - 2; if (y > CUT && y < h - 1 - CUT) { add(a, y, 2, 250); add(a + 1, y, 1, 250); add(a - 1, y, 1, 250); add(a, y + 1, 1, 250); add(a, y - 1, 1, 250); } } }
        if (on[CHASERS]) { float t = (floatframe + offset) * ts; int n = (int) (20 * s); for (int i = 0; i < n; i++) { t += .08f * ts * 20 / n; for (int p = 0; p < chasers; p++) { int a = (int) (p == 0 ? cx + s * 74 * cos(t * .1102 + 10) + s * 65 * cos(t * .1312 + 20) : cx + s * 64 * cos(t * .1213 + 33) + s * 55 * cos(t * .1408 + 15)), b = (int) (p == 0 ? cy + s * 54 * cos(t * .1204 + 40) + s * 55 * cos(t * .1715 + 30) : cy + s * 52 * cos(t * .1304 + 12) + s * 51 * cos(t * .1103 + 21)); if (in(a, b)) now[b * w + a] = (byte) (255 - (255 - (now[b * w + a] & 255)) * .6f); } } }
        if (on[BAR]) { float t = (floatframe + offset * .6f) * .55f / 1.6f, x1 = cx + s * 16 * cos(t * .1102 + 10) + s * 15 * cos(t * .1312 + 20), y1 = cy + s * 15 * cos(t * .1204 + 40) + s * 10 * cos(t * .1715 + 30), x2 = cx + s * 14 * cos(t * .1213 + 33) + s * 13 * cos(t * .1408 + 15), y2 = cy + s * 13 * cos(t * .1304 + 12) + s * 11 * cos(t * .1103 + 21); int n = (int) (s * 50); for (int k = 0; k < n; k++) { float f = k / (float) n; add((int) (x1 * f + x2 * (1 - f)), (int) (y1 * f + y2 * (1 - f)), 16, 223); } }
        if (on[DOTS]) { float t = floatframe * ts; int a = cx + (int) (s * 64 * cos(t * .0613 + 33) + s * 55 * cos(t * .0708 + 15)), b = cy + (int) (s * 52 * cos(t * .0704 + 12) + s * 51 * cos(t * .0503 + 21)); if (b > CUT && b < h - 1 - CUT) { trailAt = (trailAt + 1) % 20; trail[trailAt] = new int[] {a, b, (int) (127 + 126 * Math.sin(t * .0613 + 33))}; for (int[] d : trail) { if (in(d[0], d[1])) now[d[1] * w + d[0]] = (byte) d[2]; d[0]++; } } }
        if (on[NUCLIDE] && silent && r.nextInt(12) == 0) blobs(3 + r.nextInt(8), 34 + r.nextInt(8));
        if (on[GRID]) { int inc = w / 30; float f = frame * 30 / fps; int c = (int) Math.max(0, 65 + 45 * Math.sin(f * .06033) + 35 * cos(f * .0471 + 1) + 25 * cos(f * .00523 - 1)), m = frame % inc * -gridDir; for (int y = CUT; y < h - CUT; y += inc) for (int x = 0; x < w; x += inc) max(x + m, y, c); }
        if (on[SOLAR]) solar((int) ((3 + solarMax * 1.6 + solarMax * .43 * Math.sin(frame * .05) + solarMax * .43 * Math.sin(frame * .038 + 1)) * .05));
    }
    private void after() { if (!on[NUCLIDE] || silent || vol <= narrow * 1.1f) return; int rad = 34 + r.nextInt(8); blobs((int) Math.max(1, Math.min(10, 3 + 40 * (vol / narrow - 1.1f))), w > 1024 ? rad * w / 1024 : rad); }
    private void blobs(int size, int rad) {
        int n = 3 + r.nextInt(5); float ph = r.nextInt(1000); for (int k = 0; k < n; k++) { float a = k / (float) n * TAU + ph; int x0 = map.cx + (int) (rad * cos(a)), y0 = map.cy + (int) (rad * Math.sin(a)); if (y0 - 10 <= CUT || y0 + 10 >= h - 1 - CUT) continue; for (int y = -10; y < 10; y++) for (int x = -10; x < 10; x++) { float v = (size - (float) Math.sqrt(x * x + y * y)) * 25; if (v > 0) add(x0 + x, y0 + y, (int) v, 255); } }
    }
    private void solar(int n) {
        for (int i = 0; i < n * 4; i++) { int x, y; float d; do { y = r.nextInt(72) - 36; x = r.nextInt(96) - 48; d = (float) Math.sqrt(x * x + y * y); } while (d >= 35); int px = map.cx + x, py = map.cy + y; if (py <= CUT || py >= h - 1 - CUT) continue; int v = 2 + r.nextInt(2) + (int) ((35 - d) / 9); if (!in(px, py) || (now[py * w + px] & 255) >= 207 - v) continue;
            add(px, py, v, 255); for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (a != 0 || b != 0) add(px + a, py + b, Math.max(0, a == 0 || b == 0 ? v - 1 : v - 2), 255); }
    }
}
