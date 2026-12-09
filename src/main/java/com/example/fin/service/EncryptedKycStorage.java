package com.example.fin.service;

import com.mongodb.client.gridfs.model.GridFSFile;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.gridfs.GridFsResource;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** Stores encrypted KYC document bytes in MongoDB GridFS. */
@Service
public class EncryptedKycStorage {
	private final GridFsTemplate gridFs;
	private final byte[] key;
	public EncryptedKycStorage(GridFsTemplate gridFs, @Value("${app.kyc.encryption-key:}") String encodedKey) {
		this.gridFs = gridFs;
		try { this.key = encodedKey == null || encodedKey.isBlank() ? null : Base64.getDecoder().decode(encodedKey); }
		catch (IllegalArgumentException ex) { throw new IllegalStateException("KYC_ENCRYPTION_KEY must be Base64", ex); }
		if (key != null && key.length != 32) throw new IllegalStateException("KYC_ENCRYPTION_KEY must decode to exactly 32 bytes");
	}
	public String store(byte[] document) {
		if (key == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "KYC storage is not configured; set KYC_ENCRYPTION_KEY");
		try {
			byte[] nonce = new byte[12]; new java.security.SecureRandom().nextBytes(nonce);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
			byte[] encrypted = cipher.doFinal(document);
			byte[] data = ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
			ObjectId id = gridFs.store(new ByteArrayInputStream(data), "kyc-" + UUID.randomUUID() + ".enc", "application/octet-stream");
			return id.toHexString();
		} catch (Exception ex) { throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not store encrypted KYC document"); }
	}
	public byte[] read(String reference) {
		if (key == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "KYC storage is not configured");
		try {
			GridFSFile file = find(reference);
			if (file == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "KYC document not found");
			GridFsResource resource = gridFs.getResource(file);
			byte[] data;
			try (InputStream input = resource.getInputStream(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
				input.transferTo(output); data = output.toByteArray();
			}
			if (data.length < 29) throw new IllegalArgumentException("Invalid encrypted document");
			ByteBuffer buffer = ByteBuffer.wrap(data); byte[] nonce = new byte[12]; buffer.get(nonce);
			byte[] encrypted = new byte[buffer.remaining()]; buffer.get(encrypted);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
			return cipher.doFinal(encrypted);
		} catch (ResponseStatusException ex) { throw ex; }
		catch (Exception ex) { throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not read encrypted KYC document"); }
	}
	public void delete(String reference) {
		try { if (ObjectId.isValid(reference)) gridFs.delete(Query.query(Criteria.where("_id").is(new ObjectId(reference)))); }
		catch (Exception ignored) { }
	}
	private GridFSFile find(String reference) {
		if (!ObjectId.isValid(reference)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid document reference");
		return gridFs.findOne(Query.query(Criteria.where("_id").is(new ObjectId(reference))));
	}
}
