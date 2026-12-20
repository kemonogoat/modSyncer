package net.minecraftforge.fml.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Solo para compilar: une la anotación de Forge 1.8-1.12 (modid...) y la de 1.13+ (value). No va en el jar. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Mod {
    String value() default "";
    String modid() default "";
    String name() default "";
    String version() default "";
    String acceptableRemoteVersions() default "";
}
