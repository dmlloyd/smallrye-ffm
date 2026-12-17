package io.smallrye.ffm;

import static java.lang.annotation.ElementType.*;
import static java.lang.annotation.RetentionPolicy.*;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

/**
 * Restrict the parameter to be output-only.
 */
@Target(PARAMETER)
@Retention(CLASS)
public @interface Out {
    /**
     * Specify whether an automatically allocated temporary native buffer for an output-only
     * parameter must be zero-initialized prior to invoking the native function.
     * <p>
     * By default ({@code true}), any temporary buffer allocated from a caller-supplied
     * {@link java.lang.foreign.SegmentAllocator} or {@link java.lang.foreign.Arena} is zero-filled
     * before the call (automatically created confined arenas already allocate zero-initialized memory,
     * so no extra fill is performed in that case).
     * <p>
     * Setting this to {@code false} avoids the clear when the caller knows the allocator
     * already returns zeroed memory or the native function writes the entire buffer; however,
     * for {@code String[]} output-only parameters, any unwritten non-null pointer slots will
     * still be dereferenced when reading the array back.
     *
     * @return {@code true} if the output buffer must be zero-initialized before the call (default),
     *         or {@code false} to allow uninitialized memory
     */
    boolean zeroed() default true;
}
