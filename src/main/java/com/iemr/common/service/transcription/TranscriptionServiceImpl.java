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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.iemr.common.data.transcription.TranscriptionLog;
import com.iemr.common.repository.transcription.TranscriptionLogRepository;
import com.iemr.common.repository.users.UserRoleMappingRepository;
import com.iemr.common.service.transcription.AlgoSuiteClient.Extraction;

@Service
public class TranscriptionServiceImpl implements TranscriptionService {

	private static final String PROVIDER = "ALGOSUITE";

	private static final String REQUESTED_BY = "requestedBy";

	private static final long SLOT_WAIT_MS = 10_000;

	private final TranscriptionProperties properties;

	private final ExtractRequestValidator validator;

	private final AlgoSuiteClient algoSuiteClient;

	private final AlgoSuiteMapper mapper;

	private final CentralTranscriptionClient centralClient;

	private final TranscriptionLogger transcriptionLogger;

	private final TranscriptionLogRepository logRepository;

	private final UserRoleMappingRepository userRoleMappingRepository;

	private final RequestConnection requestConnection;

	private final Semaphore slots;

	private final long slotWaitMs;

	@Autowired
	public TranscriptionServiceImpl(TranscriptionProperties properties, ExtractRequestValidator validator,
			AlgoSuiteClient algoSuiteClient, AlgoSuiteMapper mapper, CentralTranscriptionClient centralClient,
			TranscriptionLogger transcriptionLogger, TranscriptionLogRepository logRepository,
			UserRoleMappingRepository userRoleMappingRepository, RequestConnection requestConnection) {
		this(properties, validator, algoSuiteClient, mapper, centralClient, transcriptionLogger, logRepository,
				userRoleMappingRepository, requestConnection, SLOT_WAIT_MS);
	}

	TranscriptionServiceImpl(TranscriptionProperties properties, ExtractRequestValidator validator,
			AlgoSuiteClient algoSuiteClient, AlgoSuiteMapper mapper, CentralTranscriptionClient centralClient,
			TranscriptionLogger transcriptionLogger, TranscriptionLogRepository logRepository,
			UserRoleMappingRepository userRoleMappingRepository, RequestConnection requestConnection,
			long slotWaitMs) {
		this.properties = properties;
		this.validator = validator;
		this.algoSuiteClient = algoSuiteClient;
		this.mapper = mapper;
		this.centralClient = centralClient;
		this.transcriptionLogger = transcriptionLogger;
		this.logRepository = logRepository;
		this.userRoleMappingRepository = userRoleMappingRepository;
		this.requestConnection = requestConnection;
		this.slots = new Semaphore(properties.getMaxConcurrent(), true);
		this.slotWaitMs = slotWaitMs;
	}

	@Override
	public JsonObject status(String providerServiceMapId, Caller caller) throws TranscriptionException {
		Integer psmId = ExtractRequestValidator.providerServiceMapId(providerServiceMapId);
		requireMapping(caller.userId(), psmId);
		JsonObject status = new JsonObject();
		status.addProperty("enabled", properties.isEnabledFor(psmId));
		status.add("inputModes", new Gson().toJsonTree(properties.getInputModes()));
		status.addProperty("maxAudioSeconds", properties.getMaxAudioSeconds());
		status.addProperty("maxFileSizeMb", properties.getMaxFileSizeMb());
		return status;
	}

	@Override
	public JsonObject extract(ExtractRequest request, Caller caller) throws TranscriptionException {
		Integer psmId = ExtractRequestValidator.providerServiceMapId(request.getProviderServiceMapID());
		if (!properties.isEnabledFor(psmId)) {
			throw new TranscriptionException(TranscriptionErrorCode.STT_DISABLED);
		}
		Integer requestedBy = clinician(request.getRequestedBy(), caller);
		requireMapping(requestedBy, psmId);
		ExtractRequestValidator.Details details = validator.details(request);
		DictationInput input = validator.input(request);
		if (properties.isForward()) {
			requestConnection.release();
			return centralClient.extract(input, forwardFields(psmId, details, requestedBy));
		}
		return extractDirect(input, newRow(psmId, details, input, requestedBy, caller.userName()));
	}

	private JsonObject extractDirect(DictationInput input, TranscriptionLog newRow) throws TranscriptionException {
		TranscriptionLog row = transcriptionLogger.start(newRow);
		requestConnection.release();
		String requestId = row.getLogId() == null ? UUID.randomUUID().toString() : row.getLogId().toString();
		long startedAt = System.nanoTime();
		boolean slotTaken = false;
		try {
			slotTaken = takeSlot();
			startedAt = System.nanoTime();
			Extraction extraction = algoSuiteClient.transcribe(input, requestId);
			long latencyMs = millisSince(startedAt);
			JsonObject data = new JsonObject();
			data.addProperty("logId", row.getLogId());
			data.addProperty("schemaVersion", AlgoSuiteMapper.SCHEMA_VERSION);
			data.add("clinical", mapper.map(extraction.extractedData()));
			transcriptionLogger.finish(row, extraction.providerRequestId(), null, latencyMs);
			return data;
		} catch (TranscriptionException e) {
			transcriptionLogger.finish(row, e.getProviderRequestId(), e.getCode(), millisSince(startedAt));
			throw e;
		} finally {
			if (slotTaken) {
				slots.release();
			}
		}
	}

