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
package com.iemr.common.controller.transcription;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import com.iemr.common.service.transcription.TranscriptionErrorCode;
import com.iemr.common.utils.exception.GlobalExceptionHandler;

import jakarta.servlet.http.HttpServletRequest;

/**
 * An upload over the server's limit is refused before any controller is chosen, so the documented
 * STT_FILE_TOO_LARGE is answered here. Other endpoints keep the answer they had.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class UploadTooLargeAdvice {

	private final GlobalExceptionHandler globalExceptionHandler;

	public UploadTooLargeAdvice(GlobalExceptionHandler globalExceptionHandler) {
		this.globalExceptionHandler = globalExceptionHandler;
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<?> handle(MaxUploadSizeExceededException e, HttpServletRequest request) {
		if (!request.getRequestURI().startsWith(request.getContextPath() + "/transcription/v1/")) {
			return globalExceptionHandler.handleException(e);
		}
		TranscriptionErrorCode code = TranscriptionErrorCode.STT_FILE_TOO_LARGE;
		return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
				.body(TranscriptionController.error(code, code.getMessage()));
	}
}
