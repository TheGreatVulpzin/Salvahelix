package salvahelix;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.JNI.*;
import static org.lwjgl.system.MemoryUtil.*;
import java.io.File;
import java.nio.*;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.*;

/** O MilkDrop, pela biblioteca projectM. Desenha em uma janela escondida e devolve os pixels. Tudo na mesma linha de execucao. */
final class Milk {
    int w, h; int[] rgb; private final long win, pm; private final SharedLibrary lib; private ByteBuffer px; private FloatBuffer sound;
    static String gpu;
    Milk(File dlls, File textures, int w, int h) {
        this.w = w; this.h = h; rgb = new int[w * h]; px = memAlloc(w * h * 4);
        for (String s : new String[] {"libwinpthread-1", "libgcc_s_seh-1", "libstdc++-6", "glew32"}) System.load(new File(dlls, s + ".dll").getAbsolutePath());
        if (!glfwInit()) throw new IllegalStateException("glfw"); glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE); glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3); glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3); glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE); glfwWindowHint(GLFW_DECORATED, GLFW_FALSE);
        win = glfwCreateWindow(w, h, "", 0, 0); if (win == 0) throw new IllegalStateException("sem OpenGL 3.3"); glfwMakeContextCurrent(win); glfwSwapInterval(0); GL.createCapabilities(); gpu = glGetString(GL_RENDERER) + ", OpenGL " + glGetString(GL_VERSION);
        SharedLibrary glew = org.lwjgl.system.Library.loadNative(Milk.class, "salvahelix", new File(dlls, "glew32.dll").getAbsolutePath()); int e = invokeI(glew.getFunctionAddress("glewInit")); if (e != 0) throw new IllegalStateException("glew " + e); // o projectM usa as funcoes dela
        lib = org.lwjgl.system.Library.loadNative(Milk.class, "salvahelix", new File(dlls, "libprojectM-4-4.dll").getAbsolutePath()); pm = invokeP(f("projectm_create")); if (pm == 0) throw new IllegalStateException("projectm_create");
        invokePPPV(pm, w, h, f("projectm_set_window_size")); invokePPPV(pm, 48, 36, f("projectm_set_mesh_size")); invokePV(pm, 30, f("projectm_set_fps")); invokePV(pm, 1, f("projectm_set_preset_locked")); invokePV(pm, 1, f("projectm_set_aspect_correction"));
        try (MemoryStack s = MemoryStack.stackPush()) { long a = s.npointer(memAddress(s.UTF8(textures.getAbsolutePath()))); invokePPPV(pm, a, 1, f("projectm_set_texture_search_paths")); }
    }
    private long f(String n) { long a = lib.getFunctionAddress(n); if (a == 0) throw new IllegalStateException(n); return a; }
    void preset(File m, boolean smooth) { try { String t = java.nio.file.Files.readString(m.toPath(), java.nio.charset.StandardCharsets.ISO_8859_1); ByteBuffer b = memASCII(t); invokePPV(pm, memAddress(b), smooth ? 1 : 0, f("projectm_load_preset_data")); memFree(b); } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); } }
    void size(int nw, int nh) { if (nw == w && nh == h) return; w = nw; h = nh; rgb = new int[w * h]; memFree(px); px = memAlloc(w * h * 4); glfwSetWindowSize(win, w, h); glfwPollEvents(); invokePPPV(pm, w, h, f("projectm_set_window_size")); }
    /** As amostras que tocaram desde o quadro anterior, esquerda e direita alternadas. */
    void step(float[] pcm) {
        if (sound == null || sound.capacity() < pcm.length) sound = memAllocFloat(pcm.length); sound.clear(); sound.put(pcm).flip(); invokePPV(pm, memAddress(sound), pcm.length / 2, 2, f("projectm_pcm_add_float")); invokePV(pm, f("projectm_opengl_render_frame"));
    }
    void read() { glReadBuffer(GL_BACK); glReadPixels(0, 0, w, h, org.lwjgl.opengl.GL12.GL_BGRA, GL_UNSIGNED_BYTE, px); IntBuffer i = px.asIntBuffer(); for (int y = 0; y < h; y++) i.get((h - 1 - y) * w, rgb, y * w, w); glfwSwapBuffers(win); glfwPollEvents(); }
    /** O ultimo a fechar encerra o GLFW, que e do programa todo. */
    void close(boolean last) { invokePV(pm, f("projectm_destroy")); GL.setCapabilities(null); glfwDestroyWindow(win); if (last) glfwTerminate(); memFree(px); if (sound != null) memFree(sound); }
}
