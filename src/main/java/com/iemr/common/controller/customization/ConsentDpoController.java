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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import com.iemr.common.service.customization.ConsentDpoService;
import com.iemr.common.utils.JwtUtil;
import com.iemr.common.utils.response.OutputResponse;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;

/**
 * The DPO's consent audit tools for Admin-UI (feature 023): the audit-log integrity check and one patient's export,
 * forwarded to Consent-API A15–A16 for users with a DPO role.
 */
@RequestMapping(value = "/customization/consent/dpo")
@RestController
public class ConsentDpoController {

	private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

	private final ConsentDpoService service;

	private final JwtUtil jwtUtil;

	private final Logger logger = LoggerFactory.getLogger(this.getClass().getName());

	public ConsentDpoController(ConsentDpoService service, JwtUtil jwtUtil) {
		this.service = service;
		this.jwtUtil = jwtUtil;
	}

	@Operation(summary = "A15: check that no consent audit-log entry was changed or removed")
	@RequestMapping(value = "/integrity", method = RequestMethod.POST, consumes = JSON, produces = JSON,
			headers = "Authorization")
	public String integrity(@RequestBody String request,
			@RequestHeader(value = "Authorization") String authorization, HttpServletRequest httpRequest) {
		return run("integrity", httpRequest, userId -> service.integrity(request, userId, authorization));
	}

	@Operation(summary = "A16: one patient's consent history, proofs, audit entries and integrity check")
	@RequestMapping(value = "/export", method = RequestMethod.POST, consumes = JSON, produces = JSON,
			headers = "Authorization")
	public String export(@RequestBody String request, @RequestHeader(value = "Authorization") String authorization,
			HttpServletRequest httpRequest) {
		return run("export", httpRequest, userId -> service.export(request, userId, authorization));
	}

	private String run(String action, HttpServletRequest httpRequest, Action call) {
		OutputResponse response = new OutputResponse();
		try {
			response.setResponse(call.run(jwtUtil.getUserIdFromRequest(httpRequest)));
		} catch (Exception e) {
			logger.error("Consent DPO {} failed: {}", action, e.getClass().getSimpleName());
			response.setError(OutputResponse.GENERIC_FAILURE, e.getMessage());
		}
		return response.toString();
	}

	/** One forwarded call for the logged-in user. */
	@FunctionalInterface
	private interface Action {
		String run(Integer userId) throws Exception;
	}
}
