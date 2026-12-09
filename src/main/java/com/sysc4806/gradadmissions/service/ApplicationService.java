package com.sysc4806.gradadmissions.service;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sysc4806.gradadmissions.model.AdmissionCycle;
import com.sysc4806.gradadmissions.model.Applicant;
import com.sysc4806.gradadmissions.model.Application;
import com.sysc4806.gradadmissions.model.ApplicationStatus;
import com.sysc4806.gradadmissions.model.PersonalInfo;
import com.sysc4806.gradadmissions.model.Professor;
import com.sysc4806.gradadmissions.model.ResearchField;
import com.sysc4806.gradadmissions.repository.AdmissionCycleRepository;
import com.sysc4806.gradadmissions.repository.ApplicationRepository;
import com.sysc4806.gradadmissions.repository.ProfessorRepository;
import com.sysc4806.gradadmissions.repository.ResearchFieldRepository;

/**
 * Applicant-facing use cases. Rule violations are reported as
 * {@link IllegalArgumentException} (bad input) or {@link IllegalStateException}
 * (a rule of the domain model, e.g. deadline passed); the message is safe to show to the user.
 */
@Service
public class ApplicationService {

    private final ApplicationRepository applications;
    private final AdmissionCycleRepository cycles;
    private final ResearchFieldRepository fields;
    private final ProfessorRepository professors;

    public ApplicationService(ApplicationRepository applications, AdmissionCycleRepository cycles,
                              ResearchFieldRepository fields, ProfessorRepository professors) {
        this.applications = applications;
        this.cycles = cycles;
        this.fields = fields;
        this.professors = professors;
    }

    @Transactional(readOnly = true)
    public List<ResearchField> researchFields() {
        return fields.findAll(Sort.by("name"));
    }

    @Transactional(readOnly = true)
    public List<Professor> professorsForField(Long fieldId) {
        return professors.findByResearchFieldsIdOrderByNameAsc(fieldId);
    }

    @Transactional(readOnly = true)
    public Optional<Application> findApplication(Long id) {
        return applications.findById(id);
    }

    /** The active admission cycle, if any; /apply shows its application deadline. */
    @Transactional(readOnly = true)
    public Optional<AdmissionCycle> activeCycle() {
        return cycles.findByActiveTrue();
    }

    /**
     * Saves a draft application for the active cycle; field and professors are optional. Like
     * submitting, it is rejected once the application deadline has passed at {@code now}.
     */
    @Transactional
    public Application saveDraft(Applicant applicant, PersonalInfo personalInfo, Long fieldId,
                                 List<Long> professorIds, LocalDateTime now) {
        AdmissionCycle cycle = requireActiveCycle();
        Application application = editableDraft(applicant, cycle, personalInfo);
        cycle.requireApplicationOpen(now.toLocalDate());
        ResearchField field = null;
        if (fieldId != null) {
            field = researchField(fieldId);
        } else if (professorIds != null && !professorIds.isEmpty()) {
            throw new IllegalArgumentException("Choose a research field before selecting professors");
        }
        choose(application, field, professorIds);
        return applications.save(application);
    }

    /**
     * Creates the application in the active cycle (or completes the draft) and submits it at
     * {@code now}; {@link Application#submit} rejects it once the application deadline has passed.
     */
    @Transactional
    public Application submit(Applicant applicant, PersonalInfo personalInfo, Long fieldId,
                              List<Long> professorIds, LocalDateTime now) {
        AdmissionCycle cycle = requireActiveCycle();
        ResearchField field = researchField(fieldId);
        Application application = editableDraft(applicant, cycle, personalInfo);
        choose(application, field, professorIds);
        application.submit(now);
        return applications.save(application);
    }

    private AdmissionCycle requireActiveCycle() {
        return activeCycle()
                .orElseThrow(() -> new IllegalStateException("Applications are not open right now"));
    }

    private ResearchField researchField(Long fieldId) {
        return fields.findById(fieldId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown research field"));
    }

    /**
     * The applicant's draft in {@code cycle} (a new one if they have none) with the form's personal
     * info. An application that was already submitted can't be changed.
     */
    private Application editableDraft(Applicant applicant, AdmissionCycle cycle, PersonalInfo personalInfo) {
        Application application = applications.findByApplicantIdAndCycleId(applicant.getId(), cycle.getId())
                .orElseGet(() -> new Application(applicant, cycle, personalInfo));
        if (application.getId() != null && application.getStatus() != ApplicationStatus.DRAFT) {
            throw new IllegalStateException("You already submitted an application for this admission cycle");
        }
        // The contact email is always the account's, whatever the form sent.
        personalInfo.setEmail(applicant.getEmail());
        application.setPersonalInfo(personalInfo);
        return application;
    }

    /**
     * Replaces the application's field and preferred professors. Each professor must work in the
     * field; with no field, no professors are kept.
     */
    private void choose(Application application, ResearchField field, List<Long> professorIds) {
        application.setDesiredField(field);
        for (Professor previous : List.copyOf(application.getPreferredProfessors())) {
            application.removePreferredProfessor(previous);
        }
        if (field == null || professorIds == null) {
            return;
        }
        for (Long professorId : new LinkedHashSet<>(professorIds)) {
            Professor professor = professors.findById(professorId)
                    .orElseThrow(() -> new IllegalArgumentException("Unknown professor"));
            if (!professor.getResearchFields().contains(field)) {
                throw new IllegalArgumentException(professor.getName() + " does not work in " + field.getName());
            }
            application.addPreferredProfessor(professor);
        }
    }

    /** The applicant's application in the active cycle, if any. */
    @Transactional(readOnly = true)
    public Optional<Application> findActiveCycleApplicationForApplicant(Applicant applicant) {
        return cycles.findByActiveTrue()
                .flatMap(cycle -> applications.findByApplicantIdAndCycleId(applicant.getId(), cycle.getId()));
    }
}
