package com.sysc4806.gradadmissions.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.LockModeType;

import com.sysc4806.gradadmissions.model.Application;
import com.sysc4806.gradadmissions.model.ApplicationStatus;

public interface ApplicationRepository extends JpaRepository<Application, Long>, JpaSpecificationExecutor<Application> {

	List<Application> findByStatusOrderBySubmittedAtAsc(ApplicationStatus status);

	/** Applicant status page: field, preferred professors and documents in one query. */
	@EntityGraph(attributePaths = {"desiredField", "preferredProfessors", "documents"})
	Optional<Application> findByApplicantIdAndCycleId(Long applicantId, Long cycleId);


	/**
	 * Every application not in {@code status}, newest submission first. The entity graph fetches
	 * the field and preferred professors in the same query, avoiding one extra query per row (N+1).
	 */
	@EntityGraph(attributePaths = {"desiredField", "preferredProfessors"})
	List<Application> findByStatusNotOrderBySubmittedAtDesc(ApplicationStatus status);

	@EntityGraph(attributePaths = {"desiredField", "preferredProfessors"})
	@Override
	List<Application> findAll(Specification<Application> specification, Sort sort);

	/** Sets only {@code decisionNotifiedAt}, so it can't overwrite anything changed meanwhile. */
	@Transactional
	@Modifying
	@Query("update Application a set a.decisionNotifiedAt = :notifiedAt where a.id = :id")
	int markDecisionNotified(@Param("id") Long id, @Param("notifiedAt") LocalDateTime notifiedAt);

	/**
	 * The application with its row locked until the transaction ends, so admin changes to one
	 * application (routing, screening, deciding) run one at a time and each sees the last one's result.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<Application> findWithLockById(Long id);
}
