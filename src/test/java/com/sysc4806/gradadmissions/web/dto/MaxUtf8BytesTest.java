package com.sysc4806.gradadmissions.web.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

/** BCrypt's 72-byte password limit counted in UTF-8 bytes, not characters (#66). */
class MaxUtf8BytesTest {

	private static ValidatorFactory factory;
	private static Validator validator;

	@BeforeAll
	static void setUp() {
		factory = Validation.buildDefaultValidatorFactory();
		validator = factory.getValidator();
	}

	@AfterAll
	static void tearDown() {
		factory.close();
	}

	private boolean passwordIsValid(String password) {
		RegistrationFormDto form = new RegistrationFormDto();
		form.setPassword(password);
		return validator.validateProperty(form, "password").isEmpty();
	}

	@Test
	void seventyTwoAsciiCharactersAreAccepted() {
		assertThat(passwordIsValid("a".repeat(72))).isTrue();
		assertThat(passwordIsValid("a".repeat(73))).isFalse();
	}

	@Test
	void accentedLettersCountAsTwoBytes() {
		assertThat(passwordIsValid("é".repeat(36))).isTrue();   // 72 bytes
		assertThat(passwordIsValid("é".repeat(37))).isFalse();  // 37 characters, but 74 bytes
	}

	@Test
	void emojiCountAsFourBytes() {
		assertThat(passwordIsValid("😀".repeat(18))).isTrue();  // 72 bytes
		assertThat(passwordIsValid("😀".repeat(19))).isFalse(); // 76 bytes
	}

	@Test
	void theMinimumLengthStillCountsCharacters() {
		assertThat(passwordIsValid("short")).isFalse();
		assertThat(passwordIsValid("éééééééé")).isTrue();
	}

	@Test
	void theAdminsTemporaryPasswordHasTheSameLimit() {
		AdminProfessorFormDto form = new AdminProfessorFormDto();
		form.setTemporaryPassword("é".repeat(37));

		assertThat(validator.validateProperty(form, "temporaryPassword")).isNotEmpty();
	}
}
