package salvahelix;

import java.awt.*;

/** Icones proprios da barra de ferramentas: 16 x 16, nas 16 cores do Windows. */
final class Icons16 {
    static final int NEW = 0, PLAY = 1, STOP = 2, SAVE = 3, OPTIONS = 4, HELP = 5, PAUSE = 6, VOLUME = 7, MUTE = 8, FOLDER = 9, DRIVE = 10,
        FRESH = 11, OPEN = 12, EDIT = 13, COPY = 14, DELETE = 15, IMPORT = 16, EXPORT = 17, UNDO = 18, REDO = 19, PENCIL = 20, ERASER = 21, KEYS = 22, CHORD = 23, BOOK = 24, PAGE = 25, BACK = 26, NEXT = 27, HIDE = 28, SHOW = 29, REPEAT = 30; // estes so existem em app/icones
    private static final Color K = Color.BLACK, W = Color.WHITE, Y = Color.YELLOW, C = Color.CYAN, B = Color.BLUE, N = new Color(0x000080), G = new Color(0x00FF00), D = new Color(0x008000), S = new Color(0x808080), L = new Color(0xC0C0C0), T = new Color(0x008080);
    private static Graphics g; private static int ox, oy; private static boolean on; private static Color flat;
    private static void r(Color c, int x, int y, int w, int h) { if (!on && (c == W || c == L || c == Y || c == G || c == C)) return; W98.rect(g, on ? c : flat, ox + x, oy + y, w, h); }

    private static final String[] FILE = {"gerar", "tocar", "parar", "salvar", "opcoes", "help", "pausar", "volume", "mudo", "pasta", "disco", "new", "open", "edit", "duplicate", "delete", "import", "export", "undo", "redo", "pencil", "eraser", "keyboard", "chord", "book", "topic", "back", "forward", "hide", "show", "repeat"};
    /** Desenha num quadro de 16 x 16. */
    static void paint(Graphics q, int k, int x, int y, boolean enabled) {
        java.awt.image.BufferedImage im = WinIcons.pack(FILE[k]);
        if (im != null) {
            int s = W98.S;
            if (enabled) q.drawImage(im, x * s, y * s, 16 * s, 16 * s, null);
            else for (int pass = 1; pass >= 0; pass--) for (int j = 0; j < Math.min(16, im.getHeight()); j++) for (int i = 0; i < Math.min(16, im.getWidth()); i++) { // apagado: relevo, como no Windows 98
                int c = im.getRGB(i, j); if (c >>> 24 > 127 && ((c >> 16 & 255) * 3 + (c >> 8 & 255) * 6 + (c & 255)) / 10 < 170) W98.rect(q, pass == 1 ? Color.WHITE : W98.SHADOW, x + i + pass, y + j + pass, 1, 1); }
            return;
        }
        if (k > DRIVE) return;
        g = q; on = enabled; if (!on) { ox = x + 1; oy = y + 1; flat = Color.WHITE; draw(k); flat = W98.SHADOW; } ox = x; oy = y; draw(k);
    }
    private static void draw(int k) {
        switch (k) {
            case NEW -> { // folha com nota musical
                r(K, 2, 0, 9, 1); r(K, 2, 0, 1, 16); r(K, 2, 15, 12, 1); r(K, 13, 3, 1, 13); r(W, 3, 1, 10, 14); r(K, 10, 0, 1, 4); r(K, 10, 3, 4, 1); r(K, 11, 1, 1, 1); r(K, 12, 2, 1, 1); r(L, 11, 2, 1, 1);
                r(N, 6, 5, 1, 7); r(N, 10, 5, 1, 6); r(N, 6, 5, 5, 2); r(N, 4, 11, 3, 2); r(N, 8, 10, 3, 2); }
            case PLAY -> { for (int i = 0; i < 7; i++) { r(K, 4, 1 + i, i + 2, 1); r(K, 4, 14 - i, i + 2, 1); } for (int i = 1; i < 7; i++) { r(G, 5, 1 + i, i, 1); r(D, 5, 14 - i, i, 1); } }
            case STOP -> { r(K, 2, 2, 12, 12); r(B, 3, 3, 10, 10); r(C, 3, 3, 9, 1); r(C, 3, 3, 1, 9); r(N, 4, 12, 9, 1); r(N, 12, 4, 1, 9); }
            case PAUSE -> { for (int x = 3; x < 10; x += 6) { r(K, x, 2, 5, 12); r(B, x + 1, 3, 3, 10); r(C, x + 1, 3, 1, 9); } }
            case VOLUME -> { r(K, 1, 5, 4, 6); for (int i = 0; i < 4; i++) r(K, 5 + i, 4 - i, 1, 8 + 2 * i); r(S, 11, 5, 1, 6); r(S, 13, 3, 1, 10); }
            case MUTE -> { draw(VOLUME); Color red = new Color(0xFF0000); for (int i = 0; i < 14; i++) r(red, 1 + i, 1 + i, 2, 1); }
            case FOLDER -> { r(K, 1, 2, 6, 1); r(K, 0, 3, 1, 11); r(K, 7, 3, 7, 1); r(K, 14, 4, 1, 10); r(K, 0, 13, 15, 1); r(Y, 1, 3, 6, 1); r(Y, 1, 4, 13, 9); }
            case DRIVE -> { r(K, 1, 5, 14, 7); r(L, 2, 6, 12, 5); r(W, 2, 6, 12, 1); r(K, 3, 9, 7, 1); r(D, 12, 8, 1, 1); }
            case SAVE -> { r(K, 1, 1, 14, 14); r(T, 2, 2, 12, 12); r(K, 4, 2, 8, 6); r(W, 4, 2, 8, 5); r(S, 6, 3, 4, 1); r(S, 6, 5, 4, 1); r(K, 4, 9, 8, 5); r(L, 5, 10, 6, 4); r(K, 6, 11, 2, 3); r(L, 1, 14, 1, 1); }
            case OPTIONS -> { for (int i = 0; i < 3; i++) { int x = 2 + 5 * i, y = new int[] {3, 9, 5}[i]; r(K, x, 1, 1, 14); r(W, x + 1, 1, 1, 14); r(K, x - 2, y, 5, 4); r(new Color[] {Y, C, G}[i], x - 1, y + 1, 3, 2); } }
            default -> { r(K, 4, 0, 8, 1); r(K, 2, 1, 2, 1); r(K, 12, 1, 2, 1); r(K, 1, 2, 1, 7); r(K, 14, 2, 1, 7); r(K, 2, 9, 2, 1); r(K, 12, 9, 2, 1); r(K, 4, 10, 2, 1); r(K, 8, 10, 4, 1); r(W, 4, 1, 8, 9); r(W, 2, 2, 12, 7); r(W, 6, 10, 2, 2); r(K, 5, 11, 1, 3); r(K, 8, 11, 1, 1); r(K, 7, 12, 1, 1); r(K, 6, 13, 1, 1); r(W, 6, 12, 1, 1);
                r(B, 7, 2, 2, 1); r(B, 6, 4, 3, 1); r(B, 7, 5, 2, 3); r(B, 6, 8, 4, 1); }
        }
    }
}
