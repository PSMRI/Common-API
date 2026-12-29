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

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.iemr.common.utils.RestTemplateUtil;
import com.iemr.common.utils.exception.ConsentConfigConflictException;
import com.iemr.common.utils.exception.ConsentServiceUnavailableException;
import com.iemr.common.utils.exception.IEMRException;

/**
 * Calls Consent-API's admin endpoints: the Admin "Consent message" tab (A6–A8, feature 006) and the legacy consent
 * upload (A9–A10, feature 008). Sends the
 * caller's Authorization (as {@link ConsentMastersClient}), the {@code Idempotency-Key} and the service key that
 * Consent-API requires on {@code /consent/v1/admin/**}. Neither the key nor any body is logged.
 */
@Component
public class ConsentNoticeClient {

	static final String SERVICE_KEY_HEADER = "X-Consent-Service-Key";

	static final String LIST_PATH = "/consent/v1/admin/projects/{projectId}/notices";

	static final String DRAFT_PATH = LIST_PATH + "/{context}/draft";

	static final String PUBLISH_PATH = LIST_PATH + "/{context}/publish";

	static final String LEGACY_BATCHES_PATH = "/consent/v1/admin/legacy/batches";

	static final String LEGACY_IMPORT_PATH = LEGACY_BATCHES_PATH + "/{batchId}/import";

	static final String RIGHTS_PATH = "/consent/v1/admin/rights-requests";

	static final String RIGHTS_LIST_PATH = RIGHTS_PATH + "?status={status}&type={type}&page={page}&size={size}";

	static final String RIGHTS_ONE_PATH = RIGHTS_PATH + "/{referenceNo}";

	static final String AUDIT_INTEGRITY_PATH = "/consent/v1/admin/audit-log/integrity";

	static final String DPO_EXPORT_PATH = "/consent/v1/admin/principals/{benRegId}/export?reason={reason}";

	private static final String STALE_VERSION = "STALE_VERSION";

	private final RestTemplate restTemplate;

	/** For the audit tools, which can take much longer than the other calls. */
	private final RestTemplate auditRestTemplate;

	private final String baseUrl;

	private final String serviceKey;

	@Autowired
	public ConsentNoticeClient(@Value("${consent-api-url:}") String baseUrl,
			@Value("${consent-api.service-key:}") String serviceKey,
			@Value("${consent-api.timeout-ms:5000}") int timeoutMs,
			@Value("${consent-api.audit-timeout-ms:55000}") int auditTimeoutMs) {
		this(buildRestTemplate(timeoutMs), buildRestTemplate(auditTimeoutMs), baseUrl, serviceKey);
	}

	ConsentNoticeClient(RestTemplate restTemplate, RestTemplate auditRestTemplate, String baseUrl,
			String serviceKey) {
		this.restTemplate = restTemplate;
		this.auditRestTemplate = auditRestTemplate;
		String trimmed = baseUrl == null ? "" : baseUrl.trim();
		this.baseUrl = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
		this.serviceKey = serviceKey == null ? "" : serviceKey;
	}

	private static RestTemplate buildRestTemplate(int timeoutMs) {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(timeoutMs);
		factory.setReadTimeout(timeoutMs);
		return new RestTemplate(factory);
	}

	/** A6: the project's message entries. */
	public JsonElement list(Integer projectId, String authorization) throws IEMRException {
		return call(HttpMethod.GET, LIST_PATH, null, null, authorization, projectId);
	}

	/** A7: saves the English draft. */
	public JsonElement saveDraft(Integer projectId, String context, String body, String idempotencyKey,
			String authorization) throws IEMRException {
		return call(HttpMethod.PUT, DRAFT_PATH, body, idempotencyKey, authorization, projectId, context);
	}

	/** A8: publishes the draft. */
	public JsonElement publish(Integer projectId, String context, String body, String idempotencyKey,
			String authorization) throws IEMRException {
		return call(HttpMethod.POST, PUBLISH_PATH, body, idempotencyKey, authorization, projectId, context);
	}

	/** A9: checks the rows of a legacy file and stores the batch. */
	public JsonElement checkLegacy(String body, String idempotencyKey, String authorization) throws IEMRException {
		return call(HttpMethod.POST, LEGACY_BATCHES_PATH, body, idempotencyKey, authorization);
	}

	/** A10: imports the valid rows of a checked batch; "Batch already imported" comes back as an IEMRException. */
	public JsonElement importLegacy(String batchId, String idempotencyKey, String authorization)
			throws IEMRException {
		return call(HttpMethod.POST, LEGACY_IMPORT_PATH, "{}", idempotencyKey, authorization, batchId);
	}

	/** A11: the review queue; blank status or type = all. */
	public JsonElement rightsList(String status, String type, int page, int size, String authorization)
			throws IEMRException {
		return call(HttpMethod.GET, RIGHTS_LIST_PATH, null, null, authorization, status == null ? "" : status,
				type == null ? "" : type, page, size);
	}

