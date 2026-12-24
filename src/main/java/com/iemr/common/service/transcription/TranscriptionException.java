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

/** A dictation request that failed with one of the documented codes. The message is safe to show to the user. */
public class TranscriptionException extends Exception {

	private static final long serialVersionUID = 1L;

	private final TranscriptionErrorCode code;

	private final String providerRequestId;

	public TranscriptionException(TranscriptionErrorCode code) {
		this(code, code.getMessage(), null);
	}

	public TranscriptionException(TranscriptionErrorCode code, String message) {
		this(code, message, null);
	}

	TranscriptionException(TranscriptionErrorCode code, String message, String providerRequestId) {
		super(message);
		this.code = code;
		this.providerRequestId = providerRequestId;
	}

	public TranscriptionErrorCode getCode() {
		return code;
	}

	/** The provider's own request ID when the provider answered, otherwise null. */
	public String getProviderRequestId() {
		return providerRequestId;
	}
}
