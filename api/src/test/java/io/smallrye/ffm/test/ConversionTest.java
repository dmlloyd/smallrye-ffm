package io.smallrye.ffm.test;

import static io.smallrye.ffm.AsType.*;
import static java.lang.foreign.ValueLayout.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.math.BigInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.smallrye.common.os.OS;
import io.smallrye.ffm.As;
import io.smallrye.ffm.Bootstraps;
import io.smallrye.ffm.Dispatch;
import io.smallrye.ffm.Link;
import io.smallrye.ffm.Variadic;

/**
 * Value conversions between Java types and native types of a different width or kind.
 * The native side is an upcall stub, so the test controls exactly which native value is passed or returned.
 */
public final class ConversionTest {
    public ConversionTest() {
    }

    @BeforeEach
    public void checkNativeAccess() {
        assumeTrue(ConversionTest.class.getModule().isNativeAccessEnabled());
    }

    // identity functions, called back from native code

    private static byte idByte(byte v) {
        return v;
    }

    private static short idShort(short v) {
        return v;
    }

    private static int idInt(int v) {
        return v;
    }

    private static long idLong(long v) {
        return v;
    }

    private static MemorySegment idPtr(MemorySegment v) {
        return v;
    }

    private static int boolToInt(boolean v) {
        return v ? 1 : 0;
    }

    private static long sumTwoU32(int a1, int a2, int a3, int a4, int a5, int a6, int a7, int a8, int a9, int a10) {
        return Integer.toUnsignedLong(a9) + Integer.toUnsignedLong(a10);
    }

    private static int packTwoU8(int a1, int a2, int a3, int a4, int a5, int a6, int a7, int a8, byte a9, byte a10) {
        return ((a9 & 0xff) << 8) | (a10 & 0xff);
    }

