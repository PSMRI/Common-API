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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

import com.iemr.common.data.transcription.TranscriptionLog;
import com.iemr.common.repository.transcription.TranscriptionLogRepository;

/** Writes the audit row of a dictation. A failed write is reported and never fails the dictation. */
@Component
public class TranscriptionLogger {

	private static final int MAX_PROVIDER_REQUEST_ID = 64;

	private final Logger logger = LoggerFactory.getLogger(TranscriptionLogger.class);

	private final TranscriptionLogRepository repository;

	public TranscriptionLogger(TranscriptionLogRepository repository) {
		this.repository = repository;
	}

	/** Saves the row before the provider is called, because its ID goes out as the request ID. */
	TranscriptionLog start(TranscriptionLog row) {
		row.setStatus("STARTED");
		return save(row);
	}

	void finish(TranscriptionLog row, String providerRequestId, TranscriptionErrorCode error, long latencyMs) {
		row.setStatus(error == null ? "SUCCESS" : "FAILED");
		row.setErrorCode(error == null ? null : error.name());
		row.setLatencyMs((int) latencyMs);
		if (providerRequestId != null && providerRequestId.length() > MAX_PROVIDER_REQUEST_ID) {
			row.setProviderRequestId(providerRequestId.substring(0, MAX_PROVIDER_REQUEST_ID));
		} else {
			row.setProviderRequestId(providerRequestId);
		}
		logger.info("Dictation {}: logId={}, input={}, error={}, latencyMs={}, providerRequestId={}", row.getStatus(),
				row.getLogId(), row.getInputMode(), row.getErrorCode(), latencyMs, row.getProviderRequestId());
		if (row.getLogId() != null) {
			save(row);
		}
	}

	private TranscriptionLog save(TranscriptionLog row) {
		try {
			return repository.save(row);
		} catch (DataAccessException | TransactionException e) {
			logger.error("Dictation log row could not be saved: {}", e.getClass().getSimpleName());
			return row;
		}
	}
}
