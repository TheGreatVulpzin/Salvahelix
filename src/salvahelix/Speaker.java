package salvahelix;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.*;
import java.util.Map;
import java.util.concurrent.Callable;
import javax.sound.sampled.*;

/**
 * A saida de som das musicas, entre o sintetizador e a placa. O Java tem uma segunda fila ("jitter correction"), que
 * cresce quando o computador esta ocupado e atrasa os cliques; aqui so existe uma, de tamanho fixo. Em Pausar e Parar,
 * o que esta na fila e trocado por um fim curto.
 * Na pausa, o sintetizador fica parado no lugar, e o que a pessoa nao ouviu toca quando ela continua.
 */
final class Speaker {
    private static final AudioFormat FORMAT = new AudioFormat(44100, 16, 2, true, false);
    /** Como abrir o sintetizador com "line". */
    static final Map<String, Object> HOW = Map.of("load default soundbank", false, "jitter correction", false, "latency", 250_000L);
    /** Fila da placa (110 ms), fim curto (150 ms) e volta (8 ms). */
    private static final int QUEUE = 44100 * 110 / 1000 * 4; private static final float DOWN = -1 / (44100 * .150f), UP = 1 / (44100 * .008f);
    static Callable<SourceDataLine> device = () -> AudioSystem.getSourceDataLine(FORMAT);

    private final SourceDataLine line; private final byte[] ring = new byte[1 << 17], heard = new byte[1 << 17]; private long sent; // tudo o que foi para a placa
    private byte[] due; private int at; private ByteArrayOutputStream rest; private boolean open, held, shut; private float gain, step; private long next;

    Speaker() throws Exception { line = device.call(); }

    /** A linha que o sintetizador recebe. So a escrita passa por aqui. */
    SourceDataLine line() {
        return (SourceDataLine) Proxy.newProxyInstance(Speaker.class.getClassLoader(), new Class<?>[] {SourceDataLine.class}, (o, m, a) -> {
            if (m.getName().equals("write")) return write((byte[]) a[0], (int) a[1], (int) a[2]);
            try { return m.invoke(line, a); } catch (InvocationTargetException e) { throw e.getCause(); }
        });
    }

    private int write(byte[] b, int off, int n) {
        while (true) {
            synchronized (this) {
                if (shut || !line.isOpen()) return n;
                int q = line.getBufferSize() - line.available(); long now = System.nanoTime();
                if (q + n <= QUEUE && (q < QUEUE / 2 || now >= next)) { // em passos regulares, para o ritmo nao tremer
                    next = Math.max(next, now - 20_000_000) + n * 5500L;
                    if (due != null) { int k = Math.min(due.length - at, n); out(due, at, k); if ((at += k) == due.length) due = null; }
                    else if (!held) { out(b, off, n); return n; }
                    else if (gain > 0) { rest.write(b, off, n); out(b, off, n); return n; }
                    else out(b, off, n); // silencio, com o sintetizador parado
                    continue;
                }
            }
            try { Thread.sleep(2); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return n; }
        }
    }
    private void out(byte[] b, int off, int n) {
        byte[] x = new byte[n];
        for (int i = 0; i < n; i++) ring[(int) ((sent + i) % ring.length)] = b[off + i];
        for (int i = 0; i < n; i += 4) {
            for (int k = i; k < i + 4; k += 2) { int v = Math.round((short) (b[off + k] & 255 | b[off + k + 1] << 8) * gain); x[k] = (byte) v; x[k + 1] = (byte) (v >> 8); }
            if (step != 0) { gain += step; if (gain <= 0 || gain >= 1) { gain = gain <= 0 ? 0 : 1; step = 0; } }
        }
        for (int i = 0; i < n; i++) heard[(int) ((sent + i) % heard.length)] = x[i];
        line.write(x, 0, n); sent += n;
    }
    /** A saida que tocou por ultimo: a da musica ou a do Styler. */
    private static volatile Speaker now;
    /** Os ultimos n pares de amostras que a pessoa ouviu, de -1 a 1. Sem som, zeros. */
    static float[] last(int n) { Speaker s = now; float[] r = new float[n * 2]; if (s != null) s.copy(r); return r; }
    private synchronized void copy(float[] r) {
        if (shut || !line.isOpen()) return; long from = sent - (line.getBufferSize() - line.available()) / 4 * 4L - r.length * 2L; from -= from % 4;
        for (int i = 0; i < r.length; i++) { long p = from + i * 2L; if (p >= 0) { int k = (int) (p % heard.length); r[i] = (short) (heard[k] & 255 | heard[k + 1] << 8) / 32768f; } }
    }
    /** Tira da placa o que ainda nao tocou. */
    private byte[] back() {
        int k = (int) Math.max(0, Math.min(sent - line.getLongFramePosition() * 4, line.getBufferSize())), more = due == null ? 0 : due.length - at; byte[] r = new byte[k + more];
        for (int i = 0; i < k; i++) r[i] = ring[(int) ((sent - k + i) % ring.length)];
        if (more > 0) System.arraycopy(due, at, r, k, more); line.flush(); return r;
    }
    private void next(byte[] b) { due = b.length == 0 ? null : b; at = 0; }

    synchronized void play() { now = this; if (open && !held) return; if (held || gain == 0) next(new byte[0]); held = false; rest = null; open = true; step = UP; }
    synchronized void pause() { if (!open || held) return; byte[] b = back(); held = true; rest = new ByteArrayOutputStream(); rest.writeBytes(b); next(b); step = DOWN; }
    synchronized void resume() { now = this; if (!held) { play(); return; } back(); next(rest.toByteArray()); rest = null; held = false; gain = 0; step = UP; }
    synchronized void stop() { if (!open) return; open = false; if (held) { held = false; rest = null; } else { next(back()); step = DOWN; } }
    /** Antes de fechar o sintetizador, que espera a ultima escrita terminar. */
    synchronized void close() { shut = true; }
}
