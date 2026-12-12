package android.os;

import java.util.Map;
import java.util.HashMap;

public class Handler {
    public static final Map<Runnable, Long> queue = new HashMap<>();
    public Handler(Looper looper) {}
    public void removeCallbacks(Runnable job) {queue.remove(job);}
    public boolean postAtTime(Runnable job, long time) {queue.put(job, time); return true;}
    public static void advance(long time) {
        SystemClock.now = time;
        for (Runnable job : queue.keySet().toArray(new Runnable[0])) {
            if (queue.get(job) <= time) {
                queue.remove(job);
                job.run();
            }
        }
    }
}
