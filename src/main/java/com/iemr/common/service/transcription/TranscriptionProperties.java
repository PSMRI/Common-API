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

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;
import lombok.ToString;

/** The {@code stt.*} settings (dictation through AlgoSuite). */
@Component
@ConfigurationProperties(prefix = "stt")
@Data
public class TranscriptionProperties {

	private static final long BYTES_PER_MB = 1024L * 1024L;

	/** DIRECT calls AlgoSuite (central); FORWARD sends the request to central Common-API (MMU van laptops). */
	public enum Mode {
		DIRECT, FORWARD
	}

	private boolean enabled;

	private Mode mode = Mode.DIRECT;

	private List<Integer> enabledPsmIds = new ArrayList<>();

	private List<String> inputModes = List.of("AUDIO", "TEXT");

	private int maxAudioSeconds = 180;

	private int maxFileSizeMb = 25;

	private int maxConcurrent = 3;

	/** On central: the login name van laptops use. Only this user may send {@code requestedBy}. */
	private String forwardServiceUser = "";

	private AlgoSuite algosuite = new AlgoSuite();

	private Central central = new Central();

	public boolean isForward() {
		return mode == Mode.FORWARD;
	}

	public boolean isEnabledFor(Integer providerServiceMapId) {
		return enabled && enabledPsmIds.contains(providerServiceMapId);
	}

	public long getMaxFileSizeBytes() {
		return maxFileSizeMb * BYTES_PER_MB;
	}

	@Data
	public static class AlgoSuite {
		private String baseUrl = "";
		private String username = "";
		@ToString.Exclude
		private String password = "";
		/** Expected organization; a different one in an answer means the output format may have changed. */
		private Integer organizationId;
		private int connectTimeoutMs = 10_000;
		private int audioTimeoutMs = 180_000;
		private int textTimeoutMs = 120_000;
	}

	@Data
	public static class Central {
		private String url = "";
		private String username = "";
		@ToString.Exclude
		private String password = "";
	}
}
