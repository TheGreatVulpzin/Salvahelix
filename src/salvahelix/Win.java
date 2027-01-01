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
    private static MethodHandle open, save, create, parse, free, ole, item, show, find, owner;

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
    private static void load() throws Exception {
        cLinker = type("Linker"); cArena = type("Arena"); cDesc = type("FunctionDescriptor"); cLayout = type("MemoryLayout"); cSeg = type("MemorySegment"); cOpt = type("Linker$Option");
        linker = cLinker.getMethod("nativeLinker").invoke(null); arena = cArena.getMethod("global").invoke(null); INT = type("ValueLayout").getField("JAVA_INT").get(null); LONG = type("ValueLayout").getField("JAVA_LONG").get(null);
        open = fn("comdlg32", "GetOpenFileNameW", INT, LONG); save = fn("comdlg32", "GetSaveFileNameW", INT, LONG);
        create = fn("ole32", "CoCreateInstance", INT, LONG, LONG, INT, LONG, LONG); parse = fn("shell32", "SHCreateItemFromParsingName", INT, LONG, LONG, LONG, LONG);
        free = fn("ole32", "CoTaskMemFree", LONG, LONG); ole = fn("ole32", "OleInitialize", INT, LONG);
        item = fn("shell32", "ILCreateFromPathW", LONG, LONG); show = fn("shell32", "SHOpenFolderAndSelectItems", INT, LONG, INT, LONG, INT);
        find = fn("user32", "FindWindowExW", LONG, LONG, LONG, LONG, LONG); owner = fn("user32", "GetWindowThreadProcessId", INT, LONG, LONG);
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
        for (String k : new String[] {"SunAwtDialog", "SunAwtFrame"}) { long w = handle(title, k); if (w != 0) return w; } return 0;
    }
    private static String name(Window o) { return o instanceof Dialog d ? d.getTitle() : ((Frame) o).getTitle(); }
    private static long handle(String title, String of) throws Throwable {
        Mem m = new Mem(); ByteBuffer pid = m.block(4); long name = m.text(title), kind = m.text(of), w = 0;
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
    static Pick file(Window o, boolean saving, String title, File dir, String name, List<Type> types, int type) {
        String over = name(o);
        return wait(() -> {
            try {
                ole.invokeWithArguments(0L); Mem m = new Mem(); ByteBuffer b = m.block(152), file = m.room(name, 4096); StringBuilder f = new StringBuilder(); for (Type t : types) f.append(t.label).append('\0').append(t.mask).append('\0');
                String mask = types.get(type).mask; b.putInt(0, 152); b.putLong(8, handle(over)); b.putLong(24, m.text(f.toString())); b.putInt(44, type + 1); b.putLong(48, m.at(file)); b.putInt(56, 4096); b.putLong(80, m.text(near(dir))); b.putLong(88, m.text(title));
                b.putInt(96, 0x80000 | 0x8 | 0x4 | (saving ? 0x800 : 0x1000)); // sem gancho, o Windows usa a janela nova. EXPLORER, NOCHANGEDIR, HIDEREADONLY, PATHMUSTEXIST ou FILEMUSTEXIST
                if (saving) b.putLong(104, m.text(mask.substring(mask.lastIndexOf('.') + 1)));
                int r = (Integer) (saving ? save : open).invokeWithArguments(m.at(b)); Pick p = r == 0 ? null : new Pick(new File(text(file)), Math.max(0, Math.min(types.size(), b.getInt(44)) - 1));
                Reference.reachabilityFence(m); return p;
            } catch (Throwable e) { throw wrap(e); }
        });
    }

    /** Chama a funcao "slot" de um objeto COM. Os objetos tem primeiro o endereco da tabela de funcoes. */
    private static int com(long obj, int slot, Object... a) throws Throwable {
        long f = peek(peek(obj) + slot * 8L); Object[] t = new Object[a.length + 1], v = new Object[a.length + 1]; t[0] = LONG; v[0] = obj; for (int i = 0; i < a.length; i++) { t[i + 1] = a[i] instanceof Integer ? INT : LONG; v[i + 1] = a[i]; }
        MethodHandle h = (MethodHandle) cLinker.getMethod("downcallHandle", cSeg, cDesc, cOpt.arrayType()).invoke(linker, cSeg.getMethod("ofAddress", long.class).invoke(null, f), desc(INT, t), many(cOpt)); return (Integer) h.invokeWithArguments(v);
    }
    private static ByteBuffer at(long a, long n) throws Exception { Object s = cSeg.getMethod("ofAddress", long.class).invoke(null, a); return ((ByteBuffer) cSeg.getMethod("asByteBuffer").invoke(cSeg.getMethod("reinterpret", long.class).invoke(s, n))).order(ByteOrder.nativeOrder()); }
    private static long peek(long a) throws Exception { return at(a, 8).getLong(0); }
    private static long guid(Mem m, String s) throws Exception { UUID u = UUID.fromString(s); ByteBuffer b = m.block(16); long h = u.getMostSignificantBits(); b.putInt(0, (int) (h >>> 32)); b.putShort(4, (short) (h >>> 16)); b.putShort(6, (short) h); b.order(ByteOrder.BIG_ENDIAN).putLong(8, u.getLeastSignificantBits()); return m.at(b); }
    private static void good(int r) { if (r < 0) throw new IllegalStateException("COM " + Integer.toHexString(r)); }

    /** A escolha de pasta do Explorer. Devolve null se a pessoa cancelar. */
    static File folder(Window o, String title, File now) {
        String over = name(o);
        return wait(() -> {
            long d = 0, it = 0;
            try {
                ole.invokeWithArguments(0L); Mem m = new Mem(); ByteBuffer out = m.block(8), opt = m.block(4); long p = m.at(out);
                good((Integer) create.invokeWithArguments(guid(m, "dc1c5a9c-e88a-4dde-a5a1-60f82a20aef7"), 0L, 1, guid(m, "d57c7288-d4ad-4768-be02-9d969532d960"), p)); d = out.getLong(0); // IFileOpenDialog
                good(com(d, 10, m.at(opt))); good(com(d, 9, opt.getInt(0) | 0x20 | 0x40 | 0x8)); com(d, 17, m.text(title)); // PICKFOLDERS, FORCEFILESYSTEM, NOCHANGEDIR
                String from = near(now); if (from != null && (Integer) parse.invokeWithArguments(m.text(from), 0L, guid(m, "43826d1e-e718-42ee-bc55-a1e261c37bfe"), p) >= 0) { it = out.getLong(0); com(d, 12, it); com(it, 2); it = 0; }
                int r = com(d, 3, handle(over)); if (r < 0) return null; good(com(d, 20, p)); it = out.getLong(0); good(com(it, 5, 0x80058000, p)); long s = out.getLong(0); StringBuilder t = new StringBuilder(); for (int i = 0; i < 32768; i++) { char c = at(s + i * 2L, 2).getChar(0); if (c == 0) break; t.append(c); } free.invokeWithArguments(s);
                Reference.reachabilityFence(m); return new File(t.toString());
            } catch (Throwable e) { throw wrap(e); } finally { try { if (it != 0) com(it, 2); if (d != 0) com(d, 2); } catch (Throwable e) { e.printStackTrace(); } }
        });
    }

    /** Abre a pasta do arquivo com ele selecionado; se ela ja esta aberta, usa a mesma janela. Nao chamar na linha da tela. */
    static void select(File f) throws Throwable {
        ole.invokeWithArguments(0L); Mem m = new Mem(); long id = (Long) item.invokeWithArguments(m.text(f.getAbsolutePath())); Reference.reachabilityFence(m); if (id == 0) return;
        show.invokeWithArguments(id, 0, 0L, 0); free.invokeWithArguments(id);
    }
}
