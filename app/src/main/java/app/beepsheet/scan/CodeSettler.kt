package app.beepsheet.scan

/**
 * Decides when a lone code seen by the camera may be taken.
 *
 * A live camera rarely decodes every code in view on the first frame: while it focuses, or while
 * the phone moves in, one code becomes readable a moment before its neighbours. Taking it at once
 * means taking whichever code happened to be first. So a lone code is taken only after it has been
 * the only code in view for [settleMs] and at least [minFrames] frames; if another code shows up
 * meanwhile, the wait starts again, and a frame with several codes goes to the chooser instead.
 *
 * Used on the camera's analysis thread only.
 */
class CodeSettler(
    private val settleMs: Long = SETTLE_MS,
    private val minFrames: Int = MIN_FRAMES,
    private val forgetMs: Long = FORGET_MS,
) {
    private var pending: String? = null
    private var since = 0L
    private var frames = 0
    private var lastSeen = 0L

    /** A frame with exactly one code: returns it when it may be taken now, else null. */
    fun single(text: String, now: Long): String? {
        if (pending != text || now - lastSeen > forgetMs) {
            pending = text
            since = now
            frames = 0
        }
        frames++
        lastSeen = now
        if (frames >= minFrames && now - since >= settleMs) {
            reset()
            return text
        }
        return null
    }

    /** A frame with several codes (or none for a while): the lone code seen so far is no longer trusted. */
    fun reset() {
        pending = null
        frames = 0
    }

    companion object {
        const val SETTLE_MS = 350L
        const val MIN_FRAMES = 3
        /** Frames without any code in between longer than this start the wait again. */
        const val FORGET_MS = 400L
    }
}
