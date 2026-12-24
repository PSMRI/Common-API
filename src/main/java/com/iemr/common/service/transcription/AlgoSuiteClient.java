/*
 * AMRIT – Accessible Medical Records via Integrated Technology
 * Integrated EHR (Electronic Health Records) Solution
 *
 * Copyright (C) "Piramal Swasthya Management and Research Institute"
 *
 * This file is part of AMRIT.
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see https://www.gnu.org/licenses/.
 */
package com.iemr.common.service.transcription;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.google.gson.JsonObject;

/**
 * AlgoSuite's Login and Transcribe calls, with the token cache and the retry rules agreed for a request a clinician
 * is waiting on. Logs status, timing and request IDs only: never audio, text, clinical data, credentials or tokens.
 */
@Component
public class AlgoSuiteClient {

	static final String LOGIN_PATH = "/api/v1/auth/login";

	static final String TRANSCRIBE_PATH = "/api/v1/transcribe/transcribe";

	static final String REQUEST_ID = "X-Request-ID";

	private static final int LOGIN_TIMEOUT_MS = 30_000;

	private static final Duration TOKEN_REUSE = Duration.ofHours(24).minusMinutes(10);

	private static final long RETRY_WAIT_MS = 2_000;

	private final Logger logger = LoggerFactory.getLogger(AlgoSuiteClient.class);

	private final TranscriptionProperties.AlgoSuite settings;

	private final RestTemplate loginRest;

	private final RestTemplate audioRest;

	private final RestTemplate textRest;

	private final Clock clock;

	private final long retryWaitMs;

	private String token;

	private Instant renewAt = Instant.MIN;

	@Autowired
	public AlgoSuiteClient(TranscriptionProperties properties, Clock clock) {
		this(properties, clock, rest(properties, LOGIN_TIMEOUT_MS),
				rest(properties, properties.getAlgosuite().getAudioTimeoutMs()),
				rest(properties, properties.getAlgosuite().getTextTimeoutMs()), RETRY_WAIT_MS);
	}

	AlgoSuiteClient(TranscriptionProperties properties, Clock clock, RestTemplate loginRest, RestTemplate audioRest,
			RestTemplate textRest, long retryWaitMs) {
		this.settings = properties.getAlgosuite();
		this.clock = clock;
		this.loginRest = loginRest;
		this.audioRest = audioRest;
		this.textRest = textRest;
		this.retryWaitMs = retryWaitMs;
	}

	private static RestTemplate rest(TranscriptionProperties properties, int readTimeoutMs) {
		return HttpClients.restTemplate(properties.getAlgosuite().getConnectTimeoutMs(), readTimeoutMs);
	}

	/** AlgoSuite's {@code extracted_data} (never null) and the request ID it answered with. */
	public record Extraction(JsonObject extractedData, String providerRequestId) {
	}

	/** Sends one dictation. Each kind of failure that may be retried is retried once at most. */
	public Extraction transcribe(DictationInput input, String requestId) throws TranscriptionException {
		boolean loggedInAgain = false;
		boolean emptyRetried = false;
		boolean serverErrorRetried = false;
		while (true) {
			String currentToken = token();
			try {
				ResponseEntity<String> response = send(input, requestId, currentToken);
				Extraction extraction = read(response);
				if (extraction.extractedData() != null) {
					return extraction;
				}
				if (emptyRetried) {
					throw failure(TranscriptionErrorCode.STT_EMPTY_RESULT, extraction.providerRequestId());
				}
				emptyRetried = true;
			} catch (HttpStatusCodeException e) {
				int status = e.getStatusCode().value();
				String detail = JsonFields.text(JsonFields.parseObject(e.getResponseBodyAsString()), "detail");
				String providerRequestId = requestId(e.getResponseHeaders());
				logger.warn("AlgoSuite transcribe failed: requestId={}, providerRequestId={}, status={}", requestId,
						providerRequestId, status);
				if (status == 401 && !loggedInAgain && !"User not found".equalsIgnoreCase(detail)) {
					loggedInAgain = true;
					discard(currentToken);
				} else if (isServerFault(status, detail) && !input.isAudio() && !serverErrorRetried) {
					serverErrorRetried = true;
					pause();
				} else {
					throw failure(codeFor(status, detail), providerRequestId);
				}
			} catch (RestClientException e) {
				// Timeout or no connection. Not retried: AlgoSuite keeps working on a call that timed out.
				logger.error("AlgoSuite transcribe got no answer: requestId={}, cause={}", requestId, causeName(e));
				throw failure(TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE, null);
			}
		}
	}

