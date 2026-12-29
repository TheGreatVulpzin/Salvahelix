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
        ok &= mp3();
        ok &= volume();
        ok &= history();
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

    private static boolean say(boolean good, String s) { System.out.println((good ? "ok    " : "FALHA ") + s); return good; }

    /** O MP3 tem 192 kbps e a mesma duracao do WAV. */
    private static boolean mp3() throws Exception {
        Engine.Song s = Engine.generate(new Engine.Params("MP3", 2, true, 240, 0, 32));
        File f = File.createTempFile("salva", ".mp3");
        try {
            Engine.saveMp3(s, all(s), f, v -> { }, () -> false);
            byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
            double sec = b.length * 8 / 192000.0;
            return say((b[0] & 255) == 0xFF && (b[1] & 0xE0) == 0xE0 && sec > s.seconds() && sec < s.seconds() + 5, "MP3 " + b.length + " bytes, " + Math.round(sec) + " s");
        } finally { f.delete(); }
    }

    /** Metade do volume tem de soar mais baixo, e zero tem de ser silencio. */
    private static boolean volume() throws Exception {
        double full = loud(100), half = loud(50), none = loud(0);
        return say(half < full * .4 && half > full * .1 && none == 0, "volume 100, 50 e 0: " + Math.round(full) + ", " + Math.round(half) + ", " + Math.round(none));
    }
    private static double loud(int volume) throws Exception {
        try (var syn = Engine.synth()) {
            var in = syn.openStream(new javax.sound.sampled.AudioFormat(44100, 16, 2, true, false), null); Engine.loadBank(syn); Engine.volume(syn, volume);
            in.readNBytes(44100); syn.getReceiver().send(new javax.sound.midi.ShortMessage(0x90, 60, 80), -1);
            byte[] b = in.readNBytes(44100 * 2); double sum = 0;
            for (int i = 0; i < b.length; i += 2) { int v = (short) (b[i] & 255 | b[i + 1] << 8); sum += v * (double) v; }
            return Math.sqrt(sum / (b.length / 2));
        }
    }

    /** O historico guarda 20, sem repetir, e volta igual do arquivo. */
    private static boolean history() throws Exception {
        App.cfgFile = File.createTempFile("salva", ".properties");
        try {
            Engine.Params odd = new Engine.Params("Rock & Roll | a\u00e7\u00e3o = #1", 1, true, 137, 8, 96);
            History.toggle(odd); for (int i = 0; i < 25; i++) History.add(new Engine.Params("m" + i, 0, false, 0, 0, 0)); History.add(odd); History.add(odd);
            var c = new Properties(); try (var in = new FileInputStream(App.cfgFile)) { c.load(in); }
            var before = List.copyOf(History.recent); boolean good = before.size() == 20 && before.get(0).equals(odd) && before.get(1).name().equals("m24");
            App.CFG.clear(); App.CFG.putAll(c);
            return say(good && History.load("historico").equals(before) && History.load("favorito").equals(List.of(odd)) && !History.toggle(odd), "historico e favoritos");
        } finally { App.cfgFile.delete(); }
    }
}
