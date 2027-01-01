package salvahelix

import com.jme3.app.SimpleApplication
import com.jme3.post.SceneProcessor
import com.jme3.profile.AppProfiler
import com.jme3.renderer.RenderManager
import com.jme3.renderer.ViewPort
import com.jme3.renderer.queue.RenderQueue
import com.jme3.system.JmeContext
import com.jme3.texture.FrameBuffer
import com.jme3.texture.FrameBuffer.FrameBufferTarget
import com.jme3.texture.Image
import com.jme3.util.BufferUtils
import org.wysko.kmidi.midi.reader.StandardMidiFileReader
import org.wysko.midis2jam2.domain.settings.AppSettings
import org.wysko.midis2jam2.domain.settings.AppSettings.*
import org.wysko.midis2jam2.domain.settings.AppSettings.GraphicsSettings.*
import org.wysko.midis2jam2.manager.*
import org.wysko.midis2jam2.midi.toPerformanceSequence
import org.wysko.midis2jam2.midi.transport.Transport
import org.wysko.midis2jam2.starter.configuration.PerformanceConfig
import org.wysko.midis2jam2.starter.setupState
import org.wysko.midis2jam2.world.AssetLoader
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.function.DoubleSupplier
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import com.jme3.system.AppSettings as JmeSettings

/** The midis2jam2 band, with no window and no sound. It follows the SalvaHelix clock and gives each frame as pixels. */
class Band(w: Int, h: Int, private val models: File, private val clock: DoubleSupplier) : SimpleApplication() {
    /** The newest frame, with its size. */
    class Frame(@JvmField val w: Int, @JvmField val h: Int, @JvmField val rgb: IntArray)

    @Volatile @JvmField var frame: Frame? = null
    @Volatile @JvmField var frames = 0
    /** Milliseconds of work for each frame. */
    @Volatile @JvmField var ms = 0.0
    @Volatile @JvmField var loading = true
    @Volatile @JvmField var failure: Throwable? = null
    /** With no window to show it, the band does not draw. */
    @Volatile @JvmField var idle = false
    /** The engine stopped with an error, so there is no thread to wait for. */
    @Volatile private var dead = false
    @Volatile private var width = w
    @Volatile private var height = h
    private var turning = false
    private fun config(camera: Int) = PerformanceConfig(
        AppSettings(
            graphicsSettings = GraphicsSettings(shadowsSettings = ShadowsSettings(isUseShadows = false)),
            onScreenElementsSettings = OnScreenElementsSettings(isShowHeadsUpDisplay = false),
            cameraSettings = CameraSettings(isStartAutocamWithSong = true, autoCamMode = if (camera == CLASSIC) CameraSettings.AutoCamMode.Classic else CameraSettings.AutoCamMode.Smart),
        )
    )
    private var buffer: FrameBuffer? = null
    private var smooth: FrameBuffer? = null
    private var px: ByteBuffer? = null
    private var warm = 0
    private var assets: AssetLoader? = null
    private var performance: PerformanceManager? = null
    private var managers: List<BaseManager> = emptyList()
    private var began = 0L

    init {
        setSettings(JmeSettings(true).apply {
            setResolution(w, h); frameRate = 30; isVSync = false; isGammaCorrection = false; audioRenderer = null; renderer = JmeSettings.LWJGL_OPENGL32; setUseJoysticks(false)
        })
        isShowSettings = false; isPauseOnLostFocus = false; setDisplayFps(false); setDisplayStatView(false)
    }

    /** Waits until the engine is ready. */
    fun open() { java.util.logging.Logger.getLogger("com.jme3").level = java.util.logging.Level.SEVERE; start(JmeContext.Type.OffscreenSurface, true) }
    fun size(w: Int, h: Int) { width = w; height = h }
    fun close() { idle = false; stop(!dead) }

    /** Builds the band for a song. The last frame stays until the band is ready. */
    fun song(midi: ByteArray, name: String, camera: Int) { loading = true; enqueue(Runnable { try { build(midi, name, camera) } catch (e: Throwable) { e.printStackTrace(); failure = e } }) }

    override fun simpleInitApp() {
        Installed.open(models); assetManager.registerLocator("", Installed::class.java)
        setupState(config(SMART), false, Platform.Desktop)
        assets = AssetLoader(assetManager)
        resize()
        guiViewPort.addProcessor(Reader())
    }

