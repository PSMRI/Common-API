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
 * Feature 023. Under the service provider, only a user with one of the {@code consent.dpo.role-names} may check the
 * audit log, and only a user with one of the {@code consent.dpo.export-role-names} may export a patient's records
 * (both comma-separated, default {@code DPO}). Nothing from the export is logged.
 */
@Service
public class ConsentDpoServiceImpl implements ConsentDpoService {

	static final String NOT_ALLOWED = "You do not have access to the consent audit tools";

	static final String EXPORT_NOT_ALLOWED = "You do not have access to export consent records";

	private final ConsentNoticeClient client;

	private final ConsentProjectAccess access;

	private final List<String> checkRoles;

	private final List<String> exportRoles;

	public ConsentDpoServiceImpl(ConsentNoticeClient client, ConsentProjectAccess access,
			@Value("${consent.dpo.role-names:DPO}") String checkRoles,
			@Value("${consent.dpo.export-role-names:DPO}") String exportRoles) {
		this.client = client;
		this.access = access;
		this.checkRoles = names(checkRoles);
		this.exportRoles = names(exportRoles);
	}

	private static List<String> names(String list) {
		return Arrays.stream(list.split(",")).map(String::trim).filter(name -> !name.isEmpty()).toList();
	}

	@Override
	public String integrity(String request, Integer userId, String authorization) throws IEMRException {
		allowed(request, userId, checkRoles, NOT_ALLOWED);
		return forward(() -> client.auditIntegrity(authorization));
	}

	@Override
	public String export(String request, Integer userId, String authorization) throws IEMRException {
		JsonObject body = allowed(request, userId, exportRoles, EXPORT_NOT_ALLOWED);
		Long benRegId = number(body, "beneficiaryRegId");
		if (benRegId == null || benRegId <= 0) {
			throw new IEMRException("beneficiaryRegId is required");
		}
		String reason = text(body, "reason");
		if (reason == null) {
			throw new IEMRException("Select a reason for the export");
		}
		return forward(() -> client.dpoExport(benRegId, reason, authorization));
	}

	/** The body, once the caller is checked to hold one of the roles under its service provider. */
	private JsonObject allowed(String request, Integer userId, List<String> roles, String refusal)
			throws IEMRException {
		JsonObject body = parse(request);
		Long serviceProviderId = number(body, "serviceProviderId");
		if (serviceProviderId == null) {
			throw new IEMRException("serviceProviderId is required");
		}
		try {
			access.requireProviderRole(userId, serviceProviderId.intValue(), roles);
		} catch (IEMRException e) {
			throw new IEMRException(refusal);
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

	/** The field's text, or null when it is missing or blank. */
	private static String text(JsonObject body, String field) {
		JsonElement value = body.get(field);
		if (value == null || !value.isJsonPrimitive() || value.getAsString().isBlank()) {
			return null;
		}
		return value.getAsString().trim();
	}

	/** A Consent-API call. */
	@FunctionalInterface
	private interface Call {
		JsonElement run() throws IEMRException;
	}
}
