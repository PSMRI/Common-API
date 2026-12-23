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

package com.iemr.common.service.customization;

/**
 * Consent review queue for the admin / grievance officer (Consent-API feature 021, A11–A14): withdrawal reviews and
 * erasure requests. The caller must belong to the service provider; Consent-API records the decisions.
 */
public interface ConsentRightsService {

	/** A11: {serviceProviderId, status?, type?, page?, size?}. */
	String list(String request, Integer userId, String authorization) throws Exception;

	/** A12: {serviceProviderId, referenceNo}. */
	String get(String request, Integer userId, String authorization) throws Exception;

	/** A13: {serviceProviderId, referenceNo, decision, legalReason?, note?}. */
	String decide(String request, Integer userId, String idempotencyKey, String authorization) throws Exception;

	/** A14: {serviceProviderId, referenceNo, note}. */
	String complete(String request, Integer userId, String idempotencyKey, String authorization) throws Exception;
}
