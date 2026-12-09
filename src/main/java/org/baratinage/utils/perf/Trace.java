package org.baratinage.utils.perf;

import java.util.HashMap;
import java.util.Map;
import org.baratinage.utils.ConsoleLogger;

public class Trace implements AutoCloseable {

  private static final Map<String, long[]> ACC = new HashMap<>(); // [count, totalNanos]
  private static final boolean ENABLED =
      !"false".equals(System.getProperty("baratinage.trace", "true"));

  private final String key;
  private final long t0 = System.nanoTime();

  private Trace(String key) {
    this.key = key;
  }

  public static Trace start(String key) {
    return new Trace(key);
  }

  @Override
  public void close() {
    if (!ENABLED) {
      return;
    }
    long dt = System.nanoTime() - t0;
    synchronized (ACC) {
      long[] v = ACC.computeIfAbsent(key, k -> new long[2]);
      v[0]++;
      v[1] += dt;
    }
  }

  public static void reset() {
    synchronized (ACC) {
      ACC.clear();
    }
  }

  public static void dump() {
    synchronized (ACC) {
      ConsoleLogger.log("=== TRACE DUMP ===");
      ACC.entrySet().stream()
          .sorted((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]))
          .forEach(e -> {
            long n = Math.max(e.getValue()[0], 1);
            double ms = e.getValue()[1] / 1e6;
            ConsoleLogger.log(
                String.format(
                    "TRACE %-55s %9.1f ms  n=%-4d avg=%9.1f ms", e.getKey(), ms, n, ms / n));
          });
      ConsoleLogger.log("=== TRACE END ===");
    }
  }
}
