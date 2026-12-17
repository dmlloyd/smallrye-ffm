package io.smallrye.ffm.test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.*;

import org.junit.jupiter.api.Test;

import io.smallrye.ffm.Lib;
import io.smallrye.ffm.Link;

/**
 * Tests for repeatable {@code @Lib} annotations on methods and classes.
 */
public final class LibListTest {

    /**
     * Construct a new instance.
     */
    public LibListTest() {
    }

    /**
     * Verify that repeatable {@code @Lib} annotations on a method are all searched in order.
     */
    @Test
    public void testMethodRepeatableLib() {
        assumeTrue(LibListTest.class.getModule().isNativeAccessEnabled());
        assertEquals(42, absSecond(-42));
        assertEquals(42, absFirst(-42));
    }

    /**
     * Verify that repeatable {@code @Lib} annotations on an enclosing type are all searched in order.
     */
    @Test
    public void testClassRepeatableLib() {
        assumeTrue(LibListTest.class.getModule().isNativeAccessEnabled());
        assertEquals(42, ClassLevel.abs(-42));
    }

    @Link(name = "abs")
    @Lib("<<LOADER>>")
    @Lib("<<SYSTEM>>")
    private static native int absSecond(int n);

    @Link(name = "abs")
    @Lib("<<SYSTEM>>")
    @Lib("<<LOADER>>")
    private static native int absFirst(int n);

    @Lib("<<LOADER>>")
    @Lib("<<SYSTEM>>")
    static final class ClassLevel {
        private ClassLevel() {
        }

        @Link
        static native int abs(int n);
    }
}
