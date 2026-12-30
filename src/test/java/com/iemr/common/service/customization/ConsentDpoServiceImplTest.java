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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonParser;
import com.iemr.common.utils.exception.ConsentServiceUnavailableException;
import com.iemr.common.utils.exception.IEMRException;

/** The consent audit tools are forwarded only for users with one of the configured roles under the service provider. */
class ConsentDpoServiceImplTest {

	private static final String AUTH = "Bearer token";

	private ConsentNoticeClient client;

	private ConsentProjectAccess access;

	private ConsentDpoServiceImpl service;

	@BeforeEach
	void setUp() {
		client = mock(ConsentNoticeClient.class);
		access = mock(ConsentProjectAccess.class);
		service = new ConsentDpoServiceImpl(client, access, " DPO , ProviderAdmin ,,", " DPO ,");
	}

	@Test
	void theDpoGetsTheIntegrityReportAndTheExport() throws Exception {
		when(client.auditIntegrity(AUTH)).thenReturn(JsonParser.parseString("{\"intact\":true}"));
		when(client.dpoExport(1001L, "AUDIT", AUTH)).thenReturn(null);

		assertThat(service.integrity("{\"serviceProviderId\":1}", 501, AUTH)).isEqualTo("{\"intact\":true}");
		assertThat(service.export("{\"serviceProviderId\":1,\"beneficiaryRegId\":1001,\"reason\":\"AUDIT\"}", 501, AUTH)).isNull();
		verify(access).requireProviderRole(501, 1, List.of("DPO", "ProviderAdmin"));
		verify(access).requireProviderRole(501, 1, List.of("DPO"));
	}

	@Test
	void othersAreRefused() throws Exception {
		doThrow(new IEMRException("project not found")).when(access).requireProviderRole(any(), anyInt(), any());

		assertThatThrownBy(() -> service.integrity("{\"serviceProviderId\":1}", 501, AUTH))
				.hasMessage(ConsentDpoServiceImpl.NOT_ALLOWED);
		verifyNoInteractions(client);
	}

	@Test
	void aProviderAdminChecksTheLogButCannotExport() throws Exception {
		doThrow(new IEMRException("project not found")).when(access).requireProviderRole(501, 1, List.of("DPO"));

		service.integrity("{\"serviceProviderId\":1}", 501, AUTH);
		assertThatThrownBy(() -> service.export("{\"serviceProviderId\":1,\"beneficiaryRegId\":1001,\"reason\":\"AUDIT\"}", 501, AUTH))
				.hasMessage(ConsentDpoServiceImpl.EXPORT_NOT_ALLOWED);
		verify(client, org.mockito.Mockito.never()).dpoExport(anyLong(), any(), any());
	}

	@Test
	void theBodyIsChecked() throws Exception {
		assertThatThrownBy(() -> service.integrity(null, 501, AUTH)).hasMessage("Request body is required");
		assertThatThrownBy(() -> service.integrity("[1]", 501, AUTH)).hasMessage("Request body is required");
		assertThatThrownBy(() -> service.integrity("{bad", 501, AUTH)).hasMessage("Invalid request body");
		assertThatThrownBy(() -> service.integrity("{}", 501, AUTH)).hasMessage("serviceProviderId is required");
		assertThatThrownBy(() -> service.integrity("{\"serviceProviderId\":null}", 501, AUTH))
				.hasMessage("serviceProviderId is required");
		assertThatThrownBy(() -> service.integrity("{\"serviceProviderId\":\"x\"}", 501, AUTH))
				.hasMessage("serviceProviderId must be a number");
		assertThatThrownBy(() -> service.export("{\"serviceProviderId\":1}", 501, AUTH))
				.hasMessage("beneficiaryRegId is required");
		assertThatThrownBy(() -> service.export("{\"serviceProviderId\":1,\"beneficiaryRegId\":0}", 501, AUTH))
				.hasMessage("beneficiaryRegId is required");
		for (String reason : List.of("", ",\"reason\":null", ",\"reason\":\" \"", ",\"reason\":[]")) {
			assertThatThrownBy(
					() -> service.export("{\"serviceProviderId\":1,\"beneficiaryRegId\":1001" + reason + "}", 501, AUTH))
					.hasMessage("Select a reason for the export");
		}
		verify(client, org.mockito.Mockito.never()).dpoExport(anyLong(), any(), any());
	}

	@Test
	void anUnavailableConsentServiceIsReported() throws Exception {
		when(client.auditIntegrity(AUTH)).thenThrow(new ConsentServiceUnavailableException());

		assertThatThrownBy(() -> service.integrity("{\"serviceProviderId\":1}", 501, AUTH))
				.isInstanceOf(IEMRException.class);
	}
}
