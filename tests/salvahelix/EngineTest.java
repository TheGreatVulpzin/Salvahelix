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
        // sem argumentos, faz tudo; com nomes, so aqueles testes
        Set<String> only = Set.of(a); boolean ok = true;
        if (only.isEmpty() || only.contains("musicas")) for (int i = 0; i < 6; i++) {
            Engine.Style st = Engine.STYLES.get(i / 2);
            Engine.Params q = new Engine.Params("O pinh\u00e3o c\u00f3smico", i / 2, i % 2 == 1, 137, 8, st.minBars());
            String h = hash(Engine.generate(q)), again = hash(Engine.generate(q));
            boolean good = h.equals(again) && h.equals(GOLDEN[i]);
            System.out.println((good ? "ok    " : "FALHA ") + st.en() + (q.manual() ? " manual " : " auto ") + h);
            ok &= good;
        }
        if (only.isEmpty() || only.contains("wav")) ok &= wav();
        if (only.isEmpty() || only.contains("mp3")) ok &= mp3();
        if (only.isEmpty() || only.contains("volume")) ok &= volume();
        if (only.isEmpty() || only.contains("history")) ok &= history();
        if (only.isEmpty() || only.contains("mixer")) ok &= mixer();
        if (only.isEmpty() || only.contains("loop")) ok &= loop();
        if (only.isEmpty() || only.contains("bank")) ok &= bank();
        System.exit(ok ? 0 : 1);
    }

    private static Mix all(Engine.Song s) { return Mix.all(Engine.STYLES.get(s.params().style()).parts().size()); }

    private static String hash(Engine.Song s) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        MidiSystem.write(Engine.filtered(s, all(s)), 1, o);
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
            var in = syn.openStream(new javax.sound.sampled.AudioFormat(44100, 16, 2, true, false), Engine.EMPTY); Engine.loadBank(syn, null); Engine.volume(syn, volume);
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

    /** Forca das notas de um instrumento. */
    private static int force(Engine.Song s, Mix m, int part) throws Exception {
        int sum = 0; Engine.Style st = Engine.STYLES.get(s.params().style());
        for (var e : Engine.ordered(Engine.filtered(s, m))) if (e.getMessage() instanceof javax.sound.midi.ShortMessage n && n.getCommand() == 0x90 && Engine.partOf(st, n) == part) sum += n.getData2();
        return sum;
    }

    /** Na percussao, que divide um canal, o volume muda so as notas do instrumento. No piano, muda o canal. Tocar e salvar usam a mesma conta. */
    private static boolean mixer() throws Exception {
        Engine.Song s = Engine.generate(new Engine.Params("Mixer", 2, true, 240, 0, 32)), p = Engine.generate(new Engine.Params("Mixer", 0, true, 200, 0, 96));
        int k = 0, two = 1; Mix all = all(s), half = all(s), zero = all(s); // um instrumento com muitas notas e outro qualquer
        for (int i = 0; i < 7; i++) if (force(s, all, i) > force(s, all, k)) { two = k; k = i; } else if (i != k && force(s, all, i) > 0) two = i;
        half.vol()[k] = 50; zero.vol()[k] = 0;
        int a = force(s, all, k), h = force(s, half, k); boolean drums = a > 0 && Math.abs(h - a / 2.0) < a * .02 && force(s, zero, k) == 0 && force(s, half, two) == force(s, all, two) && force(s, all, two) > 0;
        Mix pm = all(p); pm.vol()[4] = 30; int c = Engine.STYLES.get(0).parts().get(4).channel(), cc = -1;
        for (var e : Engine.ordered(Engine.filtered(p, pm))) if (e.getMessage() instanceof javax.sound.midi.ShortMessage n && n.getCommand() == 0xB0 && n.getChannel() == c && n.getData1() == 7) cc = n.getData2();
        List<String> sent = new ArrayList<>();
        var live = new Mix.Live(new javax.sound.midi.Receiver() { public void send(javax.sound.midi.MidiMessage m, long t) { sent.add(HexFormat.of().formatHex(m.getMessage())); } public void close() { } });
        Mix kick = all(s); kick.vol()[0] = 50; live.song(Engine.STYLES.get(2), kick); live.send(new javax.sound.midi.ShortMessage(0x99, 36, 100), -1); live.song(Engine.STYLES.get(0), pm); pm.vol()[4] = 10; live.changed();
        return say(drums && cc == 30 && sent.contains("992432") && sent.contains(String.format("b%x070a", c)), "mixer: percussao " + a + " para " + h + ", canal do baixo " + cc);
    }

    /** O trecho emenda sem falha, os arquivos tem o mesmo tamanho e a soma dos instrumentos e a musica. */
    private static boolean loop() throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("salva").toFile(); boolean ok = true;
        try {
            for (int style = 0; style < 3; style++) {
                Engine.Style st = Engine.STYLES.get(style); int n = st.parts().size();
                Engine.Song s = Engine.generate(new Engine.Params("Loop", style, true, 180, 0, st.minBars())); Mix m = all(s); m.vol()[1] = 60;
                Loop.Part p = Loop.pick(s, m.on(), 8); List<String> names = new ArrayList<>(); for (int i = 0; i < n; i++) names.add("p" + i);
                List<File> f = Loop.export(s, m, p, true, true, new File(dir, "" + style), "tudo", names, v -> { }, () -> false);
                short[] full = pcm(f.get(0)); int[] sum = new int[full.length]; boolean same = f.size() == n + 1;
                for (File x : f) { short[] y = pcm(x); same &= y.length == full.length && x.length() == Loop.size(s, 8, 1); if (x != f.get(0)) for (int i = 0; i < y.length; i++) sum[i] += y[i]; }
                int worst = 0, top = 0; for (int i = 0; i < full.length; i++) { worst = Math.max(worst, Math.abs(sum[i] - full[i])); top = Math.max(top, Math.abs(full[i])); }
                byte[] b = java.nio.file.Files.readAllBytes(f.get(0).toPath()); var h = java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN); int at = 44 + full.length * 2;
                boolean head = h.getInt(4) == b.length - 8 && new String(b, at, 4).equals("smpl") && h.getInt(at + 8 + 28) == 1 && h.getInt(at + 8 + 36 + 8) == 0 && h.getInt(at + 8 + 36 + 12) == full.length / 2 - 1;
                boolean len = full.length / 2 == Math.round(8 * 4 * 60.0 / 180 * 44100) && p.from() % 4 == 0;
                ok &= say(same && head && len && worst <= 40 && top > 22000 && top < 23500, "loop " + st.en() + ": compasso " + (p.from() + 1) + ", " + full.length / 2 + " amostras, pico " + top + ", soma difere " + worst);
            }
        } finally { try (var w = java.nio.file.Files.walk(dir.toPath())) { w.sorted(Comparator.reverseOrder()).forEach(q -> q.toFile().delete()); } }
        return ok;
    }
    private static short[] pcm(File f) throws Exception {
        try (var in = javax.sound.sampled.AudioSystem.getAudioInputStream(f)) { byte[] b = in.readAllBytes(); short[] r = new short[b.length / 2]; java.nio.ByteBuffer.wrap(b).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(r); return r; }
    }

    /** Aceita um banco valido e recusa um arquivo qualquer. */
    private static boolean bank() throws Exception {
        File bad = File.createTempFile("salva", ".sf2"); java.nio.file.Files.writeString(bad.toPath(), "nada"); File good = new File(Engine.appDir(), "TimGM6mb.sf2");
        try { Engine.bank = new File("nao-existe.sf2"); boolean back = Engine.bankFile().equals(good); Engine.bank = null; return say(back && Engine.badBank(good) == null && Engine.badBank(bad) != null && Engine.badBank(new File("nao-existe.sf2")) != null, "banco de sons") & links(good); } finally { bad.delete(); }
    }
    /** O atalho entra uma vez so, volta do arquivo e sai da lista sem apagar o banco. */
    private static boolean links(File sf) throws Exception {
        File dir = java.nio.file.Files.createTempDirectory("salva").toFile(), list = new File(dir, "soundfonts.txt"); App.cfgFile = new File(dir, "config.properties");
        try {
            Banks.link(sf); Banks.link(sf); boolean in = Banks.all().contains(sf) && Banks.linked(sf) && java.nio.file.Files.readAllLines(list.toPath()).size() == 1 && Banks.from(Banks.key(sf)).equals(sf);
            Banks.unlink(sf); File own = new File(Banks.dir(), "x.sf2"); Banks.link(own);
            return say(in && !Banks.all().contains(sf) && sf.isFile() && !Banks.linked(own) && Banks.key(own).equals("x.sf2") && Banks.from("x.sf2").equals(own), "lista de bancos");
        } finally { list.delete(); dir.delete(); }
    }
}
