package com.codencode.myfi.feature.chat.server;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class ChatEventChannelTest {

    @Test
    public void publishText_assignsSequentialIdsAndNotifiesListeners() {
        ChatEventChannel channel = new ChatEventChannel();
        List<ChatEvent> observed = new ArrayList<>();
        channel.addListener(observed::add);

        ChatEvent first = channel.publishText("PHONE", "Danis-PC", "hello");
        ChatEvent second = channel.publishFileOffer("PHONE", "Danis-PC", "photo.jpg", 1234, "image/jpeg", "/get-file?id=0");

        assertEquals(1L, first.seq);
        assertEquals(2L, second.seq);
        assertEquals(2L, channel.getLatestSeq());
        assertEquals(2, observed.size());
        assertEquals("hello", observed.get(0).text);
        assertEquals("photo.jpg", observed.get(1).fileName);
    }

    @Test
    public void getEventsSince_wakesImmediatelyWhenEventPublished() throws Exception {
        ChatEventChannel channel = new ChatEventChannel();
        channel.open();

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<ChatEventChannel.EventsBatch> result = new AtomicReference<>();

        Thread waiter = new Thread(() -> {
            started.countDown();
            try {
                result.set(channel.getEventsSince(0L, 5_000L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                finished.countDown();
            }
        });
        waiter.start();

        assertTrue(started.await(1, TimeUnit.SECONDS));
        Thread.sleep(50);
        channel.publishText("DESKTOP", "Danis-PC", "ping");

        assertTrue(finished.await(1, TimeUnit.SECONDS));
        assertEquals(1, result.get().events.size());
        assertEquals("ping", result.get().events.get(0).text);
        assertEquals(1L, result.get().latestSeq);
    }
}
