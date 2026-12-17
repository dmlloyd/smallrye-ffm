package io.smallrye.ffm.test;

import static java.lang.invoke.MethodHandles.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.CallSite;
import java.lang.invoke.MethodType;
import java.lang.invoke.WrongMethodTypeException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import io.smallrye.common.os.OS;
import io.smallrye.ffm.AsType;
import io.smallrye.ffm.Bootstraps;
import io.smallrye.ffm.Errno;

/**
 * Exhaustive parameterized matrix tests for {@link Bootstraps#downcall}.
 */
public final class DowncallMatrixTest {

    private static final List<String> PARAM_CODES = List.of(
            "uB", "uc", "uS", "us", "uI", "ui", "uJ", "ul", "u*",
            "sB", "sc", "sS", "ss", "sI", "si", "sJ", "sl", "s*",
            "e", "c", "w", "*", "Z", "F", "D");

    private static final List<String> ALL_RETURN_CODES;

    static {
        List<String> all = new ArrayList<>(PARAM_CODES);
        all.add("V");
        ALL_RETURN_CODES = List.copyOf(all);
    }

    private static final List<Class<?>> PARAM_TYPES = List.of(
            boolean.class, byte.class, short.class, char.class,
            int.class, long.class, float.class, double.class,
            Errno.class, MemorySegment.class,
            byte[].class, short[].class, char[].class,
            int[].class, long[].class, float[].class, double[].class,
            boolean[].class, String.class);

    private static final List<Class<?>> RETURN_TYPES = List.of(
            void.class,
            boolean.class, byte.class, short.class, char.class,
            int.class, long.class, float.class, double.class,
            Errno.class, MemorySegment.class, String.class, int[].class);

    private static final Set<Class<?>> PTR_PARAM_TYPES = Set.of(
            long.class, MemorySegment.class,
            byte[].class, short[].class, char[].class,
            int[].class, long[].class, float[].class, double[].class);

    private static final Set<Class<?>> PTR_RETURN_TYPES = Set.of(
            boolean.class, int.class, long.class, MemorySegment.class);

    private static final boolean WCHAR_IS_32BIT = Linker.nativeLinker().canonicalLayouts().get("wchar_t").byteSize() == 4;

    /**
     * Construct a new instance.
     */
    public DowncallMatrixTest() {
    }

    /**
     * Exercises every non-void descriptor code against every candidate Java parameter type
     * in fixed, variadic, and 9th-integer-argument (stack) positions.
     *
     * @return dynamic tests covering the parameter matrix
     */
    @TestFactory
    public Stream<DynamicTest> downcallParameterMatrix() {
        assumeTrue(DowncallMatrixTest.class.getModule().isNativeAccessEnabled());
        List<DynamicTest> tests = new ArrayList<>();
        for (String code : PARAM_CODES) {
            for (Class<?> paramType : PARAM_TYPES) {
                boolean expectedValid = isParamCompatible(code, paramType);
                // Fixed parameter
                String fixedDesc = "(" + code + ")V";
                MethodType fixedType = MethodType.methodType(void.class, MemorySegment.class, paramType);
                tests.add(DynamicTest.dynamicTest("fixed " + fixedDesc + " <- " + paramType.getSimpleName(),
                        () -> assertDowncall(fixedDesc, fixedType, expectedValid)));

                // Variadic parameter
                String varDesc = "(~" + code + ")V";
                tests.add(DynamicTest.dynamicTest("variadic " + varDesc + " <- " + paramType.getSimpleName(),
                        () -> assertDowncall(varDesc, fixedType, expectedValid)));
            }
        }
        // Stack-slot path (intArgIndex == 8) for 8-bit integer descriptors (e.g., Darwin ARM64 stack packing)
        for (String code : List.of("uB", "uc", "c", "sB", "sc")) {
            for (Class<?> paramType : List.of(boolean.class, byte.class, short.class, char.class, int.class, long.class,
                    float.class, double.class, Errno.class)) {
                String stackDesc = "(sIsIsIsIsIsIsIsI" + code + ")V";
                MethodType stackType = MethodType.methodType(void.class, MemorySegment.class,
                        int.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class, paramType);
                tests.add(DynamicTest.dynamicTest("stack " + stackDesc + " <- " + paramType.getSimpleName(),
                        () -> assertDowncall(stackDesc, stackType, isParamCompatible(code, paramType))));
            }
        }
        return tests.stream();
    }

    /**
     * Exercises every descriptor code (including {@code V}) against every candidate Java return type.
     *
     * @return dynamic tests covering the return matrix
     */
    @TestFactory
    public Stream<DynamicTest> downcallReturnMatrix() {
        assumeTrue(DowncallMatrixTest.class.getModule().isNativeAccessEnabled());
        List<DynamicTest> tests = new ArrayList<>();
        for (String code : ALL_RETURN_CODES) {
            for (Class<?> returnType : RETURN_TYPES) {
                String desc = "()" + code;
                MethodType methodType = MethodType.methodType(returnType, MemorySegment.class);
                boolean expectedValid = isReturnCompatible(code, returnType);
                tests.add(DynamicTest.dynamicTest("return " + desc + " -> " + returnType.getSimpleName(),
                        () -> assertDowncall(desc, methodType, expectedValid)));
            }
        }
        return tests.stream();
    }

