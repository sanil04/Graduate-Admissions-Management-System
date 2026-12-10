package com.sysc4806.gradadmissions.web;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.sysc4806.gradadmissions.model.Application;
import com.sysc4806.gradadmissions.model.ApplicationStatus;
import com.sysc4806.gradadmissions.model.Evaluation;
import com.sysc4806.gradadmissions.model.Professor;
import com.sysc4806.gradadmissions.model.Recommendation;
import com.sysc4806.gradadmissions.service.AdminApplicationService;
import com.sysc4806.gradadmissions.service.NotificationService;

/** The admin's view of submitted applications: list, detail, routing, screening out and the final decision. */
@Controller
@RequestMapping("/admin/applications")
public class AdminController {

    private final AdminApplicationService service;
    private final NotificationService notifications;

    public AdminController(AdminApplicationService service, NotificationService notifications) {
        this.service = service;
        this.notifications = notifications;
    }

    @GetMapping
    public String list(@RequestParam(required = false) Long fieldId,
                       @RequestParam(required = false) Long professorId,
                       @RequestParam(required = false) ApplicationStatus status,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate submittedFrom,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate submittedTo, Model model) {
        model.addAttribute("applications", filtered(fieldId, professorId, status, submittedFrom, submittedTo));
        model.addAttribute("fields", service.researchFields());
        model.addAttribute("professors", service.allProfessors());
        model.addAttribute("statuses", Arrays.stream(ApplicationStatus.values())
                .filter(value -> value != ApplicationStatus.DRAFT).toList());
        model.addAttribute("fieldId", fieldId);
        model.addAttribute("professorId", professorId);
        model.addAttribute("status", status);
        model.addAttribute("submittedFrom", submittedFrom);
        model.addAttribute("submittedTo", submittedTo);
        model.addAttribute("notificationStatus", notifications.status());
        return "admin/applications";
    }

    /** The list with the same filters, as a CSV download. */
    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<String> export(@RequestParam(required = false) Long fieldId,
                                         @RequestParam(required = false) Long professorId,
                                         @RequestParam(required = false) ApplicationStatus status,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate submittedFrom,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate submittedTo) {
        String csv = ApplicationCsv.write(filtered(fieldId, professorId, status, submittedFrom, submittedTo));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("applications-" + LocalDate.now() + ".csv").build().toString())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv);
    }

    private List<Application> filtered(Long fieldId, Long professorId, ApplicationStatus status,
                                       LocalDate submittedFrom, LocalDate submittedTo) {
        try {
            return service.submittedApplications(fieldId, professorId, status, submittedFrom, submittedTo);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        Application application = service.findSubmittedApplication(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        List<Evaluation> evaluations = service.evaluationsFor(id);
        Set<Long> routedIds = evaluations.stream()
                .map(evaluation -> evaluation.getProfessor().getId())
                .collect(Collectors.toSet());
        Set<Long> preferredIds = application.getPreferredProfessors().stream()
                .map(Professor::getId)
                .collect(Collectors.toSet());

        model.addAttribute("app", application);
        model.addAttribute("evaluations", evaluations);
        // Professors it can still be routed to; the applicant's preferred ones are pre-selected.
        model.addAttribute("routableProfessors", service.allProfessors().stream()
                .filter(professor -> !routedIds.contains(professor.getId()))
                .toList());
        model.addAttribute("preferredIds", preferredIds);
        Map<Recommendation, Long> counts = new EnumMap<>(Recommendation.class);
        for (Recommendation recommendation : Recommendation.values()) counts.put(recommendation, 0L);
        evaluations.stream().filter(Evaluation::isSubmitted)
                .forEach(evaluation -> counts.merge(evaluation.getRecommendation(), 1L, Long::sum));
        model.addAttribute("recommendationCounts", counts);
        model.addAttribute("pendingCount", evaluations.stream().filter(evaluation -> !evaluation.isSubmitted()).count());
        return "admin/application";
    }

    @PostMapping("/{id}/route")
    public String route(@PathVariable Long id,
                        @RequestParam(name = "professorIds", required = false) List<Long> professorIds,
                        RedirectAttributes redirect) {
        List<Evaluation> created;
        try {
            created = service.route(id, professorIds, LocalDateTime.now());
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/applications/" + id;
        }
        NotificationService.Result emails = notifications.notifyRouted(created, LocalDateTime.now());
        redirect.addFlashAttribute("message", "Routed to " + created.stream()
                .map(evaluation -> evaluation.getProfessor().getName())
                .collect(Collectors.joining(", ")) + ". " + describe(emails));
        return "redirect:/admin/applications/" + id;
    }

    private static String describe(NotificationService.Result emails) {
        return emails.mailConfigured()
                ? "Emails: %d sent, %d failed, %d skipped.".formatted(emails.sent(), emails.failed(), emails.skipped())
                : "No mail server is configured, so no email was sent.";
    }

    @PostMapping("/{id}/screen-out")
    public String screenOut(@PathVariable Long id, RedirectAttributes redirect) {
        Application application;
        try {
            application = service.screenOut(id);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/applications/" + id;
        }
        // The decision is saved before the applicant is emailed, so a failed email never undoes it.
        NotificationService.Result email = notifications.notifyDecision(application, LocalDateTime.now());
        redirect.addFlashAttribute("message", "The application was screened out. " + describe(email));
        return "redirect:/admin/applications/" + id;
    }

    @PostMapping("/{id}/decision")
    public String decide(@PathVariable Long id, @RequestParam ApplicationStatus decision, RedirectAttributes redirect) {
        Application application;
        try {
            application = service.decide(id, decision, LocalDateTime.now());
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/applications/" + id;
        }
        NotificationService.Result email = notifications.notifyDecision(application, LocalDateTime.now());
        redirect.addFlashAttribute("message",
                "The application was " + decision.name().toLowerCase() + ". " + describe(email));
        return "redirect:/admin/applications/" + id;
    }
}
