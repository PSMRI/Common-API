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

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestTemplate;

import com.google.gson.Gson;

/**
 * HTTP clients with their own timeouts; the shared RestTemplate has none. The JDK client is used because
 * HttpURLConnection drops the body of a 401 to an upload, and that body tells an expired token from a removed user.
 */
final class HttpClients {

	private HttpClients() {
	}

	/** Multipart fields that RestTemplate cannot write to the log: at DEBUG it logs the body of every request. */
	static final class UnloggedParts extends LinkedMultiValueMap<String, Object> {

		private static final long serialVersionUID = 1L;

		@Override
		public String toString() {
			return "parts not logged";
		}
	}

	/** A JSON body as bytes, which RestTemplate does not write to the log in readable form. */
	static HttpEntity<byte[]> unloggedJson(Map<String, String> body) {
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		return new HttpEntity<>(new Gson().toJson(body).getBytes(StandardCharsets.UTF_8), headers);
	}

	static RestTemplate restTemplate(int connectTimeoutMs, int readTimeoutMs) {
		HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
				.connectTimeout(Duration.ofMillis(connectTimeoutMs)).build();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
		factory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
		// Buffered so that uploads carry a Content-Length instead of being chunked.
		return new RestTemplate(new BufferingClientHttpRequestFactory(factory));
	}
}
