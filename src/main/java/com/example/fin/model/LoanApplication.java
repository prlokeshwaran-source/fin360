package com.example.fin.model;

import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("loan_applications")
public class LoanApplication {
	public enum Status { PENDING, APPROVED, REJECTED }
	@Id private String id;
	@Version private Long version;
	@Indexed private String applicantId;
	@Indexed private String applicantEmail;
	private String applicantName;
	private BigDecimal principal;
	private BigDecimal annualInterestRate;
	private int termMonths;
	private String purpose;
	private Status status=Status.PENDING;
	private String reviewedBy;
	private String reviewReason;
	private Instant appliedAt=Instant.now();
	private Instant reviewedAt;
	protected LoanApplication() {}
	public LoanApplication(User applicant, BigDecimal principal, BigDecimal annualInterestRate, int termMonths, String purpose) {
		this.applicantId=applicant.getId(); this.applicantEmail=applicant.getEmail(); this.applicantName=applicant.getName();
		this.principal=principal; this.annualInterestRate=annualInterestRate; this.termMonths=termMonths; this.purpose=purpose;
	}
	public String getId() { return id; } public String getApplicantId() { return applicantId; }
	public String getApplicantEmail() { return applicantEmail; } public String getApplicantName() { return applicantName; }
	public BigDecimal getPrincipal() { return principal; } public BigDecimal getAnnualInterestRate() { return annualInterestRate; }
	public int getTermMonths() { return termMonths; } public String getPurpose() { return purpose; }
	public Status getStatus() { return status; } public String getReviewedBy() { return reviewedBy; }
	public String getReviewReason() { return reviewReason; } public Instant getAppliedAt() { return appliedAt; }
	public Instant getReviewedAt() { return reviewedAt; }
	public void review(Status status, String reviewer, String reason, BigDecimal approvedRate) { this.status=status; this.reviewedBy=reviewer; this.reviewReason=reason; this.reviewedAt=Instant.now(); this.annualInterestRate=approvedRate; }
}
