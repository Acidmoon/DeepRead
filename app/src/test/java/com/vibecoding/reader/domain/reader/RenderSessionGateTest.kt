package com.vibecoding.reader.domain.reader

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderSessionGateTest {

    @Test
    fun closedSessionRejectsFurtherWork() = runBlocking {
        val session = RenderSessionGate()
        assertEquals("ok", session.withOpen { "ok" })
        session.close()
        assertTrue(session.isClosed)
        assertNull(session.withOpen { "should not run" })
        session.close() // 幂等
        assertNull(session.withOpen { "still closed" })
    }

    @Test
    fun closeWaitsForInFlightWorkThenBlocksReuse() = runBlocking {
        val session = RenderSessionGate()
        val work = async {
            session.withOpen {
                delay(50)
                "rendered"
            }
        }
        delay(10)
        session.close()
        assertEquals("rendered", work.await())
        assertNull(session.withOpen { "after close" })
    }

    @Test
    fun nextBookMustUseAFreshSessionNotThePreviousPdf() = runBlocking {
        assertTrue(RenderSessionGate.mustOpenFreshSession(null, "/books/b.pdf"))
        assertTrue(RenderSessionGate.mustOpenFreshSession("/books/a.pdf", "/books/b.pdf"))
        assertTrue(RenderSessionGate.mustOpenFreshSession("/books/a.pdf", "/books/a.txt"))
        assertFalse(RenderSessionGate.mustOpenFreshSession("/books/a.pdf", "/books/a.pdf"))

        val firstBook = RenderSessionGate()
        firstBook.close()
        val nextBook = RenderSessionGate()
        assertTrue(firstBook.isClosed)
        assertFalse(nextBook.isClosed)
        assertNull(firstBook.withOpen { "stale renderer" })
        assertEquals("fresh", nextBook.withOpen { "fresh" })
    }
}
