package salvahelix;

import com.soundhelix.component.player.impl.MidiPlayer;
import com.soundhelix.component.songnameengine.SongNameEngine;
import com.soundhelix.misc.SongContext;
import com.soundhelix.util.SongUtils;
import com.soundhelix.util.XMLUtils;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.DoubleConsumer;
import javax.sound.midi.*;
import javax.sound.sampled.*;
import org.w3c.dom.Node;

/** Gera musicas com o SoundHelix, separa por instrumento e exporta. */
final class Engine {
    /** Um instrumento: rotulos e o que ele cobre (canal, ou notas da bateria). */
    record Part(String pt, String en, int channel, Set<Integer> pitches) {}
    record Style(String pt, String en, String file, boolean hasKey, int minBars, int maxBars, List<Part> parts) {}
    record Params(String name, int style, boolean manual, int bpm, int key, int bars) {}
    record Song(Params params, Sequence seq, int bpm, int key, int bars, double seconds) {}

    private static Part p(String pt, String en, int ch, Integer... n) { return new Part(pt, en, ch - 1, Set.of(n)); }

    static final List<Style> STYLES = List.of(
        new Style("Piano", "Piano", "Piano.xml", true, 96, 192, List.of(
            p("Melodia", "Melody", 3), p("Acompanhamento", "Accompaniment", 2), p("Arpejo", "Arpeggio", 1), p("Fundo", "Pad", 4),
            p("Baixo", "Bass", 5), p("Baixo aleatório", "Random bass", 6), p("Bateria", "Drums", 10))),
        new Style("Piano 2", "Piano 2", "Piano2.xml", true, 80, 200, List.of(
            p("Melodia", "Melody", 3), p("Melodia 2", "Melody 2", 4), p("Acompanhamento", "Accompaniment", 2), p("Baixo", "Bass", 1))),
        new Style("Percussão", "Percussion", "Percussion.xml", false, 32, 400, List.of(
            p("Bumbo", "Bass drum", 10, 36), p("Caixa e palmas", "Snare and clap", 10, 38, 39),
            p("Pratos", "Cymbals", 10, 42, 46, 49, 53), p("Tons", "Toms", 10, 41, 43, 45, 47, 48, 50),
            p("Congas e timbales", "Congas and timbales", 10, 60, 61, 62, 63, 64, 65, 66),
            p("Madeira", "Wood", 10, 75, 76, 77), p("Outros", "Others", 10))));

    static File appDir() {
        try {
            File f = new File(Engine.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return f.isFile() ? f.getParentFile() : new File(System.getProperty("salva.app", "app"));
        } catch (Exception e) { return new File("app"); }
    }

    static Song generate(Params q) throws Exception {
        Style st = STYLES.get(q.style);
        File f = new File(appDir(), "examples/" + st.file);
        String xml = Files.readString(f.toPath(), StandardCharsets.UTF_8);
        if (q.manual) {
            xml = xml.replaceFirst("(?s)<bars>.*?</bars>", "<bars>" + q.bars + "</bars>");
            int i = xml.indexOf("<player");
            String pl = xml.substring(i).replaceFirst("(?s)<bpm>.*?</bpm>", "<bpm>" + q.bpm + "</bpm>");
            if (st.hasKey) pl = pl.replaceFirst("(?s)<transposition>.*?</transposition>", "<transposition>" + (q.key < 2 ? 72 + q.key : 60 + q.key) + "</transposition>");
            xml = xml.substring(0, i) + pl;
        }
        SongContext c = SongUtils.generateSong(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), f.toURI().toASCIIString() /* o XInclude recusa acentos no caminho */, q.name.trim());
        MidiPlayer mp = (MidiPlayer) c.getPlayer();
        Sequence raw = mp.renderSequence(c);
        int bpm = mp.getMilliBPM() / 1000, bars = c.getStructure().getBars();
        double sec = bars * c.getStructure().getBeatsPerBar() * 60.0 / bpm;
        return new Song(q, split(raw, st), bpm, Math.floorMod(mp.getTransposition(), 12), bars, sec);
    }

    /** Uma trilha para os dados gerais e uma para cada instrumento, para poder ligar e desligar. */
    private static Sequence split(Sequence raw, Style st) throws Exception {
        Sequence s = new Sequence(raw.getDivisionType(), raw.getResolution());
        for (int i = 0; i <= st.parts.size(); i++) s.createTrack();
        Track[] out = s.getTracks();
        long end = raw.getTickLength();
        for (Track t : raw.getTracks()) for (int i = 0; i < t.size(); i++) {
            MidiEvent e = t.get(i);
            if (e.getMessage() instanceof ShortMessage m) out[partOf(st, m) + 1].add(new MidiEvent((MidiMessage) m.clone(), e.getTick()));
            else if (e.getMessage() instanceof MetaMessage m && m.getType() != 0x2F) out[0].add(new MidiEvent((MidiMessage) m.clone(), e.getTick()));
        }
        for (Track t : out) t.get(t.size() - 1).setTick(Math.max(end, t.ticks()));
        return s;
    }

