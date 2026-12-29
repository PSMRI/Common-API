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

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.iemr.common.utils.exception.ConsentServiceUnavailableException;
import com.iemr.common.utils.exception.IEMRException;

/**
 * Feature 023. Only a user with one of the DPO roles ({@code consent.dpo.role-names}, comma-separated, default
 * {@code DPO}) under the service provider may check the audit log or export a patient's records. Nothing from the
 * export is logged.
 */
@Service
public class ConsentDpoServiceImpl implements ConsentDpoService {

	static final String NOT_ALLOWED = "Only the Data Protection Officer can use the consent audit tools";

	private final ConsentNoticeClient client;

	private final ConsentProjectAccess access;

	private final List<String> roleNames;

	public ConsentDpoServiceImpl(ConsentNoticeClient client, ConsentProjectAccess access,
			@Value("${consent.dpo.role-names:DPO}") String roleNames) {
		this.client = client;
		this.access = access;
		this.roleNames = Arrays.stream(roleNames.split(",")).map(String::trim).filter(name -> !name.isEmpty())
				.toList();
	}

	@Override
	public String integrity(String request, Integer userId, String authorization) throws IEMRException {
		dpo(request, userId);
		return forward(() -> client.auditIntegrity(authorization));
	}

	@Override
	public String export(String request, Integer userId, String authorization) throws IEMRException {
		JsonObject body = dpo(request, userId);
		Long benRegId = number(body, "beneficiaryRegId");
		if (benRegId == null || benRegId <= 0) {
			throw new IEMRException("beneficiaryRegId is required");
		}
		return forward(() -> client.dpoExport(benRegId, authorization));
	}

	/** The body, once the caller is checked to hold a DPO role under its service provider. */
	private JsonObject dpo(String request, Integer userId) throws IEMRException {
		JsonObject body = parse(request);
		Long serviceProviderId = number(body, "serviceProviderId");
		if (serviceProviderId == null) {
			throw new IEMRException("serviceProviderId is required");
		}
		try {
			access.requireProviderRole(userId, serviceProviderId.intValue(), roleNames);
		} catch (IEMRException e) {
			throw new IEMRException(NOT_ALLOWED);
		}
		return body;
	}

	private static String forward(Call call) throws IEMRException {
		try {
			JsonElement data = call.run();
			return data == null ? null : data.toString();
		} catch (ConsentServiceUnavailableException e) {
			throw new IEMRException(e.getMessage());
		}
	}

	private static JsonObject parse(String request) throws IEMRException {
		JsonElement element;
		try {
			element = request == null ? null : JsonParser.parseString(request);
		} catch (JsonParseException e) {
			throw new IEMRException("Invalid request body");
		}
		if (element == null || !element.isJsonObject()) {
			throw new IEMRException("Request body is required");
		}
		return element.getAsJsonObject();
	}

	private static Long number(JsonObject body, String field) throws IEMRException {
		if (!body.has(field) || body.get(field).isJsonNull()) {
			return null;
		}
		try {
			return body.get(field).getAsLong();
		} catch (RuntimeException e) {
			throw new IEMRException(field + " must be a number");
		}
	}

	/** A Consent-API call. */
	@FunctionalInterface
	private interface Call {
		JsonElement run() throws IEMRException;
	}
}
