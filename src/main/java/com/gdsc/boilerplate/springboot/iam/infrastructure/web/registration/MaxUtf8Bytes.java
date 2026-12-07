package com.gdsc.boilerplate.springboot.iam.infrastructure.web.registration;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

@Constraint(validatedBy = MaxUtf8Bytes.Validator.class)
@Target({
    ElementType.FIELD,
    ElementType.PARAMETER,
    ElementType.RECORD_COMPONENT,
})
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxUtf8Bytes {

    String message() default "{password_max_utf8_bytes}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    int value();

    final class Validator
        implements ConstraintValidator<MaxUtf8Bytes, CharSequence> {

        private int max;

        @Override
        public void initialize(MaxUtf8Bytes constraint) {
            max = constraint.value();
        }

        @Override
        public boolean isValid(
            CharSequence value,
            ConstraintValidatorContext context
        ) {
            return (
                value == null ||
                value.toString().getBytes(StandardCharsets.UTF_8).length <= max
            );
        }
    }
}
