package com.sysc4806.gradadmissions.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import com.sysc4806.gradadmissions.config.SecurityConfig;
import com.sysc4806.gradadmissions.model.AdmissionCycle;
import com.sysc4806.gradadmissions.model.Applicant;
import com.sysc4806.gradadmissions.model.Application;
import com.sysc4806.gradadmissions.model.ApplicationStatus;
import com.sysc4806.gradadmissions.model.PersonalInfo;
import com.sysc4806.gradadmissions.model.Professor;
import com.sysc4806.gradadmissions.model.Recommendation;
import com.sysc4806.gradadmissions.model.ResearchField;
import com.sysc4806.gradadmissions.service.ApplicationService;
import com.sysc4806.gradadmissions.service.CurrentUserService;

@WebMvcTest(HomeController.class)
@Import(SecurityConfig.class)
@WithMockUser(roles = "APPLICANT")
class ApplicantStatusControllerTest {

	private static final LocalDateTime SUBMITTED_AT = LocalDateTime.of(2026, 11, 7, 12, 0);

	@Autowired private MockMvc mockMvc;
	@MockitoBean private ApplicationService applications;
	@MockitoBean private CurrentUserService currentUsers;

	private Applicant ada;

	@BeforeEach
	void setUp() {
		ada = new Applicant("Ada Lovelace", "ada@example.com");
		ReflectionTestUtils.setField(ada, "id", 1L);
		when(currentUsers.currentApplicant()).thenReturn(ada);
	}

	private Application applicationWith(ApplicationStatus status) {
		AdmissionCycle cycle = new AdmissionCycle("Fall 2027", LocalDate.of(2027, 1, 15), LocalDate.of(2027, 3, 1));
		Application app = new Application(ada, cycle,
				new PersonalInfo("Ada", "Lovelace", "ada@example.com", null, "Canada"));
		ReflectionTestUtils.setField(app, "id", 5L);
		app.setDesiredField(new ResearchField("AI"));
		Professor alice = new Professor("Alice Chen", "achen@gradadmissions.local");
		alice.setId(7L);
		app.addPreferredProfessor(alice);
		app.setStatus(status);
		if (status != ApplicationStatus.DRAFT) {
			ReflectionTestUtils.setField(app, "submittedAt", SUBMITTED_AT);
		}
		return app;
	}

	@Test
	void noApplicationShowsALinkToStartApplying() throws Exception {
		when(applications.findActiveCycleApplicationForApplicant(ada)).thenReturn(Optional.empty());

		mockMvc.perform(get("/applicant"))
				.andExpect(status().isOk())
				.andExpect(view().name("applicant/index"))
				.andExpect(content().string(containsString("have not applied")))
				.andExpect(content().string(containsString("href=\"/apply\"")))
				.andExpect(content().string(not(containsString("View confirmation"))));

		verify(applications).findActiveCycleApplicationForApplicant(ada);
	}

	static Stream<Arguments> statusesAndLabels() {
		return Stream.of(
				Arguments.of(ApplicationStatus.DRAFT, "Draft"),
				Arguments.of(ApplicationStatus.SUBMITTED, "Submitted"),
				Arguments.of(ApplicationStatus.UNDER_REVIEW, "Under review"),
				Arguments.of(ApplicationStatus.SCREENED_OUT, "Screened out"),
				Arguments.of(ApplicationStatus.ADMITTED, "Admitted"),
				Arguments.of(ApplicationStatus.REJECTED, "Rejected"));
	}

	@ParameterizedTest
	@MethodSource("statusesAndLabels")
	void eachStatusIsShownInPlainWords(ApplicationStatus status, String label) throws Exception {
		when(applications.findActiveCycleApplicationForApplicant(ada))
				.thenReturn(Optional.of(applicationWith(status)));

		mockMvc.perform(get("/applicant"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(label)))
				.andExpect(content().string(containsString("AI")))
				.andExpect(content().string(containsString("Alice Chen")))
				.andExpect(content().string(not(containsString(Recommendation.RECOMMEND_WITH_FUNDING.getLabel()))));
	}

	@Test
	void aDraftShowsContinueAndUploadLinksButNotConfirmation() throws Exception {
		when(applications.findActiveCycleApplicationForApplicant(ada))
				.thenReturn(Optional.of(applicationWith(ApplicationStatus.DRAFT)));

		mockMvc.perform(get("/applicant"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Continue application")))
				.andExpect(content().string(containsString("href=\"/apply\"")))
				.andExpect(content().string(containsString("Upload documents")))
				.andExpect(content().string(containsString("href=\"/apply/5/documents\"")))
				.andExpect(content().string(not(containsString("View confirmation"))))
				.andExpect(content().string(not(containsString("/apply/confirmation/"))));
	}

	@Test
	void aSubmittedApplicationShowsConfirmationAndDocumentsButNotContinue() throws Exception {
		when(applications.findActiveCycleApplicationForApplicant(ada))
				.thenReturn(Optional.of(applicationWith(ApplicationStatus.SUBMITTED)));

		mockMvc.perform(get("/applicant"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("View confirmation")))
				.andExpect(content().string(containsString("href=\"/apply/confirmation/5\"")))
				.andExpect(content().string(containsString("View documents")))
				.andExpect(content().string(containsString("href=\"/apply/5/documents\"")))
				.andExpect(content().string(containsString("2026-11-07 12:00")))
				.andExpect(content().string(not(containsString("Continue application"))));
	}

	@Test
	void anotherApplicantsApplicationIsNeverRequested() throws Exception {
		Applicant other = new Applicant("Grace Hopper", "grace@example.com");
		ReflectionTestUtils.setField(other, "id", 99L);
		when(applications.findActiveCycleApplicationForApplicant(ada)).thenReturn(Optional.empty());

		mockMvc.perform(get("/applicant")).andExpect(status().isOk());

		verify(applications).findActiveCycleApplicationForApplicant(ada);
		verify(applications, org.mockito.Mockito.never()).findActiveCycleApplicationForApplicant(other);
	}
}
