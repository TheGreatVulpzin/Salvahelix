package salvahelix;

import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import javax.sound.midi.MidiSystem;

/** O mesmo nome com os mesmos ajustes tem de gerar sempre a mesma musica, em qualquer versao e em qualquer PC. */
final class EngineTest {
    /** Uma musica de cada estilo, no automatico e no manual. Os codigos sao os da versao 1.1. */
    private static final String[] GOLDEN = {
        "b391b38e6b981d09", "ab758fd1743554ae", "7924d3331a054717", "850f0f49d38223b9", "a2a914533a908f1d", "42bcb3ebba347516"};

    public static void main(String[] a) throws Exception {
        boolean ok = true;
        for (int i = 0; i < 6; i++) {
            Engine.Style st = Engine.STYLES.get(i / 2);
            Engine.Params q = new Engine.Params("O pinh\u00e3o c\u00f3smico", i / 2, i % 2 == 1, 137, 8, st.minBars());
            String h = hash(Engine.generate(q)), again = hash(Engine.generate(q));
            boolean good = h.equals(again) && h.equals(GOLDEN[i]);
            System.out.println((good ? "ok    " : "FALHA ") + st.en() + (q.manual() ? " manual " : " auto ") + h);
            ok &= good;
        }
        ok &= wav();
        System.exit(ok ? 0 : 1);
    }

    private static boolean[] all(Engine.Song s) { boolean[] b = new boolean[Engine.STYLES.get(s.params().style()).parts().size()]; Arrays.fill(b, true); return b; }

    private static String hash(Engine.Song s) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        MidiSystem.write(Engine.filtered(s.seq(), all(s)), 1, o);
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(o.toByteArray()), 0, 8);
    }

    /** Salva um WAV curto e confere se ele tem som. */
    private static boolean wav() throws Exception {
        Engine.Song s = Engine.generate(new Engine.Params("WAV", 2, true, 240, 0, 32));
        File f = File.createTempFile("salva", ".wav");
        try {
            Engine.saveWav(s, all(s), f, v -> { }, () -> false);
            int peak = 0;
            try (var in = javax.sound.sampled.AudioSystem.getAudioInputStream(f)) {
                byte[] b = in.readAllBytes();
                for (int i = 0; i + 1 < b.length; i += 2) peak = Math.max(peak, Math.abs((short) (b[i] & 255 | b[i + 1] << 8)));
            }
            boolean good = f.length() > 44100 * 4 * s.seconds() && peak > 1000;
            System.out.println((good ? "ok    " : "FALHA ") + "WAV " + f.length() + " bytes, pico " + peak);
            return good;
        } finally { f.delete(); }
    }
}