    private fun build(midi: ByteArray, name: String, camera: Int) {
        val config = config(camera)
        performance?.let { p -> (managers.asReversed() + p).forEach(stateManager::detach); rootNode.detachChild(p.root) }
        val sequence = StandardMidiFileReader().readByteArray(midi).toPerformanceSequence(config.settings)
        val p = PerformanceManager(this, sequence, name, config, assets!!, CollectorsManager(), onError = { m, e -> System.err.println("band: $m"); e.printStackTrace() })
        p.buildBand()
        managers = instantiateManagers(p, Follow(sequence.duration), onPlaybackComplete = {}, profile = ManagerProfile.Headless, isRecording = true).filterNot { it is HudManager }
        stateManager.attach(p); stateManager.attachAll(managers); rootNode.attachChild(p.root)
        performance = p; turning = camera == TURNING; warm = WARM
    }

    override fun update() {
        while (idle) Thread.sleep(30)
        began = System.nanoTime()
        if (buffer!!.width != width || buffer!!.height != height) resize(); super.update()
        if (turning && warm == 1) { turning = false; performance!!.camera.onAction(ActionsManager.ACTION_CAMERA_PLUGIN_ROTATING, true, 0f) }
    }

    /** Both viewports draw into our own image, not into the hidden window. */
    private fun resize() {
        val w = width; val h = height
        buffer?.dispose(); smooth?.dispose()
        fun image(samples: Int) = FrameBuffer(w, h, samples).apply {
            setDepthTarget(FrameBufferTarget.newTarget(Image.Format.Depth)); addColorTarget(FrameBufferTarget.newTarget(Image.Format.RGBA8))
        }
        buffer = image(1); smooth = image(SAMPLES)
        px = BufferUtils.createByteBuffer(w * h * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (v in listOf(viewPort, guiViewPort)) { v.outputFrameBuffer = smooth; v.camera.resize(w, h, true) }
    }

    override fun destroy() { super.destroy(); Installed.close() }

    override fun handleError(errMsg: String?, t: Throwable?) { dead = true; failure = t ?: IllegalStateException(errMsg); t?.printStackTrace(); stop() }

    /** The external clock. Nothing here plays sound. */
    private inner class Follow(override val duration: Duration) : Transport {
        override val position: Duration get() = clock.asDouble.seconds
        override var visualOffset: Duration = Duration.ZERO
        override val isPlaying = true
        override val isSettling = false
        override val isFinished = false
        override fun play() = Unit
        override fun pause() = Unit
        override fun seek(position: Duration) = Unit
        override fun swapSong(sequence: org.wysko.kmidi.midi.TimeBasedSequence) = Unit
        override fun close() = Unit
    }

    private inner class Reader : SceneProcessor {
        private var ready = false
        override fun initialize(rm: RenderManager, vp: ViewPort) { ready = true }
        override fun reshape(vp: ViewPort, w: Int, h: Int) = Unit
        override fun isInitialized() = ready
        override fun preFrame(tpf: Float) = Unit
        override fun postQueue(rq: RenderQueue) = Unit
        override fun cleanup() = Unit
        override fun setProfiler(profiler: AppProfiler?) = Unit
        override fun postFrame(out: FrameBuffer?) {
            if (performance == null) return
            if (warm > 0) { if (--warm == 0) { loading = false; ms = 0.0 }; return } // the first frames compile shaders
            if (loading) return
            val b = buffer!!; val w = b.width; val h = b.height; val p = px!!
            renderer.copyFrameBuffer(smooth, b, true, false)
            p.clear(); renderer.readFrameBufferWithFormat(b, p, Image.Format.BGRA8); p.rewind()
            val i = p.asIntBuffer(); val rgb = IntArray(w * h)
            for (y in 0 until h) i.get((h - 1 - y) * w, rgb, y * w, w)
            frame = Frame(w, h, rgb); frames++
            val t = (System.nanoTime() - began) / 1e6; ms = if (ms == 0.0) t else ms * .95 + t * .05
        }
    }

    companion object {
        /** The cameras: theirs that follows the music, the MIDIJam one, and the one that turns around the stage. */
        const val SMART = 0
        const val CLASSIC = 1
        const val TURNING = 2
        private const val SAMPLES = 4
        private const val WARM = 4
    }
}
