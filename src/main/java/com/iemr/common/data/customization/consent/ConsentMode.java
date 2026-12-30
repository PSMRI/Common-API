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
package com.iemr.common.data.customization.consent;

/**
 * Ways consent can be taken at the facility. VOICE_CLIP is no longer offered; it is kept so old configurations
 * still load and new requests that send it get a clear refusal.
 */
public enum ConsentMode {
	SELF_READ("Patient read it", true),
	READ_ALOUD("Read aloud + recorded agreement", true),
	VOICE_CLIP("Voice clip", false),
	WITNESSED("Guardian / Representative", true),
	SIGNATURE_PHOTO("Signed consent form (signature / thumb)", true),
	OTP("OTP to patient's phone", true);

	private final String displayName;

	private final boolean offered;

	ConsentMode(String displayName, boolean offered) {
		this.displayName = displayName;
		this.offered = offered;
	}

	public String getDisplayName() {
		return displayName;
	}

	/** Whether the mode may be configured and is returned to the apps. */
	public boolean isOffered() {
		return offered;
	}
}
