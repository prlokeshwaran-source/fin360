package com.example.fin.model;

import java.time.Instant;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("kyc_documents")
public class KycDocument {
	public enum DocumentType { PASSPORT, NATIONAL_ID, DRIVERS_LICENSE, RESIDENCE_PERMIT }
	public enum Status { PENDING, VERIFIED, REJECTED, MANUAL_REVIEW }
	@Id private String id;
	@Version private Long version;
	@Indexed private String userId;
	@Indexed private String userEmail;
	private String userName;
	private DocumentType documentType;
	@Indexed(unique = true) private String documentReference;
	private String mediaType;
	private Status status = Status.PENDING;
	private boolean nameMatched;
	private boolean dateOfBirthMatched;
	private boolean ocrCompleted;
	private String rejectionReason;
	private String reviewNote;
	private Instant uploadedAt = Instant.now();
	private Instant verifiedAt;
	protected KycDocument() {}
	public KycDocument(User user, DocumentType documentType, String documentReference, String mediaType,
			boolean ocrCompleted, boolean nameMatched, boolean dateOfBirthMatched) {
		this.userId=user.getId(); this.userEmail=user.getEmail(); this.userName=user.getName();
		this.documentType=documentType; this.documentReference=documentReference; this.mediaType=mediaType;
		this.ocrCompleted=ocrCompleted; this.nameMatched=nameMatched; this.dateOfBirthMatched=dateOfBirthMatched; this.status=Status.MANUAL_REVIEW;
	}
	public String getId() { return id; } public String getUserId() { return userId; }
	public String getUserEmail() { return userEmail; } public String getUserName() { return userName; }
	public DocumentType getDocumentType() { return documentType; } public String getDocumentReference() { return documentReference; }
	public String getMediaType() { return mediaType; } public Status getStatus() { return status; }
	public boolean isNameMatched() { return nameMatched; } public boolean isDateOfBirthMatched() { return dateOfBirthMatched; }
	public boolean isOcrCompleted() { return ocrCompleted; }
	public String getRejectionReason() { return rejectionReason; } public String getReviewNote() { return reviewNote; }
	public Instant getUploadedAt() { return uploadedAt; } public Instant getVerifiedAt() { return verifiedAt; }
	public void decide(Status status, String reason, String note) { this.status=status; this.rejectionReason=reason; this.reviewNote=note; this.verifiedAt=status==Status.VERIFIED ? Instant.now() : null; }
	public void invalidateForProfileChange() { this.status=Status.MANUAL_REVIEW; this.nameMatched=false; this.dateOfBirthMatched=false; this.rejectionReason=null; this.verifiedAt=null; }
}
