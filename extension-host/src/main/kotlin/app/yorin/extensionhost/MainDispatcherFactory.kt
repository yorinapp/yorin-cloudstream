package app.yorin.extensionhost

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.MainCoroutineDispatcher
import kotlin.coroutines.CoroutineContext

/**
 * `Dispatchers.Main` for extensions (kotlinx-coroutines-android on Android): the thread the android.os.Handler
 * stand-in runs main-thread work on. Extensions switch to it to set up a WebView; without it they failed with
 * "Module with the Main dispatcher is missing" before reaching the WebView's clear message. Any other Main a process
 * has (a UI toolkit's, kotlinx-coroutines-test's) wins.
 */
@OptIn(InternalCoroutinesApi::class)
class MainDispatcherFactory : kotlinx.coroutines.internal.MainDispatcherFactory {
    override val loadPriority: Int get() = -1

    override fun createDispatcher(allFactories: List<kotlinx.coroutines.internal.MainDispatcherFactory>): MainCoroutineDispatcher =
        HandlerDispatcher(isImmediate = false)

    private class HandlerDispatcher(private val isImmediate: Boolean) : MainCoroutineDispatcher() {
        private val handler = Handler(Looper.getMainLooper())

        override val immediate: MainCoroutineDispatcher
            get() = if (isImmediate) this else HandlerDispatcher(isImmediate = true)

        override fun isDispatchNeeded(context: CoroutineContext): Boolean = !isImmediate || !Looper.getMainLooper().isCurrentThread

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            handler.post(block)
        }

        override fun toString(): String = if (isImmediate) "Dispatchers.Main.immediate" else "Dispatchers.Main"
    }
}
