package com.example.fin.controller;

import com.example.fin.model.KycDocument;
import com.example.fin.service.KycService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/kyc")
public class KycController {
	private final KycService kyc;
	public KycController(KycService kyc) { this.kyc = kyc; }

	@PutMapping("/profile")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void updateProfile(@AuthenticationPrincipal String email, @RequestBody KycService.ProfileRequest request) {
		kyc.updateProfile(email, request);
	}

	@PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public KycService.KycView upload(@AuthenticationPrincipal String email,
			@RequestParam KycDocument.DocumentType documentType, @RequestParam("file") MultipartFile file) {
		return kyc.upload(email, documentType, file);
	}

	@GetMapping("/me")
	public Object mine(@AuthenticationPrincipal String email) { return kyc.mine(email); }

	@RestController
	@RequestMapping("/api/employee/kyc")
	public static class EmployeeKycController {
		private final KycService kyc;
		public EmployeeKycController(KycService kyc) { this.kyc = kyc; }
		@GetMapping public Object all() { return kyc.all(); }
		@GetMapping("/{id}/document")
		public ResponseEntity<byte[]> document(@PathVariable String id, @AuthenticationPrincipal String actor) {
			KycService.Download file = kyc.getDocument(id, actor);
			return ResponseEntity.ok().contentType(MediaType.parseMediaType(file.mediaType()))
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=kyc-document")
				.header("X-Content-Type-Options", "nosniff").body(file.bytes());
		}
		@PatchMapping("/{id}/decision")
		public KycService.KycView decide(@PathVariable String id, @Valid @RequestBody KycService.DecisionRequest request,
				@AuthenticationPrincipal String actor) { return kyc.decide(id, request, actor); }
	}
}
