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

import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Checks the parts of an extract request; every refusal carries the documented code. */
@Component
public class ExtractRequestValidator {

	static final int MAX_TEXT_LENGTH = 20_000;

	private static final Set<String> SERVICE_LINES = Set.of("MMU", "TM");

	private static final Set<String> STAGES = Set.of("NURSE", "DOCTOR");

	private static final Set<String> VISIT_CATEGORIES = Set.of("GENERAL_OPD", "ANC", "PNC", "NCD_CARE",
			"NCD_SCREENING");

	/** Accepted types; AlgoSuite refuses the x- names, so they are sent under their registered name. */
	private static final Map<String, String> AUDIO_TYPES = Map.of("audio/wav", "audio/wav", "audio/x-wav", "audio/wav",
			"audio/mpeg", "audio/mpeg", "audio/mp4", "audio/mp4", "audio/m4a", "audio/m4a", "audio/x-m4a", "audio/m4a",
			"audio/flac", "audio/flac", "audio/ogg", "audio/ogg");

	private final TranscriptionProperties properties;

	public ExtractRequestValidator(TranscriptionProperties properties) {
		this.properties = properties;
	}

	/** The identifiers and labels of a request, checked. */
	record Details(String serviceLine, String stage, String visitCategory, Long beneficiaryRegId, Long visitCode) {
	}

	Details details(ExtractRequest request) throws TranscriptionException {
		String stage = oneOf("stage", request.getStage(), STAGES, false);
		// A visit gets its code when the nurse saves, so a nurse's dictation may come before there is one.
		boolean visitCodeRequired = !"NURSE".equals(stage);
		return new Details(oneOf("serviceLine", request.getServiceLine(), SERVICE_LINES, true), stage,
				oneOf("visitCategory", request.getVisitCategory(), VISIT_CATEGORIES, false),
				id("beneficiaryRegID", request.getBeneficiaryRegID(), true),
				id("visitCode", request.getVisitCode(), visitCodeRequired));
	}

	DictationInput input(ExtractRequest request) throws TranscriptionException {
		MultipartFile file = request.getFile();
		boolean hasFile = file != null && !file.isEmpty();
		boolean hasText = request.getText() != null && !request.getText().isBlank();
		if (hasFile == hasText) {
			throw invalid("Send either a recording or text");
		}
		if (hasText) {
			String text = request.getText().trim();
			if (text.length() > MAX_TEXT_LENGTH) {
				throw invalid("text must be at most " + MAX_TEXT_LENGTH + " characters");
			}
			return DictationInput.ofText(text);
		}
		String type = file.getContentType() == null ? "" : file.getContentType().split(";", 2)[0].trim();
		String audioType = AUDIO_TYPES.get(type.toLowerCase(Locale.ENGLISH));
		if (audioType == null) {
			throw new TranscriptionException(TranscriptionErrorCode.STT_UNSUPPORTED_MEDIA);
		}
		if (file.getSize() > properties.getMaxFileSizeBytes()) {
			throw new TranscriptionException(TranscriptionErrorCode.STT_FILE_TOO_LARGE);
		}
		try {
			return DictationInput.ofAudio(file.getBytes(), audioType);
		} catch (IOException e) {
			throw invalid("The recording could not be read");
		}
	}

	static Integer providerServiceMapId(String value) throws TranscriptionException {
		return intId("providerServiceMapID", value);
	}

	static Integer intId(String name, String value) throws TranscriptionException {
		Long id = id(name, value, true);
		if (id > Integer.MAX_VALUE) {
			throw invalid(name + " is not valid");
		}
		return id.intValue();
	}

	private static Long id(String name, String value, boolean required) throws TranscriptionException {
		if (value == null || value.isBlank()) {
			if (required) {
				throw invalid(name + " is required");
			}
			return null;
		}
		try {
			long id = Long.parseLong(value.trim());
			if (id > 0) {
				return id;
			}
		} catch (NumberFormatException e) {
			// answered below, like zero and negative numbers
		}
		throw invalid(name + " is not valid");
	}

	private static String oneOf(String name, String value, Set<String> allowed, boolean required)
			throws TranscriptionException {
		if ((value == null || value.isBlank()) && !required) {
			return null;
		}
		if (value == null || !allowed.contains(value.trim())) {
			throw invalid(name + " must be one of " + String.join(", ", allowed.stream().sorted().toList()));
		}
		return value.trim();
	}

	static TranscriptionException invalid(String message) {
		return new TranscriptionException(TranscriptionErrorCode.STT_VALIDATION, message);
	}
}
