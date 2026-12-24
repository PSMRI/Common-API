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

import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
import com.iemr.common.utils.encryption.AESUtil;
import com.iemr.common.utils.response.OutputResponse;

/**
 * FORWARD mode (MMU van laptops): sends the dictation to central Common-API, logged in as a central service user, and
 * returns central's answer. The laptop never holds AlgoSuite credentials.
 */
@Component
public class CentralTranscriptionClient {

	static final String LOGIN_PATH = "/user/userAuthenticate";

	static final String EXTRACT_PATH = "/transcription/v1/extract";

	private static final String JWT = "Jwttoken";

	/** Longer than central's own wait for AlgoSuite, so central's answer is the one the user sees. */
	private static final int READ_TIMEOUT_MS = 200_000;

	private final Logger logger = LoggerFactory.getLogger(CentralTranscriptionClient.class);

	private final TranscriptionProperties.Central settings;

	private final RestTemplate rest;

	private final AESUtil aesUtil;

	private final String passPhrase;

	private Session session;

	private record Session(String key, String jwt) {
	}

	@Autowired
	public CentralTranscriptionClient(TranscriptionProperties properties, AESUtil aesUtil,
			@Value("${encryption.passphrase}") String passPhrase) {
		this(properties, aesUtil, passPhrase,
				HttpClients.restTemplate(properties.getAlgosuite().getConnectTimeoutMs(), READ_TIMEOUT_MS));
	}

	CentralTranscriptionClient(TranscriptionProperties properties, AESUtil aesUtil, String passPhrase,
			RestTemplate rest) {
		this.settings = properties.getCentral();
		this.aesUtil = aesUtil;
		this.passPhrase = passPhrase;
		this.rest = rest;
	}

	/** @param fields the text parts of the request, already validated */
	JsonObject extract(DictationInput input, Map<String, String> fields) throws TranscriptionException {
		MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
		fields.forEach((name, value) -> parts.add(name, AlgoSuiteClient.textPart(value)));
		if (input.isAudio()) {
			parts.add("file", AlgoSuiteClient.filePart(input));
		} else {
			parts.add("text", AlgoSuiteClient.textPart(input.text()));
		}
		return post(EXTRACT_PATH, parts, MediaType.MULTIPART_FORM_DATA);
	}

	JsonObject feedback(long logId, JsonObject counts) throws TranscriptionException {
		return post(EXTRACT_PATH + "/" + logId + "/feedback", counts.toString(), MediaType.APPLICATION_JSON);
	}

	private JsonObject post(String path, Object body, MediaType contentType) throws TranscriptionException {
		boolean loggedInAgain = false;
		while (true) {
			Session current = session();
			HttpHeaders headers = new HttpHeaders();
			headers.setContentType(contentType);
			headers.set(HttpHeaders.AUTHORIZATION, current.key());
			headers.set(JWT, current.jwt());
			try {
				return data(rest.postForObject(settings.getUrl() + path, new HttpEntity<>(body, headers),
						String.class));
			} catch (HttpStatusCodeException e) {
				logger.warn("Central transcription call failed: status={}", e.getStatusCode().value());
				if (e.getStatusCode().value() != 401 || loggedInAgain) {
					throw unavailable();
				}
				loggedInAgain = true;
				discard(current);
			} catch (RestClientException e) {
				logger.warn("Central Common-API got no answer: {}", e.getClass().getSimpleName());
				throw unavailable();
			}
		}
	}

	/** Central's {@code data}, or central's error with its own code and message. */
	private static JsonObject data(String body) throws TranscriptionException {
		JsonObject answer = JsonFields.parseObject(body);
		JsonObject data = JsonFields.object(answer, "data");
		if (data != null && String.valueOf(OutputResponse.SUCCESS).equals(JsonFields.text(answer, "statusCode"))) {
			return data;
		}
		String code = JsonFields.text(data, "code");
		for (TranscriptionErrorCode known : TranscriptionErrorCode.values()) {
			if (known.name().equals(code)) {
				throw new TranscriptionException(known, JsonFields.text(data, "message"));
			}
		}
		throw unavailable();
	}

	private synchronized Session session() throws TranscriptionException {
		if (session == null) {
			session = login();
		}
		return session;
	}

	private synchronized void discard(Session refused) {
		if (refused.equals(session)) {
			session = null;
		}
	}

	private Session login() throws TranscriptionException {
		if (settings.getUrl().isBlank() || settings.getUsername().isBlank() || settings.getPassword().isBlank()) {
			logger.error("ALERT forwarding to central is not configured: set its URL, username and password");
			throw unavailable();
		}
		try {
			// doLogout is left out on purpose: it would end the sessions of the other vans using this account.
			Map<String, String> body = Map.of("userName", settings.getUsername(), "password",
					aesUtil.encrypt(passPhrase, settings.getPassword()));
			ResponseEntity<String> response = rest.postForEntity(settings.getUrl() + LOGIN_PATH, body, String.class);
			String key = JsonFields.text(JsonFields.object(JsonFields.parseObject(response.getBody()), "data"), "key");
			String jwt = jwtCookie(response.getHeaders().get(HttpHeaders.SET_COOKIE));
			if (key != null && jwt != null) {
				return new Session(key, jwt);
			}
			logger.error("ALERT central login of the dictation service user was refused");
		} catch (RestClientException e) {
			logger.warn("Central login got no answer: {}", e.getClass().getSimpleName());
		}
		throw unavailable();
	}

	private static String jwtCookie(List<String> cookies) {
		String prefix = JWT + "=";
		return cookies == null ? null
				: cookies.stream().filter(cookie -> cookie.startsWith(prefix))
						.map(cookie -> cookie.substring(prefix.length()).split(";", 2)[0])
						.filter(value -> !value.isBlank()).findFirst().orElse(null);
	}

	private static TranscriptionException unavailable() {
		return new TranscriptionException(TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
	}
}
