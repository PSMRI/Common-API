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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Map;

import org.hamcrest.Matchers;
import org.hamcrest.text.MatchesPattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import com.google.gson.JsonObject;
import com.iemr.common.utils.encryption.AESUtil;

/** FORWARD mode: a van laptop's Common-API calling central. */
class CentralTranscriptionClientTest {

	private static final String BASE = "https://central.test/common-api";
	private static final String EXTRACT = BASE + CentralTranscriptionClient.EXTRACT_PATH;
	private static final DictationInput TEXT = DictationInput.ofText("fever");
	private static final Map<String, String> FIELDS = Map.of("requestedBy", "501", "serviceLine", "MMU");

	private TranscriptionProperties properties;
	private MockRestServiceServer server;
	private CentralTranscriptionClient client;

	@BeforeEach
	void setUp() {
		properties = new TranscriptionProperties();
		properties.getCentral().setUrl(BASE);
		properties.getCentral().setUsername("vanstt");
		properties.getCentral().setPassword("secret");
		RestTemplate rest = new RestTemplate();
		server = MockRestServiceServer.bindTo(rest).build();
		client = new CentralTranscriptionClient(properties, new AESUtil(), "phrase", rest);
	}

	@AfterEach
	void verify() {
		server.verify();
	}

	private void expectLogin(String key, String jwt) {
		HttpHeaders headers = new HttpHeaders();
		headers.add(HttpHeaders.SET_COOKIE, "Jwttoken=" + jwt + "; Path=/; HttpOnly");
		server.expect(requestTo(BASE + CentralTranscriptionClient.LOGIN_PATH))
				.andExpect(jsonPath("$.userName").value("vanstt"))
				.andExpect(jsonPath("$.password").value(MatchesPattern.matchesPattern("[0-9A-F]{96}.+")))
				.andExpect(jsonPath("$.doLogout").doesNotExist())
				.andRespond(withSuccess("{\"data\":{\"key\":\"" + key + "\"},\"statusCode\":200}",
						MediaType.APPLICATION_JSON).headers(headers));
	}

	@Test
	void sendsTheRequestAsTheServiceUserAndReturnsCentralsData() throws Exception {
		expectLogin("k1", "j1");
		server.expect(requestTo(EXTRACT)).andExpect(header("Authorization", "k1")).andExpect(header("Jwttoken", "j1"))
				.andExpect(content().string(Matchers.allOf(Matchers.containsString("name=\"requestedBy\""),
						Matchers.containsString("name=\"text\""))))
				.andRespond(withSuccess("{\"data\":{\"logId\":7},\"statusCode\":200}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(EXTRACT + "/7/feedback")).andExpect(jsonPath("$.accepted").value(2)).andRespond(
				withSuccess("{\"data\":{\"logId\":7},\"statusCode\":200}", MediaType.APPLICATION_JSON));

		assertThat(client.extract(TEXT, FIELDS).get("logId").getAsInt()).isEqualTo(7);
		JsonObject counts = new JsonObject();
		counts.addProperty("accepted", 2);
		client.feedback(7, counts);
	}

	@Test
	void logsInAgainWhenTheCentralSessionHasExpired() throws Exception {
		expectLogin("k1", "j1");
		server.expect(requestTo(EXTRACT)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
		expectLogin("k2", "j2");
		server.expect(requestTo(EXTRACT)).andExpect(header("Authorization", "k2"))
				.andRespond(withSuccess("{\"data\":{\"logId\":7},\"statusCode\":200}", MediaType.APPLICATION_JSON));

		assertThat(client.extract(TEXT, FIELDS).has("logId")).isTrue();
	}

	@Test
	void passesOnCentralsErrorCode() {
		expectLogin("k1", "j1");
		server.expect(requestTo(EXTRACT))
				.andRespond(withSuccess("{\"data\":{\"code\":\"STT_NO_SPEECH\",\"message\":\"none\"},"
						+ "\"statusCode\":5000}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> client.extract(TEXT, FIELDS)).hasMessage("none").isInstanceOfSatisfying(
				TranscriptionException.class,
				e -> assertThat(e.getCode()).isEqualTo(TranscriptionErrorCode.STT_NO_SPEECH));
	}

	@Test
	void aRefusedLoginMeansUnavailable() {
		server.expect(requestTo(BASE + CentralTranscriptionClient.LOGIN_PATH)).andRespond(
				withSuccess("{\"statusCode\":5002,\"errorMessage\":\"no\"}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> client.extract(TEXT, FIELDS)).isInstanceOfSatisfying(TranscriptionException.class,
				e -> assertThat(e.getCode()).isEqualTo(TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE));
	}
}
