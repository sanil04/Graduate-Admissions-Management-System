package com.sysc4806.gradadmissions.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.sysc4806.gradadmissions.model.Applicant;
import com.sysc4806.gradadmissions.service.ApplicationService;
import com.sysc4806.gradadmissions.service.CurrentUserService;

/**
 * Serves the landing page and the landing page of each role section.
 * Feature pages (forms, lists, ...) belong to their own controllers and are
 * linked from the section pages once they are built.
 */
@Controller
public class HomeController {

    private final CurrentUserService currentUsers;
    private final ApplicationService applications;

    public HomeController(CurrentUserService currentUsers, ApplicationService applications) {
        this.currentUsers = currentUsers;
        this.applications = applications;
    }

    @GetMapping("/")
    public String home() {
        return "index";
    }

    /** The applicant's status page: their active-cycle application, if any. */
    @GetMapping("/applicant")
    public String applicant(Model model) {
        Applicant me = currentUsers.currentApplicant();
        model.addAttribute("app", applications.findActiveCycleApplicationForApplicant(me).orElse(null));
        return "applicant/index";
    }

    @GetMapping("/professor")
    public String professor() {
        return "professor/index";
    }

    @GetMapping("/admin")
    public String admin() {
        return "admin/index";
    }
}