    private static MemorySegment upcall(String name, Class<?> ret, FunctionDescriptor fd, Class<?>... args) {
        try {
            return Linker.nativeLinker().upcallStub(
                    MethodHandles.lookup().findStatic(ConversionTest.class, name, MethodType.methodType(ret, args)),
                    fd, Arena.ofAuto());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final MemorySegment ID_BYTE = upcall("idByte", byte.class,
            FunctionDescriptor.of(JAVA_BYTE, JAVA_BYTE), byte.class);
    private static final MemorySegment ID_SHORT = upcall("idShort", short.class,
            FunctionDescriptor.of(JAVA_SHORT, JAVA_SHORT), short.class);
    private static final MemorySegment ID_INT = upcall("idInt", int.class,
            FunctionDescriptor.of(JAVA_INT, JAVA_INT), int.class);
    private static final MemorySegment ID_LONG = upcall("idLong", long.class,
            FunctionDescriptor.of(JAVA_LONG, JAVA_LONG), long.class);
    private static final MemorySegment ID_PTR = upcall("idPtr", MemorySegment.class,
            FunctionDescriptor.of(ADDRESS, ADDRESS), MemorySegment.class);
    private static final MemorySegment BOOL_TO_INT = upcall("boolToInt", int.class,
            FunctionDescriptor.of(JAVA_INT, JAVA_BOOLEAN), boolean.class);
    private static final MemorySegment SUM_TWO_U32 = upcall("sumTwoU32", long.class,
            FunctionDescriptor.of(JAVA_LONG, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT,
                    JAVA_INT, JAVA_INT),
            int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class);
    private static final MemorySegment PACK_TWO_U8 = upcall("packTwoU8", int.class,
            FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT,
                    JAVA_BYTE, JAVA_BYTE),
            int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class, byte.class, byte.class);

    // boolean <- byte/short/char

    @Test
    public void testS8ReturnAsBoolean() {
        assertFalse(s8AsBoolean(ID_BYTE, (byte) 0));
        assertTrue(s8AsBoolean(ID_BYTE, (byte) 1));
        assertTrue(s8AsBoolean(ID_BYTE, (byte) 0x80));
    }

    @Test
    public void testS16ReturnAsBoolean() {
        assertFalse(s16AsBoolean(ID_SHORT, (short) 0));
        assertTrue(s16AsBoolean(ID_SHORT, (short) 0x100));
        assertTrue(s16AsBoolean(ID_SHORT, (short) -1));
    }

    @Test
    public void testBooleanParamFromByteShortChar() {
        assertEquals(0, byteAsBool(BOOL_TO_INT, (byte) 0));
        assertEquals(1, byteAsBool(BOOL_TO_INT, (byte) 2));
        assertEquals(0, shortAsBool(BOOL_TO_INT, (short) 0));
        assertEquals(1, shortAsBool(BOOL_TO_INT, (short) 0x100));
        assertEquals(0, charAsBool(BOOL_TO_INT, '\0'));
        assertEquals(1, charAsBool(BOOL_TO_INT, 'Ā'));
    }

    // byte <- short

    @Test
    public void testShortToS8() {
        assertEquals((byte) -1, shortAsS8(ID_BYTE, (short) 0x1ff));
        assertEquals((byte) 0x7f, s16AsByte(ID_SHORT, (short) 0x17f));
    }

    // char <- int

    @Test
    public void testS32ReturnAsChar() {
        assertEquals('A', s32AsChar(ID_INT, 0x1_0041));
        assertEquals('￿', s32AsChar(ID_INT, -1));
    }

    @Test
    public void testLibcIntReturnAsChar() {
        assertEquals('A', toupper('a'));
        assertEquals('1', toupper('1'));
        assertTrue(isdigit('7'));
        assertFalse(isdigit('x'));
    }

    // float/double <- unsigned 64-bit, compared with the binary conversion of BigInteger, which rounds to nearest even

    @Test
    public void testU64ReturnAsDouble() {
        for (long v : U64_SAMPLES) {
            assertEquals(new BigInteger(Long.toUnsignedString(v)).doubleValue(), u64AsDouble(ID_LONG, v),
                    Long.toUnsignedString(v));
        }
    }

    @Test
    public void testU64ReturnAsFloat() {
        for (long v : U64_SAMPLES) {
            assertEquals(new BigInteger(Long.toUnsignedString(v)).floatValue(), u64AsFloat(ID_LONG, v),
                    Long.toUnsignedString(v));
        }
    }

    private static final long[] U64_SAMPLES = {
            0, 1, 12345, Long.MAX_VALUE, Long.MIN_VALUE, -1,
            // values whose lowest bit decides the rounding
            0x8000_0000_0000_0401L, 0x8000_0000_0000_0400L, 0x8000_0080_0000_0001L, 0xffff_ffff_ffff_fbffL,
            // values where rounding by adding a bias before the shift goes to the wrong side
            0xffff_ff7f_ffff_fffdL, 0xffff_ffff_ffff_fc00L,
    };

    @Test
    public void testU32ReturnMasksUpperBits() {
        assertEquals(0xffff_ffffL, u32IntReturnAsLong(ID_INT, -1));
        assertEquals(4294967295.0, u32IntReturnAsDouble(ID_INT, -1));
        assumeTrue(ADDRESS.byteSize() == 8);
        // Simulate a native callee returning uint32_t while leaving bits 32-63 dirty in the 64-bit return register
        assertEquals(42L, u32ReturnAsLong(ID_LONG, 0x1234_5678_0000_002aL));
        assertEquals(0xffff_ffffL, u32ReturnAsLong(ID_LONG, 0x1234_5678_ffff_ffffL));
        assertEquals(42.0, u32ReturnAsDouble(ID_LONG, 0x1234_5678_0000_002aL));
    }

    @Test
    public void testU8RegisterZeroExtension() {
        assertEquals(0xff, u8ByteToInt(ID_INT, (byte) -1));
        assertEquals(0xff, u8ShortToInt(ID_INT, (short) -1));
        assertEquals(0xff, u8IntToInt(ID_INT, -1));
        assertEquals(0, u8DoubleToInt(ID_INT, -10.0));
        assertEquals(255, u8DoubleToInt(ID_INT, 300.0));
        assertEquals(0xab, u8DoubleToInt(ID_INT, 171.9));
        assumeTrue(ADDRESS.byteSize() == 8);
        // Dirty upper 56 bits in a 64-bit return register must be masked off for u8 returns
        assertEquals(0xc8, u8ReturnAsInt(ID_LONG, 0x1234_5678_9abc_dec8L));
        assertEquals(0xc8L, u8ReturnAsLong(ID_LONG, 0x1234_5678_9abc_dec8L));
        assertEquals('\u00c8', u8ReturnAsChar(ID_LONG, 0x1234_5678_9abc_dec8L));
        assertFalse(u8ReturnAsBoolean(ID_LONG, 0x1234_5678_9abc_de00L));
        assertTrue(u8ReturnAsBoolean(ID_LONG, 0x1234_5678_9abc_de01L));
        assertEquals(200.0, u8ReturnAsDouble(ID_LONG, 0x1234_5678_9abc_dec8L));
    }

    @Test
    public void testUnannotatedCharU16() {
        // Unannotated Java char maps to u16 on both parameter and return sides
        assertEquals('A', unannotatedChar(ID_INT, 'A'));
        assertEquals('\uffff', unannotatedChar(ID_INT, '\uffff'));
        assumeTrue(ADDRESS.byteSize() == 8);
        assertEquals('A', unannotatedCharFromLong(ID_LONG, 0x1234_5678_9abc_0041L));
        assertEquals('\ufedc', unannotatedCharFromLong(ID_LONG, 0x1234_5678_9abc_fedcL));
    }

    @Test
    public void testU32ParamsAndFloatReturn() {
        assertEquals(0xffff_ffffL, u32IntParamAsLong(ID_INT, -1));
        assertEquals(0xffffL, u32CharParamAsLong(ID_INT, '\uffff'));
        assertEquals(0L, u32DoubleParamAsLong(ID_INT, -5.0));
        assertEquals(0xffff_ffffL, u32DoubleParamAsLong(ID_INT, 1e12));
        assertEquals(4294967295.0f, u32IntReturnAsFloat(ID_INT, -1));
        assumeTrue(ADDRESS.byteSize() == 8);
        assertEquals(42.0f, u32ReturnAsFloat(ID_LONG, 0x1234_5678_0000_002aL));
    }

    @Test
    public void testStdcUnsignedLong64BitPlatform() {
        ValueLayout longLayout = (ValueLayout) Linker.nativeLinker().canonicalLayouts().get("long");
        assumeTrue(longLayout.byteSize() == 8);
        assertEquals(0xffff_ffffL, ulIntParam(ID_LONG, -1));
        assertEquals(0xffffL, ulCharParam(ID_LONG, '\uffff'));
        assertEquals(0xffff_ffff_ffff_ffffL, ulParamAndReturn(ID_LONG, -1L));
        assertEquals(new BigInteger(Long.toUnsignedString(-1L)).doubleValue(), ulReturnAsDouble(ID_LONG, -1L));
    }

    @Test
    public void testStdcChar() {
        int expected = stdc_char.isSigned() ? -1 : 0xff;
        assertEquals(expected, stdcCharParamAndReturn(ID_INT, (byte) -1));
        assertEquals(expected, stdcCharStackParamAndReturn(PACK_CHAR_9, 1, 2, 3, 4, 5, 6, 7, 8, (byte) -1));
        assumeTrue(ADDRESS.byteSize() == 8);
        assertEquals(expected, stdcCharFromLong(ID_LONG, 0x1234_5678_9abc_deffL));
    }

    @Test
    public void testStdcWcharT() {
        boolean is32Bit = Linker.nativeLinker().canonicalLayouts().get("wchar_t").byteSize() == 4;
        if (is32Bit) {
            if (stdc_wchar_t.isSigned()) {
                assertEquals(-5L, stdcWcharParamAndReturn(ID_INT, -5));
                assumeTrue(ADDRESS.byteSize() == 8);
                assertEquals(-5L, stdcWcharFromLong(ID_LONG, 0x1234_5678_ffff_fffbL));
            } else {
                assertEquals(0xffff_fffbL, stdcWcharParamAndReturn(ID_INT, -5));
                assumeTrue(ADDRESS.byteSize() == 8);
                assertEquals(0xffff_fffbL, stdcWcharFromLong(ID_LONG, 0x1234_5678_ffff_fffbL));
            }
        } else {
            assertEquals(0xfedcL, stdcWcharParamAndReturn(ID_INT, 0x1_fedc));
            assumeTrue(ADDRESS.byteSize() == 8);
            assertEquals(0xfedcL, stdcWcharFromLong(ID_LONG, 0x1234_5678_9abc_fedcL));
        }
    }

    @Test
    public void testDarwinAArch64StackPackedArgs() {
        assumeTrue(OS.current() == OS.MAC && "aarch64".equals(System.getProperty("os.arch")));
        assertEquals(0x9111_1112L, sumStackU32(SUM_TWO_U32, 1, 2, 3, 4, 5, 6, 7, 8, 0x1111_1111L, 0x8000_0001L));
        assertEquals(0xabcd, packStackU8(PACK_TWO_U8, 1, 2, 3, 4, 5, 6, 7, 8, (byte) 0xab, (byte) 0xcd));
    }

    @Test
    public void testStdcUnsignedLong32BitPlatform() {
        ValueLayout longLayout = (ValueLayout) Linker.nativeLinker().canonicalLayouts().get("long");
        assumeTrue(longLayout.byteSize() == 4);
        assertEquals(0xffff_ffffL, ulIntReturnAsLong(ID_INT, -1));
        assertEquals(0x1111_1111L, ulParamAndReturn(ID_INT, 0x1_1111_1111L));
        assumeTrue(ADDRESS.byteSize() == 8);
        assertEquals(42L, ulReturnAsLong(ID_LONG, 0x1234_5678_0000_002aL));
    }

    @Test
    public void testCharToS8() {
        assertEquals((byte) -1, charAsS8(ID_BYTE, '\u01ff'));
        assertEquals((byte) 65, charAsS8(ID_BYTE, 'A'));
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment buf = arena.allocate(32);
            int n = snprintfCharAsS8(buf, 32, "%d", '\u01ff');
            assertEquals("-1", buf.getString(0).substring(0, n));
        }
    }

