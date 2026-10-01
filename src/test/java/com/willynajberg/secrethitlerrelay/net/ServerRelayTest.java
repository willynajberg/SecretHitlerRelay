package com.willynajberg.secrethitlerrelay.net;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class ServerRelayTest {
    @Test
    void drainOnClose() {
        ServerRelay relay = new ServerRelay(null, null, 0, 0);
        List<Integer> completed = new CopyOnWriteArrayList<>();
        try {
            for (int i = 0; i < 20; i++) {
                int value = i;
                relay.addTask(() -> completed.add(value));
            }
        } finally {
            relay.close();
        }
        assertEquals(java.util.stream.IntStream.range(0, 20).boxed().toList(), completed);
    }

    @Test
    void closedRelay() {
        ServerRelay relay = new ServerRelay(null, null, 0, 0);
        relay.close();
        List<Integer> completed = new CopyOnWriteArrayList<>();
        relay.addTask(() -> completed.add(1));
        relay.addRequest(() -> completed.add(2));
        relay.close();
        assertFalse(relay.running);
        assertTrue(completed.isEmpty());
    }

    @Test
    void orderedWorker() throws Exception {
        try (ServerRelay relay = new ServerRelay(null, null, 0, 0)) {
            List<Integer> order = new CopyOnWriteArrayList<>();
            List<Thread> workers = new CopyOnWriteArrayList<>();
            CountDownLatch done = new CountDownLatch(1);
            relay.addTask(() -> { workers.add(Thread.currentThread()); order.add(1); });
            relay.addRequest(() -> {
                workers.add(Thread.currentThread());
                order.add(2);
            });
            relay.addTask(() -> { order.add(3); done.countDown(); });
            assertTrue(done.await(5, TimeUnit.SECONDS));
            assertEquals(List.of(1, 2, 3), order);
            assertEquals(2, workers.size());
            assertSame(workers.get(0), workers.get(1));
        }
    }

    @Test
    void failedTask() throws Exception {
        ServerRelay relay = new ServerRelay(null, null, 0, 0);
        AtomicReference<Thread> worker = new AtomicReference<>();
        try {
            CountDownLatch done = new CountDownLatch(1);
            relay.addTask(() -> { throw new IllegalArgumentException("test malformed request"); });
            relay.addTask(() -> { worker.set(Thread.currentThread()); done.countDown(); });
            assertTrue(done.await(5, TimeUnit.SECONDS));
        } finally {
            relay.close();
        }
        assertFalse(relay.running);
        assertFalse(worker.get().isAlive());
    }
}