	/** A12: one request in full. */
	public JsonElement rightsDetail(String referenceNo, String authorization) throws IEMRException {
		return call(HttpMethod.GET, RIGHTS_ONE_PATH, null, null, authorization, referenceNo);
	}

	/** A13: the decision. */
	public JsonElement rightsDecide(String referenceNo, String body, String idempotencyKey, String authorization)
			throws IEMRException {
		return call(HttpMethod.POST, RIGHTS_ONE_PATH + "/decision", body, idempotencyKey, authorization, referenceNo);
	}

	/** A15 (feature 023): the audit-log integrity check. */
	public JsonElement auditIntegrity(String authorization) throws IEMRException {
		return call(auditRestTemplate, HttpMethod.GET, AUDIT_INTEGRITY_PATH, null, null, authorization);
	}

	/** A16 (feature 023): one patient's records for the DPO; Consent-API checks and audits the reason. */
	public JsonElement dpoExport(Long benRegId, String reason, String authorization) throws IEMRException {
		return call(auditRestTemplate, HttpMethod.GET, DPO_EXPORT_PATH, null, null, authorization, benRegId,
				reason);
	}

	/** A14: the anonymisation or deletion was done. */
	public JsonElement rightsComplete(String referenceNo, String body, String idempotencyKey, String authorization)
			throws IEMRException {
		return call(HttpMethod.POST, RIGHTS_ONE_PATH + "/completion", body, idempotencyKey, authorization,
				referenceNo);
	}

	private JsonElement call(HttpMethod method, String path, String body, String idempotencyKey,
			String authorization, Object... variables) throws IEMRException {
		return call(restTemplate, method, path, body, idempotencyKey, authorization, variables);
	}

	/**
	 * @return Consent-API's {@code data}
	 * @throws ConsentConfigConflictException     on 409 STALE_VERSION
	 * @throws IEMRException                      on any other refusal, with Consent-API's message
	 * @throws ConsentServiceUnavailableException when Consent-API is not configured, unreachable or failing
	 */
	private JsonElement call(RestTemplate template, HttpMethod method, String path, String body,
			String idempotencyKey, String authorization, Object... variables) throws IEMRException {
		if (baseUrl.isEmpty() || serviceKey.isBlank()) {
			throw new ConsentServiceUnavailableException();
		}
		HttpHeaders headers = new HttpHeaders();
		headers.addAll(RestTemplateUtil.createRequestEntity(null, authorization).getHeaders());
		headers.set(SERVICE_KEY_HEADER, serviceKey);
		if (idempotencyKey != null) {
			headers.set("Idempotency-Key", idempotencyKey);
		}
		try {
			ResponseEntity<String> response = template.exchange(baseUrl + path, method,
					new HttpEntity<>(body, headers), String.class, variables);
			JsonObject answer = parse(response.getBody());
			return answer == null ? null : answer.get("data");
		} catch (HttpStatusCodeException e) {
			if (e.getStatusCode().is5xxServerError()) {
				throw new ConsentServiceUnavailableException(e);
			}
			JsonObject answer = parse(e.getResponseBodyAsString());
			JsonObject error = object(answer, "error");
			boolean conflict = e.getStatusCode().value() == HttpStatus.CONFLICT.value();
			if (conflict && STALE_VERSION.equals(text(error, "code"))) {
				throw new ConsentConfigConflictException();
			}
			throw new IEMRException(message(answer, error));
		} catch (RestClientException e) {
			throw new ConsentServiceUnavailableException(e);
		}
	}

	/** Consent-API's message, or its first field detail ("body: must not be blank") when there is one. */
	private static String message(JsonObject answer, JsonObject error) {
		JsonElement details = error == null ? null : error.get("details");
		if (details != null && details.isJsonArray() && !details.getAsJsonArray().isEmpty()
				&& details.getAsJsonArray().get(0).isJsonObject()) {
			JsonObject detail = details.getAsJsonArray().get(0).getAsJsonObject();
			return text(detail, "field") + ": " + text(detail, "message");
		}
		String message = text(answer, "message");
		return message != null ? message : "Consent service refused the request";
	}

	private static JsonObject object(JsonObject parent, String key) {
		JsonElement value = parent == null ? null : parent.get(key);
		return value != null && value.isJsonObject() ? value.getAsJsonObject() : null;
	}

	private static String text(JsonObject parent, String key) {
		JsonElement value = parent == null ? null : parent.get(key);
		return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
	}

	private static JsonObject parse(String body) {
		try {
			JsonElement element = body == null || body.isBlank() ? null : JsonParser.parseString(body);
			return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
		} catch (JsonParseException e) {
			return null;
		}
	}
}
