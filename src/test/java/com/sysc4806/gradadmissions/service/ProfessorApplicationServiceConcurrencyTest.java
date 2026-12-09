package com.sysc4806.gradadmissions.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import com.sysc4806.gradadmissions.model.*;
import com.sysc4806.gradadmissions.repository.EvaluationRepository;

/**
 * Two requests both read the evaluation as unsubmitted; the first one saves, so the second one's
 * save finds a newer {@code @Version}. The service must report that as "already submitted" (#60).
 */
class ProfessorApplicationServiceConcurrencyTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 20, 9, 0);

	@Test
	void aConcurrentSubmitIsReportedAsAlreadySubmitted() {
		AdmissionCycle cycle = new AdmissionCycle("Fall 2027", LocalDate.of(2027, 1, 15), LocalDate.of(2027, 3, 1));
		Application application = new Application(new Applicant("Ada Doe", "ada@example.com"), cycle,
				new PersonalInfo("Ada", "Doe", "ada@example.com", null, null));
		Evaluation unsubmitted = new Evaluation(application, new Professor("Alice Chen", "alice@carleton.ca"), NOW);

		EvaluationRepository evaluations = mock(EvaluationRepository.class);
		when(evaluations.findByApplicationIdAndProfessorId(5L, 7L)).thenReturn(Optional.of(unsubmitted));
		ObjectOptimisticLockingFailureException staleVersion =
				new ObjectOptimisticLockingFailureException(Evaluation.class, 1L);
		when(evaluations.saveAndFlush(any())).thenThrow(staleVersion);
		ProfessorApplicationService service = new ProfessorApplicationService(evaluations);

		assertThatThrownBy(() -> service.submitAssessment(5L, 7L, Recommendation.RECOMMEND_WITH_FUNDING, "Strong", NOW))
				.isInstanceOf(IllegalStateException.class)
				.hasMessage("This assessment has already been submitted")
				.hasCause(staleVersion);
	}
}
