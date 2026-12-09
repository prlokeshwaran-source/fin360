package com.example.fin.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GeminiAnalysisService {
	public record Analysis(String model, Instant generatedAt, String analysis) {}
	private final String apiKey;
	private final String model;
	private final ObjectMapper mapper;
	private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

	public GeminiAnalysisService(@Value("${app.gemini.api-key:}") String apiKey,
			@Value("${app.gemini.model:gemini-3.5-flash-lite}") String model, ObjectMapper mapper) {
		this.apiKey = apiKey;
		this.model = model;
		this.mapper = mapper;
	}

	public Analysis analyze(String instructions, String data) {
		if (apiKey == null || apiKey.isBlank()) {
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Gemini is not configured; set GEMINI_API_KEY");
		}
		try {
			ObjectNode body = mapper.createObjectNode();
			var parts = body.putArray("contents").addObject().putArray("parts");
			parts.addObject().put("text", instructions + "\n\nData (JSON):\n" + data);
			body.putObject("generationConfig").put("maxOutputTokens", 900).put("temperature", 0.2);
			HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
				.timeout(Duration.ofSeconds(40)).header("x-goog-api-key", apiKey)
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body))).build();
			HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Gemini analysis request failed (HTTP " + response.statusCode() + ")");
			}
			JsonNode root = mapper.readTree(response.body());
			JsonNode text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
			if (!text.isTextual()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Gemini returned no analysis text");
			return new Analysis(model, Instant.now(), text.asText());
		} catch (ResponseStatusException ex) {
			throw ex;
		} catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT, "Gemini analysis was interrupted");
		} catch (Exception ex) {
			throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Could not complete Gemini analysis");
		}
	}
}
