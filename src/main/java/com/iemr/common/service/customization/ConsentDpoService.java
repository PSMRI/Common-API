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

/** The DPO's consent audit tools (feature 023), forwarded to Consent-API A15–A16 after the DPO role is checked. */
public interface ConsentDpoService {

	/** A15: {serviceProviderId}; checks every consent audit-log entry. */
	String integrity(String request, Integer userId, String authorization) throws Exception;

	/** A16: {serviceProviderId, beneficiaryRegId}; one patient's consent records for an audit or regulator. */
	String export(String request, Integer userId, String authorization) throws Exception;
}
