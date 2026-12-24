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

/** Error codes of /transcription/v1; the UI branches on the name, the message is the default text. */
public enum TranscriptionErrorCode {
	STT_DISABLED("Dictation is not enabled for this facility"),
	STT_FORBIDDEN("You do not have access to this facility"),
	STT_VALIDATION("The request is not valid"),
	STT_UNSUPPORTED_MEDIA("This audio format is not supported"),
	STT_FILE_TOO_LARGE("The recording is too large"),
	STT_NO_SPEECH("No speech was heard in the recording"),
	STT_EMPTY_RESULT("No clinical details were found"),
	STT_PROVIDER_UNAVAILABLE("Dictation unavailable");

	private final String message;

	TranscriptionErrorCode(String message) {
		this.message = message;
	}

	public String getMessage() {
		return message;
	}
}
