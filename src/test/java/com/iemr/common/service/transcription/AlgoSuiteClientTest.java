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
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestTemplate;

/** AlgoSuite's login and transcribe calls: every row of the retry table. */
class AlgoSuiteClientTest {

	private static final String BASE = "https://algosuite.test";
	private static final String LOGIN = BASE + AlgoSuiteClient.LOGIN_PATH;
	private static final String TRANSCRIBE = BASE + AlgoSuiteClient.TRANSCRIBE_PATH;
	private static final DictationInput TEXT = DictationInput.ofText("बुखार 3 दिन");
	private static final DictationInput AUDIO = DictationInput.ofAudio(new byte[] { 1, 2 }, "audio/wav");
	private static final String OK = "{\"extracted_data\":{\"symptoms\":[]},\"organization_id\":4}";
	private static final String NULL_DATA = "{\"extracted_data\":null,\"organization_id\":4}";

	private static final class MovingClock extends Clock {
		private Instant now = Instant.parse("2026-12-23T10:00:00Z");

		@Override
		public Instant instant() {
			return now;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}
	}

	private final MovingClock clock = new MovingClock();
	private TranscriptionProperties properties;
	private MockRestServiceServer server;
	private AlgoSuiteClient client;

	@BeforeEach
	void setUp() {
		properties = new TranscriptionProperties();
		properties.getAlgosuite().setBaseUrl(BASE);
		properties.getAlgosuite().setUsername("amrit");
		properties.getAlgosuite().setPassword("secret");
		RestTemplate rest = new RestTemplate();
		server = MockRestServiceServer.bindTo(rest).build();
		client = new AlgoSuiteClient(properties, clock, rest, rest, rest, 0);
	}

	@AfterEach
	void everyExpectedCallWasMadeAndNoOther() {
		server.verify();
	}

	private void expectLogin(String token) {
		server.expect(requestTo(LOGIN)).andExpect(jsonPath("$.username").value("amrit"))
				.andExpect(jsonPath("$.password").value("secret"))
				.andRespond(withSuccess("{\"access_token\":\"" + token + "\"}", MediaType.APPLICATION_JSON));
	}

	private void expectTranscribe(String token, ResponseCreator answer) {
		server.expect(requestTo(TRANSCRIBE)).andExpect(header("Authorization", "Bearer " + token))
				.andExpect(header("X-Request-ID", "77")).andRespond(answer);
	}

	private static ResponseCreator status(int status, String detail) {
		return withStatus(HttpStatus.valueOf(status)).contentType(MediaType.APPLICATION_JSON)
				.header("X-Request-ID", "alg-9").body("{\"detail\":\"" + detail + "\"}");
	}

	private static ResponseCreator ok(String body) {
		return withSuccess(body, MediaType.APPLICATION_JSON);
	}

	private void assertFails(DictationInput input, TranscriptionErrorCode code) {
		assertThatThrownBy(() -> client.transcribe(input, "77")).isInstanceOfSatisfying(TranscriptionException.class,
				e -> assertThat(e.getCode()).isEqualTo(code));
	}

	@Test
	void reusesTheTokenAndRenewsItTenMinutesBeforeItExpires() throws Exception {
		expectLogin("t1");
		expectTranscribe("t1", ok(OK));
		expectTranscribe("t1", ok(OK));
		expectLogin("t2");
		expectTranscribe("t2", ok(OK));

		client.transcribe(TEXT, "77");
		clock.now = clock.now.plus(Duration.ofHours(23));
		client.transcribe(TEXT, "77");
		clock.now = clock.now.plus(Duration.ofMinutes(50));
		client.transcribe(TEXT, "77");
	}