	/** AlgoSuite allows a few calls at once per account; a call that waits too long for its turn fails fast. */
	private boolean takeSlot() throws TranscriptionException {
		try {
			if (slots.tryAcquire(slotWaitMs, TimeUnit.MILLISECONDS)) {
				return true;
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		throw new TranscriptionException(TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE);
	}

	@Override
	public JsonObject feedback(String logId, String body, Caller caller) throws TranscriptionException {
		JsonObject request = JsonFields.parseObject(body);
		if (request == null) {
			throw ExtractRequestValidator.invalid("The body must be a JSON object");
		}
		Integer id = ExtractRequestValidator.intId("logId", logId);
		int accepted = count(request, "accepted");
		int edited = count(request, "edited");
		int rejected = count(request, "rejected");
		Integer requestedBy = clinician(JsonFields.text(request, REQUESTED_BY), caller);
		if (requestedBy == null) {
			throw new TranscriptionException(TranscriptionErrorCode.STT_FORBIDDEN);
		}
		if (properties.isForward()) {
			JsonObject counts = new JsonObject();
			counts.addProperty("accepted", accepted);
			counts.addProperty("edited", edited);
			counts.addProperty("rejected", rejected);
			counts.addProperty(REQUESTED_BY, requestedBy);
			requestConnection.release();
			return centralClient.feedback(id, counts);
		}
		TranscriptionLog row = logRepository.findById(id.longValue()).orElse(null);
		// The same answer for a missing row and for someone else's, so IDs cannot be probed.
		if (row == null || !requestedBy.equals(row.getRequestedBy())) {
			throw ExtractRequestValidator.invalid("logId is not valid");
		}
		row.setAcceptedCount(accepted);
		row.setEditedCount(edited);
		row.setRejectedCount(rejected);
		row.setModifiedBy(caller.userName());
		logRepository.save(row);
		JsonObject saved = new JsonObject();
		saved.addProperty("logId", row.getLogId());
		return saved;
	}

	private static int count(JsonObject request, String name) throws TranscriptionException {
		try {
			int count = Integer.parseInt(String.valueOf(JsonFields.text(request, name)));
			if (count >= 0) {
				return count;
			}
		} catch (NumberFormatException e) {
			// answered below, like negative counts
		}
		throw ExtractRequestValidator.invalid(name + " must be a number, 0 or more");
	}

	/** Who dictated: the caller, or the user a van laptop's service user names. */
	private Integer clinician(String requestedBy, Caller caller) throws TranscriptionException {
		String serviceUser = properties.getForwardServiceUser();
		boolean fromVan = !serviceUser.isBlank() && serviceUser.equalsIgnoreCase(caller.userName());
		if (fromVan && requestedBy != null && !requestedBy.isBlank()) {
			return ExtractRequestValidator.intId(REQUESTED_BY, requestedBy);
		}
		return caller.userId();
	}

	private void requireMapping(Integer userId, Integer psmId) throws TranscriptionException {
		if (userId == null || userRoleMappingRepository.countActiveMappings(userId.longValue(), psmId) == 0) {
			throw new TranscriptionException(TranscriptionErrorCode.STT_FORBIDDEN);
		}
	}

	private static Map<String, String> forwardFields(Integer psmId, ExtractRequestValidator.Details details,
			Integer requestedBy) {
		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("providerServiceMapID", psmId.toString());
		fields.put("serviceLine", details.serviceLine());
		fields.put("stage", details.stage());
		fields.put("visitCategory", details.visitCategory());
		fields.put("beneficiaryRegID", details.beneficiaryRegId().toString());
		fields.put("visitCode", details.visitCode() == null ? null : details.visitCode().toString());
		fields.put(REQUESTED_BY, requestedBy.toString());
		fields.values().removeIf(value -> value == null);
		return fields;
	}

	private static TranscriptionLog newRow(Integer psmId, ExtractRequestValidator.Details details,
			DictationInput input, Integer requestedBy, String userName) {
		TranscriptionLog row = new TranscriptionLog();
		row.setServiceLine(details.serviceLine());
		row.setStage(details.stage());
		row.setVisitCategory(details.visitCategory());
		row.setProviderServiceMapId(psmId);
		row.setBeneficiaryRegId(details.beneficiaryRegId());
		row.setVisitCode(details.visitCode());
		row.setRequestedBy(requestedBy);
		row.setInputMode(input.isAudio() ? "AUDIO" : "TEXT");
		row.setAudioSizeBytes(input.isAudio() ? (long) input.audio().length : null);
		row.setProvider(PROVIDER);
		row.setCreatedBy(userName);
		return row;
	}

	private static long millisSince(long startedAt) {
		return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
	}
}
