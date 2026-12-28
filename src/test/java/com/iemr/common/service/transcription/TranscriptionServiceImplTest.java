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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockMultipartFile;

import com.google.gson.JsonObject;
import com.iemr.common.data.transcription.TranscriptionLog;
import com.iemr.common.repository.transcription.TranscriptionLogRepository;
import com.iemr.common.repository.users.UserRoleMappingRepository;
import com.iemr.common.service.transcription.AlgoSuiteClient.Extraction;

class TranscriptionServiceImplTest {

	private static final Caller DOCTOR = new Caller(501, "doctor");
	private static final Caller VAN = new Caller(900, "vanstt");

	private final TranscriptionProperties properties = new TranscriptionProperties();
	private final AlgoSuiteClient algoSuite = mock(AlgoSuiteClient.class);
	private final CentralTranscriptionClient central = mock(CentralTranscriptionClient.class);
	private final TranscriptionLogRepository logs = mock(TranscriptionLogRepository.class);
	private final UserRoleMappingRepository mappings = mock(UserRoleMappingRepository.class);
	private final RequestConnection requestConnection = mock(RequestConnection.class);
	private TranscriptionServiceImpl service;

	@BeforeEach
	void setUp() throws Exception {
		properties.setEnabled(true);
		properties.setEnabledPsmIds(List.of(12));
		properties.setForwardServiceUser("vanstt");
		properties.setMaxConcurrent(1);
		when(mappings.countActiveMappings(501L, 12)).thenReturn(1L);
		when(logs.save(any())).thenAnswer(call -> {
			TranscriptionLog row = call.getArgument(0);
			row.setLogId(1042L);
			return row;
		});
		when(algoSuite.transcribe(any(), any())).thenReturn(new Extraction(new JsonObject(), "alg-9"));
		service = new TranscriptionServiceImpl(properties, new ExtractRequestValidator(properties), algoSuite,
				new AlgoSuiteMapper(Clock.systemUTC()), central, new TranscriptionLogger(logs), logs, mappings,
				requestConnection, 20);
	}

	private static ExtractRequest textRequest() {
		ExtractRequest request = new ExtractRequest();
		request.setText("fever for 3 days");
		request.setProviderServiceMapID("12");
		request.setServiceLine("MMU");
		request.setStage("DOCTOR");
		request.setVisitCategory("GENERAL_OPD");
		request.setBeneficiaryRegID("7001");
		request.setVisitCode("30012345678901");
		return request;
	}

	private void assertRefused(ExtractRequest request, Caller caller, TranscriptionErrorCode code) {
		assertThatThrownBy(() -> service.extract(request, caller)).isInstanceOfSatisfying(
				TranscriptionException.class, e -> assertThat(e.getCode()).isEqualTo(code));
	}

	@Test
	void returnsTheDraftAndWritesOneRowWithoutClinicalText() throws Exception {
		JsonObject data = service.extract(textRequest(), DOCTOR);

		assertThat(data.get("logId").getAsLong()).isEqualTo(1042);
		assertThat(data.get("schemaVersion").getAsString()).isEqualTo("amrit-clinical-v1");
		assertThat(data.getAsJsonObject("clinical").keySet()).hasSize(16);
		verify(algoSuite).transcribe(any(), eq("1042"));
		TranscriptionLog row = lastRow();
		assertThat(row.getStatus()).isEqualTo("SUCCESS");
		assertThat(row.getRequestedBy()).isEqualTo(501);
		assertThat(row.getVisitCategory()).isEqualTo("GENERAL_OPD");
		assertThat(row.getInputMode()).isEqualTo("TEXT");
		assertThat(row.getProviderRequestId()).isEqualTo("alg-9");
		assertThat(row.toString()).doesNotContain("fever");
	}

	private TranscriptionLog lastRow() {
		ArgumentCaptor<TranscriptionLog> row = ArgumentCaptor.forClass(TranscriptionLog.class);
		verify(logs, atLeastOnce()).save(row.capture());
		return row.getValue();
	}

	@Test
	void freesTheDatabaseConnectionBeforeCallingAnotherServer() throws Exception {
		service.extract(textRequest(), DOCTOR);
		InOrder direct = inOrder(logs, requestConnection, algoSuite);
		direct.verify(logs).save(any());
		direct.verify(requestConnection).release();
		direct.verify(algoSuite).transcribe(any(), any());

		properties.setMode(TranscriptionProperties.Mode.FORWARD);
		service.extract(textRequest(), DOCTOR);
		InOrder forward = inOrder(requestConnection, central);
		forward.verify(requestConnection, times(2)).release();
		forward.verify(central).extract(any(), any());
	}

