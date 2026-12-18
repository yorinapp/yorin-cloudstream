// Yorin Server stand-in for the Android class of the same name: only what CloudStream extensions call (the memory
// figures some read to size caches), answered from this JVM's heap.
package android.app;

public class ActivityManager {
    public static class MemoryInfo {
        public long availMem;
        public long totalMem;
        public long threshold;
        public boolean lowMemory;
    }

    public void getMemoryInfo(MemoryInfo outInfo) {
        Runtime runtime = Runtime.getRuntime();
        long max = runtime.maxMemory();
        long used = runtime.totalMemory() - runtime.freeMemory();
        outInfo.totalMem = max;
        outInfo.availMem = Math.max(0, max - used);
        outInfo.threshold = max / 10;
        outInfo.lowMemory = outInfo.availMem < outInfo.threshold;
    }

    public boolean isLowRamDevice() {
        return false;
    }

    public int getMemoryClass() {
        return (int) (Runtime.getRuntime().maxMemory() / (1024 * 1024));
    }
}
