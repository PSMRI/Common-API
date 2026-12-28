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
import java.time.Clock;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.iemr.common.service.transcription.TimePhrases.Period;

/**
 * Turns AlgoSuite's {@code extracted_data} into AMRIT's own draft format, amrit-clinical-v1. All 16 lists are always
 * present and every item has all its fields (null when not given). Missing lists and unknown fields are tolerated,
 * because AlgoSuite's output format is configured per organization. A value that does not fit its field is kept as
 * text in {@code other}, so nothing that was dictated is dropped silently.
 */
@Component
public class AlgoSuiteMapper {

	public static final String SCHEMA_VERSION = "amrit-clinical-v1";

	private static final Set<String> NO_VALUE = Set.of("not mentioned", "not specified", "not provided",
			"not available", "not stated", "not given", "n/a", "na", "null", "-");

	private static final Set<String> DIAGNOSIS_TYPES = Set.of("PRINCIPAL", "SECONDARY", "DIFFERENTIAL", "PROVISIONAL");

	private static final Set<String> RESULT_FLAGS = Set.of("HIGH", "LOW", "NORMAL", "ABNORMAL", "BORDERLINE_HIGH",
			"BORDERLINE_LOW");

	private static final Set<String> FOLLOW_UP_TYPES = Set.of("APPOINTMENT", "INVESTIGATION", "MONITORING",
			"REFERRAL");

	private static final Pattern BP = Pattern.compile("(?<!\\d)(\\d{2,3})\\s*(?:/|over|by)\\s*(\\d{2,3})(?!\\d)",
			Pattern.CASE_INSENSITIVE);

	private static final Pattern RELATION = Pattern.compile("\\b(grand\\s?(?:father|mother|parent)|father|mother"
			+ "|brother|sister|son|daughter|spouse|husband|wife)s?\\b", Pattern.CASE_INSENSITIVE);

	private final Clock clock;

	public AlgoSuiteMapper(Clock clock) {
		this.clock = clock;
	}

	/** @param data AlgoSuite's {@code extracted_data} */
	public JsonObject map(JsonObject data) {
		JsonArray other = new JsonArray();
		JsonObject draft = new JsonObject();
		draft.add("chiefComplaints", list(data, "symptoms", this::complaint));
		draft.add("findings", list(data, "findings", this::finding));
		draft.add("diagnoses", list(data, "diagnoses", this::diagnosis));
		draft.add("medications", list(data, "treatments", this::medication));
		draft.add("vitals", vitals(data, other));
		draft.add("history", list(data, "history", this::history));
		draft.add("comorbidities", list(data, "co_morbidities", this::comorbidity));
		draft.add("currentMedications", list(data, "current_medications", this::currentMedication));
		draft.add("allergies", list(data, "allergy_details", this::allergy));
		draft.add("investigationResults",
				list(data, "investigations", source -> investigationResult(source, other)));
		draft.add("investigations", list(data, "followup_investigations", this::investigation));
		draft.add("followUp", list(data, "followup", this::followUp));
		draft.add("imaging", list(data, "imaging_radiology_reports", this::imaging));
		draft.add("clinicalScores", list(data, "clinical_scores", source -> clinicalScore(source, other)));
		draft.add("remarks", list(data, "remarks", this::remark));
		other.addAll(list(data, "other_relevant_clinical_details", this::otherDetail));
		draft.add("other", other);
		return draft;
	}

	private JsonObject complaint(JsonObject source) {
		JsonObject item = item("text", text(source, "symptom_description"));
		addDuration(item, text(source, "duration"));
		copy(source, item, "severity", "character", "location");
		return item;
	}

	private JsonObject finding(JsonObject source) {
		JsonObject item = item("text", text(source, "finding_description"));
		item.addProperty("bodySystem", text(source, "body_system"));
		copy(source, item, "significance");
		return item;
	}

	private JsonObject diagnosis(JsonObject source) {
		JsonObject item = item("text", text(source, "diagnosis_description"));
		item.addProperty("type", oneOf(DIAGNOSIS_TYPES, text(source, "diagnosis_type")));
		item.addProperty("icdCode", text(source, "icd_code"));
		copy(source, item, "status");
		return item;
	}

	private JsonObject medication(JsonObject source) {
		JsonObject item = item("name", text(source, "medication_name"));
		item.addProperty("dose", text(source, "dosage"));
		copy(source, item, "frequency");
		addDuration(item, text(source, "duration"));
		copy(source, item, "route");
		return item;
	}

	private JsonObject history(JsonObject source) {
		String details = text(source, "details");
		String type = historyType(text(source, "history_type"));
		String onset = text(source, "onset");
		Period ago = TimePhrases.timeAgo(onset, currentYear());
		JsonObject item = new JsonObject();
		item.addProperty("type", type);
		item.addProperty("text", details);
		addPeriod(item, "timeAgo", ago != null ? ago : TimePhrases.timeAgo(details, currentYear()));
		item.addProperty("relation", "FAMILY".equals(type) ? relation(details) : null);
		item.addProperty("onset", onset);
		copy(source, item, "status", "significance");
		return item;
	}

