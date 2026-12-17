package io.smallrye.ffm.maven;

import static java.lang.constant.ConstantDescs.CD_String;
import static java.lang.constant.ConstantDescs.CD_int;
import static java.lang.constant.ConstantDescs.CD_void;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.apache.maven.plugin.logging.SystemStreamLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.smallrye.classfile.Annotation;
import io.smallrye.classfile.ClassFile;
import io.smallrye.classfile.attribute.MethodParameterInfo;
import io.smallrye.classfile.attribute.MethodParametersAttribute;
import io.smallrye.classfile.attribute.RuntimeInvisibleAnnotationsAttribute;
import io.smallrye.classfile.attribute.RuntimeInvisibleParameterAnnotationsAttribute;

/**
 * Tests for edge cases in classfile attribute parsing inside {@link Generator}.
 */
public final class GeneratorEdgeCasesTest {
    private static final Annotation LINK = Annotation.of(ClassDesc.of("io.smallrye.ffm.Link"));
    private static final Annotation IN = Annotation.of(ClassDesc.of("io.smallrye.ffm.In"));

    @TempDir
    Path dir;

    /**
     * Construct a new instance.
     */
    public GeneratorEdgeCasesTest() {
    }

    /**
     * Verify that {@code RuntimeInvisibleParameterAnnotations} with fewer entries than method parameters
     * applies the leading offset without throwing {@link IndexOutOfBoundsException}.
     */
    @Test
    public void testShortParameterAnnotationsOffset() throws Exception {
        Path pkg = Files.createDirectories(dir.resolve("org/example"));
        byte[] bytes = ClassFile.of().build(ClassDesc.of("org.example.Natives"), zb -> zb.withMethod(
                "f", MethodTypeDesc.of(CD_void, CD_int, CD_String.arrayType()),
                ClassFile.ACC_STATIC | ClassFile.ACC_NATIVE, mb -> {
                    mb.with(RuntimeInvisibleAnnotationsAttribute.of(LINK));
                    // 2 parameters, but only 1 parameter annotation entry (annOffs == 1 -> applies to parameter 1)
                    mb.with(RuntimeInvisibleParameterAnnotationsAttribute.of(List.of(List.of(IN))));
                }));
        Files.write(pkg.resolve("Natives.class"), bytes);
        assertEquals(List.of(), transform());
    }

    /**
     * Verify that {@code MethodParameters} with fewer entries than method parameters
     * does not throw {@link IndexOutOfBoundsException}.
     */
    @Test
    public void testShortMethodParametersAttribute() throws Exception {
        Path pkg = Files.createDirectories(dir.resolve("org/example"));
        byte[] bytes = ClassFile.of().build(ClassDesc.of("org.example.Natives"), zb -> zb.withMethod(
                "g", MethodTypeDesc.of(CD_void, CD_int, CD_int),
                ClassFile.ACC_STATIC | ClassFile.ACC_NATIVE, mb -> {
                    mb.with(RuntimeInvisibleAnnotationsAttribute.of(LINK));
                    // 2 parameters, but only 1 MethodParameters entry
                    mb.with(MethodParametersAttribute.of(List.of(MethodParameterInfo.ofParameter(Optional.of("a"), 0))));
                }));
        Files.write(pkg.resolve("Natives.class"), bytes);
        assertEquals(List.of(), transform());
    }

    private List<String> transform() throws Exception {
        List<String> warnings = new ArrayList<>();
        TransformMojo mojo = new TransformMojo();
        mojo.setLog(new SystemStreamLog() {
            @Override
            public void warn(CharSequence content) {
                warnings.add(content.toString());
            }
        });
        Field field = TransformMojo.class.getDeclaredField("classesDirectory");
        field.setAccessible(true);
        field.set(mojo, dir.toFile());
        mojo.execute();
        return warnings;
    }
}
