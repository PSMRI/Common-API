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

/** The DPO's consent audit tools, forwarded to Consent-API after the DPO role is checked. */
public interface ConsentDpoService {

	/** Checks every consent audit-log entry. Body: {serviceProviderId}. */
	String integrity(String request, Integer userId, String authorization) throws Exception;

	/** One patient's consent records. Body: {serviceProviderId, beneficiaryRegId, reason}. */
	String export(String request, Integer userId, String authorization) throws Exception;
}
