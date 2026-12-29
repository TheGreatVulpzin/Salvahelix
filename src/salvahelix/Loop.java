package salvahelix;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.*;
import javax.sound.midi.*;
import javax.sound.sampled.*;

/**
 * Exporta para jogos: um trecho em WAV que volta ao inicio sem falha. O eco que passa do fim entra no comeco,
 * o ponto de loop fica no arquivo (bloco smpl) e todos os instrumentos saem com o mesmo tamanho e o mesmo ganho,
 * entao a soma deles e a musica completa.
 */
final class Loop {
    static final int RATE = 44100, TAIL = 8;

    /** Compassos [from, from + bars) da musica. */
    record Part(int from, int bars) {}

    static double barTicks(Engine.Song s) { return s.seconds() * s.bpm() / 60 * s.seq().getResolution() / s.bars(); }
    static int frames(Engine.Song s, int bars) { return (int) Math.round(s.seconds() / s.bars() * bars * RATE); }

    /** O trecho com mais instrumentos tocando; no empate, o primeiro. Comeca sempre em um multiplo de 4 compassos. */
    static Part pick(Engine.Song s, boolean[] on, int bars) {
        if (bars <= 0 || bars >= s.bars()) return new Part(0, s.bars());
        double tb = barTicks(s); int n = s.bars() / 4 + 1; int[] score = new int[n];
        Track[] ts = s.seq().getTracks();
        for (int t = 1; t < ts.length; t++) if (on[t - 1]) {
            boolean[] hit = new boolean[n];
            for (int i = 0; i < ts[t].size(); i++) if (ts[t].get(i).getMessage() instanceof ShortMessage m && m.getCommand() == ShortMessage.NOTE_ON && m.getData2() > 0) hit[Math.min(n - 1, (int) (ts[t].get(i).getTick() / tb / 4 + 1e-6))] = true;
            for (int i = 0; i < n; i++) if (hit[i]) score[i]++;
        }
        int best = 0, top = -1;
        for (int b = 0; b + bars <= s.bars(); b += 4) { int sum = 0; for (int i = b / 4; i < (b + bars) / 4; i++) sum += score[i]; if (sum > top) { top = sum; best = b; } }
        return new Part(best, bars);
    }

    private record Ev(long us, int part, ShortMessage m) {}

    /**
     * Mensagens do trecho. O estado anterior (timbre, volume) entra no instante zero.
     * O sintetizador nao aceita duas mensagens no mesmo microssegundo e atrasa a segunda. Por isso cada mensagem recebe
     * um instante proprio, contado com todos os instrumentos: sozinho ou junto, cada um toca na mesma amostra.
     */
    private static List<Ev> events(Engine.Song s, Mix mix, Part p) throws Exception {
        long a = Math.round(p.from * barTicks(s)), b = Math.round((p.from + p.bars) * barTicks(s)); double us = 60e6 / s.bpm() / s.seq().getResolution();
        Engine.Style st = Engine.STYLES.get(s.params().style()); int n = st.parts().size(); Track[] ts = s.seq().getTracks(); List<Ev> all = new ArrayList<>();
        for (int t = 0; t < ts.length; t++) {
            Map<Integer, ShortMessage> state = new LinkedHashMap<>(); int[] held = new int[16 * 128]; List<Ev> r = new ArrayList<>();
            if (t > 0) { ShortMessage v = new ShortMessage(ShortMessage.CONTROL_CHANGE, st.parts().get(t - 1).channel(), 7, 100); state.put(v.getStatus() << 8 | 7, v); }
            for (int i = 0; i < ts[t].size(); i++) {
                long at = ts[t].get(i).getTick(); if (at >= b || !(ts[t].get(i).getMessage() instanceof ShortMessage m) || m.getStatus() >= 0xF0) continue;
                boolean on = m.getCommand() == ShortMessage.NOTE_ON && m.getData2() > 0, off = m.getCommand() == ShortMessage.NOTE_OFF || m.getCommand() == ShortMessage.NOTE_ON && !on;
                if (at < a) { if (!on && !off) { int k = m.getStatus() << 8 | (m.getCommand() == ShortMessage.CONTROL_CHANGE ? m.getData1() : 0); state.remove(k); state.put(k, m); } continue; }
                int h = m.getChannel() * 128 + m.getData1(); if (on) held[h]++; else if (off && --held[h] < 0) { held[h] = 0; continue; } // a nota comecou antes do trecho
                r.add(new Ev(Math.round((at - a) * us), t - 1, m));
            }
            for (ShortMessage m : state.values()) all.add(new Ev(0, t - 1, m));
            all.addAll(r); for (int h = 0; h < held.length; h++) for (; held[h] > 0; held[h]--) all.add(new Ev(Math.round((b - a) * us), t - 1, new ShortMessage(ShortMessage.NOTE_OFF, h / 128, h % 128, 0)));
        }
        all.sort(Comparator.comparingLong(Ev::us).thenComparingInt(e -> e.m.getCommand() == ShortMessage.NOTE_ON ? 1 : 0));
        List<Ev> out = new ArrayList<>(); long last = -1;
        for (Ev e : all) {
            last = Math.max(last + 1, e.us); MidiMessage m = e.part < 0 || e.part >= n ? e.m : !mix.on()[e.part] ? null : mix.apply(st, e.part, e.m);
            if (m != null) out.add(new Ev(last, e.part, (ShortMessage) m));
        }
        return out;
    }

