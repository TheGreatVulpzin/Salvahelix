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
        if (only.isEmpty() || only.contains("estilos")) ok &= styles();
        if (only.isEmpty() || only.contains("editor")) ok &= editor();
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

    /** Abrir um estilo no Styler nao muda a musica dele, e um estilo muito mexido ainda gera musica. */
    private static boolean editor() throws Exception {
        String[] part = System.getProperty("parte", "0/1").split("/"); int which = Integer.parseInt(part[0]), of = Integer.parseInt(part[1]);
        List<String> bad = new java.util.concurrent.CopyOnWriteArrayList<>() { @Override public boolean add(String x) { System.out.println("      " + x); return super.add(x); } }; var pool = java.util.concurrent.Executors.newFixedThreadPool(of > 1 ? 1 : 2, r -> { Thread t = new Thread(r); t.setDaemon(true); return t; });
        List<java.util.concurrent.Future<?>> l = new ArrayList<>(); List<Engine.Style> all = new ArrayList<>(Engine.STYLES);
        for (int k = which; k < all.size(); k += of) {
            int id = k; Engine.Style s = all.get(k);
            l.add(pool.submit(() -> {
                String at = "copia"; try {
                    StyleDoc d = StyleDoc.of(s); String xml = d.xml(); Engine.Params q = new Engine.Params("Copia fiel", id, true, 120, 0, s.minBars());
                    if (!notes(Engine.generate(q)).equals(notes(Engine.generate(q, d.style(), xml)))) bad.add(s.en() + ": a copia toca outra musica"); d.load(xml); if (!d.xml().equals(xml)) bad.add(s.en() + ": abrir de novo muda o arquivo");
                    for (int seed = 0; seed < 3; seed++) {
                        Random r = new Random(id * 10L + seed); d = StyleDoc.of(s); StringBuilder did = new StringBuilder();
                        for (int n = 0; n < 12; n++) {
                            StyleDoc.Row w = d.rows.get(r.nextInt(d.rows.size())); int what = r.nextInt(9); did.append(' ').append(what); at = did.toString();
                            switch (what) {
                                case 0, 1 -> { int step = r.nextInt(d.rhythm(w).len); boolean on = r.nextInt(4) > 0; d.set(w, step, on); if (d.rhythm(w).on(step) != on) bad.add(s.en() + ": o passo nao mudou," + at); }
                                case 2 -> { if (!w.isDrum()) { int c = r.nextInt(4); d.kind(w, c); if (d.kind(w) != c && c != StyleDoc.BASS && c != StyleDoc.SINGLE) bad.add(s.en() + ": tipo de notas " + c); } }
                                case 3 -> { if (d.rows.size() > 2) { int was = d.rows.size(); d.remove(w); if (d.rows.size() != was - 1) bad.add(s.en() + ": excluir," + at); } }
                                case 4 -> { if (r.nextBoolean()) d.addDrum(d.freeDrum()); else if (d.freeChannel() >= 0) d.addInstrument(r.nextInt(128), r.nextInt(4)); d.set(d.rows.get(d.rows.size() - 1), 0, true); }
                                case 5 -> { int p = r.nextInt(101); d.presence(w, p); if (Math.abs(d.presence(w) - p) > 1) bad.add(s.en() + ": presenca " + p + " virou " + d.presence(w)); }
                                case 6 -> { int[] m = {2, 3, 4}; d.meter(m[r.nextInt(3)], r.nextBoolean() ? 4 : 6); }
                                case 7 -> { int b = 70 + r.nextInt(100); d.bpm(b, b + r.nextInt(20)); }
                                default -> { if (w.isDrum()) d.sound(w, d.freeDrum()); else { d.sound(w, r.nextInt(128)); d.octave(w, 2 + r.nextInt(5)); } }
                            }
                        }
                        String x = d.xml(); d.load(x); if (!d.xml().equals(x)) bad.add(s.en() + ": gravar e abrir muda o arquivo," + at); if (!d.sounds()) continue;
                        Engine.Song g = Engine.generate(new Engine.Params("Editado " + seed, id, false, 0, 0, 0), d.style(), x); if (notes(g).isEmpty()) bad.add(s.en() + ": ficou muda," + at);
                    }
                } catch (Throwable e) { while (e.getCause() != null) e = e.getCause(); bad.add(s.en() + " (" + at + "): " + e + " " + Arrays.toString(Arrays.copyOf(e.getStackTrace(), 5))); }
            }));
        }
        for (int k = 0; k < l.size(); k++) try { l.get(k).get(30, java.util.concurrent.TimeUnit.SECONDS); } catch (java.util.concurrent.TimeoutException e) { bad.add(all.get(which + k * of).en() + ": travou"); }
        pool.shutdownNow(); return say(bad.isEmpty(), "editor de estilos, " + l.size() * 3 + " estilos mexidos");
    }
    private static List<String> notes(Engine.Song s) { List<String> l = new ArrayList<>(); for (var t : s.seq().getTracks()) for (int i = 0; i < t.size(); i++) if (t.get(i).getMessage() instanceof javax.sound.midi.ShortMessage m && (m.getCommand() == 0x90 || m.getCommand() == 0x80)) l.add(t.get(i).getTick() + ":" + m.getStatus() + ":" + m.getData1() + ":" + (m.getChannel() == 9 ? 0 : m.getData2())); Collections.sort(l); return l; }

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

    /** Todo estilo gera no automatico e nos dois limites de duracao, sempre igual, e todo instrumento toca em alguma musica. */
    private static boolean styles() throws Exception {
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2); List<java.util.concurrent.Future<String>> l = new ArrayList<>(); boolean ok = Engine.STYLES.size() >= 25;
        for (int i = 0; i < Engine.STYLES.size(); i++) { int k = i; l.add(pool.submit(() -> style(k))); }
        for (int i = 0; i < l.size(); i++) { String bad = l.get(i).get(); if (!bad.isEmpty()) ok = say(false, Engine.STYLES.get(i).en() + ":" + bad); }
        pool.shutdown(); return say(ok, Engine.STYLES.size() + " estilos");
    }
    private static String style(int i) {
        Engine.Style st = Engine.STYLES.get(i); StringBuilder bad = new StringBuilder(); int[] notes = new int[st.parts().size()]; long slow = 0;
        try {
            for (int k = 0; k < 5; k++) {
                Engine.Params q = new Engine.Params("Teste " + k, i, k > 2, 120, 3, k == 3 ? st.minBars() : st.maxBars()); long t = System.nanoTime(); Engine.Song s = Engine.generate(q); slow = Math.max(slow, System.nanoTime() - t);
                if (k == 0 && !hash(s).equals(hash(Engine.generate(q)))) bad.append(" muda;"); if (k > 2 && (s.bars() != q.bars() || s.bpm() != 120 || st.hasKey() && s.key() != 3)) bad.append(" ajustes;");
                if (k < 3 && (s.bpm() < st.bpmMin() || s.bpm() > st.bpmMax() || s.seconds() < 120 || s.seconds() > 450)) bad.append(" tempo " + s.bpm() + " BPM " + Math.round(s.seconds()) + " s;");
                var tr = s.seq().getTracks(); for (int t2 = 0; t2 < tr.length; t2++) for (int e = 0; e < tr[t2].size(); e++) if (tr[t2].get(e).getMessage() instanceof javax.sound.midi.ShortMessage m && m.getCommand() == 0x90 && m.getData2() > 0) { if (t2 == 0) bad.append(" nota sem dono;"); else notes[t2 - 1]++; }
            }
            for (int k = 0; k < notes.length; k++) if (notes[k] == 0 && i != 2) bad.append(" mudo: " + st.parts().get(k).en() + ";"); if (slow > 7e9) bad.append(" lento: " + slow / 1000000 + " ms;");
        } catch (Exception e) { bad.append(" " + e); }
        return bad.toString();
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