    static int partOf(Style st, ShortMessage m) {
        int any = -1;
        for (int i = 0; i < st.parts.size(); i++) {
            Part p = st.parts.get(i);
            if (p.channel != m.getChannel()) continue;
            if (p.pitches.contains(m.getData1())) return i;
            if (p.pitches.isEmpty()) any = i;
        }
        return any;
    }

    /** Copia so os instrumentos ligados, com o volume do mixer. */
    static Sequence filtered(Song song, Mix mix) throws Exception {
        Sequence s = song.seq; Style st = STYLES.get(song.params.style);
        Sequence r = new Sequence(s.getDivisionType(), s.getResolution());
        Track[] ts = s.getTracks();
        for (int i = 0; i < ts.length; i++) {
            if (i > 0 && !mix.on()[i - 1]) continue;
            Track t = r.createTrack();
            if (i > 0 && mix.vol()[i - 1] != 100 && Mix.ownChannel(st, i - 1)) t.add(new MidiEvent(new ShortMessage(ShortMessage.CONTROL_CHANGE, st.parts.get(i - 1).channel, 7, mix.vol()[i - 1]), 0));
            for (int k = 0; k < ts[i].size(); k++) {
                MidiEvent e = ts[i].get(k); if (i == 0 || !(e.getMessage() instanceof ShortMessage m)) { t.add(e); continue; }
                MidiMessage n = mix.apply(st, i - 1, m); if (n != null) t.add(n == m ? e : new MidiEvent(n, e.getTick()));
            }
            t.get(t.size() - 1).setTick(ts[i].ticks());
        }
        return r;
    }

    static void saveMidi(Song song, Mix mix, File out) throws Exception {
        File tmp = tmp(out);
        try {
            MidiSystem.write(filtered(song, mix), 1, tmp);
            Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally { tmp.delete(); }
    }

    static File tmp(File out) throws IOException {
        File d = out.getAbsoluteFile().getParentFile();
        d.mkdirs();
        return File.createTempFile("salva", ".tmp", d);
    }

    static final class Cancelled extends IOException {}

    static com.sun.media.sound.SoftSynthesizer synth() { return new com.sun.media.sound.SoftSynthesizer(); }
    /** O sintetizador abre vazio: sem isto, ele carrega o banco do Windows a cada vez, so para o programa descartar. */
    static final Map<String, Object> EMPTY = Map.of("load default soundbank", false);

    /** Banco de sons escolhido nas opcoes; null usa o que vem com o programa. */
    static volatile File bank;
    /** O arquivo escolhido, ou null se ele nao existe mais. */
    static File bank(File b) { return b != null && b.isFile() ? b : null; }
    static File bankFile() { File b = bank(bank); return b != null ? b : defaultBank(); }
    private static File defaultBank() { return new File(appDir(), "TimGM6mb.sf2"); }

    private record Bank(File file, long size, long time, Soundbank sounds) {
        boolean same(File f) { return file.equals(f) && size == f.length() && time == f.lastModified(); }
    }
    /** Bancos abertos, repartidos entre os sintetizadores: cada amostra fica uma vez so na memoria. */
    private static final List<Bank> OPEN = new ArrayList<>();

    /** O Java le o arquivo byte por byte, direto do disco. O buffer evita a demora; um banco enorme fica no disco, para caber na memoria. */
    private static Soundbank open(File f) throws Exception {
        if (f.length() > 200L << 20) return MidiSystem.getSoundbank(f);
        try (InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16)) { return MidiSystem.getSoundbank(in); }
    }

