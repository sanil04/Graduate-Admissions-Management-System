package com.sysc4806.gradadmissions.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.util.HtmlUtils;

import com.sysc4806.gradadmissions.config.SecurityConfig;
import com.sysc4806.gradadmissions.model.AdmissionCycle;
import com.sysc4806.gradadmissions.model.Applicant;
import com.sysc4806.gradadmissions.model.Application;
import com.sysc4806.gradadmissions.model.Document;
import com.sysc4806.gradadmissions.model.DocumentType;
import com.sysc4806.gradadmissions.model.Evaluation;
import com.sysc4806.gradadmissions.model.PersonalInfo;
import com.sysc4806.gradadmissions.model.Professor;
import com.sysc4806.gradadmissions.model.ResearchField;
import com.sysc4806.gradadmissions.service.AdminApplicationService;
import com.sysc4806.gradadmissions.service.ApplicationService;
import com.sysc4806.gradadmissions.service.CurrentUserService;
import com.sysc4806.gradadmissions.service.DocumentService;
import com.sysc4806.gradadmissions.service.NotificationService;
import com.sysc4806.gradadmissions.service.ProfessorApplicationService;
import com.sysc4806.gradadmissions.service.ProfessorService;
import com.sysc4806.gradadmissions.service.RegistrationService;

@WebMvcTest({HomeController.class, LoginController.class, RegistrationController.class,
        ApplicationController.class,
        AdminController.class, ProfessorController.class, ProfessorApplicationController.class,
        AdminProfessorController.class, DocumentController.class})
@Import(SecurityConfig.class)
class HomeControllerTest {

    /** Each role and the section it may open. */
    private static final Map<String, String> SECTIONS =
            Map.of("APPLICANT", "applicant", "PROFESSOR", "professor", "ADMIN", "admin");

    @Autowired private MockMvc mockMvc;

    @MockitoBean private ApplicationService applicationService;
    @MockitoBean private AdminApplicationService adminApplicationService;
    @MockitoBean private ProfessorService professorService;
    @MockitoBean private ProfessorApplicationService professorApplicationService;
    @MockitoBean private CurrentUserService currentUserService;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private RegistrationService registrationService;
    @MockitoBean private DocumentService documentService;

    @BeforeEach
    void stubListsForLinkedPages() {
        Applicant applicant = new Applicant("Demo Applicant", "applicant@example.com");
        ReflectionTestUtils.setField(applicant, "id", 1L);
        when(currentUserService.currentApplicant()).thenReturn(applicant);
        when(currentUserService.currentUser()).thenReturn(Optional.of(applicant));
        Professor professor = new Professor("Alice Chen", "alice@carleton.ca");
        professor.setId(1L);
        when(currentUserService.currentProfessor()).thenReturn(professor);
        ResearchField field = new ResearchField("AI");
        ReflectionTestUtils.setField(field, "id", 2L);
        professor.getResearchFields().add(field);
        when(applicationService.researchFields()).thenReturn(List.of(field));
        when(applicationService.professorsForField(2L)).thenReturn(List.of(professor));
        when(professorService.researchFields()).thenReturn(List.of(field));
        when(professorService.findAll()).thenReturn(List.of(professor));
        when(professorService.findById(1L)).thenReturn(Optional.of(professor));

        AdmissionCycle cycle = new AdmissionCycle("Link check", LocalDate.now().plusDays(1),
                LocalDate.now().plusDays(2));
        Application application = new Application(applicant, cycle,
                new PersonalInfo("Demo", "Applicant", applicant.getEmail(), null, null));
        ReflectionTestUtils.setField(application, "id", 5L);
        application.setDesiredField(field);
        application.addPreferredProfessor(professor);
        application.submit(LocalDateTime.now());
        application.startReview();
        Evaluation evaluation = new Evaluation(application, professor, LocalDateTime.now());
        Document document = new Document(application, DocumentType.CV);
        ReflectionTestUtils.setField(document, "id", 7L);
        document.replace("cv.pdf", "%PDF-1.7".getBytes(StandardCharsets.US_ASCII), LocalDateTime.now());
        application.getDocuments().add(document);

        when(applicationService.findActiveCycleApplicationForApplicant(any())).thenReturn(Optional.of(application));
        when(applicationService.findApplication(5L)).thenReturn(Optional.of(application));
        when(adminApplicationService.submittedApplications(any(), any(), any(), any(), any()))
                .thenReturn(List.of(application));
        when(adminApplicationService.findSubmittedApplication(5L)).thenReturn(Optional.of(application));
        when(adminApplicationService.evaluationsFor(5L)).thenReturn(List.of(evaluation));
        when(adminApplicationService.allProfessors()).thenReturn(List.of(professor));
        when(adminApplicationService.researchFields()).thenReturn(List.of(field));
        when(professorApplicationService.assignedTo(1L)).thenReturn(List.of(evaluation));
        when(professorApplicationService.findAssigned(5L, 1L)).thenReturn(Optional.of(evaluation));
        when(documentService.ownedApplication(5L, applicant)).thenReturn(application);
        when(documentService.uploadedDocuments(5L, applicant)).thenReturn(List.of(document));
        when(documentService.download(eq(7L), any())).thenReturn(document);
    }

