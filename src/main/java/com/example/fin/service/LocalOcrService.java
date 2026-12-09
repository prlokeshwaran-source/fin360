package com.example.fin.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LocalOcrService {
	private final String command;
	public LocalOcrService(@Value("${app.kyc.ocr-command:tesseract}") String command) { this.command = command; }
	public String extractText(byte[] image, String suffix) {
		Path input = null, output = null;
		try {
			input = Files.createTempFile("kyc-ocr-", suffix);
			output = Files.createTempFile("kyc-ocr-output-", ".txt");
			Files.write(input, image);
			Process process = new ProcessBuilder(command, input.toString(), "stdout", "-l", "eng")
				.redirectError(ProcessBuilder.Redirect.DISCARD).redirectOutput(output.toFile()).start();
			if (!process.waitFor(25, TimeUnit.SECONDS)) { process.destroyForcibly(); return ""; }
			if (process.exitValue() != 0) return "";
			byte[] text = Files.readAllBytes(output);
			return new String(text, 0, Math.min(text.length, 1_000_000), StandardCharsets.UTF_8);
		} catch (IOException ex) { return ""; }
		catch (InterruptedException ex) { Thread.currentThread().interrupt(); return ""; }
		finally {
			try { if (input != null) Files.deleteIfExists(input); } catch (IOException ignored) { }
			try { if (output != null) Files.deleteIfExists(output); } catch (IOException ignored) { }
		}
	}
}