    /** O trecho pronto para repetir, em estereo, sem limitador: assim os instrumentos somam igual a musica. */
    static float[] render(Engine.Song s, Mix mix, Part p, DoubleConsumer progress, BooleanSupplier cancel) throws Exception {
        int len = frames(s, p.bars) * 2; float[] r = new float[len];
        AudioFormat fmt = new AudioFormat(AudioFormat.Encoding.PCM_FLOAT, RATE, 32, 2, 8, RATE, false);
        try (var syn = Engine.synth()) {
            AudioInputStream in = syn.openStream(fmt, Map.of("auto gain control", false, "max polyphony", 256, "load default soundbank", false)); Engine.loadBank(syn, s.seq());
            Receiver to = syn.getReceiver(); for (Ev e : events(s, mix, p)) to.send(e.m, e.us);
            byte[] buf = new byte[RATE * 8 / 4]; long total = len + TAIL * RATE * 2L;
            for (long at = 0; at < total; ) {
                if (cancel.getAsBoolean()) throw new Engine.Cancelled();
                int n = in.readNBytes(buf, 0, (int) Math.min(buf.length, (total - at) * 4)); if (n <= 0) break;
                FloatBuffer f = ByteBuffer.wrap(buf, 0, n).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); float peak = 0;
                while (f.hasRemaining()) { float v = f.get(); peak = Math.max(peak, Math.abs(v)); r[(int) (at++ % len)] += v; }
                progress.accept(Math.min(1, at / (double) len)); if (at >= len && peak < 1e-5f) break; // o eco acabou
            }
        }
        return r;
    }

    static float peak(float[] x) { float p = 0; for (float v : x) p = Math.max(p, Math.abs(v)); return p; }

    /** WAV de 16 bits com um loop do inicio ao fim, no bloco smpl. */
    static void wav(float[] x, float gain, File out) throws IOException {
        File tmp = Engine.tmp(out); int data = x.length * 2;
        try {
            try (OutputStream o = new BufferedOutputStream(new FileOutputStream(tmp), 1 << 16)) {
                ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
                h.put("RIFF".getBytes()).putInt(36 + data + 68).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2).putInt(RATE).putInt(RATE * 4).putShort((short) 4).putShort((short) 16).put("data".getBytes()).putInt(data);
                o.write(h.array());
                for (float v : x) { int i = Math.max(-32768, Math.min(32767, Math.round(v * gain * 32767))); o.write(i); o.write(i >> 8); }
                ByteBuffer l = ByteBuffer.allocate(68).order(ByteOrder.LITTLE_ENDIAN);
                l.put("smpl".getBytes()).putInt(60).putInt(0).putInt(0).putInt(1000000000 / RATE).putInt(60).putInt(0).putInt(0).putInt(0).putInt(1).putInt(0);
                l.putInt(0).putInt(0).putInt(0).putInt(x.length / 2 - 1).putInt(0).putInt(0); o.write(l.array());
            }
            Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally { tmp.delete(); }
    }

    /** Bytes que a exportacao ocupa. */
    static long size(Engine.Song s, int bars, int files) { return files * (frames(s, bars) * 4L + 112); }

    /** Salva a musica completa e/ou um arquivo por instrumento ligado. names: rotulo da musica completa e de cada instrumento. */
    static List<File> export(Engine.Song s, Mix mix, Part p, boolean full, boolean each, File dir, String full0, List<String> names, DoubleConsumer progress, BooleanSupplier cancel) throws Exception {
        List<Integer> parts = new ArrayList<>(); if (each) for (int i = 0; i < mix.on().length; i++) if (mix.on()[i]) parts.add(i);
        double[] done = new double[1 + parts.size()]; List<File> out = new ArrayList<>(); Files.createDirectories(dir.toPath());
        IntFunction<DoubleConsumer> step = k -> v -> { synchronized (done) { done[k] = v; progress.accept(Arrays.stream(done).average().orElse(0)); } };
        float gain = first(s, mix, p, full ? new File(dir, full0 + ".wav") : null, step.apply(0), cancel); if (full) out.add(new File(dir, full0 + ".wav"));
        // dois por vez: usa os dois nucleos de um PC simples sem gastar memoria demais
        ExecutorService ex = Executors.newFixedThreadPool(Math.min(2, Runtime.getRuntime().availableProcessors())); AtomicBoolean failed = new AtomicBoolean();
        try {
            List<Future<File>> l = new ArrayList<>();
            for (int k = 0; k < parts.size(); k++) {
                int i = parts.get(k); DoubleConsumer v = step.apply(k + 1);
                l.add(ex.submit(() -> { File f = new File(dir, names.get(i) + ".wav"); wav(render(s, mix.only(i), p, v, () -> failed.get() || cancel.getAsBoolean()), gain, f); return f; }));
            }
            for (Future<File> f : l) out.add(f.get());
        } catch (ExecutionException e) { failed.set(true); throw e.getCause() instanceof Exception c ? c : e;
        } finally { ex.shutdown(); ex.awaitTermination(10, TimeUnit.SECONDS); }
        return out;
    }

    /** A musica completa define o ganho de todos os arquivos: 3 dB de folga. */
    private static float first(Engine.Song s, Mix mix, Part p, File out, DoubleConsumer v, BooleanSupplier cancel) throws Exception {
        float[] x = render(s, mix, p, v, cancel); float top = peak(x), gain = top > 0 ? .7f / top : 1; if (out != null) wav(x, gain, out); return gain;
    }
}
