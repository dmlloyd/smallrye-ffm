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

import io.smallrye.ffm.Bootstraps;
import io.smallrye.ffm.Dispatch;
import io.smallrye.ffm.In;
import io.smallrye.ffm.Out;

/**
 * Tests for passing {@code null} primitive array arguments.
 */
public final class PrimitiveArrayNullTest {

    private static MemorySegment idPtr(MemorySegment seg) {
        return seg;
    }

    private static final MemorySegment ID_PTR;

    static {
        try {
            ID_PTR = Linker.nativeLinker().upcallStub(
                    MethodHandles.lookup().findStatic(PrimitiveArrayNullTest.class, "idPtr",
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
    public PrimitiveArrayNullTest() {
    }

    /**
     * Verify that {@code null} primitive arrays are passed as {@link MemorySegment#NULL}
     * for {@code @In}, {@code @Out}, and default {@code @In @Out} parameters.
     */
    @Test
    public void testNullPrimitiveArrays() {
        assumeTrue(PrimitiveArrayNullTest.class.getModule().isNativeAccessEnabled());
        assertEquals(0L, passIn(ID_PTR, null).address());
        assertEquals(0L, passOut(ID_PTR, null).address());
        assertEquals(0L, passInOut(ID_PTR, null).address());
        assertEquals(0L, passBytes(ID_PTR, null).address());
    }

    /**
     * Verify that {@link Bootstraps#downcall} (used for {@code @Critical(heap = true)} primitive arrays)
     * maps {@code null} primitive arrays to {@link MemorySegment#NULL}.
     *
     * @throws Throwable if handle invocation fails
     */
    @Test
    public void testDowncallNullPrimitiveArrays() throws Throwable {
        assumeTrue(PrimitiveArrayNullTest.class.getModule().isNativeAccessEnabled());
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        for (Class<?> arrayType : new Class<?>[] {
                byte[].class, char[].class, double[].class, float[].class, int[].class, long[].class, short[].class
        }) {
            MemorySegment result = (MemorySegment) Bootstraps
                    .downcall(lookup, "(*)*", MethodType.methodType(MemorySegment.class, MemorySegment.class, arrayType))
                    .getTarget()
                    .invoke(ID_PTR, null);
            assertEquals(0L, result.address(), arrayType.getSimpleName());
        }
    }

    @Dispatch
    private static native MemorySegment passIn(MemorySegment fn, @In int[] arr);

    @Dispatch
    private static native MemorySegment passOut(MemorySegment fn, @Out int[] arr);

    @Dispatch
    private static native MemorySegment passInOut(MemorySegment fn, int[] arr);

    @Dispatch
    private static native MemorySegment passBytes(MemorySegment fn, byte[] arr);
}
