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

/** One validated dictation: either audio with its real content type, or text. */
public record DictationInput(byte[] audio, String contentType, String text) {

	static DictationInput ofAudio(byte[] audio, String contentType) {
		return new DictationInput(audio, contentType, null);
	}

	static DictationInput ofText(String text) {
		return new DictationInput(null, null, text);
	}

	boolean isAudio() {
		return audio != null;
	}

	/** A neutral file name: the name on the user's device may hold patient details. */
	String fileName() {
		return "dictation." + contentType.substring(contentType.indexOf('/') + 1);
	}
}