    @Test
    public void testSignedNarrowToUnsignedWiderRejected() {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        assertThrows(IllegalArgumentException.class, () -> Bootstraps.downcall(lookup, "(uS)V",
                MethodType.methodType(void.class, MemorySegment.class, byte.class)));
        assertThrows(IllegalArgumentException.class, () -> Bootstraps.downcall(lookup, "(~uS)V",
                MethodType.methodType(void.class, MemorySegment.class, byte.class)));
        assertThrows(IllegalArgumentException.class, () -> Bootstraps.downcall(lookup, "()sB",
                MethodType.methodType(char.class, MemorySegment.class)));
    }

    @Test
    public void testPointerToBoolean() {
        assertFalse(ptrAsBoolean(ID_PTR, MemorySegment.NULL));
        assertFalse(ptrAsBoolean(ID_PTR, MemorySegment.ofAddress(0)));
        assertTrue(ptrAsBoolean(ID_PTR, MemorySegment.ofAddress(0x1234)));
    }

    @Dispatch
    private static native @As(s8) boolean s8AsBoolean(MemorySegment fn, byte v);

    @Dispatch
    private static native @As(s16) boolean s16AsBoolean(MemorySegment fn, short v);

    @Dispatch
    private static native int byteAsBool(MemorySegment fn, @As(stdc_bool) byte v);