    private static RequestPostProcessor as(String role) {
        return user(role.toLowerCase() + "@example.com").roles(role);
    }

    @Test
    void anonymousHomePageAsksToLogInAndLinksToNoSection() throws Exception {
        mockMvc.perform(get("/").with(anonymous()))
                .andExpect(status().isOk())
                .andExpect(view().name("index"))
                .andExpect(content().string(containsString("href=\"/login\"")))
                .andExpect(content().string(not(containsString("href=\"/applicant\""))))
                .andExpect(content().string(not(containsString("href=\"/professor\""))))
                .andExpect(content().string(not(containsString("href=\"/admin\""))))
                .andExpect(content().string(not(containsString("Log out"))));
    }

    @Test
    void homePageLinksOnlyToTheSectionOfTheUsersRole() throws Exception {
        for (Map.Entry<String, String> entry : SECTIONS.entrySet()) {
            String html = mockMvc.perform(get("/").with(as(entry.getKey())))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            for (String section : SECTIONS.values()) {
                boolean linked = html.contains("href=\"/" + section + "\"");
                if (section.equals(entry.getValue()) != linked) {
                    throw new AssertionError(entry.getKey() + " home page link to /" + section + ": " + linked);
                }
            }
        }
    }

    @Test
    void navShowsWhoIsLoggedInAndALogoutButton() throws Exception {
        mockMvc.perform(get("/").with(as("PROFESSOR")))
                .andExpect(content().string(containsString("professor@example.com (Professor)")))
                .andExpect(content().string(matchesPattern("(?s).*<form[^>]*action=\"/logout\"[^>]*method=\"post\".*")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("Log out")))
                .andExpect(content().string(not(containsString("href=\"/login\""))));
    }

    @Test
    void homePageUsesSharedHeaderAndNav() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(content().string(containsString("class=\"site-header\"")))
                .andExpect(content().string(containsString("aria-label=\"Main navigation\"")))
                .andExpect(content().string(containsString("class=\"site-footer\"")));
    }

    @Test
    void sectionPagesRenderWithSharedLayoutAndActiveNav() throws Exception {
        for (Map.Entry<String, String> entry : SECTIONS.entrySet()) {
            String section = entry.getValue();
            mockMvc.perform(get("/" + section).with(as(entry.getKey())))
                    .andExpect(status().isOk())
                    .andExpect(view().name(section + "/index"))
                    .andExpect(content().string(containsString("class=\"site-header\"")))
                    .andExpect(content().string(matchesPattern(
                            "(?s).*<a[^>]*href=\"/" + section + "\"[^>]*class=\"active\".*|(?s).*<a[^>]*class=\"active\"[^>]*href=\"/" + section + "\".*")));
        }
    }

    @Test
    void pagesOnlyLinkToPagesThatExist() throws Exception {
        assertThat(checkLinks(anonymous(), List.of("/"))).contains("/login", "/register");
        assertThat(checkLinks(as("APPLICANT"), List.of("/", "/apply", "/apply/confirmation/5")))
                .contains("/applicant", "/apply", "/apply/5/documents", "/documents/7");
        assertThat(checkLinks(as("PROFESSOR"), List.of("/")))
                .contains("/professor/profiles", "/professor/1", "/professor/1/edit",
                        "/professor/applications", "/professor/applications/5", "/documents/7");
        assertThat(checkLinks(as("ADMIN"), List.of("/")))
                .contains("/admin/applications", "/admin/applications/5", "/admin/professors/new", "/documents/7");
    }

    private Set<String> checkLinks(RequestPostProcessor who, List<String> pages) throws Exception {
        Set<String> visited = new LinkedHashSet<>();
        var pending = new ArrayDeque<>(pages);
        while (!pending.isEmpty()) {
            String page = pending.remove();
            if (!visited.add(page)) continue;
            var response = mockMvc.perform(get(page).with(who)).andExpect(status().isOk())
                    .andReturn().getResponse();
            if (page.startsWith("/documents/")) {
                assertThat(response.getContentType()).isEqualTo("application/pdf");
                assertThat(response.getHeader("Content-Disposition")).startsWith("attachment;");
                continue;
            }
            String html = response.getContentAsString();
            assertThat(html).as("Layout of %s", page).contains("class=\"site-header\"",
                    "class=\"site-footer\"", "<h1");
            Matcher m = Pattern.compile("href=\"(/[^\"]*)\"").matcher(html);
            while (m.find()) {
                String link = m.group(1);
                if (link.startsWith("/css/")) continue;
                pending.add(HtmlUtils.htmlUnescape(link));
            }
        }
        return visited;
    }
}
