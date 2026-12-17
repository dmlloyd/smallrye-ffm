package io.smallrye.ffm.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import io.smallrye.common.os.OS;
import io.smallrye.ffm.As;
import io.smallrye.ffm.AsType;
import io.smallrye.ffm.LastErrorConsumer;
import io.smallrye.ffm.Lib;
import io.smallrye.ffm.Link;
import io.smallrye.ffm.WSALastErrorConsumer;

/**
 * Windows runtime tests for {@link LastErrorConsumer} and {@link WSALastErrorConsumer}.
 */
public final class LastErrorTest {

    /**
     * Construct a new instance.
     */
    public LastErrorTest() {
    }

    /**
     * Verify that {@link LastErrorConsumer} captures {@code GetLastError}.
     */
    @Test
    public void testLastErrorConsumer() {
        assumeTrue(OS.current() == OS.WINDOWS);
        assumeTrue(LastErrorTest.class.getModule().isNativeAccessEnabled());
        AtomicInteger captured = new AtomicInteger();
        SetLastError(12345, captured::set);
        assertEquals(12345, captured.get());
    }

    /**
     * Verify that {@link WSALastErrorConsumer} captures {@code WSAGetLastError}.
     */
    @Test
    public void testWSALastErrorConsumer() {
        assumeTrue(OS.current() == OS.WINDOWS);
        assumeTrue(LastErrorTest.class.getModule().isNativeAccessEnabled());
        AtomicInteger captured = new AtomicInteger();
        WSASetLastError(10060, captured::set);
        assertEquals(10060, captured.get());
    }

    @Link
    @Lib("kernel32")
    private static native void SetLastError(@As(AsType.u32) int dwErrCode, LastErrorConsumer consumer);

    @Link
    @Lib("ws2_32")
    private static native void WSASetLastError(@As(AsType.stdc_int) int iError, WSALastErrorConsumer consumer);
}