	@Test
	void recordsAFailureWithItsCode() throws Exception {
		when(algoSuite.transcribe(any(), any())).thenThrow(
				new TranscriptionException(TranscriptionErrorCode.STT_NO_SPEECH, "none", "alg-10"));

		assertRefused(textRequest(), DOCTOR, TranscriptionErrorCode.STT_NO_SPEECH);
		assertThat(lastRow().getStatus()).isEqualTo("FAILED");
		assertThat(lastRow().getErrorCode()).isEqualTo("STT_NO_SPEECH");
		assertThat(lastRow().getProviderRequestId()).isEqualTo("alg-10");
	}

	@Test
	void worksWithoutTheLogTable() throws Exception {
		doThrow(new DataAccessResourceFailureException("no table")).when(logs).save(any());

		assertThat(service.extract(textRequest(), DOCTOR).get("logId").isJsonNull()).isTrue();
	}

	@Test
	void refusesWhenOffOrNotAPilotFacility() {
		ExtractRequest elsewhere = textRequest();
		elsewhere.setProviderServiceMapID("13");
		assertRefused(elsewhere, DOCTOR, TranscriptionErrorCode.STT_DISABLED);
		properties.setEnabled(false);
		assertRefused(textRequest(), DOCTOR, TranscriptionErrorCode.STT_DISABLED);
		verifyNoInteractions(algoSuite, logs);
	}

	@Test
	void refusesUsersNotMappedToTheFacility() {
		assertRefused(textRequest(), new Caller(502, "other"), TranscriptionErrorCode.STT_FORBIDDEN);
		assertRefused(textRequest(), new Caller(null, null), TranscriptionErrorCode.STT_FORBIDDEN);
		verifyNoInteractions(algoSuite, logs);
	}

	@Test
	void requiresExactlyOneInput() {
		ExtractRequest neither = textRequest();
		neither.setText(" ");
		assertRefused(neither, DOCTOR, TranscriptionErrorCode.STT_VALIDATION);
		ExtractRequest both = textRequest();
		both.setFile(audio("audio/wav", 10));
		assertRefused(both, DOCTOR, TranscriptionErrorCode.STT_VALIDATION);
		ExtractRequest tooLong = textRequest();
		tooLong.setText("x".repeat(20_001));
		assertRefused(tooLong, DOCTOR, TranscriptionErrorCode.STT_VALIDATION);
	}

	private static MockMultipartFile audio(String type, int size) {
		return new MockMultipartFile("file", "Ravi Kumar.wav", type, new byte[size]);
	}

	private static ExtractRequest audioRequest(String type, int size) {
		ExtractRequest request = textRequest();
		request.setText(null);
		request.setFile(audio(type, size));
		return request;
	}

	@ParameterizedTest
	@CsvSource({ "audio/x-wav,audio/wav", "audio/x-m4a,audio/m4a", "audio/ogg;codecs=opus,audio/ogg",
			"audio/mpeg,audio/mpeg" })
	void sendsAudioUnderATypeAlgoSuiteAccepts(String type, String sent) throws Exception {
		service.extract(audioRequest(type, 10), DOCTOR);

		ArgumentCaptor<DictationInput> input = ArgumentCaptor.forClass(DictationInput.class);
		verify(algoSuite).transcribe(input.capture(), any());
		assertThat(input.getValue().contentType()).isEqualTo(sent);
		assertThat(input.getValue().fileName()).doesNotContain("Ravi");
		assertThat(lastRow().getAudioSizeBytes()).isEqualTo(10);
	}

	@Test
	void refusesOtherTypesAndLargeFiles() {
		assertRefused(audioRequest("audio/webm", 10), DOCTOR, TranscriptionErrorCode.STT_UNSUPPORTED_MEDIA);
		assertRefused(audioRequest(null, 10), DOCTOR, TranscriptionErrorCode.STT_UNSUPPORTED_MEDIA);
		properties.setMaxFileSizeMb(1);
		assertRefused(audioRequest("audio/wav", 1024 * 1024 + 1), DOCTOR, TranscriptionErrorCode.STT_FILE_TOO_LARGE);
	}

	@Test
	void refusesMissingOrBadFields() {
		for (String bad : new String[] { null, "", "abc", "0", "-1" }) {
			ExtractRequest request = textRequest();
			request.setBeneficiaryRegID(bad);
			assertRefused(request, DOCTOR, TranscriptionErrorCode.STT_VALIDATION);
			ExtractRequest facility = textRequest();
			facility.setProviderServiceMapID(bad);
			assertRefused(facility, DOCTOR, TranscriptionErrorCode.STT_VALIDATION);
		}
		ExtractRequest line = textRequest();
		line.setServiceLine("104");
		assertRefused(line, DOCTOR, TranscriptionErrorCode.STT_VALIDATION);
	}

