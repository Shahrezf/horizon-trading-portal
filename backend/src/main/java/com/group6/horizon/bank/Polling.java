package com.group6.horizon.bank;

import java.time.Duration;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Re-reads something a sandbox is still settling, a few times, then gives up quietly. */
final class Polling {

  private Polling() {}

  /** Returns the first value that is {@code done}, or the last one read after all attempts. */
  static <T> T until(T first, Supplier<T> read, Predicate<T> done, int attempts, Duration pause) {
    T current = first;
    for (int i = 0; i < attempts && !done.test(current); i++) {
      sleep(pause);
      current = read.get();
    }
    return current;
  }

  private static void sleep(Duration pause) {
    if (pause.isZero() || pause.isNegative()) {
      return;
    }
    try {
      Thread.sleep(pause);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
