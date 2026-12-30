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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.iemr.common.utils.exception.ConsentServiceUnavailableException;
import com.iemr.common.utils.exception.IEMRException;

/** The consent review queue is forwarded only for members of the service provider, with only the known fields. */
class ConsentRightsServiceImplTest {

	private static final String AUTH = "Bearer token";

	private static final String IDEM = "3f2504e0-4f89-11d3-9a0c-0305e82c3301";

	private static final String REF = "RR26122312345";

	private ConsentNoticeClient client;

	private ConsentProjectAccess access;

	private ConsentRightsServiceImpl service;

	@BeforeEach
	void setUp() {
		client = mock(ConsentNoticeClient.class);
		access = mock(ConsentProjectAccess.class);
		service = new ConsentRightsServiceImpl(client, access);
	}

	@Test
	void listWithDefaultsAndFilters() throws Exception {
		when(client.rightsList(any(), any(), anyInt(), anyInt(), eq(AUTH)))
				.thenReturn(JsonParser.parseString("{\"total\":0}"));

		assertThat(service.list("{\"serviceProviderId\":1}", 501, AUTH)).isEqualTo("{\"total\":0}");
		verify(client).rightsList(null, null, 0, 20, AUTH);
		service.list("{\"serviceProviderId\":1,\"status\":\"OPEN\",\"type\":\"ERASURE\",\"page\":2,\"size\":5}",
				501, AUTH);
		verify(client).rightsList("OPEN", "ERASURE", 2, 5, AUTH);
		verify(access, org.mockito.Mockito.times(2)).requireProviderMember(501, 1);
	}

	@Test
	void getDecideAndCompleteForwardOnlyTheirFields() throws Exception {
		when(client.rightsDetail(REF, AUTH)).thenReturn(null);
		when(client.rightsDecide(eq(REF), anyString(), eq(IDEM), eq(AUTH))).thenReturn(JsonParser.parseString("{}"));
		when(client.rightsComplete(eq(REF), anyString(), eq(IDEM), eq(AUTH)))
				.thenReturn(JsonParser.parseString("{}"));

		assertThat(service.get("{\"serviceProviderId\":1,\"referenceNo\":\"" + REF + "\"}", 501, AUTH)).isNull();
		service.decide("{\"serviceProviderId\":1,\"referenceNo\":\"" + REF
				+ "\",\"decision\":\"KEEP\",\"legalReason\":\"Retention\",\"extra\":1}", 501, IDEM, AUTH);
		verify(client).rightsDecide(REF, "{\"decision\":\"KEEP\",\"legalReason\":\"Retention\"}", IDEM, AUTH);
		service.complete("{\"serviceProviderId\":1,\"referenceNo\":\"" + REF + "\",\"note\":\"done\"}", 501, IDEM,
				AUTH);
		verify(client).rightsComplete(REF, "{\"note\":\"done\"}", IDEM, AUTH);
	}

	@Test
	void refusals() throws Exception {
		doThrow(new IEMRException("project not found")).when(access).requireProviderMember(501, 2);
		assertThatThrownBy(() -> service.list("{\"serviceProviderId\":2}", 501, AUTH))
				.hasMessage(ConsentRightsServiceImpl.NOT_ALLOWED);
		assertThatThrownBy(() -> service.list("{}", 501, AUTH)).hasMessage("serviceProviderId is required");
		assertThatThrownBy(() -> service.list("[]", 501, AUTH)).hasMessage("Request body is required");
		assertThatThrownBy(() -> service.list(null, 501, AUTH)).hasMessage("Request body is required");
		assertThatThrownBy(() -> service.list("{bad", 501, AUTH)).hasMessage("Invalid request body");
		assertThatThrownBy(() -> service.list("{\"serviceProviderId\":\"x\"}", 501, AUTH))
				.hasMessage("serviceProviderId must be a number");
		assertThatThrownBy(() -> service.get("{\"serviceProviderId\":1,\"referenceNo\":\"RR1\"}", 501, AUTH))
				.hasMessage("referenceNo is required");
		assertThatThrownBy(() -> service.get("{\"serviceProviderId\":1,\"serviceProviderId2\":null}", 501, AUTH))
				.hasMessage("referenceNo is required");
		verifyNoInteractions(client);

		when(client.rightsList(any(), any(), anyInt(), anyInt(), any()))
				.thenThrow(new ConsentServiceUnavailableException());
		assertThatThrownBy(() -> service.list("{\"serviceProviderId\":1,\"page\":null}", 501, AUTH))
				.isInstanceOf(IEMRException.class);
	}
}
