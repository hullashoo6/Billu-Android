package app.sahayak.speech

import android.os.SystemClock

/**
 * One spoken request that began with the wake word ("बिल्लू सेटिंग खोल दो"), captured by
 * [WakeWordService] without closing the microphone, so nothing said right after "बिल्लू" is lost.
 *
 * How the big assistants do it (and how this works): the wake-word listener always keeps the
 * last moment of audio in a small rolling buffer. When it hears the wake word it does NOT hand
 * the microphone over (that gap is where words were lost); it keeps recording and streams
 * "pre-roll + everything after" to the command recogniser until the speaker stops.
 *
 * 16 kHz, mono, 16-bit PCM. Kept only in memory, never stored; dropped after use.
 * Several readers may read it from the start (e.g. Google's recogniser, then our own model as fallback).
 */
class WakeUtterance {
    private val lock = Object()
    private var data = ByteArray(16000 * 2 * 4)
    private var size = 0
    @Volatile var ended = false
        private set
    /** Set by the consumer when it has its answer: the capture stops at once. */
    @Volatile var cancelled = false
        private set
    /** True if the speaker said something after the wake word (not only "बिल्लू"). */
    @Volatile var speechAfterWake = false
    val createdAt = SystemClock.elapsedRealtime()

    fun write(b: ByteArray, n: Int = b.size) {
        synchronized(lock) {
            if (ended || n <= 0) return
            if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
            System.arraycopy(b, 0, data, size, n); size += n
            lock.notifyAll()
        }
    }

    fun end() = synchronized(lock) { ended = true; lock.notifyAll() }
    fun cancel() { cancelled = true; end() }

    /** A cursor over the audio from its start; [read] blocks until audio arrives or the end. */
    inner class Reader {
        private var pos = 0
        /** @return bytes copied into [out], or -1 at the end of the utterance. */
        fun read(out: ByteArray, timeoutMs: Long = 2000): Int {
            synchronized(lock) {
                val deadline = SystemClock.elapsedRealtime() + timeoutMs
                while (pos >= size && !ended) {
                    val left = deadline - SystemClock.elapsedRealtime()
                    if (left <= 0) return 0
                    lock.wait(left)
                }
                if (pos >= size) return -1
                val n = minOf(out.size, size - pos)
                System.arraycopy(data, pos, out, 0, n); pos += n
                return n
            }
        }
    }

    fun reader() = Reader()
}

/**
 * Hand-off point between the wake-word service and the screen that answers.
 * The foreground बिल्लू screen registers [consumer]; otherwise the quick sheet is opened and
 * picks the utterance up with [take].
 */
object WakeHandoff {
    @Volatile private var pending: WakeUtterance? = null
    /** Set while a बिल्लू screen is in front: it gets the utterance directly (also interrupts speech). */
    @Volatile var consumer: ((WakeUtterance) -> Unit)? = null

    fun offer(u: WakeUtterance) { pending = u }

    /** The waiting utterance if it is fresh (a few seconds), else null. Each utterance is taken once. */
    fun take(): WakeUtterance? {
        val u = pending ?: return null
        pending = null
        return u.takeIf { SystemClock.elapsedRealtime() - it.createdAt < 15_000 && !it.cancelled }
    }
}
