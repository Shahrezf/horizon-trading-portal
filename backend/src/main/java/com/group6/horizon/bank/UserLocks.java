package com.group6.horizon.bank;

import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Runs one money operation per user at a time (a double-clicked "Link" or "Fund"). Provider calls
 * take seconds, so they run outside a database transaction; this lock and the unique constraints in
 * V4 stop two requests racing. Striped, so memory stays fixed. One backend instance runs today; a
 * second one would need a database lock instead.
 */
@Component
public class UserLocks {

  private static final int STRIPES = 64;
  private final ReentrantLock[] locks = new ReentrantLock[STRIPES];

  public UserLocks() {
    for (int i = 0; i < STRIPES; i++) {
      locks[i] = new ReentrantLock();
    }
  }

  public <T> T withLock(UUID userId, Supplier<T> work) {
    ReentrantLock lock = locks[Math.floorMod(userId.hashCode(), STRIPES)];
    lock.lock();
    try {
      return work.get();
    } finally {
      lock.unlock();
    }
  }
}