    /**
     * Carrega so os instrumentos que a musica usa (null: o piano). Primeiro os do banco padrao e, por cima, os do banco
     * escolhido: o que falta nele, como a bateria em um banco so de piano, vem do padrao.
     */
    static synchronized void loadBank(com.sun.media.sound.SoftSynthesizer syn, Sequence seq) throws Exception {
        File base = defaultBank(), own = bankFile(); List<File> l = own.equals(base) ? List.of(base) : List.of(base, own);
        OPEN.removeIf(b -> l.stream().noneMatch(b::same)); boolean banks = false; boolean[][] used = new boolean[2][128]; used[0][0] = used[1][0] = true;
        if (seq != null) for (Track t : seq.getTracks()) for (int i = 0; i < t.size(); i++) if (t.get(i).getMessage() instanceof ShortMessage m) {
            if (m.getCommand() == ShortMessage.PROGRAM_CHANGE) used[m.getChannel() == 9 ? 1 : 0][m.getData1()] = true; else if (m.getCommand() == ShortMessage.CONTROL_CHANGE && (m.getData1() == 0 || m.getData1() == 32)) banks = true;
        }
        boolean any = banks; // as musicas de hoje so usam o banco 0
        try {
            for (File f : l) {
                Bank b = OPEN.stream().filter(x -> x.same(f)).findFirst().orElse(null); if (b == null) OPEN.add(b = new Bank(f, f.length(), f.lastModified(), open(f)));
                syn.loadInstruments(b.sounds, Arrays.stream(b.sounds.getInstruments()).map(Instrument::getPatch).filter(p -> (any || p.getBank() == 0) && used[drums(p) ? 1 : 0][p.getProgram()]).toArray(Patch[]::new));
            }
        } catch (OutOfMemoryError e) { OPEN.clear(); throw new IOException("banco grande demais: " + own, e); }
    }
    private static boolean drums(Patch p) { return p instanceof com.sun.media.sound.ModelPatch m && m.isPercussion(); }

    /** O texto do erro, ou null se o banco serve. */
    static String badBank(File f) {
        try {
            Soundbank b = open(f); boolean sf2 = b instanceof com.sun.media.sound.SF2Soundbank;
            if (!sf2 && !(b instanceof com.sun.media.sound.DLSSoundbank)) return "mBank";
            if (sf2 && b.getVersion().startsWith("3.")) return "mBank3"; // o .sf3 guarda as amostras em Ogg, que o Java nao le
            return Arrays.stream(b.getInstruments()).map(Instrument::getPatch).anyMatch(p -> drums(p) ? p.getProgram() == 0 : p.getBank() == 0) ? null : "mBankNo";
        } catch (Exception | OutOfMemoryError e) { e.printStackTrace(); return "mBank"; }
    }

    /** Volume geral da reproducao, de 0 a 100. Nao muda os arquivos salvos. */
    static void volume(com.sun.media.sound.SoftSynthesizer syn, int percent) throws Exception {
        int v = Math.round(16383 * percent / 100f); // o sintetizador ja aplica a curva
        byte[] m = {(byte) 0xF0, 0x7F, 0x7F, 0x04, 0x01, (byte) (v & 127), (byte) (v >> 7), (byte) 0xF7};
        try (Receiver r = syn.getReceiver()) { r.send(new SysexMessage(m, m.length), -1); }
    }

    private interface Writer { void write(AudioInputStream in, File out) throws Exception; }

    static void saveWav(Song song, Mix mix, File out, DoubleConsumer progress, java.util.function.BooleanSupplier cancel) throws Exception {
        render(song, mix, out, progress, cancel, (in, f) -> AudioSystem.write(in, AudioFileFormat.Type.WAVE, f));
    }

    /** MP3 estereo de 192 kbps, com o jump3r (LAME em Java). */
    static void saveMp3(Song song, Mix mix, File out, DoubleConsumer progress, java.util.function.BooleanSupplier cancel) throws Exception {
        render(song, mix, out, progress, cancel, (in, f) -> {
            var enc = new de.sciss.jump3r.lowlevel.LameEncoder(in.getFormat(), 192, de.sciss.jump3r.lowlevel.LameEncoder.CHANNEL_MODE_JOINT_STEREO, 5, false);
            byte[] mp3 = new byte[enc.getPCMBufferSize() + 7200];
            // um nucleo gera o proximo pedaco enquanto o outro converte o atual
            ExecutorService ex = Executors.newSingleThreadExecutor();
            Callable<byte[]> read = () -> in.readNBytes(enc.getPCMBufferSize());
            try (OutputStream o = new BufferedOutputStream(new FileOutputStream(f))) {
                Future<byte[]> next = ex.submit(read);
                for (byte[] pcm; (pcm = next.get()).length > 0; ) { next = ex.submit(read); o.write(mp3, 0, enc.encodeBuffer(pcm, 0, pcm.length, mp3)); }
                o.write(mp3, 0, enc.encodeFinish(mp3));
            } catch (ExecutionException e) { throw e.getCause() instanceof Exception x ? x : e;
            } finally { ex.shutdown(); ex.awaitTermination(10, TimeUnit.SECONDS); enc.close(); }
        });
    }

    /** Todas as trilhas juntas. No mesmo instante, primeiro solta notas, depois toca. */
    static List<MidiEvent> ordered(Sequence s) {
        List<MidiEvent> ev = new ArrayList<>();
        for (Track t : s.getTracks()) for (int i = 0; i < t.size(); i++) ev.add(t.get(i));
        ev.sort(Comparator.comparingLong(MidiEvent::getTick).thenComparingInt(e -> e.getMessage().getStatus() >> 4 == 9 ? 1 : 0));
        return ev;
    }

