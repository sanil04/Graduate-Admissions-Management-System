package com.sysc4806.gradadmissions.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import com.sysc4806.gradadmissions.model.*;

@DataJpaTest
class ApplicationRepositoryTest {

	private static final LocalDateTime DECIDED = LocalDateTime.of(2026, 12, 1, 9, 0);

	@Autowired private TestEntityManager em;
	@Autowired private ApplicationRepository applications;

	@Test
	void markingTheDecisionEmailSentOnlySetsItsTimestamp() {
		AdmissionCycle cycle = em.persist(new AdmissionCycle("Fall 2027", LocalDate.of(2027, 1, 15), LocalDate.of(2027, 3, 1)));
		Applicant applicant = em.persist(new Applicant("Ada", "ada@example.com"));
		Application application = new Application(applicant, cycle,
				new PersonalInfo("Ada", "Lovelace", "ada@example.com", null, null));
		application.setStatus(ApplicationStatus.SCREENED_OUT);
		Long id = em.persistAndFlush(application).getId();
		em.clear();

		assertThat(applications.markDecisionNotified(id, DECIDED.plusMinutes(1))).isEqualTo(1);
		em.clear();

		Application saved = applications.findById(id).orElseThrow();
		assertThat(saved.getDecisionNotifiedAt()).isEqualTo(DECIDED.plusMinutes(1));
		assertThat(saved.getStatus()).isEqualTo(ApplicationStatus.SCREENED_OUT);
	}
}
