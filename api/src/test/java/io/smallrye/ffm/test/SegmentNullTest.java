package io.smallrye.ffm.test;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.junit.jupiter.api.Test;

import io.smallrye.ffm.Critical;
import io.smallrye.ffm.Dispatch;
import io.smallrye.ffm.In;
import io.smallrye.ffm.Link;
import io.smallrye.ffm.Out;

/**
 * Tests for {@code null} and {@link MemorySegment#NULL} {@link MemorySegment} arguments.
 */
public final class SegmentNullTest {

    private static MemorySegment idPtr(MemorySegment seg) {
        return seg;
    }

    private static final MemorySegment ID_PTR;

    static {
        try {
            ID_PTR = Linker.nativeLinker().upcallStub(
                    MethodHandles.lookup().findStatic(SegmentNullTest.class, "idPtr",
                            MethodType.methodType(MemorySegment.class, MemorySegment.class)),
                    FunctionDescriptor.of(ADDRESS, ADDRESS),
                    Arena.ofAuto());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Construct a new instance.
     */
    public SegmentNullTest() {
    }

    /**
     * Verify that Java {@code null} {@link MemorySegment} throws {@link NullPointerException},
     * while {@link MemorySegment#NULL} is passed as C {@code NULL}.
     */
    @Test
    public void testNullSegmentArguments() {
        assumeTrue(SegmentNullTest.class.getModule().isNativeAccessEnabled());
        assertThrows(NullPointerException.class, () -> passIn(ID_PTR, null));
        assertThrows(NullPointerException.class, () -> passOut(ID_PTR, null));
        assertThrows(NullPointerException.class, () -> passInOut(ID_PTR, null));

        assertEquals(0L, passIn(ID_PTR, MemorySegment.NULL).address());
        assertEquals(0L, passOut(ID_PTR, MemorySegment.NULL).address());
        assertEquals(0L, passInOut(ID_PTR, MemorySegment.NULL).address());

        try (Arena arena = Arena.ofConfined()) {
            MemorySegment str = arena.allocateFrom("123.0");
            assertThrows(NullPointerException.class, () -> strtodCritical(str, null));
            assertEquals(123.0, strtodCritical(str, MemorySegment.NULL));
        }
    }

    @Dispatch
    private static native MemorySegment passIn(MemorySegment fn, @In MemorySegment seg);

    @Dispatch
    private static native MemorySegment passOut(MemorySegment fn, @Out MemorySegment seg);

    @Dispatch
    private static native MemorySegment passInOut(MemorySegment fn, MemorySegment seg);

    @Link(name = "strtod")
    @Critical(heap = true)
    private static native double strtodCritical(MemorySegment str, @Out MemorySegment endPtr);
}
