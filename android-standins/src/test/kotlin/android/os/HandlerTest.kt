package android.os

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/** Extensions post work to the main thread and cancel a timeout they posted once they are done. */
class HandlerTest {
    @Test
    fun removedCallbacksDoNotRun() {
        val handler = Handler(Looper.getMainLooper())
        val ran = AtomicInteger()
        val timeout = Runnable { ran.incrementAndGet() }
        handler.postDelayed(timeout, 200)
        handler.removeCallbacks(timeout)
        val done = CountDownLatch(1)
        handler.post { assertTrue(Looper.getMainLooper().isCurrentThread); done.countDown() }
        assertTrue(done.await(5, TimeUnit.SECONDS))
        Thread.sleep(400)
        assertEquals(0, ran.get())
    }
}