	private JsonObject comorbidity(JsonObject source) {
		String description = text(source, "co_morbidity_description");
		JsonObject item = item("name", text(source, "co_morbidity_name"));
		item.addProperty("description", description);
		item.addProperty("icdCode", text(source, "icd_code"));
		copy(source, item, "status");
		addPeriod(item, "timeAgo", TimePhrases.timeAgo(description, currentYear()));
		return item;
	}

	private JsonObject currentMedication(JsonObject source) {
		String frequency = text(source, "frequency");
		JsonObject item = item("name", text(source, "medication_name"));
		item.addProperty("dose", text(source, "dosage"));
		item.addProperty("frequency", frequency);
		addPeriod(item, "timeAgo", TimePhrases.takenSince(frequency));
		return item;
	}

	private JsonObject allergy(JsonObject source) {
		JsonObject item = item("allergen", text(source, "allergen"));
		copy(source, item, "reaction", "severity");
		return item;
	}

	private JsonObject investigationResult(JsonObject source, JsonArray other) {
		String name = text(source, "investigation_name");
		BigDecimal result = number(source, "result");
		if (result == null && text(source, "result") != null) {
			addOther(other, "Investigation result", name, text(source, "result"), text(source, "unit"));
		}
		JsonObject item = item("name", name);
		item.addProperty("result", result);
		copy(source, item, "unit");
		item.addProperty("referenceRange", text(source, "reference_range"));
		item.addProperty("flag", oneOf(RESULT_FLAGS, text(source, "flag")));
		item.addProperty("panel", text(source, "profile"));
		item.addProperty("resultDate", text(source, "result_timestamp"));
		return item;
	}

	private JsonObject investigation(JsonObject source) {
		JsonObject item = item("name", text(source, "investigation_name"));
		copy(source, item, "timeframe", "reason");
		return item;
	}

	private JsonObject followUp(JsonObject source) {
		String timeframe = text(source, "timeframe");
		JsonObject item = new JsonObject();
		item.addProperty("type", oneOf(FOLLOW_UP_TYPES, text(source, "followup_type")));
		item.addProperty("text", text(source, "details"));
		item.addProperty("timeframe", timeframe);
		addPeriod(item, "timeframe", TimePhrases.followUp(timeframe));
		return item;
	}

	private JsonObject imaging(JsonObject source) {
		JsonObject item = item("scanType", text(source, "scan_type"));
		item.addProperty("bodyPart", text(source, "body_part"));
		copy(source, item, "findings", "impression");
		return item;
	}

	private JsonObject clinicalScore(JsonObject source, JsonArray other) {
		String name = text(source, "score_name");
		BigDecimal value = number(source, "value");
		if (value == null && text(source, "value") != null) {
			addOther(other, "Clinical score", name, text(source, "value"), text(source, "unit"));
		}
		JsonObject item = item("name", name);
		item.addProperty("value", value);
		copy(source, item, "unit", "interpretation");
		return item;
	}

	private JsonObject remark(JsonObject source) {
		JsonObject item = item("text", text(source, "remark_text"));
		copy(source, item, "context");
		return item;
	}

	private JsonObject otherDetail(JsonObject source) {
		JsonObject item = new JsonObject();
		item.addProperty("type", text(source, "detail_type"));
		item.addProperty("text", text(source, "detail_text"));
		return item;
	}

	private JsonArray vitals(JsonObject data, JsonArray other) {
		JsonArray vitals = new JsonArray();
		for (JsonObject source : objects(data, "vital_signs")) {
			String name = text(source, "vital_sign");
			BigDecimal value = number(source, "value");
			if (VitalSigns.isBloodPressure(name)) {
				addBloodPressure(vitals, other, source, name);
			} else if (value != null) {
				addVital(vitals, source, name, value);
			} else if (name != null) {
				addOther(other, "Vital sign", name, text(source, "value"), text(source, "unit"),
						text(source, "interpretation"));
			}
		}
		return vitals;
	}

	private void addVital(JsonArray vitals, JsonObject source, String name, BigDecimal value) {
		String code = VitalSigns.codeOf(name);
		String unit = text(source, "unit");
		VitalSigns.Reading reading = VitalSigns.toFormUnit(code, value, unit);
		if (reading == null) {
			// The unit cannot be converted, so the value must not reach the form field: show it, uncoded.
			vitals.add(vital(VitalSigns.OTHER, name, TimePhrases.plain(value), unit, source));
		} else {
			vitals.add(vital(code, name, reading.value(), reading.unit(), source));
		}
	}

