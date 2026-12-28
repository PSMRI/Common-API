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
package com.iemr.common.controller.transcription;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.commons.logging.Log;
import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.autoconfigure.web.embedded.EmbeddedWebServerFactoryCustomizerAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.HttpEncodingAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.MultipartAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestResponseBodyMethodProcessor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.iemr.common.data.transcription.TranscriptionLog;
import com.iemr.common.repository.transcription.TranscriptionLogRepository;
import com.iemr.common.repository.users.UserRoleMappingRepository;
import com.iemr.common.service.transcription.AlgoSuiteClient;
import com.iemr.common.utils.JwtUtil;
import com.iemr.common.utils.encryption.AESUtil;
import com.iemr.common.utils.exception.GlobalExceptionHandler;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * The endpoints over real HTTP, with the settings of application.properties: request in, multipart call to a stub
 * AlgoSuite server, draft out.
 */
@SpringBootTest(classes = TranscriptionHttpTest.App.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TranscriptionHttpTest {

	@Configuration
	@ComponentScan({ "com.iemr.common.service.transcription", "com.iemr.common.controller.transcription" })
	@ImportAutoConfiguration({ ServletWebServerFactoryAutoConfiguration.class, DispatcherServletAutoConfiguration.class,
			WebMvcAutoConfiguration.class, MultipartAutoConfiguration.class, JacksonAutoConfiguration.class,
			HttpMessageConvertersAutoConfiguration.class, ConfigurationPropertiesAutoConfiguration.class,
			HttpEncodingAutoConfiguration.class, EmbeddedWebServerFactoryCustomizerAutoConfiguration.class })
	static class App {
		@Bean
		Clock clock() {
			return Clock.systemUTC();
		}

		@Bean
		AESUtil aesUtil() {
			return new AESUtil();
		}

		@Bean
		GlobalExceptionHandler globalExceptionHandler() {
			return new GlobalExceptionHandler();
		}
	}

	private static final String LOGGING_SYSTEM = "org.springframework.boot.logging.LoggingSystem";

	static {
		// The test classpath binds SLF4J to Log4j, which Spring Boot's logging setup refuses.
		System.setProperty(LOGGING_SYSTEM, "none");
		// The test's own client would log every byte of the 27 MB upload.
		Logger.getLogger("org.apache.hc").setLevel(Level.INFO);
	}

	private static final HttpServer ALGOSUITE = startStub();
	private static final List<String> RECEIVED = new CopyOnWriteArrayList<>();
	private static volatile int nextStatus = 200;
	private static volatile String nextBody = "";

	@Autowired
	private TestRestTemplate http;
	@Autowired
	private AlgoSuiteClient algoSuiteClient;
	@Autowired
	private RequestMappingHandlerAdapter handlerAdapter;
	@MockBean
	private TranscriptionLogRepository logs;
	@MockBean
	private UserRoleMappingRepository mappings;
	@MockBean
	private JwtUtil jwtUtil;

	@DynamicPropertySource
	static void settings(DynamicPropertyRegistry registry) {
		registry.add("STT_ENABLED", () -> "true");
		registry.add("STT_ENABLED_PSM_IDS", () -> "11,12");
		registry.add("ALGOSUITE_USERNAME", () -> "amrit");
		registry.add("ALGOSUITE_PASSWORD", () -> "secret");
		registry.add("ALGOSUITE_BASE_URL", () -> "http://localhost:" + ALGOSUITE.getAddress().getPort());
	}

	private static HttpServer startStub() {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
			server.createContext("/api/v1/auth/login",
					exchange -> answer(exchange, 200, "{\"access_token\":\"t\",\"organization_id\":4}"));
			server.createContext("/api/v1/transcribe/transcribe", exchange -> {
				RECEIVED.add("Content-Length: " + exchange.getRequestHeaders().getFirst("Content-Length") + "\n"
						+ new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
				answer(exchange, nextStatus, nextBody);
			});
			server.start();
			return server;
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void answer(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.getResponseHeaders().add("X-Request-ID", "alg-1");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	@AfterAll
	static void stopStub() {
		ALGOSUITE.stop(0);
		System.clearProperty(LOGGING_SYSTEM);
	}

	@BeforeEach
	void setUp() throws IOException {
		RECEIVED.clear();
		nextStatus = 200;
		try (var in = getClass().getResourceAsStream("/transcription/algosuite-full.json")) {
			nextBody = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		when(jwtUtil.getUserIdFromRequest(any())).thenReturn(501);
		when(jwtUtil.getUsernameFromRequest(any())).thenReturn("doctor");
		when(mappings.countActiveMappings(anyLong(), anyInt())).thenReturn(1L);
		when(logs.save(any())).thenAnswer(call -> {
			TranscriptionLog row = call.getArgument(0);
			row.setLogId(1042L);
			return row;
		});
	}

	private static MultiValueMap<String, Object> fields() {
		MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
		parts.add("providerServiceMapID", "12");
		parts.add("serviceLine", "TM");
		parts.add("stage", "DOCTOR");
		parts.add("beneficiaryRegID", "7001");
		parts.add("visitCode", "30012345678901");
		return parts;
	}

	private static void addAudio(MultiValueMap<String, Object> parts, String type, int size) {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.parseMediaType(type));
		parts.add("file", new HttpEntity<>(new ByteArrayResource(new byte[size]) {
			@Override
			public String getFilename() {
				return "Ravi Kumar.wav";
			}
		}, headers));
	}

	private JsonObject send(HttpMethod method, String path, Object body, MediaType type) {
		HttpHeaders headers = new HttpHeaders();
		headers.set("Authorization", "key");
		headers.setContentType(type);
		ResponseEntity<String> response = http.exchange("/transcription/v1" + path, method,
				new HttpEntity<>(body, headers), String.class);
		assertThat(response.getStatusCode().value()).isEqualTo(200);
		return JsonParser.parseString(response.getBody()).getAsJsonObject();
	}

	private JsonObject extract(MultiValueMap<String, Object> parts) {
		return send(HttpMethod.POST, "/extract", parts, MediaType.MULTIPART_FORM_DATA);
	}

	private static void assertError(JsonObject answer, String code) {
		assertThat(answer.get("statusCode").getAsInt()).isEqualTo(5000);
		assertThat(answer.getAsJsonObject("data").get("code").getAsString()).isEqualTo(code);
	}

	@Test
	void aRecordingComesBackAsADraft() {
		MultiValueMap<String, Object> parts = fields();
		addAudio(parts, "audio/x-wav", 5 * 1024 * 1024);

		JsonObject answer = extract(parts);

		assertThat(answer.get("statusCode").getAsInt()).isEqualTo(200);
		assertThat(answer.get("status").getAsString()).isEqualTo("Success");
		JsonObject data = answer.getAsJsonObject("data");
		assertThat(data.get("logId").getAsJsonPrimitive().isNumber()).isTrue();
		JsonObject clinical = data.getAsJsonObject("clinical");
		assertThat(clinical.keySet()).hasSize(16);
		JsonObject vital = clinical.getAsJsonArray("vitals").get(0).getAsJsonObject();
		assertThat(vital.get("value").getAsJsonPrimitive().isNumber()).isTrue();
		assertThat(vital.get("value").getAsDouble()).isEqualTo(100.4);
		// Fields without a value are present as null.
		assertThat(clinical.getAsJsonArray("history").get(0).getAsJsonObject().has("relation")).isTrue();
		assertThat(RECEIVED).hasSize(1);
		assertThat(RECEIVED.get(0)).contains("filename=\"dictation.wav\"", "Content-Type: audio/wav")
				.doesNotContain("Ravi", "Content-Length: null");
	}

	/** UAT logs at DEBUG, where Spring writes request and response bodies to the log. */
	@Test
	void nothingDictatedAndNoCredentialsReachTheLogAtDebug() {
		List<String> logged = new CopyOnWriteArrayList<>();
		Log debugLog = (Log) Proxy.newProxyInstance(Log.class.getClassLoader(), new Class<?>[] { Log.class },
				(proxy, method, args) -> {
					if (method.getName().startsWith("is")) {
						return !"isTraceEnabled".equals(method.getName());
					}
					logged.add(String.valueOf(args[0]));
					return null;
				});
		Map<Object, Object> loggersBefore = new IdentityHashMap<>();
		List.of("loginRest", "textRest").forEach(field -> loggersBefore
				.put(ReflectionTestUtils.getField(algoSuiteClient, field), null));
		handlerAdapter.getReturnValueHandlers().stream().filter(RequestResponseBodyMethodProcessor.class::isInstance)
				.forEach(handler -> loggersBefore.put(handler, null));
		loggersBefore.replaceAll((owner, none) -> ReflectionTestUtils.getField(owner, "logger"));
		MultiValueMap<String, Object> parts = fields();
		parts.add("text", "patient Ravi has fever");
		ReflectionTestUtils.setField(algoSuiteClient, "token", null);
		try {
			loggersBefore.keySet().forEach(owner -> ReflectionTestUtils.setField(owner, "logger", debugLog));
			assertThat(extract(parts).get("statusCode").getAsInt()).isEqualTo(200);
		} finally {
			loggersBefore.forEach((owner, logger) -> ReflectionTestUtils.setField(owner, "logger", logger));
		}

		assertThat(logged).as("login, dictation and answer").filteredOn(line -> line.startsWith("Writing ["))
				.hasSize(3);
		assertThat(String.join("\n", logged)).doesNotContain("secret", "Ravi", "fever", "chiefComplaints",
				"Sore throat");
	}

	@Test
	void typedNotesKeepTheirHindiText() {
		MultiValueMap<String, Object> parts = fields();
		HttpHeaders utf8 = new HttpHeaders();
		utf8.setContentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8));
		parts.add("text", new HttpEntity<>("मरीज को बुखार, 3 days", utf8));

		assertThat(extract(parts).get("statusCode").getAsInt()).isEqualTo(200);
		assertThat(RECEIVED.get(0)).contains("name=\"user_context\"", "मरीज को बुखार, 3 days");
	}

	@Test
	void vendorAnswersBecomeDocumentedCodes() {
		MultiValueMap<String, Object> parts = fields();
		addAudio(parts, "audio/wav", 10);
		nextStatus = 500;
		nextBody = "{\"detail\":\"Transcription failed\"}";
		assertError(extract(parts), "STT_NO_SPEECH");
		nextStatus = 401;
		nextBody = "{\"detail\":\"User not found\"}";
		RECEIVED.clear();
		assertError(extract(parts), "STT_PROVIDER_UNAVAILABLE");
		assertThat(RECEIVED).as("a removed account is not retried").hasSize(1);
	}

	@Test
	void anUploadOverTheServerLimitIsFileTooLarge() {
		MultiValueMap<String, Object> parts = fields();
		addAudio(parts, "audio/wav", 27 * 1024 * 1024);

		assertError(extract(parts), "STT_FILE_TOO_LARGE");
		assertThat(RECEIVED).isEmpty();
	}

	@Test
	void badRequestsAreValidationErrors() {
		assertError(extract(fields()), "STT_VALIDATION");
		assertError(send(HttpMethod.GET, "/status?providerServiceMapID=abc", null, MediaType.APPLICATION_JSON),
				"STT_VALIDATION");
		assertError(send(HttpMethod.GET, "/status", null, MediaType.APPLICATION_JSON), "STT_VALIDATION");
	}

	@Test
	void statusAnswersPerFacility() {
		assertThat(send(HttpMethod.GET, "/status?providerServiceMapID=12", null, MediaType.APPLICATION_JSON)
				.getAsJsonObject("data").get("enabled").getAsBoolean()).isTrue();
		assertThat(send(HttpMethod.GET, "/status?providerServiceMapID=13", null, MediaType.APPLICATION_JSON)
				.getAsJsonObject("data").get("enabled").getAsBoolean()).isFalse();
	}

	@Test
	void feedbackIsStored() {
		TranscriptionLog row = new TranscriptionLog();
		row.setLogId(1042L);
		row.setRequestedBy(501);
		when(logs.findById(1042L)).thenReturn(Optional.of(row));

		send(HttpMethod.POST, "/extract/1042/feedback", "{\"accepted\":5,\"edited\":1,\"rejected\":0}",
				MediaType.APPLICATION_JSON);

		assertThat(row.getAcceptedCount()).isEqualTo(5);
	}
}
