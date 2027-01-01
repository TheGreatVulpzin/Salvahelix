package salvahelix;

import java.util.*;

/** Ultimas musicas e favoritas. Guarda so o nome e os ajustes: a musica e gerada de novo, igual. */
final class History {
    static final int MAX = 20;
    static final List<Engine.Params> recent = load("historico"), favorites = load("favorito");

    static void add(Engine.Params q) {
        recent.remove(q); recent.add(0, q);
        while (recent.size() > MAX) recent.remove(MAX);
        save();
    }

    /** Coloca ou tira dos favoritos; devolve true se ficou nos favoritos. */
    static boolean toggle(Engine.Params q) {
        boolean add = !favorites.remove(q);
        if (add) favorites.add(0, q);
        save(); return add;
    }

    /** O estilo mudou de posicao; -1 se foi excluido. */
    static void moved(int from, int to) {
        for (List<Engine.Params> l : List.of(recent, favorites)) for (var it = l.listIterator(); it.hasNext(); ) { Engine.Params q = it.next(); if (q.style() != from) continue; if (to < 0) it.remove(); else it.set(new Engine.Params(q.name(), to, q.manual(), q.bpm(), q.key(), q.bars())); }
        save();
    }

    static void save() {
        App.CFG.stringPropertyNames().stream().filter(k -> k.matches("(historico|favorito)\\.\\d+")).forEach(App.CFG::remove);
        store("historico", recent); store("favorito", favorites); App.store();
    }

    static String title(Engine.Params q) {
        Engine.Style s = Engine.STYLES.get(q.style());
        return q.name() + " - " + s.name() + (q.manual() ? " (" + q.bpm() + " BPM)" : "");
    }

    private static void store(String key, List<Engine.Params> l) {
        for (int i = 0; i < l.size(); i++) {
            Engine.Params q = l.get(i);
            App.CFG.setProperty(key + "." + i, String.join("|", Engine.STYLES.get(q.style()).file(), "" + q.manual(), "" + q.bpm(), "" + q.key(), "" + q.bars(), q.name()));
        }
    }

    static List<Engine.Params> load(String key) {
        List<Engine.Params> l = new ArrayList<>();
        for (int i = 0; App.CFG.getProperty(key + "." + i) != null; i++) try {
            String[] c = App.CFG.getProperty(key + "." + i).split("\\|", 6);
            int k = Styles.find(c[0]); if (k >= 0) l.add(new Engine.Params(c[5], k, Boolean.parseBoolean(c[1]), Integer.parseInt(c[2]), Integer.parseInt(c[3]), Integer.parseInt(c[4])));
        } catch (RuntimeException e) { /* linha estragada: pula */ }
        return l;
    }
}