    @Dispatch
    private static native int shortAsBool(MemorySegment fn, @As(stdc_bool) short v);

    @Dispatch
    private static native int charAsBool(MemorySegment fn, @As(stdc_bool) char v);

    @Dispatch
    private static native byte shortAsS8(MemorySegment fn, @As(s8) short v);

    @Dispatch
    private static native @As(s16) byte s16AsByte(MemorySegment fn, short v);

    @Dispatch
    private static native @As(s32) char s32AsChar(MemorySegment fn, int v);

    @Dispatch
    private static native @As(u64) double u64AsDouble(MemorySegment fn, long v);

    @Dispatch
    private static native @As(u64) float u64AsFloat(MemorySegment fn, long v);

    @Link
    private static native @As(stdc_int) char toupper(@As(stdc_int) char c);

    @Dispatch
    private static native @As(u32) long u32IntReturnAsLong(MemorySegment fn, int v);

    @Dispatch
    private static native @As(u32) double u32IntReturnAsDouble(MemorySegment fn, int v);

    @Dispatch
    private static native @As(u32) long u32ReturnAsLong(MemorySegment fn, long v);

    @Dispatch
    private static native @As(u32) double u32ReturnAsDouble(MemorySegment fn, long v);

    @Dispatch
    private static native int u8ByteToInt(MemorySegment fn, @As(u8) byte v);

    @Dispatch
    private static native int u8ShortToInt(MemorySegment fn, @As(u8) short v);

    @Dispatch
    private static native int u8IntToInt(MemorySegment fn, @As(u8) int v);

