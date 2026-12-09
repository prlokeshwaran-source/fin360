package com.example.fin.service;

import com.example.fin.model.AuditEvent;
import com.example.fin.model.KycDocument;
import com.example.fin.model.User;
import com.example.fin.repository.AuditEventRepository;
import com.example.fin.repository.KycDocumentRepository;
import com.example.fin.repository.UserRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class KycService {
	private static final long MAX_BYTES = 5L * 1024 * 1024;
	private final UserRepository users;
	private final KycDocumentRepository documents;
	private final AuditEventRepository audit;
	private final EncryptedKycStorage storage;
	private final LocalOcrService ocr;
	public KycService(UserRepository users, KycDocumentRepository documents, AuditEventRepository audit,
			EncryptedKycStorage storage, LocalOcrService ocr) {
		this.users = users; this.documents = documents; this.audit = audit; this.storage = storage; this.ocr = ocr;
	}
	public record ProfileRequest(String name, LocalDate dateOfBirth) {}
	public record DecisionRequest(KycDocument.Status status, String rejectionReason, String reviewNote) {}
	public record KycView(String id, String userId, String userName, String userEmail, KycDocument.DocumentType documentType,
		String documentReference, String documentDownloadPath, KycDocument.Status status, boolean ocrCompleted, boolean nameMatched,
		boolean dateOfBirthMatched, String rejectionReason, String reviewNote, java.time.Instant uploadedAt, java.time.Instant verifiedAt) {}
	public record CustomerKycView(String id, KycDocument.DocumentType documentType, KycDocument.Status status, boolean ocrCompleted,
		boolean nameMatched, boolean dateOfBirthMatched, String rejectionReason, java.time.Instant uploadedAt, java.time.Instant verifiedAt) {}

	public void updateProfile(String email, ProfileRequest request) {
		if (request == null || request.name() == null || request.name().isBlank() || request.name().trim().length() > 100 || request.dateOfBirth() == null || request.dateOfBirth().isAfter(LocalDate.now()))
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid name and dateOfBirth are required");
		User user = user(email);
		boolean changed = !user.getName().equals(request.name().trim()) || !request.dateOfBirth().equals(user.getDateOfBirth());
		user.setName(request.name().trim());
		user.setDateOfBirth(request.dateOfBirth());
		users.save(user);
		if (changed) {
			documents.findByUserId(user.getId()).forEach(document -> { document.invalidateForProfileChange(); documents.save(document); });
			audit.save(new AuditEvent(email, "KYC_PROFILE_UPDATED", "existing documents require review"));
		}
	}

	public KycView upload(String email, KycDocument.DocumentType type, MultipartFile file) {
		if (type == null || file == null || file.isEmpty() || file.getSize() > MAX_BYTES)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document type and a file up to 5 MB are required");
		byte[] bytes;
		try { bytes = file.getBytes(); } catch (Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read uploaded document"); }
		String mediaType = sniffType(bytes);
		if (mediaType == null) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only JPEG and PNG identity documents are accepted");
		User user = user(email);
		if (user.getDateOfBirth() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Set your date of birth at PUT /api/kyc/profile before uploading KYC");
		String extracted = ocr.extractText(bytes, mediaType.equals("image/png") ? ".png" : ".jpg");
		boolean nameMatched = nameMatches(user.getName(), extracted);
		boolean dobMatched = dateMatches(user.getDateOfBirth(), extracted);
		String reference = storage.store(bytes);
		try {
			KycDocument document = documents.save(new KycDocument(user, type, reference, mediaType, !extracted.isBlank(), nameMatched, dobMatched));
			audit.save(new AuditEvent(email, "KYC_DOCUMENT_UPLOADED", "documentId=" + document.getId() + ", status=MANUAL_REVIEW"));
			return view(document);
		} catch (RuntimeException ex) { storage.delete(reference); throw ex; }
	}
	@Transactional(readOnly = true) public java.util.List<CustomerKycView> mine(String email) {
		return documents.findByUserEmailOrderByUploadedAtDesc(email).stream().map(d -> new CustomerKycView(d.getId(), d.getDocumentType(), d.getStatus(), d.isOcrCompleted(), d.isNameMatched(), d.isDateOfBirthMatched(), d.getRejectionReason(), d.getUploadedAt(), d.getVerifiedAt())).toList();
	}
	@Transactional(readOnly = true) public java.util.List<KycView> all() { return documents.findAllByOrderByUploadedAtDesc().stream().map(this::view).toList(); }
	public KycView decide(String id, DecisionRequest request, String actor) {
		if (request == null || request.status() == null || request.status() == KycDocument.Status.PENDING)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Decision must be VERIFIED, REJECTED, or MANUAL_REVIEW");
		if (request.status() == KycDocument.Status.REJECTED && (request.rejectionReason() == null || request.rejectionReason().isBlank() || request.rejectionReason().trim().length() > 500))
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A rejection reason is required");
		if (request.reviewNote() != null && request.reviewNote().length() > 1000)
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Review note must be at most 1000 characters");
		KycDocument document = documents.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "KYC record not found"));
		document.decide(request.status(), request.status() == KycDocument.Status.REJECTED ? request.rejectionReason().trim() : null,
			request.reviewNote() == null ? null : request.reviewNote().trim());
		documents.save(document);
		audit.save(new AuditEvent(actor, "KYC_DECISION_" + request.status(), "documentId=" + id));
		return view(document);
	}
	public Download getDocument(String id, String actor) {
		KycDocument document = documents.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "KYC record not found"));
		audit.save(new AuditEvent(actor, "KYC_DOCUMENT_VIEWED", "documentId=" + id));
		return new Download(storage.read(document.getDocumentReference()), document.getMediaType());
	}
	public record Download(byte[] bytes, String mediaType) {}
	@Transactional(readOnly = true)
	public byte[] verifiedFaceReference(String email) {
		KycDocument document = documents.findByUserEmailOrderByUploadedAtDesc(email).stream()
			.filter(d -> d.getStatus() == KycDocument.Status.VERIFIED).findFirst()
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Face sign-in is unavailable"));
		return storage.read(document.getDocumentReference());
	}
	private User user(String email) { return users.findByEmail(email).filter(User::isEnabled).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User no longer exists or is disabled")); }
	private KycView view(KycDocument d) { return new KycView(d.getId(), d.getUserId(), d.getUserName(), d.getUserEmail(), d.getDocumentType(), d.getDocumentReference(), "/api/employee/kyc/" + d.getId() + "/document", d.getStatus(), d.isOcrCompleted(), d.isNameMatched(), d.isDateOfBirthMatched(), d.getRejectionReason(), d.getReviewNote(), d.getUploadedAt(), d.getVerifiedAt()); }
	private String sniffType(byte[] b) {
		if (b.length >= 8 && (b[0]&255)==137 && b[1]==80 && b[2]==78 && b[3]==71 && b[4]==13 && b[5]==10 && b[6]==26 && b[7]==10) return "image/png";
		if (b.length >= 3 && (b[0]&255)==255 && (b[1]&255)==216 && (b[2]&255)==255) return "image/jpeg";
		return null;
	}
	private boolean nameMatches(String name, String text) {
		if (text == null || text.isBlank()) return false;
		String normalized = normalize(text);
		return java.util.Arrays.stream(normalize(name).split(" ")).filter(s -> s.length() > 1).allMatch(normalized::contains);
	}
	private String normalize(String s) { return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", " ").trim().replaceAll("\\s+", " "); }
	private boolean dateMatches(LocalDate date, String text) {
		if (text == null || text.isBlank()) return false;
		String[] formats = {"yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "MM/dd/yyyy", "dd.MM.yyyy"};
		for (String format : formats) {
			String value = date.format(DateTimeFormatter.ofPattern(format));
			if (Pattern.compile("(?<![0-9])" + Pattern.quote(value) + "(?![0-9])").matcher(text).find()) return true;
		}
		return false;
	}
}
