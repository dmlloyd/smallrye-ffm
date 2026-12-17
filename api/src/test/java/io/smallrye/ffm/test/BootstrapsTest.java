package io.smallrye.ffm.test;

import static java.lang.invoke.MethodHandles.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

import java.lang.foreign.Arena;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.CallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.lang.invoke.WrongMethodTypeException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import io.smallrye.common.os.OS;
import io.smallrye.ffm.AsType;
import io.smallrye.ffm.Bootstraps;
import io.smallrye.ffm.Critical;
import io.smallrye.ffm.Errno;
import io.smallrye.ffm.ErrnoConsumer;
import io.smallrye.ffm.In;
import io.smallrye.ffm.Lib;
import io.smallrye.ffm.Link;
import io.smallrye.ffm.Out;

public final class BootstrapsTest {
    public BootstrapsTest() {
    }

    @Test
    public void testBadLinkage() {
        CallSite cs = Bootstraps.linkSymbol(lookup(), "non-existent", MethodType.methodType(MemorySegment.class),
                Linker.nativeLinker().defaultLookup());
        assertThrows(UnsatisfiedLinkError.class, () -> cs.getTarget().invoke());
    }

    @Test
    public void testGoodLinkage() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        SymbolLookup symbolLookup = Linker.nativeLinker().defaultLookup();
        // use libc's "tan" function
        Optional<MemorySegment> tan = symbolLookup.find("tan");
        assumeTrue(tan.isPresent());
        // link it
        CallSite cs = Bootstraps.linkSymbol(lookup(), "tan", MethodType.methodType(MemorySegment.class), symbolLookup);
        MemorySegment seg = (MemorySegment) cs.getTarget().invoke();
        assertEquals(seg.address(), tan.get().address());
    }

    @Test
    public void testWindowsLib() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        assumeTrue(OS.current() == OS.WINDOWS);
        try (Arena arena = Arena.ofConfined()) {
            SymbolLookup kernel32 = Bootstraps.libraryLookup(lookup(), "kernel32", SymbolLookup.class, arena,
                    Bootstraps.emptySymbolLookup(lookup(), "_", SymbolLookup.class));
            Optional<MemorySegment> getComputerNameW = kernel32.find("GetComputerNameW");
            assertTrue(getComputerNameW.isPresent());
        }
        // now run an actual function
        char[] chars = new char[512];
        int[] lenBuf = new int[1];
        lenBuf[0] = chars.length;
        boolean res = GetComputerNameW(chars, lenBuf);
        // if there's no host name, it's not worth failing the test
        assumeTrue(res);
        System.out.println("The computer name is: " + new String(chars, 0, lenBuf[0]));
    }

    @Test
    public void testLibLinking() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        boolean zlibFound = false;
        try (Arena arena = Arena.ofConfined()) {
            SymbolLookup.libraryLookup(System.mapLibraryName("z"), arena);
            zlibFound = true;
        } catch (IllegalArgumentException ignored) {
        }
        assumeTrue(zlibFound);
        System.out.println("Zlib version is: " + zlibVersion());
    }

    @Test
    public void testDowncall() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        SymbolLookup symbolLookup = Linker.nativeLinker().defaultLookup();
        // use libc's "tan" function
        Optional<MemorySegment> tan = symbolLookup.find("tan");
        assumeTrue(tan.isPresent());
        // make the downcall handle
        CallSite callSite = Bootstraps.downcall(lookup(), "(D)D",
                MethodType.methodType(double.class, MemorySegment.class, double.class));
        // handle for (double)double (accepts function pointer as first argument)
        MethodHandle tanHandle = callSite.getTarget();
        assertEquals(0.0, (double) tanHandle.invokeExact(tan.get(), 0.0));
        assertTrue(Double.isNaN((double) tanHandle.invokeExact(tan.get(), Double.POSITIVE_INFINITY)));
        // try some narrowing and widening conversions
        Bootstraps.downcall(lookup(), "(D)D", MethodType.methodType(float.class, MemorySegment.class, float.class));
        Bootstraps.downcall(lookup(), "(D)D", MethodType.methodType(int.class, MemorySegment.class, char.class));
        Bootstraps.downcall(lookup(), "(F)F", MethodType.methodType(double.class, MemorySegment.class, double.class));
    }

    @Test
    public void testDowncallCapture() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        MethodType expectedType = MethodType.methodType(int.class, MemorySegment.class, MemorySegment.class, int.class);
        CallSite cs = Bootstraps.downcall(lookup(), "e(sI)sI", expectedType);
        assertEquals(expectedType, cs.getTarget().type());
    }

    @Test
    public void testDowncallVariadic() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        // the marker sits after the last fixed argument; here no variadic arguments are passed
        MethodType expectedType = MethodType.methodType(int.class, MemorySegment.class, MemorySegment.class, int.class);
        CallSite cs = Bootstraps.downcall(lookup(), "(*sI~)sI", expectedType);
        assertEquals(expectedType, cs.getTarget().type());
    }

    @Test
    public void testDowncallErrnoT() {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        MethodType intType = MethodType.methodType(int.class, MemorySegment.class, int.class);
        assertEquals(intType, Bootstraps.downcall(lookup(), "(sI)e", intType).getTarget().type());
        assertEquals(intType, Bootstraps.downcall(lookup(), "(e)e", intType).getTarget().type());
        MethodType longType = MethodType.methodType(long.class, MemorySegment.class, long.class);
        assertEquals(longType, Bootstraps.downcall(lookup(), "(e)e", longType).getTarget().type());
        MethodType errnoType = MethodType.methodType(Errno.class, MemorySegment.class, Errno.class);
        assertEquals(errnoType, Bootstraps.downcall(lookup(), "(e)e", errnoType).getTarget().type());
    }

    @Test
    public void testDowncallWcharT() {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        MethodType intType = MethodType.methodType(int.class, MemorySegment.class, int.class);
        assertEquals(intType, Bootstraps.downcall(lookup(), "(w)w", intType).getTarget().type());
        MethodType longType = MethodType.methodType(long.class, MemorySegment.class, long.class);
        assertEquals(longType, Bootstraps.downcall(lookup(), "(w)w", longType).getTarget().type());
        MethodType charType = MethodType.methodType(char.class, MemorySegment.class, char.class);
        assertEquals(charType, Bootstraps.downcall(lookup(), "(w)w", charType).getTarget().type());
        MethodType variadicIntType = MethodType.methodType(int.class, MemorySegment.class, int.class);
        assertEquals(variadicIntType, Bootstraps.downcall(lookup(), "(~w)w", variadicIntType).getTarget().type());
        if (OS.current() == OS.LINUX && "aarch64".equals(System.getProperty("os.arch"))) {
            assertFalse(AsType.stdc_wchar_t.isSigned());
        } else if (OS.current() == OS.MAC) {
            assertTrue(AsType.stdc_wchar_t.isSigned());
        } else if (OS.current() == OS.WINDOWS) {
            assertFalse(AsType.stdc_wchar_t.isSigned());
        }
    }

    @Test
    public void testDowncallInvalidDescriptors() {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        MethodType voidType = MethodType.methodType(void.class, MemorySegment.class);
        for (String bad : new String[] {
                "", "(", "()", "(u", "(u)", "(u))V", "(uX)V",
                "()u", "()uX", "()X", "()VV", "()sIsI", "(~sI~sI)V"
        }) {
            assertThrows(IllegalArgumentException.class, () -> Bootstraps.downcall(lookup(), bad, voidType), bad);
        }
        assertThrows(WrongMethodTypeException.class, () -> Bootstraps.downcall(lookup(), "(sI)V", voidType));
        assertThrows(WrongMethodTypeException.class, () -> Bootstraps.downcall(lookup(), "e()V", voidType));
    }

    @Test
    public void testLinkFailure() throws Throwable {
        assumeTrue(BootstrapsTest.class.getModule().isNativeAccessEnabled());
        assertThrows(UnsatisfiedLinkError.class, BootstrapsTest::non_existing_function);
    }

    @Test
    public void testNoNativeAccessRequiredForBootstrapsInitOrCallerAttributedErrno() throws Exception {
        String javaBin = ProcessHandle.current().info().command().orElse(null);
        String modulePath = System.getProperty("jdk.module.path");
        assumeTrue(javaBin != null && modulePath != null);

        runProbe(javaBin, modulePath, false, "init");
        runProbe(javaBin, modulePath, true, "errno");
    }

    private static void runProbe(String javaBin, String modulePath, boolean enableTestNativeAccess, String mode)
            throws Exception {
        ProcessBuilder pb = enableTestNativeAccess
                ? new ProcessBuilder(javaBin, "--illegal-native-access=deny",
                        "--enable-native-access=io.smallrye.ffm.test",
                        "-p", modulePath, "-m", "io.smallrye.ffm.test/" + NativeAccessProbe.class.getName(), mode)
                : new ProcessBuilder(javaBin, "--illegal-native-access=deny",
                        "-p", modulePath, "-m", "io.smallrye.ffm.test/" + NativeAccessProbe.class.getName(), mode);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, p.waitFor(), "Probe '" + mode + "' failed:\n" + output);
    }

    /**
     * Standalone probe invoked in a fresh JVM to verify native-access restrictions on {@code io.smallrye.ffm}.
     */
    public static final class NativeAccessProbe {
        private NativeAccessProbe() {
        }

        /**
         * Probe entry point.
         *
         * @param args mode ({@code "init"} or {@code "errno"})
         */
        public static void main(String[] args) {
            if (args[0].equals("init")) {
                assertFalse(Bootstraps.class.getModule().isNativeAccessEnabled());
                assertNotNull(AsType.s32);
                assertEquals(ValueLayout.JAVA_INT, Bootstraps.valueLayout(lookup(), "_", ValueLayout.class, "JAVA_INT"));
            } else if (args[0].equals("errno")) {
                assertFalse(Bootstraps.class.getModule().isNativeAccessEnabled());
                AtomicReference<Errno> captured = new AtomicReference<>();
                double res = strtod("1.18973e+4932", MemorySegment.NULL, captured::set);
                assertTrue(Double.isInfinite(res));
                assertEquals(Errno.ERANGE, captured.get());
            } else {
                throw new IllegalArgumentException(args[0]);
            }
        }

        @Link
        private static native double strtod(String strVal, @Out MemorySegment endPtr, ErrnoConsumer errnoConsumer);
    }

    @Link
    private static native void non_existing_function();

    @Link
    @Lib("kernel32")
    @Critical(heap = true)
    private static native boolean GetComputerNameW(@Out char[] buffer, @In @Out int[] lenPtr);

    @Link
    @Lib("z")
    private static native String zlibVersion();
}