    private static void render(Song song, Mix mix, File out, DoubleConsumer progress, java.util.function.BooleanSupplier cancel, Writer writer) throws Exception {
        Sequence s = filtered(song, mix);
        List<MidiEvent> ev = ordered(s);
        AudioFormat fmt = new AudioFormat(44100, 16, 2, true, false);
        File tmp = tmp(out);
        try (var syn = synth()) {
            AudioInputStream in = syn.openStream(fmt, EMPTY);
            loadBank(syn, song.seq);
            Receiver r = syn.getReceiver();
            double us = 0, per = 60e6 / song.bpm / s.getResolution();
            for (MidiEvent e : ev) {
                us = e.getTick() * per;
                if (e.getMessage() instanceof ShortMessage) r.send(e.getMessage(), (long) us);
            }
            long frames = (long) ((us / 1e6 + 3) * 44100), bytes = frames * 4;
            InputStream watch = new FilterInputStream(in) {
                long n;
                @Override public int read(byte[] b, int o, int l) throws IOException {
                    if (cancel.getAsBoolean()) throw new Cancelled();
                    int k = super.read(b, o, l);
                    if (k > 0) { n += k; progress.accept(Math.min(1, n / (double) bytes)); }
                    return k;
                }
            };
            writer.write(new AudioInputStream(watch, fmt, frames), tmp);
            Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally { tmp.delete(); }
    }

    // ---------- nomes ----------

    private static final Random RND = new Random();
    private static final java.util.regex.Pattern SKIP = java.util.regex.Pattern.compile(
        "(?i)suicid|sexy|pervert|drug|acid|pants|pistol|lascivious|flaccid|self-destruct|flirt|throbbing|silicone|drunken|behind bars|middle east|-wing|raving|demented");

    static String randomName(boolean pt) {
        if (pt) return nomePt();
        try {
            var f = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            Node n = f.newDocumentBuilder().parse(new File(appDir(), "includes/Standard-SongNameEngine.xml")).getDocumentElement();
            for (int i = 0; i < 200; i++) {
                String s = XMLUtils.getInstance(null, SongNameEngine.class, n, RND.nextLong(), -1).createSongName();
                if (!SKIP.matcher(s).find()) return s;
            }
        } catch (Exception e) { e.printStackTrace(); }
        return "Song " + (1 + RND.nextInt(999));
    }

    private static final String[] SUBST = ("o gato,o cachorro,a capivara,o sapo,a coruja,o robô,a vizinha,o padeiro,a geladeira,o ventilador,a bicicleta,o disquete,"
        + "a impressora,o teclado,a lua,o cometa,a montanha,o rio,a tempestade,o trem,a estação,o farol,a janela,o pinhão,a cuia,o pudim,a pamonha,o castelo,"
        + "a floresta,o dragão,a formiga,o besouro,a mosca,o astronauta,a professora,o mágico,a rainha,o fantasma,a sombra,o relógio,a chuva,o deserto").split(",");
    private static final String[] ADJ = ("elétrico/elétrica,perdido/perdida,misterioso/misteriosa,dourado/dourada,invisível,teimoso/teimosa,sonolento/sonolenta,"
        + "digital,analógico/analógica,solitário/solitária,apressado/apressada,congelado/congelada,cósmico/cósmica,desafinado/desafinada,elegante,gigante,"
        + "silencioso/silenciosa,barulhento/barulhenta,nostálgico/nostálgica,radical,secreto/secreta,torto/torta,valente,veloz,encantado/encantada,"
        + "subterrâneo/subterrânea,pixelado/pixelada,distraído/distraída,infinito/infinita,brilhante").split(",");
    private static final String[] FIM = ("no espaço,na chuva,de madrugada,do século passado,debaixo da cama,em cima do telhado,sem pressa,fora do ar,no fim do mundo,"
        + "de volta para casa,em câmera lenta,no quintal,na contramão,depois do almoço,(parte 1),(remix),na última fase,em outra dimensão,sem bateria,no interior").split(",");

    private static String nomePt() {
        String s = SUBST[RND.nextInt(SUBST.length)], a = ADJ[RND.nextInt(ADJ.length)];
        String[] g = a.split("/");
        a = s.startsWith("a ") ? g[g.length - 1] : g[0];
        s = Character.toUpperCase(s.charAt(0)) + s.substring(1) + " " + a;
        return RND.nextInt(3) == 0 ? s : s + " " + FIM[RND.nextInt(FIM.length)];
    }
}
