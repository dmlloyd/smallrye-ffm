package io.smallrye.ffm.test;

import static io.smallrye.ffm.AsType.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

import java.lang.foreign.MemorySegment;

import org.junit.jupiter.api.Test;

import io.smallrye.ffm.As;
import io.smallrye.ffm.AsCharset;
import io.smallrye.ffm.Errno;
import io.smallrye.ffm.Link;
import io.smallrye.ffm.Out;

public final class ReturnTypesTest {
    public ReturnTypesTest() {
    }

    @Test
    public void testStdcLongReturn() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        assertEquals(123, atol("123"));
        assertEquals(-123, atol("-123"));
        assertEquals(0, atol("0"));
    }

    @Test
    public void testStdcUnsignedLongReturn() {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        assertEquals(4294967295L, strtoul("4294967295", MemorySegment.NULL, 10));
        assertEquals(123L, strtoul("123", MemorySegment.NULL, 10));
        assertEquals(0L, strtoul("0", MemorySegment.NULL, 10));
    }

    @Test
    public void testSizeTReturn() {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        assertEquals(5L, strlen("hello"));
        assertEquals(0L, strlen(""));
        assertEquals(5, strlenInt("hello"));
    }

    @Test
    public void testStdcLongLongReturn() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        assertEquals(123, atoll("123"));
        assertEquals(-123, atoll("-123"));
        assertEquals(0, atoll("0"));
    }

    @Test
    public void testStdcIntReturn() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        assertEquals(123, atoi("123"));
        assertEquals(-123, atoi("-123"));
        assertEquals(0, atoi("0"));
    }

    @Test
    public void testErrnoReturn() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        assertEquals(Errno.EDOM, atoi_as_errno(String.valueOf(Errno.EDOM.nativeValue())));
    }

    /**
     * Test that unsigned 16-bit return values are linked and converted correctly. Their layout is {@code int}, so the
     * value must be narrowed to 16 bits before it is converted to the Java return type. {@code abs} is used because it
     * is available everywhere and returns its argument unchanged for these values.
     */
    @Test
    public void testUnsignedShortReturn() throws Throwable {
        assumeTrue(ReturnTypesTest.class.getModule().isNativeAccessEnabled());
        assertEquals('A', absChar(65));
        assertEquals('\uffff', absChar(0xffff));
        assertEquals('\ufedc', absChar(0x1fedc));
        assertEquals((short) 0xfedc, absU16Short(0xfedc));
        assertEquals(0xfedc, absU16Int(0xfedc));
        assertEquals(0xfedc, absU16Int(0x1fedc));
        assertEquals(0xfedcL, absU16Long(0xfedc));
        assertEquals(0xfedcL, absU16Long(0x1fedc));
        assertTrue(absU16Boolean(1));
        assertFalse(absU16Boolean(0x10000));
        assertEquals(65244.0f, absU16Float(0x1fedc));
        assertEquals(65244.0, absU16Double(0x1fedc));
        assertEquals(Errno.EDOM, absU16Errno(0x10000 + Errno.EDOM.nativeValue()));
    }

    /**
     * Test that unsigned 8-bit return values are linked and converted correctly. Their layout is {@code int} too.
     */
    @Test
    public void testUnsignedByteReturn() throws Throwable {
        assumeTrue(ReturnTypesTest.class.getModule().isNativeAccessEnabled());
        assertEquals((byte) 200, absU8Byte(200));
        assertEquals((short) 200, absU8Short(200));
        assertEquals(200, absU8Int(200));
        assertEquals(200, absU8Int(0x1c8));
        assertEquals(200L, absU8Long(200));
        assertEquals(200L, absU8Long(0x1c8));
        assertTrue(absU8Boolean(1));
        assertFalse(absU8Boolean(0x100));
        assertEquals((char) 200, absU8Char(0x1c8));
        assertEquals(200.0f, absU8Float(0x1c8));
        assertEquals(200.0, absU8Double(0x1c8));
        assertEquals(Errno.EDOM, absU8Errno(0x100 + Errno.EDOM.nativeValue()));
    }

    /**
     * Test that signed 8- and 16-bit return values are sign-extended.
     */
    @Test
    public void testSignedNarrowReturn() throws Throwable {
        assumeTrue(ReturnTypesTest.class.getModule().isNativeAccessEnabled());
        assertEquals(-56, absS8Int(200));
        assertEquals(-56L, absS8Long(200));
        assertEquals(-292, absS16Int(0xfedc));
        assertEquals(-292L, absS16Long(0xfedc));
    }

    /**
     * Verify that {@code void}-returning Java methods annotated with a non-{@code void_} {@link As @As} type
     * link against the native return type and discard the return value.
     */
    @Test
    public void testDiscardReturnValue() {
        assumeTrue(ReturnTypesTest.class.getModule().isNativeAccessEnabled());
        absDiscard(-42);
        strtodDiscard("123.5", MemorySegment.NULL);
        getenvDiscard("PATH");
    }

    @Link
    private static native @As(stdc_int) long atoi(String numberString);

    @Link
    private static native @As(stdc_long) long atol(String numberString);

    @Link
    private static native @As(stdc_unsigned_long) long strtoul(String numberString, @Out MemorySegment endPtr, int base);

    @Link
    private static native @As(size_t) long strlen(String str);

    @Link(name = "strlen")
    private static native @As(uintptr) int strlenInt(String str);

    @Link
    private static native @As(stdc_long_long) long atoll(String numberString);

    @Link(name = "atoi")
    private static native Errno atoi_as_errno(String numberString);

    @Link(name = "abs")
    private static native char absChar(int value);

    @Link(name = "abs")
    private static native @As(u16) short absU16Short(int value);

    @Link(name = "abs")
    private static native @As(stdc_unsigned_short) int absU16Int(int value);

    @Link(name = "abs")
    private static native @As(u16) long absU16Long(int value);

    @Link(name = "abs")
    private static native @As(u16) boolean absU16Boolean(int value);

    @Link(name = "abs")
    private static native @As(u16) float absU16Float(int value);

    @Link(name = "abs")
    private static native @As(u16) double absU16Double(int value);

    @Link(name = "abs")
    private static native @As(u16) Errno absU16Errno(int value);

    @Link(name = "abs")
    private static native @As(u8) byte absU8Byte(int value);

    @Link(name = "abs")
    private static native @As(stdc_unsigned_char) short absU8Short(int value);

    @Link(name = "abs")
    private static native @As(u8) int absU8Int(int value);

    @Link(name = "abs")
    private static native @As(u8) long absU8Long(int value);

    @Link(name = "abs")
    private static native @As(u8) boolean absU8Boolean(int value);

    @Link(name = "abs")
    private static native @As(u8) char absU8Char(int value);

    @Link(name = "abs")
    private static native @As(u8) float absU8Float(int value);

    @Link(name = "abs")
    private static native @As(u8) double absU8Double(int value);

    @Link(name = "abs")
    private static native @As(u8) Errno absU8Errno(int value);

    @Test
    public void testExplicitUtf8StringReturn() {
        assumeTrue(ReturnTypesTest.class.getModule().isNativeAccessEnabled());
        assertEquals("llö", strstrUtf8("hällö", "ll"));
        assertEquals("llö", strstrUtf8Underscore("hällö", "ll"));
        assertNull(strstrUtf8("hello", "xyz"));
    }

    @Link(name = "strstr")
    @AsCharset("UTF-8")
    private static native String strstrUtf8(@AsCharset("UTF-8") String haystack, @AsCharset("UTF-8") String needle);

    @Link(name = "strstr")
    @AsCharset("utf_8")
    private static native String strstrUtf8Underscore(@AsCharset("utf_8") String haystack,
            @AsCharset("utf_8") String needle);

    @Link(name = "abs")
    private static native @As(s8) int absS8Int(int value);

    @Link(name = "abs")
    private static native @As(s8) long absS8Long(int value);

    @Link(name = "abs")
    private static native @As(s16) int absS16Int(int value);

    @Link(name = "abs")
    private static native @As(s16) long absS16Long(int value);

    @Link(name = "abs")
    private static native @As(s32) void absDiscard(int value);

    @Link(name = "strtod")
    private static native @As(f64) void strtodDiscard(String strVal, @Out MemorySegment endPtr);

    @Link(name = "getenv")
    private static native @As(ptr) void getenvDiscard(String name);
}
