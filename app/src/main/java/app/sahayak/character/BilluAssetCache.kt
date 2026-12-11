package app.sahayak.character

import android.content.Context
import android.util.Log
import java.nio.ByteBuffer
import java.util.LinkedHashMap
import java.util.concurrent.Executors

/**
 * Process-wide cache of raw GLB DirectByteBuffers so MainActivity, QuickAssistActivity,
 * and OnboardingScreen never block UI rendering reading 1.8 MB assets from APK storage.
 */
object BilluAssetCache {
    private const val TAG = "Billu3D"
    private const val MAX_ENTRIES = 2

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, ByteBuffer>(MAX_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteBuffer>?): Boolean =
            size > MAX_ENTRIES
    }
    private val ioExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "billu-glb-cache").apply { isDaemon = true }
    }

    @Volatile
    private var lastRequestedKey: String = "ginger"

    fun normalizeKey(charId: String): String = when (charId) {
        "silver" -> "silver"
        "tuxedo" -> "tuxedo"
        "brown-tabby", "brown_tabby" -> "brown_tabby"
        else -> "ginger"
    }

    /** Returns an independent rewound duplicate of the cached direct ByteBuffer, or null if not cached yet. */
    fun getCached(charId: String): ByteBuffer? {
        val key = normalizeKey(charId)
        synchronized(lock) {
            return cache[key]?.duplicate()?.apply { rewind() }
        }
    }

    /** Loads from assets (if missing from cache) and returns a ready-to-read duplicate ByteBuffer. */
    fun getOrLoadBlocking(context: Context, charId: String): ByteBuffer {
        val key = normalizeKey(charId)
        getCached(key)?.let { return it }
        val bytes = context.assets.open("billu/billu_${key}.glb").use { it.readBytes() }
        val direct = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            rewind()
        }
        synchronized(lock) {
            cache[key] = direct
            return direct.duplicate().apply { rewind() }
        }
    }

    /** Pre-reads the active character GLB off the main thread so popup opening stays instant. */
    fun prewarm(context: Context, charId: String) {
        val appCtx = context.applicationContext
        val key = normalizeKey(charId)
        lastRequestedKey = key
        if (getCached(key) != null) return
        ioExecutor.execute {
            runCatching { getOrLoadBlocking(appCtx, key) }
                .onFailure { Log.w(TAG, "GLB prewarm failed for $key: ${it.message}") }
        }
    }

    /** Async fetch callback: uses memory cache synchronously on hit, else reads off-thread and posts result. */
    fun loadAsync(context: Context, charId: String, onReady: (ByteBuffer?) -> Unit) {
        val key = normalizeKey(charId)
        getCached(key)?.let {
            onReady(it)
            return
        }
        val appCtx = context.applicationContext
        ioExecutor.execute {
            val buf = runCatching { getOrLoadBlocking(appCtx, key) }
                .onFailure { Log.w(TAG, "GLB load failed for $key: ${it.message}") }
                .getOrNull()
            onReady(buf)
        }
    }

    fun trimToActive() {
        val keep = lastRequestedKey
        synchronized(lock) {
            val it = cache.entries.iterator()
            while (it.hasNext()) {
                if (it.next().key != keep) it.remove()
            }
        }
    }
}
