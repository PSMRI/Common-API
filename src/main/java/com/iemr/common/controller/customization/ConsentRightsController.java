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

import com.iemr.common.service.customization.ConsentRightsService;
import com.iemr.common.utils.JwtUtil;
import com.iemr.common.utils.response.OutputResponse;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Consent review queue for Admin-UI (Consent-API feature 021, A11–A14): withdrawal reviews and erasure requests,
 * forwarded to Consent-API. Every body carries {@code serviceProviderId}; the caller must belong to it.
 */
@RequestMapping(value = "/customization/consent/rights")
@RestController
public class ConsentRightsController {

	private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

	private final ConsentRightsService service;

	private final JwtUtil jwtUtil;

	private final Logger logger = LoggerFactory.getLogger(this.getClass().getName());

	public ConsentRightsController(ConsentRightsService service, JwtUtil jwtUtil) {
		this.service = service;
		this.jwtUtil = jwtUtil;
	}

	@Operation(summary = "A11: the review queue (status OPEN, ACTION_PENDING, CLOSED; type WITHDRAWAL_REVIEW, ERASURE)")
	@RequestMapping(value = "/list", method = RequestMethod.POST, consumes = JSON, produces = JSON,
			headers = "Authorization")
	public String list(@RequestBody String request, @RequestHeader(value = "Authorization") String authorization,
			HttpServletRequest httpRequest) {
		return run("list", httpRequest, userId -> service.list(request, userId, authorization));
	}

	@Operation(summary = "A12: one request in full (name, remarks, notes)")
	@RequestMapping(value = "/get", method = RequestMethod.POST, consumes = JSON, produces = JSON,
			headers = "Authorization")
	public String get(@RequestBody String request, @RequestHeader(value = "Authorization") String authorization,
			HttpServletRequest httpRequest) {
		return run("get", httpRequest, userId -> service.get(request, userId, authorization));
	}

	@Operation(summary = "A13: decide KEEP (legalReason required), ANONYMISE or DELETE")
	@RequestMapping(value = "/decide", method = RequestMethod.POST, consumes = JSON, produces = JSON,
			headers = "Authorization")
	public String decide(@RequestBody String request, @RequestHeader(value = "Authorization") String authorization,
			@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
			HttpServletRequest httpRequest) {
		return run("decide", httpRequest, userId -> service.decide(request, userId, idempotencyKey, authorization));
	}

	@Operation(summary = "A14: the anonymisation or deletion was done")
	@RequestMapping(value = "/complete", method = RequestMethod.POST, consumes = JSON, produces = JSON,
			headers = "Authorization")
	public String complete(@RequestBody String request, @RequestHeader(value = "Authorization") String authorization,
			@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
			HttpServletRequest httpRequest) {
		return run("complete", httpRequest,
				userId -> service.complete(request, userId, idempotencyKey, authorization));
	}

	private String run(String action, HttpServletRequest httpRequest, Action call) {
		OutputResponse response = new OutputResponse();
		try {
			response.setResponse(call.run(jwtUtil.getUserIdFromRequest(httpRequest)));
		} catch (Exception e) {
			logger.error("Consent review {} failed: {}", action, e.getClass().getSimpleName());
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
