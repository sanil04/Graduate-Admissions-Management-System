package com.sysc4806.gradadmissions.web.dto;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * The string is at most {@link #value()} bytes in UTF-8. {@code @Size} counts characters, but BCrypt
 * limits passwords to 72 bytes and rejects longer ones, and an accented letter or emoji takes 2-4 bytes.
 * Null is valid; combine with {@code @NotNull} or {@code @NotBlank} when the value is required.
 */
@Documented
@Constraint(validatedBy = MaxUtf8Bytes.Validator.class)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxUtf8Bytes {

	/** BCrypt only uses, and Spring Security only accepts, the first 72 bytes of a password. */
	int BCRYPT_MAX_BYTES = 72;

	int value();

	String message() default "Password is too long (at most 72 bytes; accented letters and emoji count as more than one)";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

	class Validator implements ConstraintValidator<MaxUtf8Bytes, String> {

		private int max;

		@Override
		public void initialize(MaxUtf8Bytes annotation) {
			max = annotation.value();
		}

		@Override
		public boolean isValid(String value, ConstraintValidatorContext context) {
			return value == null || value.getBytes(StandardCharsets.UTF_8).length <= max;
		}
	}
}
