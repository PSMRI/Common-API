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

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.iemr.common.data.customization.consent.ConsentConfigMasters.LanguageMaster;
import com.iemr.common.data.customization.consent.ConsentConfigMasters.PurposeMaster;
import com.iemr.common.data.customization.consent.ConsentContext;
import com.iemr.common.utils.RestTemplateUtil;
import com.iemr.common.utils.exception.ConsentServiceUnavailableException;

/**
 * Reads the purposes and languages a project can choose from out of Consent-API. The purposes come from Consent-API's
 * purpose master ({@code GET /consent/v1/purposes}, Consent-API feature 013), so a purpose that no central notice
 * covers, such as the TM purpose {@code P-TELE}, can still be chosen. An older Consent-API without that endpoint
 * (404) falls back to the purposes of the active notices (REGISTRATION and REVISIT) in the reference language.
 *
 * <p>Feature 018 (project languages): the languages come from Consent-API's language master
 * ({@code GET /consent/v1/languages}, API 23: English and the 22 scheduled languages, English and Hindi
 * mandatory), so a project can choose a language before its notice text is published. Each language keeps {@code hasNotice}: whether a
 * central notice (REGISTRATION or REVISIT) is published in it. An older Consent-API without API 23 (404) falls back to
 * the languages the active notices are published in, with English and Hindi marked mandatory.
 */
@Component
public class ConsentMastersClient {

	private static final String LANGUAGES_PATH = "/consent/v1/notices/active/languages?context={context}";
	private static final String NOTICE_PATH = "/consent/v1/notices/active?context={context}&lang={lang}";
	private static final String PURPOSES_PATH = "/consent/v1/purposes";
	private static final String LANGUAGE_MASTER_PATH = "/consent/v1/languages";

	/** The languages every project must offer when Consent-API does not say which (feature 018 FR-004). */
	public static final List<String> DEFAULT_MANDATORY_LANGUAGES = List.of("en", "hi");

	private final RestTemplate restTemplate;
	private final String baseUrl;
	private final String referenceLanguage;

	@Autowired
	public ConsentMastersClient(@Value("${consent-api-url:}") String baseUrl,
			@Value("${consent-api.reference-language:en}") String referenceLanguage,
			@Value("${consent-api.timeout-ms:5000}") int timeoutMs) {
		this(buildRestTemplate(timeoutMs), baseUrl, referenceLanguage);
	}

	ConsentMastersClient(RestTemplate restTemplate, String baseUrl, String referenceLanguage) {
		this.restTemplate = restTemplate;
		String trimmed = baseUrl == null ? "" : baseUrl.trim();
		this.baseUrl = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
		this.referenceLanguage = referenceLanguage;
	}

	private static RestTemplate buildRestTemplate(int timeoutMs) {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(timeoutMs);
		factory.setReadTimeout(timeoutMs);
		return new RestTemplate(factory);
	}

	/**
	 * @throws ConsentServiceUnavailableException when Consent-API is not configured or cannot be reached
	 */
	public CentralLists load(String authorization) {
		if (baseUrl.isEmpty()) {
			throw new ConsentServiceUnavailableException();
		}
		HttpEntity<Object> entity = RestTemplateUtil.createRequestEntity(null, authorization);
		Map<String, String> published = new LinkedHashMap<>();
		Map<String, PurposeMaster> purposes = new LinkedHashMap<>();
		for (ConsentContext context : ConsentContext.values()) {
			JsonElement languageData = get(LANGUAGES_PATH, entity, context.name(), null);
			if (languageData != null && languageData.isJsonArray()) {
				for (JsonElement e : languageData.getAsJsonArray()) {
					JsonObject o = e.getAsJsonObject();
					String code = string(o, "languageCode");
					if (code != null) {
						published.putIfAbsent(code, string(o, "languageName"));
					}
				}
			}
			JsonElement notice = get(NOTICE_PATH, entity, context.name(), referenceLanguage);
			if (notice != null && notice.isJsonObject() && notice.getAsJsonObject().has("purposes")
					&& notice.getAsJsonObject().get("purposes").isJsonArray()) {
				JsonArray noticePurposes = notice.getAsJsonObject().getAsJsonArray("purposes");
				for (JsonElement e : noticePurposes) {
					JsonObject o = e.getAsJsonObject();
					String code = string(o, "purposeCode");
					if (code == null) {
						continue;
					}
					boolean mandatory = bool(o, "isMandatory");
					PurposeMaster existing = purposes.get(code);
					if (existing == null) {
						purposes.put(code, new PurposeMaster(code, string(o, "name"), mandatory));
					} else if (mandatory) {
						existing.setIsMandatory(true);
					}
				}
			}
		}
		List<PurposeMaster> master = purposeMaster(entity);
		List<LanguageMaster> languages = languageMaster(entity, published);
		return new CentralLists(master != null ? master : new ArrayList<>(purposes.values()),
				languages != null ? languages : publishedLanguages(published));
	}

