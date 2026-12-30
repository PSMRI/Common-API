/*
 * AMRIT – Accessible Medical Records via Integrated Technologies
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

package com.iemr.common.service.customization;

/** Consent review queue: withdrawal reviews and erasure requests. The caller must belong to the service provider. */
public interface ConsentRightsService {

	/** The review queue. Body: {serviceProviderId, status?, type?, page?, size?}. */
	String list(String request, Integer userId, String authorization) throws Exception;

	/** One request in full. Body: {serviceProviderId, referenceNo}. */
	String get(String request, Integer userId, String authorization) throws Exception;

	/** Records the decision. Body: {serviceProviderId, referenceNo, decision, legalReason?, note?}. */
	String decide(String request, Integer userId, String idempotencyKey, String authorization) throws Exception;

	/** Marks the anonymisation or deletion done. Body: {serviceProviderId, referenceNo, note}. */
	String complete(String request, Integer userId, String idempotencyKey, String authorization) throws Exception;
}
