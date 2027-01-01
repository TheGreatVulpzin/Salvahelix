package salvahelix;

import java.util.*;
import javax.sound.midi.*;

/** O que o mixer guarda de um estilo: instrumentos ligados e o volume de cada um, de 0 a 100. */
record Mix(boolean[] on, int[] vol) {
    static Mix all(int n) { Mix m = new Mix(new boolean[n], new int[n]); Arrays.fill(m.on, true); Arrays.fill(m.vol, 100); return m; }
    Mix copy() { return new Mix(on.clone(), vol.clone()); }
    boolean any() { for (boolean b : on) if (b) return true; return false; }
    /** So um instrumento ligado, com o mesmo volume. */
    Mix only(int part) { Mix m = new Mix(new boolean[on.length], vol.clone()); m.on[part] = true; return m; }

    /** Um canal so deste instrumento usa o volume do canal; na percussao, que divide o canal, muda a forca da nota. */
    static boolean ownChannel(Engine.Style st, int part) { int n = 0; for (Engine.Part p : st.parts()) if (p.channel() == st.parts().get(part).channel()) n++; return n == 1; }

    /** A mensagem com o volume do instrumento; null se a nota nao deve soar. */
    MidiMessage apply(Engine.Style st, int part, ShortMessage m) {
        int v = vol[part]; if (v == 100) return m;
        try {
            if (ownChannel(st, part)) return m.getCommand() == ShortMessage.CONTROL_CHANGE && m.getData1() == 7 ? new ShortMessage(m.getStatus(), 7, m.getData2() * v / 100) : m;
            if (m.getCommand() != ShortMessage.NOTE_ON || m.getData2() == 0) return m;
            return v == 0 ? null : new ShortMessage(m.getStatus(), m.getData1(), Math.max(1, m.getData2() * v / 100));
        } catch (InvalidMidiDataException e) { throw new IllegalStateException(e); }
    }

    /** Fica entre o sequenciador e o sintetizador, para o volume mudar com a musica tocando. */
    static final class Live implements Receiver {
        private final Receiver to; private Engine.Style st; private Mix mix; private final int[] raw = new int[16];
        Live(Receiver r) { to = r; }
        synchronized void song(Engine.Style s, Mix m) { st = s; mix = m; Arrays.fill(raw, 100); for (int c = 0; c < 16; c++) { channel(c); center(c); } }
        synchronized void changed() { if (st != null) for (int i = 0; i < st.parts().size(); i++) if (ownChannel(st, i)) channel(st.parts().get(i).channel()); }
        /** O pan da musica anterior nao pode ficar no canal. */
        private void center(int c) { try { to.send(new ShortMessage(ShortMessage.CONTROL_CHANGE, c, 10, 64), -1); } catch (InvalidMidiDataException e) { throw new IllegalStateException(e); } }
        private void channel(int c) {
            try {
                ShortMessage m = new ShortMessage(ShortMessage.CONTROL_CHANGE, c, 7, raw[c]); int p = Engine.partOf(st, m);
                to.send(p < 0 ? m : mix.apply(st, p, m), -1);
            } catch (InvalidMidiDataException e) { throw new IllegalStateException(e); }
        }
        @Override public synchronized void send(MidiMessage m, long t) {
            if (st != null && m instanceof ShortMessage s && s.getStatus() < 0xF0) {
                if (s.getCommand() == ShortMessage.CONTROL_CHANGE && s.getData1() == 7) raw[s.getChannel()] = s.getData2();
                int p = Engine.partOf(st, s); if (p >= 0) m = mix.apply(st, p, s);
            }
            if (m != null) to.send(m, t);
        }
        @Override public void close() { to.close(); }
    }
}