    @Dispatch
    private static native long sumStackU32(MemorySegment fn, int a1, int a2, int a3, int a4, int a5, int a6, int a7, int a8,
            @As(u32) long a9, @As(u32) long a10);

    @Dispatch
    private static native int packStackU8(MemorySegment fn, int a1, int a2, int a3, int a4, int a5, int a6, int a7, int a8,
            @As(u8) byte a9, @As(u8) byte a10);

    @Dispatch
    private static native @As(stdc_unsigned_long) long ulIntReturnAsLong(MemorySegment fn, int v);

    @Dispatch
    private static native @As(stdc_unsigned_long) long ulParamAndReturn(MemorySegment fn, @As(stdc_unsigned_long) long v);

    @Dispatch
    private static native @As(stdc_unsigned_long) long ulReturnAsLong(MemorySegment fn, long v);

    @Dispatch
    private static native byte charAsS8(MemorySegment fn, @As(s8) char v);

    @Link(name = "snprintf")
    private static native int snprintfCharAsS8(MemorySegment buf, @As(size_t) long size, String format,
            @Variadic @As(s8) char value);

    @Dispatch
    private static native @As(ptr) boolean ptrAsBoolean(MemorySegment fn, MemorySegment v);

    private static int packChar9(int a1, int a2, int a3, int a4, int a5, int a6, int a7, int a8, byte a9) {
        return a9;
    }

    private static final MemorySegment PACK_CHAR_9 = upcall("packChar9", int.class,
            FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT,
                    JAVA_BYTE),
            int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class, byte.class);

    @Link
    private static native @As(stdc_int) boolean isdigit(@As(stdc_int) char c);

    @Dispatch
    private static native int u8DoubleToInt(MemorySegment fn, @As(u8) double v);

    @Dispatch
    private static native @As(u8) int u8ReturnAsInt(MemorySegment fn, long v);

    @Dispatch
    private static native @As(u8) long u8ReturnAsLong(MemorySegment fn, long v);

    @Dispatch
    private static native @As(u8) char u8ReturnAsChar(MemorySegment fn, long v);

    @Dispatch
    private static native @As(u8) boolean u8ReturnAsBoolean(MemorySegment fn, long v);

    @Dispatch
    private static native @As(u8) double u8ReturnAsDouble(MemorySegment fn, long v);

    @Dispatch
    private static native char unannotatedChar(MemorySegment fn, char c);

    @Dispatch
    private static native char unannotatedCharFromLong(MemorySegment fn, long v);

    @Dispatch
    private static native @As(u32) long u32IntParamAsLong(MemorySegment fn, @As(u32) int v);

    @Dispatch
    private static native @As(u32) long u32CharParamAsLong(MemorySegment fn, @As(u32) char v);

    @Dispatch
    private static native @As(u32) long u32DoubleParamAsLong(MemorySegment fn, @As(u32) double v);

    @Dispatch
    private static native @As(u32) float u32IntReturnAsFloat(MemorySegment fn, int v);

    @Dispatch
    private static native @As(u32) float u32ReturnAsFloat(MemorySegment fn, long v);

    @Dispatch
    private static native @As(stdc_unsigned_long) long ulIntParam(MemorySegment fn, @As(stdc_unsigned_long) int v);

    @Dispatch
    private static native @As(stdc_unsigned_long) long ulCharParam(MemorySegment fn, @As(stdc_unsigned_long) char v);

    @Dispatch
    private static native @As(stdc_unsigned_long) double ulReturnAsDouble(MemorySegment fn, long v);

    @Dispatch
    private static native @As(stdc_char) int stdcCharParamAndReturn(MemorySegment fn, @As(stdc_char) byte v);

    @Dispatch
    private static native @As(stdc_char) int stdcCharStackParamAndReturn(MemorySegment fn, int a1, int a2, int a3, int a4,
            int a5, int a6, int a7, int a8, @As(stdc_char) byte v);

    @Dispatch
    private static native @As(stdc_char) int stdcCharFromLong(MemorySegment fn, long v);

    @Dispatch
    private static native @As(stdc_wchar_t) long stdcWcharParamAndReturn(MemorySegment fn, @As(stdc_wchar_t) int v);

    @Dispatch
    private static native @As(stdc_wchar_t) long stdcWcharFromLong(MemorySegment fn, long v);
}
