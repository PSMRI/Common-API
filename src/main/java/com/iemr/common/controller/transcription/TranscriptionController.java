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

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.google.gson.JsonObject;
import com.iemr.common.service.transcription.Caller;
import com.iemr.common.service.transcription.ExtractRequest;
import com.iemr.common.service.transcription.TranscriptionErrorCode;
import com.iemr.common.service.transcription.TranscriptionException;
import com.iemr.common.service.transcription.TranscriptionService;
import com.iemr.common.utils.JwtUtil;
import com.iemr.common.utils.response.OutputResponse;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Clinical dictation for the MMU and TM screens. Errors are OutputResponse with statusCode 5000 and
 * {@code data = {"code": "STT_...", "message": "..."}}; the UI branches on the code.
 */
@RestController
@RequestMapping(value = "/transcription/v1", headers = "Authorization", produces = MediaType.APPLICATION_JSON_VALUE)
public class TranscriptionController {

	private final Logger logger = LoggerFactory.getLogger(TranscriptionController.class);

	private final TranscriptionService transcriptionService;

	private final JwtUtil jwtUtil;

	public TranscriptionController(TranscriptionService transcriptionService, JwtUtil jwtUtil) {
		this.transcriptionService = transcriptionService;
		this.jwtUtil = jwtUtil;
	}

	private interface Call {
		JsonObject run(Caller caller) throws TranscriptionException;
	}

	@Operation(summary = "Whether dictation is enabled for the facility, and the recording limits")
	@GetMapping("/status")
	public byte[] status(@RequestParam(required = false) String providerServiceMapID, HttpServletRequest request) {
		return answer("status", request, caller -> transcriptionService.status(providerServiceMapID, caller));
	}

	@Operation(summary = "Turn one recording or typed note into a clinical draft", description = "Send either file "
			+ "(audio/wav, mpeg, mp4, m4a, flac or ogg, up to 25 MB) or text (up to 20,000 characters). visitCode may "
			+ "be left out when stage is NURSE. The draft is in the amrit-clinical-v1 format. Errors have statusCode "
			+ "5000 and data.code STT_DISABLED, STT_FORBIDDEN, STT_VALIDATION, STT_UNSUPPORTED_MEDIA, "
			+ "STT_FILE_TOO_LARGE, STT_NO_SPEECH, STT_EMPTY_RESULT or STT_PROVIDER_UNAVAILABLE.")
	@PostMapping(value = "/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public byte[] extract(@ModelAttribute ExtractRequest extractRequest, HttpServletRequest request) {
		return answer("extract", request, caller -> transcriptionService.extract(extractRequest, caller));
	}

	@Operation(summary = "Record how many draft items were accepted, edited and rejected", description = "Body: "
			+ "{\"accepted\": 5, \"edited\": 1, \"rejected\": 0}. Sent after the visit is saved.")
	@PostMapping(value = "/extract/{logId}/feedback", consumes = MediaType.APPLICATION_JSON_VALUE)
	public byte[] feedback(@PathVariable String logId, @RequestBody String body, HttpServletRequest request) {
		return answer("feedback", request, caller -> transcriptionService.feedback(logId, body, caller));
	}

	/** The answer as bytes: Spring writes the start of a String answer, so clinical text, to the log at DEBUG. */
	private byte[] answer(String endpoint, HttpServletRequest request, Call call) {
		return answerText(endpoint, request, call).getBytes(StandardCharsets.UTF_8);
	}

	private String answerText(String endpoint, HttpServletRequest request, Call call) {
		Caller caller = new Caller(jwtUtil.getUserIdFromRequest(request), jwtUtil.getUsernameFromRequest(request));
		try {
			OutputResponse response = new OutputResponse();
			response.setResponse(call.run(caller).toString());
			// Nulls are part of the draft format: every field is present in every item.
			return response.toStringWithSerializeNulls();
		} catch (TranscriptionException e) {
			logger.warn("Transcription {} refused: {}", endpoint, e.getCode());
			return error(e.getCode(), e.getMessage());
		} catch (RuntimeException e) {
			// The type only: a message could quote what was dictated.
			logger.error("Transcription {} failed: {}", endpoint, e.getClass().getName());
			return error(TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE,
					TranscriptionErrorCode.STT_PROVIDER_UNAVAILABLE.getMessage());
		}
	}

	/** The error body of these endpoints. */
	public static String error(TranscriptionErrorCode code, String message) {
		JsonObject data = new JsonObject();
		data.addProperty("code", code.name());
		data.addProperty("message", message);
		OutputResponse response = new OutputResponse();
		response.setResponse(data.toString());
		response.setError(OutputResponse.GENERIC_FAILURE, message);
		return response.toString();
	}
}
