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
package com.iemr.common.data.transcription;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

/** One dictation sent to the speech provider. Holds no audio, text or clinical data. */
@Entity
@Table(name = "t_transcription_log")
@Data
public class TranscriptionLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "LogID")
	private Long logId;

	@Column(name = "ServiceLine")
	private String serviceLine;

	@Column(name = "Stage")
	private String stage;

	@Column(name = "VisitCategory")
	private String visitCategory;

	@Column(name = "ProviderServiceMapID")
	private Integer providerServiceMapId;

	@Column(name = "BeneficiaryRegID")
	private Long beneficiaryRegId;

	@Column(name = "VisitCode")
	private Long visitCode;

	@Column(name = "RequestedBy")
	private Integer requestedBy;

	@Column(name = "InputMode")
	private String inputMode;

	@Column(name = "AudioSizeBytes")
	private Long audioSizeBytes;

	@Column(name = "Provider")
	private String provider;

	@Column(name = "ProviderRequestID")
	private String providerRequestId;

	/** STARTED while the provider works, then SUCCESS or FAILED. */
	@Column(name = "Status")
	private String status;

	@Column(name = "ErrorCode")
	private String errorCode;

	@Column(name = "LatencyMs")
	private Integer latencyMs;

	@Column(name = "AcceptedCount")
	private Integer acceptedCount;

	@Column(name = "EditedCount")
	private Integer editedCount;

	@Column(name = "RejectedCount")
	private Integer rejectedCount;

	@Column(name = "CreatedBy", updatable = false)
	private String createdBy;

	@Column(name = "ModifiedBy")
	private String modifiedBy;
}
