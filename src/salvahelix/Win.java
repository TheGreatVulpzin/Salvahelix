package salvahelix;

import java.awt.*;
import java.io.File;
import java.lang.invoke.*;
import java.lang.ref.Reference;
import java.lang.reflect.Array;
import java.nio.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * As janelas de arquivo e de pasta do proprio Windows. As do Java nao deixam escolher os tipos de arquivo nem uma pasta.
 * Usa o java.lang.foreign por reflexao, para o codigo ainda compilar no Java 17. Onde ele nao existe, OK e false.
 */
final class Win {
    /** Um tipo da lista "Tipo": o texto e o filtro, como "*.sf2;*.dls". */
    record Type(String label, String mask) {}
    /** O arquivo escolhido e a posicao do tipo na lista. */
    record Pick(File file, int type) {}

    static final boolean OK;
    private static Object linker, arena, INT, LONG; private static Class<?> cLinker, cArena, cDesc, cLayout, cSeg, cOpt;
    private static MethodHandle open, save, browse, path, free, ole, item, show, find, owner, send; private static long hook, start;

    static {
        boolean ok = false;
        if (System.getProperty("os.name").startsWith("Windows") && "64".equals(System.getProperty("sun.arch.data.model"))) try { load(); ok = true; } catch (Throwable e) { System.err.println("Sem as janelas do Windows: " + e); }
        OK = ok;
    }

    private static Class<?> type(String n) throws Exception { return Class.forName("java.lang.foreign." + n); }
    private static Object many(Class<?> k, Object... v) { Object r = Array.newInstance(k, v.length); for (int i = 0; i < v.length; i++) Array.set(r, i, v[i]); return r; }
    private static Object desc(Object ret, Object... args) throws Exception { return cDesc.getMethod("of", cLayout, cLayout.arrayType()).invoke(null, ret, many(cLayout, args)); }
    private static long address(Object seg) throws Exception { return (Long) cSeg.getMethod("address").invoke(seg); }
    private static MethodHandle fn(String dll, String name, Object ret, Object... args) throws Exception {
        Class<?> k = type("SymbolLookup"); Object l = k.getMethod("libraryLookup", String.class, cArena).invoke(null, dll, arena), sym = ((Optional<?>) k.getMethod("find", String.class).invoke(l, name)).orElseThrow();
        return (MethodHandle) cLinker.getMethod("downcallHandle", cSeg, cDesc, cOpt.arrayType()).invoke(linker, sym, desc(ret, args), many(cOpt));
    }
    private static long stub(String method) throws Exception {
        MethodHandle h = MethodHandles.lookup().findStatic(Win.class, method, MethodType.methodType(long.class, long.class, int.class, long.class, long.class));
        return address(cLinker.getMethod("upcallStub", MethodHandle.class, cDesc, cArena, cOpt.arrayType()).invoke(linker, h, desc(LONG, LONG, INT, LONG, LONG), arena, many(cOpt)));
    }
    private static void load() throws Exception {
        cLinker = type("Linker"); cArena = type("Arena"); cDesc = type("FunctionDescriptor"); cLayout = type("MemoryLayout"); cSeg = type("MemorySegment"); cOpt = type("Linker$Option");
        linker = cLinker.getMethod("nativeLinker").invoke(null); arena = cArena.getMethod("global").invoke(null); INT = type("ValueLayout").getField("JAVA_INT").get(null); LONG = type("ValueLayout").getField("JAVA_LONG").get(null);
        open = fn("comdlg32", "GetOpenFileNameW", INT, LONG); save = fn("comdlg32", "GetSaveFileNameW", INT, LONG);
        browse = fn("shell32", "SHBrowseForFolderW", LONG, LONG); path = fn("shell32", "SHGetPathFromIDListW", INT, LONG, LONG);
        free = fn("ole32", "CoTaskMemFree", LONG, LONG); ole = fn("ole32", "OleInitialize", INT, LONG);
        item = fn("shell32", "ILCreateFromPathW", LONG, LONG); show = fn("shell32", "SHOpenFolderAndSelectItems", INT, LONG, INT, LONG, INT);
        find = fn("user32", "FindWindowExW", LONG, LONG, LONG, LONG, LONG); owner = fn("user32", "GetWindowThreadProcessId", INT, LONG, LONG); send = fn("user32", "SendMessageW", LONG, LONG, INT, LONG, LONG);
        hook = stub("hook"); start = stub("start");
    }

    /** So por existir, faz o Windows usar a janela classica, com a barra de lugares. */
    static long hook(long w, int msg, long a, long b) { return 0; }
    /** Abre a janela de pasta na pasta atual (BFFM_SETSELECTIONW) e rola a lista ate ela: o Windows as vezes a deixa fora da vista. */
    static long start(long w, int msg, long a, long data) {
        try {
            if (msg == 1 && data != 0) send.invokeWithArguments(w, 0x467, 1L, data); // BFFM_INITIALIZED
            else if (msg == 2) { // BFFM_SELCHANGED
                Mem m = new Mem(); long box = (Long) find.invokeWithArguments(w, 0L, m.text("SHBrowseForFolder ShellNameSpace Control"), 0L), tree = (Long) find.invokeWithArguments(box == 0 ? w : box, 0L, m.text("SysTreeView32"), 0L);
                if (tree != 0) send.invokeWithArguments(tree, 0x1114, 0L, (Long) send.invokeWithArguments(tree, 0x110A, 9L, 0L)); // TVM_ENSUREVISIBLE no item escolhido
                Reference.reachabilityFence(m);
            }
        } catch (Throwable e) { e.printStackTrace(); }
        return 0;
    }

