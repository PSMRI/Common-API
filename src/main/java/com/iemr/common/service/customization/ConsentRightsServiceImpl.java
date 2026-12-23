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

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.iemr.common.utils.exception.ConsentServiceUnavailableException;
import com.iemr.common.utils.exception.IEMRException;

/**
 * Forwards the consent review queue (A11–A14) to Consent-API with the service key, after checking the caller has an
 * active role under the service provider. Only the listed fields are forwarded; notes are never logged.
 */
@Service
public class ConsentRightsServiceImpl implements ConsentRightsService {

	static final String NOT_ALLOWED = "You are not allowed to review consent requests";

	private static final Pattern REFERENCE = Pattern.compile("^RR[0-9]{11}$");

	private final ConsentNoticeClient client;

	private final ConsentProjectAccess access;

	public ConsentRightsServiceImpl(ConsentNoticeClient client, ConsentProjectAccess access) {
		this.client = client;
		this.access = access;
	}

	@Override
	public String list(String request, Integer userId, String authorization) throws IEMRException {
		JsonObject body = member(request, userId);
		Integer page = integer(body, "page");
		Integer size = integer(body, "size");
		return forward(() -> client.rightsList(string(body, "status"), string(body, "type"),
				page == null ? 0 : page, size == null ? 20 : size, authorization));
	}

	@Override
	public String get(String request, Integer userId, String authorization) throws IEMRException {
		JsonObject body = member(request, userId);
		String ref = reference(body);
		return forward(() -> client.rightsDetail(ref, authorization));
	}

	@Override
	public String decide(String request, Integer userId, String idempotencyKey, String authorization)
			throws IEMRException {
		JsonObject body = member(request, userId);
		String ref = reference(body);
		String forward = pick(body, List.of("decision", "legalReason", "note"));
		return forward(() -> client.rightsDecide(ref, forward, idempotencyKey, authorization));
	}

	@Override
	public String complete(String request, Integer userId, String idempotencyKey, String authorization)
			throws IEMRException {
		JsonObject body = member(request, userId);
		String ref = reference(body);
		String forward = pick(body, List.of("note"));
		return forward(() -> client.rightsComplete(ref, forward, idempotencyKey, authorization));
	}

	/** The body, once the caller is checked to belong to its service provider. */
	private JsonObject member(String request, Integer userId) throws IEMRException {
		JsonObject body = parse(request);
		Integer serviceProviderId = integer(body, "serviceProviderId");
		if (serviceProviderId == null) {
			throw new IEMRException("serviceProviderId is required");
		}
		try {
			access.requireProviderMember(userId, serviceProviderId);
		} catch (IEMRException e) {
			throw new IEMRException(NOT_ALLOWED);
		}
		return body;
	}

	private static String reference(JsonObject body) throws IEMRException {
		String ref = string(body, "referenceNo");
		if (ref == null || !REFERENCE.matcher(ref).matches()) {
			throw new IEMRException("referenceNo is required");
		}
		return ref;
	}

	private static String pick(JsonObject from, List<String> fields) {
		JsonObject out = new JsonObject();
		fields.stream().filter(from::has).forEach(field -> out.add(field, from.get(field)));
		return out.toString();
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

	private static Integer integer(JsonObject body, String field) throws IEMRException {
		if (!body.has(field) || body.get(field).isJsonNull()) {
			return null;
		}
		try {
			return body.get(field).getAsInt();
		} catch (RuntimeException e) {
			throw new IEMRException(field + " must be a number");
		}
	}

	private static String string(JsonObject body, String field) {
		return body.has(field) && body.get(field).isJsonPrimitive() ? body.get(field).getAsString() : null;
	}

	/** A Consent-API call. */
	@FunctionalInterface
	private interface Call {
		JsonElement run() throws IEMRException;
	}
}