    /**
     * Tests flag prefixes ({@code e}, {@code E}, {@code W}, {@code r}, {@code R}), capture-buffer validation,
     * and malformed descriptor strings.
     */
    @Test
    public void downcallFlagsAndValidation() {
        assumeTrue(DowncallMatrixTest.class.getModule().isNativeAccessEnabled());
        MethodType noCap = MethodType.methodType(int.class, MemorySegment.class, int.class);
        MethodType withCap = MethodType.methodType(int.class, MemorySegment.class, MemorySegment.class, int.class);

        for (String prefix : List.of("", "r", "R")) {
            CallSite cs = Bootstraps.downcall(lookup(), prefix + "(sI)sI", noCap);
            assertEquals(noCap, cs.getTarget().type());
        }
        for (String prefix : List.of("e", "er", "eR")) {
            CallSite cs = Bootstraps.downcall(lookup(), prefix + "(sI)sI", withCap);
            assertEquals(withCap, cs.getTarget().type());
        }
        if (OS.current() == OS.WINDOWS) {
            for (String prefix : List.of("E", "W", "eEW")) {
                CallSite cs = Bootstraps.downcall(lookup(), prefix + "(sI)sI", withCap);
                assertEquals(withCap, cs.getTarget().type());
            }
        } else {
            for (String prefix : List.of("E", "W", "eEW")) {
                assertThrows(IllegalArgumentException.class,
                        () -> Bootstraps.downcall(lookup(), prefix + "(sI)sI", withCap), prefix);
            }
        }

        // Capture argument must be MemorySegment
        MethodType badCapType = MethodType.methodType(int.class, MemorySegment.class, int.class, int.class);
        assertThrows(IllegalArgumentException.class, () -> Bootstraps.downcall(lookup(), "e(sI)sI", badCapType));

        // First parameter (symbol address) must be MemorySegment
        MethodType badSymType = MethodType.methodType(void.class, long.class);
        assertThrows(IllegalArgumentException.class, () -> Bootstraps.downcall(lookup(), "()V", badSymType));

        // Wrong parameter count throws WrongMethodTypeException
        assertThrows(WrongMethodTypeException.class,
                () -> Bootstraps.downcall(lookup(), "()V", MethodType.methodType(void.class)));
        assertThrows(WrongMethodTypeException.class,
                () -> Bootstraps.downcall(lookup(), "()V", MethodType.methodType(void.class, MemorySegment.class, int.class)));

        // Descriptor validation errors
        MethodType voidType = MethodType.methodType(void.class, MemorySegment.class);
        for (String bad : List.of("", "e", "()", "(", "(u", "(s", "(V)V", "(u*)V)", "()Vextra", "x()V", "(~)~V")) {
            assertThrows(IllegalArgumentException.class, () -> Bootstraps.downcall(lookup(), bad, voidType), bad);
        }
    }

    private static void assertDowncall(String desc, MethodType type, boolean expectedValid) {
        if (expectedValid) {
            CallSite cs = Bootstraps.downcall(lookup(), desc, type);
            assertEquals(type, cs.getTarget().type());
        } else {
            assertThrows(IllegalArgumentException.class, () -> Bootstraps.downcall(lookup(), desc, type),
                    desc + " with " + type);
        }
    }

    private static boolean isParamCompatible(String code, Class<?> type) {
        if (code.equals("*")) {
            return PTR_PARAM_TYPES.contains(type);
        }
        if (code.equals("F") || code.equals("D")) {
            return type.isPrimitive() && type != void.class;
        }
        if (code.equals("Z")) {
            return type.isPrimitive() && type != void.class;
        }
        if (!((type.isPrimitive() && type != void.class) || type == Errno.class)) {
            return false;
        }
        return switch (code) {
            case "uS", "us" -> type != byte.class;
            case "w" -> (WCHAR_IS_32BIT || AsType.stdc_wchar_t.isSigned()) || type != byte.class;
            default -> true;
        };
    }

    private static boolean isReturnCompatible(String code, Class<?> type) {
        if (type == void.class) {
            return true;
        }
        if (code.equals("V")) {
            return false;
        }
        if (code.equals("*")) {
            return PTR_RETURN_TYPES.contains(type);
        }
        if (code.equals("F") || code.equals("D") || code.equals("Z")) {
            return type.isPrimitive();
        }
        if (!(type.isPrimitive() || type == Errno.class)) {
            return false;
        }
        return switch (code) {
            case "sB", "sc" -> type != char.class;
            case "c" -> !AsType.stdc_char.isSigned() || type != char.class;
            default -> true;
        };
    }
}
