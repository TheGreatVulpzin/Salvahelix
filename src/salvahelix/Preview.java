package salvahelix;

import java.util.*;
import java.util.concurrent.*;
import javax.sound.midi.*;
import javax.swing.*;
import javax.swing.Timer;

/** Toca as musicas de prova das janelas de estilo, sem mexer na musica da janela principal. */
final class Preview {
    /** Um sintetizador com a sua fila. O das notas soltas responde mais depressa; o das musicas tem folga para nao falhar. */
    private final class Out {
        final long latency; volatile Speaker out; volatile com.sun.media.sound.SoftSynthesizer syn; final ExecutorService job;
        Out(String name, long ms) { latency = ms * 1000; job = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, name); t.setDaemon(true); return t; }); }
        void open() throws Exception {
            if (syn != null) return; var s = Engine.synth(); Map<String, Object> how = Map.of("load default soundbank", false, "latency", latency);
            if (Boolean.getBoolean("salva.mudo")) s.openStream(null, how); else if (this != songs) s.open(null, how); else { Speaker o = new Speaker(); s.open(o.line(), Speaker.HOW); out = o; } syn = s;
        }
        void close() { try { if (out != null) out.close(); if (syn != null) syn.close(); } catch (RuntimeException e) { e.printStackTrace(); } syn = null; out = null; }
        void cut() { Speaker o = out; if (o != null) o.stop(); }
        void quiet() { if (syn != null && syn.isOpen()) for (var c : syn.getChannels()) if (c != null) c.allNotesOff(); }
    }
    private final App a; private final Out songs = new Out("previa", 120), keys = new Out("notas", 40); private volatile Sequencer seq; private Mix.Live live;
    private volatile int turn, last; private volatile Engine.Song song; private Runnable end; private long limit; private volatile boolean loop;
    private final Timer tick = new Timer(40, e -> { if (seq == null || !seq.isRunning() || !loop && seq.getTickPosition() >= limit) end(); });
    Preview(App app) { a = app; }

    private void open() throws Exception { songs.open(); if (seq == null) { Sequencer q = MidiSystem.getSequencer(false); q.open(); live = new Mix.Live(songs.syn.getReceiver()); q.getTransmitter().setReceiver(live); seq = q; } }
    private void close() { try { if (seq != null) seq.close(); } catch (RuntimeException e) { e.printStackTrace(); } seq = null; live = null; songs.close(); }
    private void volume(Out o) throws Exception { Engine.volume(o.syn, a.silent ? 0 : App.num("volume", 100)); }
    private static Sequence programs(Collection<Integer> l) throws InvalidMidiDataException { Sequence q = new Sequence(Sequence.PPQ, 96); Track t = q.createTrack(); for (int p : l) t.add(new MidiEvent(new ShortMessage(ShortMessage.PROGRAM_CHANGE, 0, p, 0), 0)); return q; }

    /** Abre o som e carrega estes instrumentos antes do primeiro clique, que assim responde na hora. */
    void warm(Collection<Integer> l) {
        List<Integer> p = List.copyOf(l); keys.job.submit(() -> { try { keys.open(); Engine.loadBank(keys.syn, programs(p)); } catch (Exception | LinkageError e) { e.printStackTrace(); keys.close(); } });
        songs.job.submit(() -> { try { open(); Engine.loadBank(songs.syn, programs(p)); } catch (Exception | LinkageError e) { e.printStackTrace(); close(); } });
    }

    /** Toca a partir deste instante. "end" roda quando a musica para, por qualquer motivo. */
    void play(Engine.Song s, long at, Runnable end) { play(s, at, false, end); }
    void play(Engine.Song s, long at, boolean again, Runnable end) {
        stop(); a.stop(); loop = again; this.end = end; song = s; int t = ++turn;
        start(s, at, t);
    }
    private void start(Engine.Song s, long at, int t) {
        songs.job.submit(() -> {
            boolean ok = true; if (t != turn) return;
            try { open(); volume(songs); Engine.loadBank(songs.syn, s.seq()); long from = at < 0 ? seq.getTickPosition() : at; if (loop && from >= length(s)) from = 0; if (seq.isRunning()) seq.stop(); songs.quiet(); seq.setSequence(s.seq()); live.song(s.style(), Mix.all(s.style().parts().size())); loops(s); seq.setTickPosition(from); if (t == turn) { seq.start(); if (songs.out != null) songs.out.play(); } } catch (Exception | LinkageError e) { e.printStackTrace(); ok = false; close(); }
            boolean k = ok; SwingUtilities.invokeLater(() -> { if (t != turn) return; if (!k) { stop(); W98.message(java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow(), W98.ERROR, Lang.get("mNoSound"), false); return; } limit = length(s); tick.start(); });
        });
    }
    private static long length(Engine.Song s) { return Math.round(s.seconds() * s.bpm() / 60 * s.seq().getResolution()); }
    private void loops(Engine.Song s) { seq.setLoopStartPoint(0); seq.setLoopEndPoint(Math.min(length(s), seq.getTickLength())); seq.setLoopCount(loop ? Sequencer.LOOP_CONTINUOUSLY : 0); }
    /** Liga ou desliga a repeticao, tambem durante a musica. */
    void loop(boolean b) { loop = b; Engine.Song s = song; if (s != null) songs.job.submit(() -> { if (seq != null && song == s && seq.getSequence() == s.seq()) loops(s); }); }
    /** Troca a musica que esta tocando por outra versao dela, no mesmo ponto. */
    void swap(Engine.Song s) { if (!playing()) return; song = s; tick.stop(); start(s, -1, ++turn); }
    boolean playing() { return song != null; }
    Engine.Song song() { return song; }
    long at() { Sequencer q = seq; return q == null ? 0 : q.getTickPosition(); }
    /** Posicao em tempos (semiminimas do compasso). */
    double beat() { Engine.Song s = song; return seq == null || s == null ? 0 : at() / (double) s.seq().getResolution(); }
    void stop() { if (song != null) { songs.cut(); songs.job.submit(songs::cut); } end(); }
    private void end() {
        turn++; tick.stop(); if (song == null) return; song = null; Runnable e = end; end = null; songs.job.submit(() -> { if (seq != null && seq.isRunning()) seq.stop(); songs.quiet(); }); if (e != null) e.run();
    }

    /** Toca as notas uma vez. Se a pessoa arrasta depressa, so a ultima conta: as outras nao ficam na fila. */
    void notes(boolean drum, int program, int velocity, int... pitches) { held = false; sound(drum, program, velocity, pitches); }
    /** Como "notes", mas o som dura ate "release", como numa tecla de verdade. */
    void hold(int program, int velocity, int... pitches) { held = true; sound(false, program, velocity, pitches); }
    void release() { if (!held) return; held = false; int n = last; keys.job.submit(() -> later(n)); }
    private volatile boolean held; private volatile long since; private volatile Runnable off = () -> { };
    /** Um clique rapido ainda soa por 450 ms. */
    private void later(int n) { Runnable r = off; long left = 450 - (System.nanoTime() - since) / 1000000; a.work.submit(() -> { try { if (left > 0) Thread.sleep(left); } catch (InterruptedException e) { return; } if (n == last && !held) r.run(); }); }
    private void sound(boolean drum, int program, int velocity, int... pitches) {
        a.stop(); int n = ++last; keys.job.submit(() -> {
            if (n != last) return;
            try {
                keys.open(); volume(keys); int c = drum ? 9 : 0; Engine.loadBank(keys.syn, programs(drum ? List.of() : List.of(program)));
                MidiChannel ch = keys.syn.getChannels()[c]; if (!drum) { ch.allNotesOff(); ch.programChange(program); ch.controlChange(7, 100); ch.controlChange(10, 64); }
                for (int p : pitches) ch.noteOn(p, velocity); int[] all = pitches.clone(); since = System.nanoTime(); off = () -> { for (int p : all) ch.noteOff(p); }; if (!held) later(n);
            } catch (Exception | LinkageError e) { e.printStackTrace(); keys.close(); }
        });
    }
}