    /** Memoria passada ao Windows; fica viva ate o fim da chamada. */
    private static final class Mem {
        final List<ByteBuffer> all = new ArrayList<>();
        ByteBuffer block(int n) { ByteBuffer b = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder()); all.add(b); return b; }
        long at(ByteBuffer b) throws Exception { return address(cSeg.getMethod("ofBuffer", Buffer.class).invoke(null, b)); }
        ByteBuffer room(String s, int chars) { ByteBuffer b = block(chars * 2); b.asCharBuffer().put(s, 0, Math.min(s.length(), chars - 2)); return b; }
        long text(String s) throws Exception { return s == null ? 0 : at(room(s, s.length() + 2)); }
    }
    private static String text(ByteBuffer b) { StringBuilder s = new StringBuilder(); CharBuffer c = b.asCharBuffer(); while (c.hasRemaining()) { char x = c.get(); if (x == 0) break; s.append(x); } return s.toString(); }

    /** A janela do Windows por tras de uma do Java. A janela de arquivo trava ela, como em qualquer programa. */
    private static long handle(String title) throws Throwable {
        Mem m = new Mem(); ByteBuffer pid = m.block(4); long name = m.text(title), kind = m.text("SunAwtDialog"), w = 0;
        while ((w = (Long) find.invokeWithArguments(0L, w, kind, name)) != 0) { owner.invokeWithArguments(w, m.at(pid)); if (pid.getInt(0) == (int) ProcessHandle.current().pid()) break; }
        Reference.reachabilityFence(m); return w;
    }
    /** Roda em outra linha enquanto a tela do Java continua a se redesenhar. */
    private static <T> T wait(Callable<T> job) {
        SecondaryLoop loop = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop(); Object[] r = {null};
        Thread t = new Thread(() -> { try { r[0] = job.call(); } catch (Exception e) { e.printStackTrace(); } finally { loop.exit(); } }, "janela"); t.setDaemon(true);
        EventQueue.invokeLater(t::start); loop.enter(); @SuppressWarnings("unchecked") T v = (T) r[0]; return v;
    }
    private static Exception wrap(Throwable e) { return e instanceof Exception x ? x : new RuntimeException(e); }
    /** A pasta, ou a mais proxima que existir. */
    private static String near(File f) { File d = f == null ? null : f.getAbsoluteFile(); while (d != null && !d.isDirectory()) d = d.getParentFile(); return d == null ? null : d.getPath(); }

    /** Abrir ou salvar um arquivo. Devolve null se a pessoa cancelar. */
    static Pick file(Dialog o, boolean saving, String title, File dir, String name, List<Type> types, int type) {
        String over = o.getTitle();
        return wait(() -> {
            try {
                Mem m = new Mem(); ByteBuffer b = m.block(152), file = m.room(name, 4096); StringBuilder f = new StringBuilder(); for (Type t : types) f.append(t.label).append('\0').append(t.mask).append('\0');
                String mask = types.get(type).mask; b.putInt(0, 152); b.putLong(8, handle(over)); b.putLong(24, m.text(f.toString())); b.putInt(44, type + 1); b.putLong(48, m.at(file)); b.putInt(56, 4096); b.putLong(80, m.text(near(dir))); b.putLong(88, m.text(title));
                b.putInt(96, 0x80000 | 0x20 | 0x800000 | 0x8 | 0x4 | (saving ? 0x800 : 0x1000)); // EXPLORER, ENABLEHOOK, ENABLESIZING, NOCHANGEDIR, HIDEREADONLY, PATHMUSTEXIST ou FILEMUSTEXIST
                if (saving) b.putLong(104, m.text(mask.substring(mask.lastIndexOf('.') + 1))); b.putLong(120, hook);
                int r = (Integer) (saving ? save : open).invokeWithArguments(m.at(b)); Pick p = r == 0 ? null : new Pick(new File(text(file)), Math.max(0, Math.min(types.size(), b.getInt(44)) - 1));
                Reference.reachabilityFence(m); return p;
            } catch (Throwable e) { throw wrap(e); }
        });
    }

    /** A janela "Procurar pasta" do Windows. Devolve null se a pessoa cancelar. */
    static File folder(Dialog o, String text, File now) {
        String over = o.getTitle();
        return wait(() -> {
            try {
                ole.invokeWithArguments(0L); Mem m = new Mem(); ByteBuffer b = m.block(64), name = m.block(1024), out = m.block(4096);
                b.putLong(0, handle(over)); b.putLong(16, m.at(name)); b.putLong(24, m.text(text)); b.putInt(32, 0x1 | 0x40); b.putLong(40, start); b.putLong(48, m.text(near(now))); // so pastas de verdade, janela com "Criar nova pasta"
                long id = (Long) browse.invokeWithArguments(m.at(b)); if (id == 0) return null;
                int ok = (Integer) path.invokeWithArguments(id, m.at(out)); free.invokeWithArguments(id); Reference.reachabilityFence(m); return ok == 0 ? null : new File(text(out));
            } catch (Throwable e) { throw wrap(e); }
        });
    }

    /** Abre a pasta do arquivo com ele selecionado; se ela ja esta aberta, usa a mesma janela. Nao chamar na linha da tela. */
    static void select(File f) throws Throwable {
        ole.invokeWithArguments(0L); Mem m = new Mem(); long id = (Long) item.invokeWithArguments(m.text(f.getAbsolutePath())); Reference.reachabilityFence(m); if (id == 0) return;
        show.invokeWithArguments(id, 0, 0L, 0); free.invokeWithArguments(id);
    }
}
