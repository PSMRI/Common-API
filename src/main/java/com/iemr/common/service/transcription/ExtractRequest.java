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

import org.springframework.web.multipart.MultipartFile;

import lombok.Data;
import lombok.ToString;

/**
 * The parts of POST /transcription/v1/extract, as sent. Everything is text here so that a missing or badly typed
 * part is answered with STT_VALIDATION instead of a framework error.
 */
@Data
public class ExtractRequest {
	private MultipartFile file;
	@ToString.Exclude
	private String text;
	private String providerServiceMapID;
	private String serviceLine;
	private String stage;
	private String visitCategory;
	private String beneficiaryRegID;
	private String visitCode;
	/** Sent by the van laptops' service user only; ignored from anyone else. */
	private String requestedBy;
}
