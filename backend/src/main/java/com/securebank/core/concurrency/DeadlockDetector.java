package com.securebank.core.concurrency;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.Arrays;
import java.util.List;

/**
 * {@code jstack}'in yaptığını kod içinden yapar: JVM'e "kilitlenmiş thread var mı?" diye sorar.
 *
 * <p>{@link ThreadMXBean#findDeadlockedThreads()} hem {@code synchronized} monitörlerini hem de {@code ReentrantLock} gibi
 * "ownable synchronizer"ları kapsar ({@code findMonitorDeadlockedThreads} sadece monitörleri).
 */
public final class DeadlockDetector {

    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();

    private DeadlockDetector() {}

    /** Kilitlenmiş thread'lerin jstack benzeri özeti; yoksa boş liste. */
    public static List<String> findDeadlocks() {
        long[] ids = THREADS.findDeadlockedThreads();
        if (ids == null) {
            return List.of();
        }
        ThreadInfo[] infos = THREADS.getThreadInfo(ids, true, true);
        return Arrays.stream(infos)
                .map(info -> "\"" + info.getThreadName() + "\" " + info.getThreadState()
                        + " bekliyor: " + info.getLockName()
                        + " · sahibi: \"" + info.getLockOwnerName() + "\"")
                .toList();
    }
}