	@Test
	void onlyANurseMayDictateBeforeThereIsAVisitCode() throws Exception {
		ExtractRequest request = textRequest();
		request.setVisitCode(null);
		assertRefused(request, DOCTOR, TranscriptionErrorCode.STT_VALIDATION);
		request.setStage("NURSE");
		assertThat(service.extract(request, DOCTOR).has("clinical")).isTrue();
	}

	@Test
	void aCallThatGetsNoSlotFailsFast() throws Exception {
		CountDownLatch running = new CountDownLatch(1);
		CountDownLatch finish = new CountDownLatch(1);
		when(algoSuite.transcribe(any(), any())).thenAnswer(call -> {
			running.countDown();
			finish.await();
			return new Extraction(new JsonObject(), null);
		});
		CompletableFuture<JsonObject> firstCall = CompletableFuture.supplyAsync(() -> {
			try {
				return service.extract(textRequest(), DOCTOR);
			} catch (TranscriptionException e) {
				throw new IllegalStateException(e);
			}
		});
		running.await();
		assertRefused(textRequest(), DOCTOR, TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
		finish.countDown();
		assertThat(firstCall.get().has("clinical")).isTrue();
		assertThat(service.extract(textRequest(), DOCTOR).has("clinical")).isTrue();
	}

	@Test
	void onlyTheVanServiceUserMaySpeakForAnotherUser() throws Exception {
		ExtractRequest request = textRequest();
		request.setRequestedBy("501");
		service.extract(request, VAN);
		assertThat(lastRow().getRequestedBy()).isEqualTo(501);

		assertRefused(request, new Caller(502, "other"), TranscriptionErrorCode.STT_FORBIDDEN);
		request.setRequestedBy("502");
		assertRefused(request, VAN, TranscriptionErrorCode.STT_FORBIDDEN);
	}

	@Test
	void forwardModeSendsTheCheckedRequestToCentral() throws Exception {
		properties.setMode(TranscriptionProperties.Mode.FORWARD);
		JsonObject answer = new JsonObject();
		when(central.extract(any(), any())).thenReturn(answer);

		assertThat(service.extract(textRequest(), DOCTOR)).isSameAs(answer);

		verify(central).extract(any(), eq(Map.of("providerServiceMapID", "12", "serviceLine", "MMU", "stage", "DOCTOR",
				"visitCategory", "GENERAL_OPD", "beneficiaryRegID", "7001", "visitCode", "30012345678901",
				"requestedBy", "501")));
		verifyNoInteractions(algoSuite, logs);
		service.feedback("7", "{\"accepted\":1,\"edited\":0,\"rejected\":0}", DOCTOR);
		verify(central).feedback(eq(7L), any());
	}

	@Test
	void statusShowsTheLimitsAndWhetherTheFacilityIsOn() throws Exception {
		assertThat(service.status("12", DOCTOR)).hasToString("{\"enabled\":true,\"inputModes\":[\"AUDIO\",\"TEXT\"],"
				+ "\"maxAudioSeconds\":180,\"maxFileSizeMb\":25}");
		properties.setEnabled(false);
		assertThat(service.status("12", DOCTOR).get("enabled").getAsBoolean()).isFalse();
		assertThatThrownBy(() -> service.status("13", DOCTOR)).isInstanceOf(TranscriptionException.class);
	}

	private TranscriptionLog storedRow() {
		TranscriptionLog row = new TranscriptionLog();
		row.setLogId(1042L);
		row.setRequestedBy(501);
		when(logs.findById(1042L)).thenReturn(Optional.of(row));
		return row;
	}

	@Test
	void feedbackStoresTheCountsOfTheUsersOwnDictation() throws Exception {
		TranscriptionLog row = storedRow();

		service.feedback("1042", "{\"accepted\":5,\"edited\":1,\"rejected\":0}", DOCTOR);

		assertThat(row.getAcceptedCount()).isEqualTo(5);
		assertThat(row.getEditedCount()).isEqualTo(1);
		assertThat(row.getRejectedCount()).isZero();
	}

	@Test
	void feedbackRefusesOtherUsersRowsAndMissingRows() {
		storedRow();
		String counts = "{\"accepted\":5,\"edited\":1,\"rejected\":0}";
		assertThatThrownBy(() -> service.feedback("1042", counts, new Caller(502, "other")))
				.hasMessage("logId is not valid");
		assertThatThrownBy(() -> service.feedback("9", counts, DOCTOR)).hasMessage("logId is not valid");
		verify(logs, never()).save(any());
	}

	@ParameterizedTest
	@ValueSource(strings = { "[]", "not json", "{}", "{\"accepted\":-1,\"edited\":0,\"rejected\":0}",
			"{\"accepted\":\"x\",\"edited\":0,\"rejected\":0}" })
	void feedbackRefusesABadBody(String body) {
		assertThatThrownBy(() -> service.feedback("1042", body, DOCTOR)).isInstanceOf(TranscriptionException.class);
		verify(logs, never()).findById(anyLong());
	}
}
