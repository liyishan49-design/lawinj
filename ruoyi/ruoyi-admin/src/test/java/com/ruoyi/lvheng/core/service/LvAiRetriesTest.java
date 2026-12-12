package com.ruoyi.lvheng.core.service;

import java.io.EOFException;
import java.io.IOException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.channels.ClosedChannelException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.ruoyi.lvheng.core.service.LvAiRetries;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * EOF / 连接重置自动再试 2 次；4xx 和密钥错误不重试。
 */
class LvAiRetriesTest
{
    @Test
    void eofAndConnectionResetAreTransient()
    {
        assertTrue(LvAiRetries.isTransient(new EOFException("EOF")));
        assertTrue(LvAiRetries.isTransient(new SocketException("Connection reset")));
        assertTrue(LvAiRetries.isTransient(new SocketException("Connection reset by peer")));
        assertTrue(LvAiRetries.isTransient(new IOException("Broken pipe")));
        assertTrue(LvAiRetries.isTransient(new IOException("header parser received no bytes")));
        assertTrue(LvAiRetries.isTransient(new ClosedChannelException()));
        assertTrue(LvAiRetries.isTransient(new IOException("连接重置")));
        assertTrue(LvAiRetries.isTransient(new RuntimeException("wrapped", new EOFException())));
    }

    @Test
    void businessErrorsAndTimeoutsAreNotRetried()
    {
        assertFalse(LvAiRetries.isTransient(new IllegalArgumentException("bad request")));
        assertFalse(LvAiRetries.isTransient(new SocketTimeoutException("Read timed out")));
        assertFalse(LvAiRetries.isTransient(new IOException("401 Unauthorized: invalid api key")));
        assertFalse(LvAiRetries.isTransient(new IOException("Incorrect API key")));
        assertFalse(LvAiRetries.isTransient(new RuntimeException("密钥无效", new EOFException("EOF"))));
        assertFalse(LvAiRetries.isTransient(null));

        assertTrue(LvAiRetries.isBusinessStatus(400));
        assertTrue(LvAiRetries.isBusinessStatus(401));
        assertTrue(LvAiRetries.isBusinessStatus(403));
        assertTrue(LvAiRetries.isBusinessStatus(429));
        assertFalse(LvAiRetries.isBusinessStatus(200));
        assertFalse(LvAiRetries.isBusinessStatus(500));
        assertFalse(LvAiRetries.isBusinessStatus(502));
    }

    @Test
    void retriesTwiceWithBackoffThenSucceeds()
    {
        AtomicInteger calls = new AtomicInteger();
        List<Long> waits = new ArrayList<Long>();
        int tries = LvAiRetries.execute(() ->
        {
            int n = calls.incrementAndGet();
            if (n < 3)
            {
                throw new EOFException("EOF");
            }
            return LvAiRetries.AttemptResult.ok();
        }, waits::add);

        assertEquals(3, tries);
        assertEquals(3, calls.get());
        assertEquals(List.of(200L, 400L), waits);
    }

    @Test
    void businessFailureDoesNotRetry()
    {
        AtomicInteger calls = new AtomicInteger();
        List<Long> waits = new ArrayList<Long>();
        int tries = LvAiRetries.execute(() ->
        {
            calls.incrementAndGet();
            return LvAiRetries.AttemptResult.fail();
        }, waits::add);

        assertEquals(1, tries);
        assertEquals(1, calls.get());
        assertTrue(waits.isEmpty());
    }

    @Test
    void givesUpAfterTwoRetries()
    {
        AtomicInteger calls = new AtomicInteger();
        List<Long> waits = new ArrayList<Long>();
        int tries = LvAiRetries.execute(() ->
        {
            calls.incrementAndGet();
            throw new SocketException("Connection reset");
        }, waits::add);

        assertEquals(3, tries);
        assertEquals(3, calls.get());
        assertEquals(2, waits.size());
        assertEquals(LvAiRetries.MAX_RETRIES, 2);
    }
}