	/**
	 * Every active language from Consent-API's language master (API 23), in its order, with {@code hasNotice} set from
	 * the published central notice languages; null when it has none (an older Consent-API).
	 */
	private List<LanguageMaster> languageMaster(HttpEntity<Object> entity, Map<String, String> published) {
		JsonElement data;
		try {
			ResponseEntity<String> response = restTemplate.exchange(baseUrl + LANGUAGE_MASTER_PATH, HttpMethod.GET,
					entity, String.class);
			data = data(response);
		} catch (HttpClientErrorException.NotFound e) {
			return null;
		} catch (RestClientException | IllegalStateException | JsonParseException e) {
			throw new ConsentServiceUnavailableException(e);
		}
		if (data == null || !data.isJsonArray()) {
			return null;
		}
		List<LanguageMaster> master = new ArrayList<>();
		for (JsonElement e : data.getAsJsonArray()) {
			JsonObject o = e.getAsJsonObject();
			String code = string(o, "languageCode");
			if (code != null) {
				master.add(new LanguageMaster(code, string(o, "languageName"), string(o, "nativeName"),
						published.containsKey(code), bool(o, "mandatory")));
			}
		}
		return master;
	}

	/** The fallback list: the published central notice languages, English and Hindi mandatory. */
	private static List<LanguageMaster> publishedLanguages(Map<String, String> published) {
		List<LanguageMaster> languages = new ArrayList<>();
		published.forEach((code, name) -> languages.add(
				new LanguageMaster(code, name, null, true, DEFAULT_MANDATORY_LANGUAGES.contains(code))));
		return languages;
	}

	/** Every active purpose from Consent-API's purpose master, or null when it has none (an older Consent-API). */
	private List<PurposeMaster> purposeMaster(HttpEntity<Object> entity) {
		JsonElement data;
		try {
			ResponseEntity<String> response = restTemplate.exchange(baseUrl + PURPOSES_PATH, HttpMethod.GET, entity,
					String.class);
			data = data(response);
		} catch (HttpClientErrorException.NotFound e) {
			return null;
		} catch (RestClientException | IllegalStateException | JsonParseException e) {
			throw new ConsentServiceUnavailableException(e);
		}
		if (data == null || !data.isJsonArray()) {
			return null;
		}
		List<PurposeMaster> master = new ArrayList<>();
		for (JsonElement e : data.getAsJsonArray()) {
			JsonObject o = e.getAsJsonObject();
			String code = string(o, "purposeCode");
			if (code != null) {
				boolean mandatory = bool(o, "isMandatory");
				master.add(new PurposeMaster(code, string(o, "name"), mandatory));
			}
		}
		return master;
	}

	/** Returns the "data" of Consent-API's response, or null when Consent-API answers 404 (nothing active). */
	private JsonElement get(String path, HttpEntity<Object> entity, String context, String lang) {
		try {
			ResponseEntity<String> response = lang == null
					? restTemplate.exchange(baseUrl + path, HttpMethod.GET, entity, String.class, context)
					: restTemplate.exchange(baseUrl + path, HttpMethod.GET, entity, String.class, context, lang);
			return data(response);
		} catch (HttpClientErrorException.NotFound e) {
			return null;
		} catch (RestClientException | IllegalStateException | JsonParseException e) {
			throw new ConsentServiceUnavailableException(e);
		}
	}

	/** The "data" of a Consent-API answer, or null when there is no answer, no body or no data. */
	private static JsonElement data(ResponseEntity<String> response) {
		String body = response == null ? null : response.getBody();
		if (body == null || body.isBlank()) {
			return null;
		}
		JsonElement root = JsonParser.parseString(body);
		if (!root.isJsonObject() || !root.getAsJsonObject().has("data")) {
			return null;
		}
		return root.getAsJsonObject().get("data");
	}

	private static String string(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : null;
	}

	private static boolean bool(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() && o.get(key).getAsBoolean();
	}

	/** The central purpose list and the language master, as offered to the admin. */
	public static final class CentralLists {

		private final List<PurposeMaster> purposes;
		private final List<LanguageMaster> languages;

		public CentralLists(List<PurposeMaster> purposes, List<LanguageMaster> languages) {
			this.purposes = Collections.unmodifiableList(purposes);
			this.languages = Collections.unmodifiableList(languages);
		}

		public List<PurposeMaster> getPurposes() {
			return purposes;
		}

		public List<LanguageMaster> getLanguages() {
			return languages;
		}

		public boolean hasPurpose(String code) {
			return purposes.stream().anyMatch(p -> p.getPurposeCode().equals(code));
		}

		public boolean isCentrallyMandatory(String code) {
			return purposes.stream().anyMatch(p -> p.getPurposeCode().equals(code) && Boolean.TRUE.equals(p.getIsMandatory()));
		}

		public boolean hasLanguage(String code) {
			return languages.stream().anyMatch(l -> l.getLanguageCode().equals(code));
		}

		/** The codes of the mandatory languages, in master order; empty when the master marks none. */
		public List<String> mandatoryLanguages() {
			return languages.stream().filter(l -> Boolean.TRUE.equals(l.getMandatory()))
					.map(LanguageMaster::getLanguageCode).toList();
		}
	}
}
