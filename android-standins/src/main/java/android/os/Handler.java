// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// There is no UI thread: posted work runs on one daemon thread, in order.
package android.os;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class Handler {
    private static volatile Thread mainThread;
    private static final ScheduledExecutorService MAIN = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "android-main");
        t.setDaemon(true);
        mainThread = t;
        return t;
    });

    static boolean onMainThread() {
        return Thread.currentThread() == mainThread;
    }

    public Handler() {
    }

    public Handler(Looper looper) {
    }

    public final boolean post(Runnable r) {
        return postDelayed(r, 0);
    }

    /** Delayed work not yet run, per runnable, so removeCallbacks can cancel it. */
    private final java.util.Map<Runnable, java.util.List<java.util.concurrent.Future<?>>> pending = new java.util.IdentityHashMap<>();

    public final void removeCallbacks(Runnable r) {
        java.util.List<java.util.concurrent.Future<?>> futures;
        synchronized (pending) {
            futures = pending.remove(r);
        }
        if (futures != null) for (java.util.concurrent.Future<?> f : futures) f.cancel(false);
    }

    public final boolean postDelayed(Runnable r, long delayMillis) {
        java.util.concurrent.Future<?>[] self = new java.util.concurrent.Future<?>[1];
        synchronized (pending) {
            self[0] = MAIN.schedule(() -> {
                synchronized (pending) {
                    java.util.List<java.util.concurrent.Future<?>> list = pending.get(r);
                    if (list != null) {
                        list.remove(self[0]);
                        if (list.isEmpty()) pending.remove(r);
                    }
                }
                r.run();
            }, Math.max(0, delayMillis), TimeUnit.MILLISECONDS);
            pending.computeIfAbsent(r, k -> new java.util.ArrayList<>()).add(self[0]);
        }
        return true;
    }
}
