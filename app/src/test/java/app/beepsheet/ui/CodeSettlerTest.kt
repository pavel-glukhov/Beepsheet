package app.beepsheet.ui

import app.beepsheet.scan.CodeSettler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodeSettlerTest {
    @Test fun loneCodeIsTakenOnlyAfterItStaysAlone() {
        val s = CodeSettler(settleMs = 300, minFrames = 3, forgetMs = 400)
        assertNull(s.single("A", 0))
        assertNull(s.single("A", 100))
        assertNull(s.single("A", 200))
        assertEquals("A", s.single("A", 300))
        // After taking it, the wait starts over.
        assertNull(s.single("A", 400))
    }

    @Test fun neighbourShowingUpRestartsTheWait() {
        val s = CodeSettler(settleMs = 300, minFrames = 3, forgetMs = 400)
        assertNull(s.single("A", 0))
        assertNull(s.single("A", 100))
        assertNull(s.single("B", 200)) // the other code became readable: A is not taken
        assertNull(s.single("A", 300))
        assertNull(s.single("A", 400))
        assertNull(s.single("A", 500))
        assertEquals("A", s.single("A", 600))
    }

    @Test fun groupFrameAndLongGapRestartTheWait() {
        val s = CodeSettler(settleMs = 300, minFrames = 3, forgetMs = 400)
        s.single("A", 0); s.single("A", 100); s.single("A", 200)
        s.reset() // a frame with A and B
        assertNull(s.single("A", 300))
        s.single("A", 400); s.single("A", 500)
        assertNull(s.single("A", 1000)) // nothing seen for 500 ms
    }
}
