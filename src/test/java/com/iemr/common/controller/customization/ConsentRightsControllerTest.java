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

package com.iemr.common.controller.customization;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.iemr.common.service.customization.ConsentRightsService;
import com.iemr.common.utils.JwtUtil;
import com.iemr.common.utils.exception.IEMRException;

/** Review queue endpoints in the AMRIT response envelope. */
class ConsentRightsControllerTest {

	private static final String BASE = "/customization/consent/rights";

	private static final String AUTH = "Bearer token";

	private static final String IDEM = "3f2504e0-4f89-11d3-9a0c-0305e82c3301";

	private static final String BODY = "{\"serviceProviderId\":1}";

	private ConsentRightsService service;

	private MockMvc mvc;

	@BeforeEach
	void setUp() {
		service = mock(ConsentRightsService.class);
		JwtUtil jwtUtil = mock(JwtUtil.class);
		when(jwtUtil.getUserIdFromRequest(any())).thenReturn(501);
		mvc = MockMvcBuilders.standaloneSetup(new ConsentRightsController(service, jwtUtil)).build();
	}

	private static MockHttpServletRequestBuilder postJson(String path) {
		return post(BASE + path).header("Authorization", AUTH).header("Idempotency-Key", IDEM)
				.contentType(MediaType.APPLICATION_JSON).content(BODY);
	}

	@Test
	void forwardsEachCall() throws Exception {
		when(service.list(BODY, 501, AUTH)).thenReturn("{\"total\":0}");
		when(service.get(BODY, 501, AUTH)).thenReturn("{}");
		when(service.decide(BODY, 501, IDEM, AUTH)).thenReturn("{}");
		when(service.complete(BODY, 501, IDEM, AUTH)).thenReturn("{}");

		mvc.perform(postJson("/list")).andExpect(status().isOk())
				.andExpect(content().string(Matchers.containsString("\"total\":0")));
		mvc.perform(postJson("/get")).andExpect(status().isOk());
		mvc.perform(postJson("/decide")).andExpect(status().isOk());
		mvc.perform(postJson("/complete")).andExpect(status().isOk());
		verify(service).complete(eq(BODY), eq(501), eq(IDEM), anyString());
	}

	@Test
	void refusalsComeBackAsErrors() throws Exception {
		when(service.list(anyString(), any(), anyString()))
				.thenThrow(new IEMRException("You are not allowed to review consent requests"));

		mvc.perform(postJson("/list")).andExpect(status().isOk())
				.andExpect(content().string(Matchers.containsString("not allowed")));
	}
}
