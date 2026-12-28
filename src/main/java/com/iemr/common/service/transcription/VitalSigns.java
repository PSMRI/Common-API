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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Names, codes and units of vitals: AlgoSuite's wording on one side, the MMU and TM form fields on the other. */
final class VitalSigns {

	static final String OTHER = "OTHER";

	static final String BP_SYSTOLIC = "BP_SYSTOLIC";

	static final String BP_DIASTOLIC = "BP_DIASTOLIC";

	/** A value in the form's unit. */
	record Reading(BigDecimal value, String unit) {
	}

	/** How a unit converts: form value = (value * factor + offset), rounded to the form's precision. */
	private record Conversion(String formUnit, String factor, String offset, int scale) {
	}

	private static final Map<String, String> CODES = new HashMap<>();

	private static final Map<String, Map<String, Conversion>> CONVERSIONS = new HashMap<>();

	static {
		names("TEMPERATURE", "temp", "temperature", "bodytemp", "bodytemperature");
		names("PULSE_RATE", "pulse", "pulserate", "pr", "hr", "heartrate");
		names("RESPIRATORY_RATE", "rr", "resprate", "respiration", "respirationrate", "respiratoryrate");
		names("SPO2", "spo2", "sp02", "o2sat", "o2saturation", "oxygensaturation", "saturation");
		names(BP_SYSTOLIC, "sbp", "systolic", "systolicbp", "systolicbloodpressure", "bpsystolic",
				"bloodpressuresystolic");
		names(BP_DIASTOLIC, "dbp", "diastolic", "diastolicbp", "diastolicbloodpressure", "bpdiastolic",
				"bloodpressurediastolic");
		names("RBS", "rbs", "grbs", "cbg", "randombloodsugar", "randombloodglucose", "randomglucose", "bloodsugar",
				"bloodglucose", "bloodsugarrandom", "bloodglucoserandom");
		names("WEIGHT", "wt", "weight", "bodyweight");
		names("HEIGHT", "ht", "height", "bodyheight");

		convert("TEMPERATURE", new Conversion("F", "1", "0", 1), "f", "degf", "fahrenheit", "degreesfahrenheit",
				"degreefahrenheit");
		convert("TEMPERATURE", new Conversion("F", "1.8", "32", 1), "c", "degc", "celsius", "degreescelsius",
				"degreecelsius", "centigrade");
		convert("HEIGHT", new Conversion("cm", "1", "0", 1), "cm", "cms", "centimeter", "centimeters", "centimetre",
				"centimetres");
		convert("HEIGHT", new Conversion("cm", "100", "0", 1), "m", "mtr", "meter", "meters", "metre", "metres");
		convert("HEIGHT", new Conversion("cm", "2.54", "0", 1), "in", "inch", "inches");
		convert("HEIGHT", new Conversion("cm", "30.48", "0", 1), "ft", "feet", "foot");
		convert("WEIGHT", new Conversion("kg", "1", "0", 2), "kg", "kgs", "kilogram", "kilograms");
		convert("WEIGHT", new Conversion("kg", "0.001", "0", 2), "g", "gm", "gms", "gram", "grams");
		convert("WEIGHT", new Conversion("kg", "0.45359237", "0", 2), "lb", "lbs", "pound", "pounds");
		convert("RBS", new Conversion("mg/dL", "1", "0", 1), "mgdl", "mg", "mgperdl");
		convert("RBS", new Conversion("mg/dL", "18.016", "0", 0), "mmoll", "mmol", "mmolperl");
	}

	private VitalSigns() {
	}

	private static void names(String code, String... synonyms) {
		for (String synonym : synonyms) {
			CODES.put(synonym, code);
		}
	}

	private static void convert(String code, Conversion conversion, String... units) {
		Map<String, Conversion> ofCode = CONVERSIONS.computeIfAbsent(code, key -> new HashMap<>());
		for (String unit : units) {
			ofCode.put(unit, conversion);
		}
	}

	static String codeOf(String name) {
		return CODES.getOrDefault(squash(name), OTHER);
	}

	/** True for "BP" and "Blood pressure" in any wording that does not name one of the two values. */
	static boolean isBloodPressure(String name) {
		String squashed = squash(name);
		return OTHER.equals(codeOf(name)) && (squashed.startsWith("bp") || squashed.contains("bloodpressure"));
	}

	/**
	 * The value in the form's unit, or null when the unit is not one we can convert safely. A code without a form
	 * unit, and a value sent without a unit, are returned as they are.
	 */
	static Reading toFormUnit(String code, BigDecimal value, String unit) {
		Map<String, Conversion> ofCode = CONVERSIONS.get(code);
		if (ofCode == null || unit == null) {
			return new Reading(TimePhrases.plain(value), unit);
		}
		String squashed = squash(unit);
		Conversion conversion = ofCode.get(squashed);
		// "5.6 feet" is usually spoken for 5 ft 6 in, so only whole feet are safe to convert.
		boolean splitFeet = (squashed.startsWith("f")) && "HEIGHT".equals(code)
				&& TimePhrases.plain(value).scale() > 0;
		if (conversion == null || splitFeet) {
			return null;
		}
		BigDecimal converted = value.multiply(new BigDecimal(conversion.factor()))
				.add(new BigDecimal(conversion.offset())).setScale(conversion.scale(), RoundingMode.HALF_UP);
		return new Reading(TimePhrases.plain(converted), conversion.formUnit());
	}

	private static String squash(String text) {
		return text == null ? "" : text.toLowerCase(Locale.ENGLISH).replaceAll("[^a-z0-9]", "");
	}
}
