package io.smallrye.ffm.test;

import java.lang.invoke.MethodHandles;

import io.smallrye.ffm.NativeIntValued;

/**
 * Top-level {@link NativeIntValued} type used to test child-classloader resolution.
 *
 * @param nativeValue the native integer value
 */
public record ChildValued(int nativeValue) implements NativeIntValued {
    /**
     * {@return a lookup for this class in its defining class loader}
     */
    public static MethodHandles.Lookup classLookup() {
        return MethodHandles.lookup();
    }

    /**
     * {@return an instance for the given native value}
     *
     * @param value the native value
     */
    public static ChildValued ofNativeValue(int value) {
        return new ChildValued(value);
    }

    @Override
    public boolean isPresent() {
        return true;
    }
}
