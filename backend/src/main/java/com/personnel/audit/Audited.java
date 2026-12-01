package com.personnel.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标记需要写 audit_log 的服务方法。由 AuditAspect 统一落库。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {

    /** 动作，大写（CREATE/UPDATE/DELETE/RESTORE/EXPORT/UPDATE_ROLE）。 */
    String action();

    /** 对象类型，默认 EMPLOYEE。 */
    String targetType() default "EMPLOYEE";

    /** 返回值在 detail 中作为 before / after / ignore。 */
    String resultRole() default "after";

    /** 是否记录方法入参（脱敏后）。 */
    boolean includeArgs() default true;
}
