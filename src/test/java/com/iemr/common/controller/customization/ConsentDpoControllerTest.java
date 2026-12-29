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


package com.iemr.common.controller.customization;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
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

import com.iemr.common.service.customization.ConsentDpoService;
import com.iemr.common.utils.JwtUtil;
import com.iemr.common.utils.exception.IEMRException;

/** A15–A16 in the AMRIT response envelope. */
class ConsentDpoControllerTest {

	private static final String AUTH = "Bearer token";

	private static final String BODY = "{\"serviceProviderId\":1,\"beneficiaryRegId\":1001}";

	private ConsentDpoService service;

	private MockMvc mvc;

	@BeforeEach
	void setUp() {
		service = mock(ConsentDpoService.class);
		JwtUtil jwtUtil = mock(JwtUtil.class);
		when(jwtUtil.getUserIdFromRequest(any())).thenReturn(501);
		mvc = MockMvcBuilders.standaloneSetup(new ConsentDpoController(service, jwtUtil)).build();
	}

	private static MockHttpServletRequestBuilder postJson(String path) {
		return post("/customization/consent/dpo" + path).header("Authorization", AUTH)
				.contentType(MediaType.APPLICATION_JSON).content(BODY);
	}

	@Test
	void forwardsEachCall() throws Exception {
		when(service.integrity(BODY, 501, AUTH)).thenReturn("{\"intact\":true}");
		when(service.export(BODY, 501, AUTH)).thenReturn("{\"beneficiaryRegId\":1001}");

		mvc.perform(postJson("/integrity")).andExpect(status().isOk())
				.andExpect(content().string(Matchers.containsString("\"intact\":true")));
		mvc.perform(postJson("/export")).andExpect(status().isOk())
				.andExpect(content().string(Matchers.containsString("1001")));
	}

	@Test
	void refusalsComeBackAsErrors() throws Exception {
		when(service.export(anyString(), any(), anyString()))
				.thenThrow(new IEMRException("Only the Data Protection Officer can use the consent audit tools"));

		mvc.perform(postJson("/export")).andExpect(status().isOk())
				.andExpect(content().string(Matchers.containsString("Data Protection Officer")));
	}
}