	/** One "130/84" becomes two items; a reading that cannot be split is kept as text. */
	private void addBloodPressure(JsonArray vitals, JsonArray other, JsonObject source, String name) {
		for (Map.Entry<String, JsonElement> field : source.entrySet()) {
			Matcher reading = BP.matcher(field.getValue().isJsonPrimitive() ? field.getValue().getAsString() : "");
			if (reading.find() && isPlausible(reading)) {
				vitals.add(vital(VitalSigns.BP_SYSTOLIC, "Blood pressure", new BigDecimal(reading.group(1)), "mmHg",
						source));
				vitals.add(vital(VitalSigns.BP_DIASTOLIC, "Blood pressure", new BigDecimal(reading.group(2)), "mmHg",
						source));
				return;
			}
		}
		addOther(other, "Vital sign", name, text(source, "value"), text(source, "unit"),
				text(source, "interpretation"));
	}

	/** Keeps a date such as "10/12" from being read as a blood pressure. */
	private static boolean isPlausible(Matcher reading) {
		int systolic = Integer.parseInt(reading.group(1));
		return systolic >= 50 && systolic > Integer.parseInt(reading.group(2));
	}

	private static JsonObject vital(String code, String name, BigDecimal value, String unit, JsonObject source) {
		JsonObject item = new JsonObject();
		item.addProperty("code", code);
		item.addProperty("name", name);
		item.addProperty("value", value);
		item.addProperty("unit", unit);
		copy(source, item, "interpretation");
		return item;
	}

	private static void addOther(JsonArray other, String type, String... parts) {
		StringBuilder text = new StringBuilder();
		for (String part : parts) {
			if (part != null) {
				text.append(text.isEmpty() ? "" : " ").append(part);
			}
		}
		JsonObject item = new JsonObject();
		item.addProperty("type", type);
		item.addProperty("text", text.toString());
		other.add(item);
	}

	private static String historyType(String type) {
		Map<String, String> words = new LinkedHashMap<>();
		words.put("family", "FAMILY");
		words.put("surg", "PAST_SURGICAL");
		words.put("social", "PERSONAL");
		words.put("personal", "PERSONAL");
		words.put("medical", "PAST_MEDICAL");
		String lower = type == null ? "" : type.toLowerCase(Locale.ENGLISH);
		return words.entrySet().stream().filter(word -> lower.contains(word.getKey())).map(Map.Entry::getValue)
				.findFirst().orElse("OTHER");
	}

	/** The one relative named in the text; null when there are several ("mother's brother"), for the user to pick. */
	private static String relation(String details) {
		Set<String> relations = new TreeSet<>();
		Matcher matcher = RELATION.matcher(details == null ? "" : details);
		while (matcher.find()) {
			String word = matcher.group(1).toLowerCase(Locale.ENGLISH);
			if (word.startsWith("grand")) {
				relations.add("Grandparent");
			} else if ("husband".equals(word) || "wife".equals(word)) {
				relations.add("Spouse");
			} else {
				relations.add(word.substring(0, 1).toUpperCase(Locale.ENGLISH) + word.substring(1));
			}
		}
		return relations.size() == 1 ? relations.iterator().next() : null;
	}

	private int currentYear() {
		return Year.now(clock).getValue();
	}

	private static void addDuration(JsonObject item, String duration) {
		addPeriod(item, "duration", TimePhrases.duration(duration));
		item.addProperty("durationText", duration);
	}

	private static void addPeriod(JsonObject item, String prefix, Period period) {
		item.addProperty(prefix + "Value", period == null ? null : period.value());
		item.addProperty(prefix + "Unit", period == null ? null : period.unit());
	}

	private static JsonObject item(String mainField, String value) {
		JsonObject item = new JsonObject();
		item.addProperty(mainField, value);
		return item;
	}

	private static void copy(JsonObject source, JsonObject item, String... fields) {
		for (String field : fields) {
			item.addProperty(field, text(source, field));
		}
	}

	private static String oneOf(Set<String> allowed, String value) {
		String upper = value == null ? null : value.toUpperCase(Locale.ENGLISH).replace(' ', '_');
		return upper != null && allowed.contains(upper) ? upper : null;
	}

	/** Maps every object of a list, leaving out items in which AlgoSuite gave no value at all. */
	private static JsonArray list(JsonObject data, String key, Function<JsonObject, JsonObject> mapping) {
		JsonArray items = new JsonArray();
		for (JsonObject source : objects(data, key)) {
			if (source.keySet().stream().anyMatch(field -> text(source, field) != null)) {
				items.add(mapping.apply(source));
			}
		}
		return items;
	}

	private static List<JsonObject> objects(JsonObject data, String key) {
		JsonElement list = data.get(key);
		List<JsonObject> objects = new ArrayList<>();
		if (list != null && list.isJsonArray()) {
			for (JsonElement element : list.getAsJsonArray()) {
				if (element.isJsonObject()) {
					objects.add(element.getAsJsonObject());
				}
			}
		}
		return objects;
	}

	private static String text(JsonObject source, String field) {
		String value = JsonFields.text(source, field);
		String trimmed = value == null ? "" : value.trim();
		return trimmed.isEmpty() || NO_VALUE.contains(trimmed.toLowerCase(Locale.ENGLISH)) ? null : trimmed;
	}

	private static BigDecimal number(JsonObject source, String field) {
		String value = text(source, field);
		try {
			return value == null ? null : TimePhrases.plain(new BigDecimal(value));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}
