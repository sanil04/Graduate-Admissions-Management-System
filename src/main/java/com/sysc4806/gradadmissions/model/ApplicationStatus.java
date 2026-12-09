package com.sysc4806.gradadmissions.model;

/** DRAFT -> SUBMITTED -> SCREENED_OUT, or UNDER_REVIEW -> ADMITTED / REJECTED. */
public enum ApplicationStatus {
	DRAFT("Draft"),
	SUBMITTED("Submitted"),
	SCREENED_OUT("Screened out"),
	UNDER_REVIEW("Under review"),
	ADMITTED("Admitted"),
	REJECTED("Rejected");

	private final String label;

	ApplicationStatus(String label) {
		this.label = label;
	}

	/** Plain-language text for applicant-facing pages. */
	public String getLabel() {
		return label;
	}
}