	private ResponseEntity<String> send(DictationInput input, String requestId, String currentToken) {
		HttpHeaders headers = new HttpHeaders();
		headers.setBearerAuth(currentToken);
		headers.setContentType(MediaType.MULTIPART_FORM_DATA);
		headers.setAccept(List.of(MediaType.APPLICATION_JSON));
		headers.set(REQUEST_ID, requestId);
		MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
		if (input.isAudio()) {
			parts.add("audio_file", filePart(input));
		} else {
			parts.add("user_context", textPart(input.text()));
		}
		RestTemplate rest = input.isAudio() ? audioRest : textRest;
		return rest.postForEntity(settings.getBaseUrl() + TRANSCRIBE_PATH, new HttpEntity<>(parts, headers),
				String.class);
	}

	static HttpEntity<ByteArrayResource> filePart(DictationInput input) {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.parseMediaType(input.contentType()));
		return new HttpEntity<>(new ByteArrayResource(input.audio()) {
			@Override
			public String getFilename() {
				return input.fileName();
			}
		}, headers);
	}

	static HttpEntity<String> textPart(String text) {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8));
		return new HttpEntity<>(text, headers);
	}

	private Extraction read(ResponseEntity<String> response) {
		JsonObject body = JsonFields.parseObject(response.getBody());
		String providerRequestId = requestId(response.getHeaders());
		String organization = JsonFields.text(body, "organization_id");
		Integer expected = settings.getOrganizationId();
		if (expected != null && !expected.toString().equals(organization)) {
			logger.error("ALERT AlgoSuite organization changed: expected={}, received={}, providerRequestId={}. "
					+ "Its output format may differ.", expected, organization, providerRequestId);
		} else {
			logger.info("AlgoSuite answered: organization={}, providerRequestId={}", organization, providerRequestId);
		}
		return new Extraction(JsonFields.object(body, "extracted_data"), providerRequestId);
	}

	/** The cached token, or a new one; synchronized so that only one login runs at a time. */
	private synchronized String token() throws TranscriptionException {
		if (token == null || !clock.instant().isBefore(renewAt)) {
			token = login();
			renewAt = clock.instant().plus(TOKEN_REUSE);
		}
		return token;
	}

	/** Forgets a refused token, unless another request has already replaced it. */
	private synchronized void discard(String refused) {
		if (refused.equals(token)) {
			token = null;
		}
	}

	private String login() throws TranscriptionException {
		if (settings.getBaseUrl().isBlank() || settings.getUsername().isBlank() || settings.getPassword().isBlank()) {
			logger.error("ALERT AlgoSuite is not configured: set its URL, username and password");
			throw failure(TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE, null);
		}
		try {
			Map<String, String> body = Map.of("username", settings.getUsername(), "password", settings.getPassword());
			String answer = loginRest.postForObject(settings.getBaseUrl() + LOGIN_PATH, body, String.class);
			String newToken = JsonFields.text(JsonFields.parseObject(answer), "access_token");
			if (newToken != null && !newToken.isBlank()) {
				return newToken;
			}
			logger.error("ALERT AlgoSuite login answered without a token");
		} catch (HttpStatusCodeException e) {
			logger.error("ALERT AlgoSuite login failed: status={}, providerRequestId={}", e.getStatusCode().value(),
					requestId(e.getResponseHeaders()));
		} catch (RestClientException e) {
			logger.error("AlgoSuite login got no answer: cause={}", causeName(e));
		}
		throw failure(TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE, null);
	}

	private TranscriptionErrorCode codeFor(int status, String detail) {
		switch (status) {
			case 400:
			case 422:
				return TranscriptionErrorCode.STT_VALIDATION;
			case 413:
				return TranscriptionErrorCode.STT_FILE_TOO_LARGE;
			case 415:
				return TranscriptionErrorCode.STT_UNSUPPORTED_MEDIA;
			case 401:
				logger.error("ALERT AlgoSuite refused the account: check that it is active");
				return TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE;
			default:
				return isNoSpeech(status, detail) ? TranscriptionErrorCode.STT_NO_SPEECH
						: TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE;
		}
	}

	private static boolean isNoSpeech(int status, String detail) {
		return status == 500 && "Transcription failed".equalsIgnoreCase(detail);
	}

	private static boolean isServerFault(int status, String detail) {
		return status >= 500 && !isNoSpeech(status, detail);
	}

	private void pause() throws TranscriptionException {
		try {
			Thread.sleep(retryWaitMs);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw failure(TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE, null);
		}
	}

	private static String requestId(HttpHeaders headers) {
		return headers == null ? null : headers.getFirst(REQUEST_ID);
	}

	private static String causeName(Exception e) {
		return (e.getCause() == null ? e : e.getCause()).getClass().getSimpleName();
	}

	private static TranscriptionException failure(TranscriptionErrorCode code, String providerRequestId) {
		return new TranscriptionException(code, code.getMessage(), providerRequestId);
	}
}
