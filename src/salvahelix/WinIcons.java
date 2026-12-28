package salvahelix;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.*;
import javax.imageio.ImageIO;

/** Le os icones classicos dos arquivos do Windows do proprio usuario (nada da Microsoft vai junto com o programa). */
final class WinIcons {
    static final String[] FILES = {"Salvahelix", "pifmgr.dll", "moricons.dll", "shell32.dll"};
    private static final Map<String, List<BufferedImage>> CACHE = new HashMap<>();

    static synchronized List<BufferedImage> load(String name) {
        return CACHE.computeIfAbsent(name, n -> {
            if (n.equals("Salvahelix")) {
                List<BufferedImage> l = new ArrayList<>(); File[] fs = new File(Engine.appDir(), "icones/programa").listFiles((d, f) -> f.endsWith(".png"));
                if (fs != null) { Arrays.sort(fs); for (File f : fs) try { BufferedImage im = ImageIO.read(f); if (im != null) l.add(im); } catch (IOException e) { /* pula */ } }
                return l.isEmpty() ? List.of(helix()) : l;
            }
            String root = System.getenv("SystemRoot") == null ? "C:\\Windows" : System.getenv("SystemRoot");
            for (String d : new String[] {root + "/SystemResources/" + n + ".mun", root + "/System32/" + n, root + "/SysWOW64/" + n}) {
                List<BufferedImage> l = read(new File(d));
                if (!l.isEmpty()) return l;
            }
            return List.of();
        });
    }

    static List<BufferedImage> read(File f) {
        List<BufferedImage> out = new ArrayList<>();
        try {
            if (!f.isFile()) return out;
            ByteBuffer b = ByteBuffer.wrap(Files.readAllBytes(f.toPath())).order(ByteOrder.LITTLE_ENDIAN);
            int pe = b.getInt(0x3C), n = b.getShort(pe + 6), opt = pe + 24, sec = opt + b.getShort(pe + 20);
            boolean p64 = b.getShort(opt) == 0x20B;
            int rva = b.getInt(opt + (p64 ? 112 : 96) + 16), base = off(b, sec, n, rva);
            Map<Integer, int[]> icons = new HashMap<>(), groups = new LinkedHashMap<>();
            for (int[] t : entries(b, base, 0)) {
                if (t[0] != 3 && t[0] != 14) continue;
                for (int[] id : entries(b, base, t[1] & 0x7FFFFFFF)) {
                    int leaf = id[1];
                    while (leaf < 0) leaf = entries(b, base, leaf & 0x7FFFFFFF).get(0)[1];
                    (t[0] == 3 ? icons : groups).put(id[0], new int[] {off(b, sec, n, b.getInt(base + leaf)), b.getInt(base + leaf + 4)});
                }
            }
            for (int[] g : groups.values()) {
                int best = -1, score = -1;
                for (int i = 0, c = b.getShort(g[0] + 4); i < c; i++) {
                    int e = g[0] + 6 + i * 14, w = b.get(e) & 255, bits = b.getShort(e + 6);
                    int s = (w == 32 ? 1000 : w == 0 ? 1 : 500 - Math.abs(w - 32)) + bits;
                    if (s > score) { score = s; best = b.getShort(e + 12) & 0xFFFF; }
                }
                int[] r = icons.get(best);
                try { BufferedImage im = r == null ? null : dib(b, r[0], r[1]); if (im != null) out.add(im); } catch (RuntimeException | IOException x) { /* icone ruim: pula */ }
            }
        } catch (Exception e) { return new ArrayList<>(); }
        return out;
    }

    private static List<int[]> entries(ByteBuffer b, int base, int o) {
        List<int[]> l = new ArrayList<>();
        int c = (b.getShort(base + o + 12) & 0xFFFF) + (b.getShort(base + o + 14) & 0xFFFF);
        for (int i = 0; i < c; i++) l.add(new int[] {b.getInt(base + o + 16 + i * 8), b.getInt(base + o + 20 + i * 8)});
        return l;
    }

    private static int off(ByteBuffer b, int sec, int n, int rva) {
        for (int i = 0; i < n; i++) {
            int s = sec + i * 40, va = b.getInt(s + 12), sz = Math.max(b.getInt(s + 8), b.getInt(s + 16));
            if (rva >= va && rva < va + sz) return rva - va + b.getInt(s + 20);
        }
        throw new IllegalArgumentException();
    }

    private static BufferedImage dib(ByteBuffer b, int o, int len) throws IOException {
        if (b.getInt(o) == 0x474E5089) return ImageIO.read(new ByteArrayInputStream(b.array(), o, len));
        int h0 = b.getInt(o), w = b.getInt(o + 4), h = b.getInt(o + 8) / 2, bits = b.getShort(o + 14), used = b.getInt(o + 32);
        int pal = o + h0, colors = bits <= 8 ? (used == 0 ? 1 << bits : used) : 0, px = pal + colors * 4;
        int row = (w * bits + 31) / 32 * 4, mask = px + row * h, mrow = (w + 31) / 32 * 4;
        BufferedImage im = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        boolean alpha = false;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int r = px + (h - 1 - y) * row, v;
            if (bits == 32) { v = b.getInt(r + x * 4); alpha |= v >>> 24 != 0; }
            else if (bits == 24) v = (b.get(r + x * 3) & 255) | (b.get(r + x * 3 + 1) & 255) << 8 | (b.get(r + x * 3 + 2) & 255) << 16;
            else { int k = (b.get(r + x * bits / 8) & 255) >> (8 - bits - x * bits % 8) & ((1 << bits) - 1); v = b.getInt(pal + k * 4) & 0xFFFFFF; }
            im.setRGB(x, y, v);
        }
        if (!alpha) for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            boolean clear = (b.get(mask + (h - 1 - y) * mrow + x / 8) >> (7 - x % 8) & 1) == 1;
            im.setRGB(x, y, clear ? 0 : im.getRGB(x, y) | 0xFF000000);
        }
        return im;
    }

    private static final Map<String, Optional<BufferedImage>> PACK = new HashMap<>();
    /** Imagem da pasta app/icones, ou null se nao houver (ai o programa usa os desenhos proprios). */
    static synchronized BufferedImage pack(String name) {
        return PACK.computeIfAbsent(name, n -> { try { return Optional.ofNullable(ImageIO.read(new File(Engine.appDir(), "icones/" + n + ".png"))); } catch (IOException e) { return Optional.empty(); } }).orElse(null);
    }

    /** Icone proprio: helice amarela e ciano. */
    static BufferedImage helix() {
        BufferedImage im = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = im.createGraphics();
        int[][] y = {{2, 0, 3, 2}, {4, 2, 3, 2}, {7, 4, 3, 2}, {10, 6, 3, 3}, {7, 9, 3, 2}, {4, 11, 3, 2}, {2, 13, 3, 3}};
        int[][] c = {{11, 0, 3, 2}, {9, 2, 3, 2}, {3, 6, 3, 3}, {9, 11, 3, 2}, {11, 13, 3, 3}};
        g.setColor(new Color(0x000080)); g.fillRect(0, 0, 32, 32);
        g.setColor(Color.YELLOW); for (int[] r : y) g.fillRect(r[0] * 2, r[1] * 2, r[2] * 2, r[3] * 2);
        g.setColor(Color.CYAN); for (int[] r : c) g.fillRect(r[0] * 2, r[1] * 2, r[2] * 2, r[3] * 2);
        g.dispose();
        return im;
    }
}