	@Test
	void sendsTextInUtf8AndAudioWithItsTypeAndANeutralName() throws Exception {
		expectLogin("t1");
		server.expect(requestTo(TRANSCRIBE)).andExpect(content().string(Matchers.allOf(
				Matchers.containsString("name=\"user_context\""),
				Matchers.containsString(new String("बुखार 3 दिन".getBytes(StandardCharsets.UTF_8),
						StandardCharsets.UTF_8)))))
				.andRespond(ok(OK));
		server.expect(requestTo(TRANSCRIBE)).andExpect(content().string(Matchers.allOf(
				Matchers.containsString("name=\"audio_file\"; filename=\"dictation.wav\""),
				Matchers.containsString("Content-Type: audio/wav")))).andRespond(ok(OK));

		client.transcribe(TEXT, "77");
		client.transcribe(AUDIO, "77");
	}

	@Test
	void retriesNullDataOnce() throws Exception {
		expectLogin("t1");
		expectTranscribe("t1", ok(NULL_DATA));
		expectTranscribe("t1", ok(OK));
		expectTranscribe("t1", ok(NULL_DATA));
		expectTranscribe("t1", ok(NULL_DATA));

		assertThat(client.transcribe(AUDIO, "77").extractedData()).isNotNull();
		assertFails(AUDIO, TranscriptionErrorCode.STT_EMPTY_RESULT);
	}

	@Test
	void logsInAgainOnceForAnInvalidToken() throws Exception {
		expectLogin("t1");
		expectTranscribe("t1", status(401, "Invalid token"));
		expectLogin("t2");
		expectTranscribe("t2", ok(OK));
		expectTranscribe("t2", status(401, "Invalid token"));
		expectLogin("t3");
		expectTranscribe("t3", status(401, "Invalid token"));

		assertThat(client.transcribe(AUDIO, "77").extractedData()).isNotNull();
		assertFails(AUDIO, TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
	}

	@ParameterizedTest
	@CsvSource({ "401,User not found,STT_PROVIDER_UNAVAILABLE", "403,Not authenticated,STT_PROVIDER_UNAVAILABLE",
			"413,File too large,STT_FILE_TOO_LARGE", "415,Unsupported file type,STT_UNSUPPORTED_MEDIA",
			"422,x,STT_VALIDATION", "500,Transcription failed,STT_NO_SPEECH" })
	void doesNotRetryAFinalAnswer(int status, String detail, TranscriptionErrorCode code) {
		expectLogin("t1");
		expectTranscribe("t1", status(status, detail));

		assertThatThrownBy(() -> client.transcribe(TEXT, "77")).isInstanceOfSatisfying(TranscriptionException.class,
				e -> {
					assertThat(e.getCode()).isEqualTo(code);
					assertThat(e.getProviderRequestId()).isEqualTo("alg-9");
				});
	}

	@ParameterizedTest
	@CsvSource({ "500", "502", "504" })
	void retriesAServerFaultOnceForTextAndNotForAudio(int status) throws Exception {
		expectLogin("t1");
		expectTranscribe("t1", status(status, "x"));
		expectTranscribe("t1", ok(OK));
		expectTranscribe("t1", status(status, "x"));
		expectTranscribe("t1", status(status, "x"));
		expectTranscribe("t1", status(status, "x"));

		assertThat(client.transcribe(TEXT, "77").extractedData()).isNotNull();
		assertFails(TEXT, TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
		assertFails(AUDIO, TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
	}

	@Test
	void doesNotRetryATimeout() {
		expectLogin("t1");
		expectTranscribe("t1", withException(new HttpTimeoutException("timed out")));

		assertFails(TEXT, TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
	}

	@Test
	void aRefusedLoginMeansUnavailable() {
		server.expect(requestTo(LOGIN)).andRespond(status(401, "Invalid credentials"));

		assertFails(TEXT, TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
	}

	@Test
	void withoutCredentialsNothingIsCalled() {
		properties.getAlgosuite().setPassword("");

		assertFails(TEXT, TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
	}

	@Test
	void anotherOrganizationIsOnlyAnAlert() throws Exception {
		properties.getAlgosuite().setOrganizationId(5);
		expectLogin("t1");
		expectTranscribe("t1", ok(OK));

		assertThat(client.transcribe(TEXT, "77").extractedData()).isNotNull();
	}
}
