package com.sysc4806.gradadmissions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockPart;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.sysc4806.gradadmissions.config.DataSeeder;
import com.sysc4806.gradadmissions.model.ApplicationStatus;
import com.sysc4806.gradadmissions.model.DocumentType;
import com.sysc4806.gradadmissions.model.Recommendation;
import com.sysc4806.gradadmissions.repository.AdmissionCycleRepository;
import com.sysc4806.gradadmissions.repository.ApplicationRepository;
import com.sysc4806.gradadmissions.repository.DocumentRepository;
import com.sysc4806.gradadmissions.repository.EvaluationRepository;
import com.sysc4806.gradadmissions.repository.ResearchFieldRepository;
import com.sysc4806.gradadmissions.repository.UserRepository;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:full-admissions-flow;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE")
@AutoConfigureMockMvc
class FullAdmissionsFlowE2ETest {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private ResearchFieldRepository fields;
    @Autowired private AdmissionCycleRepository cycles;
    @Autowired private ApplicationRepository applications;
    @Autowired private EvaluationRepository evaluations;
    @Autowired private DocumentRepository documents;
    @MockitoBean private MailSender mailSender;

    @Test
    void aNewApplicantRegistersUploadsAppliesAndReceivesTheAdmissionDecision() throws Exception {
        var cycle = cycles.findByActiveTrue().orElseThrow();
        cycle.setApplicationDeadline(LocalDate.now().plusDays(1));
        cycle.setEvaluationDeadline(LocalDate.now().plusDays(2));
        cycles.saveAndFlush(cycle);
        String email = "admissions-flow-" + UUID.randomUUID() + "@example.com";
        String password = "Admissions-test-123";
        String professorEmail = "achen@gradadmissions.local";
        Long professorId = users.findByEmail(professorEmail).orElseThrow().getId();
        Long fieldId = fields.findByName("AI").orElseThrow().getId();

        mvc.perform(post("/register").with(csrf())
                        .param("firstName", "Casey").param("lastName", "Demo").param("email", email)
                        .param("password", password).param("confirmPassword", password))
                .andExpect(redirectedUrl("/login?registered"));
        MockHttpSession applicant = logIn(email, password);
        mvc.perform(get("/applicant").session(applicant))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You have not applied")));

        mvc.perform(post("/apply/draft").session(applicant).with(csrf())
                        .param("personalInfo.firstName", "Casey").param("personalInfo.lastName", "Demo")
                        .param("desiredFieldId", fieldId.toString()).param("professorIds", professorId.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Draft saved")));
        var owner = users.findByEmail(email).orElseThrow();
        var application = applications.findByApplicantIdAndCycleId(owner.getId(), cycle.getId()).orElseThrow();
        Long id = application.getId();
        byte[] pdf = "%PDF-1.7\nDemo CV\n%%EOF".getBytes(StandardCharsets.US_ASCII);
        // MultipartFilter reads servlet Parts; this in-memory part has no temporary file to delete.
        MockPart pdfPart = new MockPart("file", "demo-cv.pdf", pdf) {
            @Override public void delete() { }
        };
        pdfPart.getHeaders().setContentType(MediaType.APPLICATION_PDF);
        mvc.perform(multipart("/apply/" + id + "/documents").part(pdfPart)
                        .param("type", DocumentType.CV.name()).session(applicant).with(csrf()))
                .andExpect(redirectedUrl("/apply/" + id + "/documents"));
        var document = documents.findByApplicationIdAndType(id, DocumentType.CV).orElseThrow();
        mvc.perform(post("/apply").session(applicant).with(csrf())
                        .param("personalInfo.firstName", "Casey").param("personalInfo.lastName", "Demo")
                        .param("desiredFieldId", fieldId.toString()).param("professorIds", professorId.toString()))
                .andExpect(redirectedUrl("/apply/confirmation/" + id));

        MockHttpSession admin = logIn(DataSeeder.ADMIN_EMAIL, DataSeeder.ADMIN_PASSWORD);
        mvc.perform(get("/admin/applications").session(admin)
                        .param("fieldId", fieldId.toString()).param("status", "SUBMITTED"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Casey Demo")));
        mvc.perform(post("/admin/applications/" + id + "/route").session(admin).with(csrf())
                        .param("professorIds", professorId.toString()))
                .andExpect(redirectedUrl("/admin/applications/" + id))
                .andExpect(flash().attribute("message", containsString("Emails: 1 sent, 0 failed, 0 skipped.")));

        MockHttpSession professor = logIn(professorEmail, DataSeeder.PROFESSOR_PASSWORD);
        mvc.perform(get("/professor/applications/" + id).session(professor))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("demo-cv.pdf")));
        mvc.perform(get("/documents/" + document.getId()).session(professor))
                .andExpect(status().isOk()).andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes(pdf));
        String assessment = "Strong candidate with relevant research experience.";
        mvc.perform(post("/professor/applications/" + id + "/assessment").session(professor).with(csrf())
                        .param("recommendation", Recommendation.RECOMMEND_WITH_FUNDING.name())
                        .param("comments", assessment))
                .andExpect(redirectedUrl("/professor/applications/" + id));
        mvc.perform(get("/admin/applications/" + id).session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(assessment)))
                .andExpect(content().string(containsString(Recommendation.RECOMMEND_WITH_FUNDING.getLabel())));
        mvc.perform(post("/admin/applications/" + id + "/decision").session(admin).with(csrf())
                        .param("decision", ApplicationStatus.ADMITTED.name()))
                .andExpect(redirectedUrl("/admin/applications/" + id))
                .andExpect(flash().attribute("message", containsString("Emails: 1 sent, 0 failed, 0 skipped.")));

        var decided = applications.findById(id).orElseThrow();
        assertThat(decided.getStatus()).isEqualTo(ApplicationStatus.ADMITTED);
        assertThat(decided.getDecidedAt()).isNotNull();
        assertThat(decided.getDecisionNotifiedAt()).isNotNull();
        assertThat(evaluations.findByApplicationIdOrderByAssignedAtAsc(id)).singleElement()
                .satisfies(review -> {
                    assertThat(review.isSubmitted()).isTrue();
                    assertThat(review.getNotifiedAt()).isNotNull();
                });
        mvc.perform(get("/applicant").session(applicant))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<span class=\"status\">Admitted</span>")))
                .andExpect(content().string(containsString("demo-cv.pdf")))
                .andExpect(content().string(not(containsString(assessment))))
                .andExpect(content().string(not(containsString("Continue application"))));

        var sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(sent.capture());
        assertThat(sent.getAllValues().get(0).getTo()).containsExactly(professorEmail);
        SimpleMailMessage decisionEmail = sent.getAllValues().get(1);
        assertThat(decisionEmail.getTo()).containsExactly(email);
        assertThat(decisionEmail.getSubject()).contains("accepted");
        assertThat(decisionEmail.getText()).contains("Casey", "/applicant").doesNotContain(assessment);
    }

    private MockHttpSession logIn(String email, String password) throws Exception {
        return (MockHttpSession) mvc.perform(formLogin("/login").userParameter("email").user(email).password(password))
                .andExpect(authenticated()).andExpect(status().is3xxRedirection())
                .andReturn().getRequest().getSession(false);
    }
}
