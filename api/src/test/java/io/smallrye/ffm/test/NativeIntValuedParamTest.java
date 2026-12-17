package io.smallrye.ffm.test;

import static io.smallrye.ffm.AsType.size_t;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

import java.io.InputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.junit.jupiter.api.Test;

import io.smallrye.ffm.As;
import io.smallrye.ffm.Bootstraps;
import io.smallrye.ffm.Link;
import io.smallrye.ffm.NativeIntValued;
import io.smallrye.ffm.Variadic;

/**
 * Tests for {@link NativeIntValued} parameters.
 */
public final class NativeIntValuedParamTest {

    /**
     * Construct a new instance.
     */
    public NativeIntValuedParamTest() {
    }

    /**
     * Test that a {@code NativeIntValued} implementation is passed as its native value.
     */
    @Test
    public void testParameter() {
        assumeTrue(NativeIntValuedParamTest.class.getModule().isNativeAccessEnabled());
        assertEquals(5, abs(Level.LOW));
        assertEquals(4, abs(Level.HIGH));
    }

    /**
     * Test that a {@code NativeIntValued} implementation is passed as its native value in a variadic position.
     */
    @Test
    public void testVariadicParameter() {
        assumeTrue(NativeIntValuedParamTest.class.getModule().isNativeAccessEnabled());
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment buf = arena.allocate(32);
            assertEquals(2, snprintf(buf, 32, "%d", Level.LOW));
            assertEquals("-5", buf.getString(0));
        }
    }

    /**
     * Test that a package-private {@code NativeIntValued} return type in a non-exported package
     * is resolved via the caller's lookup.
     */
    @Test
    public void testPackagePrivateReturn() {
        assumeTrue(NativeIntValuedParamTest.class.getModule().isNativeAccessEnabled());
        assertEquals(42, absReturn(-42).nativeValue());
    }

    /**
     * Test that a {@code NativeIntValued} return type loaded in a child class loader
     * is resolved without relying on {@code Bootstraps.class.getClassLoader()}.
     *
     * @throws Throwable if handle resolution or invocation fails
     */
    @Test
    public void testChildClassLoaderReturn() throws Throwable {
        assumeTrue(NativeIntValuedParamTest.class.getModule().isNativeAccessEnabled());
        ClassLoader parent = NativeIntValuedParamTest.class.getClassLoader();
        String binaryName = ChildValued.class.getName();
        String resourceName = binaryName.replace('.', '/') + ".class";
        byte[] bytes;
        try (InputStream in = parent.getResourceAsStream(resourceName)) {
            assertNotNull(in);
            bytes = in.readAllBytes();
        }
        ClassLoader child = new ClassLoader(parent) {
            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals(binaryName)) {
                    Class<?> loaded = findLoadedClass(name);
                    if (loaded == null) {
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    }
                    if (resolve) {
                        resolveClass(loaded);
                    }
                    return loaded;
                }
                return super.loadClass(name, resolve);
            }
        };
        Class<?> childType = Class.forName(binaryName, true, child);
        assertSame(child, childType.getClassLoader());
        MethodHandles.Lookup childLookup = (MethodHandles.Lookup) childType.getMethod("classLookup").invoke(null);
        var absSym = java.lang.foreign.Linker.nativeLinker().defaultLookup().findOrThrow("abs");
        Object result = Bootstraps
                .downcall(childLookup, "(sI)sI",
                        MethodType.methodType(childType, MemorySegment.class, int.class))
                .getTarget()
                .invoke(absSym, -42);
        assertEquals(42, ((NativeIntValued) result).nativeValue());
    }

    /**
     * Package-private {@link NativeIntValued} return type.
     */
    record PackagePrivateCode(int nativeValue) implements NativeIntValued {
        static PackagePrivateCode ofNativeValue(int value) {
            return new PackagePrivateCode(value);
        }

        @Override
        public boolean isPresent() {
            return true;
        }
    }

    /**
     * A type with a native value which differs from its ordinal.
     */
    public enum Level implements NativeIntValued {
        LOW,
        HIGH,
        ;

        public int nativeValue() {
            return ordinal() == 0 ? -5 : 4;
        }

        public boolean isPresent() {
            return true;
        }
    }

    @Link
    private static native int abs(Level value);

    @Link
    private static native int snprintf(MemorySegment buf, @As(size_t) long size, String format, @Variadic Level value);

    @Link(name = "abs")
    private static native PackagePrivateCode absReturn(int value);
}
