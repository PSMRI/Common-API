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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

class AlgoSuiteMapperTest {

	private final AlgoSuiteMapper mapper = new AlgoSuiteMapper(
			Clock.fixed(Instant.parse("2026-12-23T10:00:00Z"), ZoneOffset.UTC));

	private JsonObject map(String extractedData) {
		return mapper.map(JsonParser.parseString(extractedData).getAsJsonObject());
	}

	private JsonObject first(String extractedData, String list) {
		return map(extractedData).getAsJsonArray(list).get(0).getAsJsonObject();
	}

	private static void same(JsonObject draft, String list, String expected) {
		assertThat(draft.get(list)).as(list).isEqualTo(JsonParser.parseString(expected.replace('\'', '"')));
	}

	static String fullAnswer() throws IOException {
		try (var in = AlgoSuiteMapperTest.class.getResourceAsStream("/transcription/algosuite-full.json")) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}

	@Test
	void mapsEveryFieldOfTheVendorsFullSample() throws IOException {
		JsonObject draft = mapper
				.map(JsonParser.parseString(fullAnswer()).getAsJsonObject().getAsJsonObject("extracted_data"));

		assertThat(draft.keySet()).hasSize(16);
		same(draft, "chiefComplaints", "[{'text':'Sore throat','durationValue':3,'durationUnit':'Days',"
				+ "'durationText':'3 days','severity':'Mild','character':'Painful on swallowing','location':'Throat'}]");
		same(draft, "findings", "[{'text':'Throat mildly congested','bodySystem':'ENT',"
				+ "'significance':'Consistent with viral infection'}]");
		same(draft, "diagnoses", "[{'text':'Viral upper respiratory tract infection','type':'PRINCIPAL',"
				+ "'icdCode':'J06.9','status':'Active'}]");
		same(draft, "medications", "[{'name':'Paracetamol','dose':'500 mg','frequency':'Every 8 hours',"
				+ "'durationValue':3,'durationUnit':'Days','durationText':'3 days','route':'Oral'}]");
		same(draft, "vitals", "[{'code':'TEMPERATURE','name':'Body Temperature','value':100.4,'unit':'F',"
				+ "'interpretation':'Elevated'}]");
		same(draft, "history", "[{'type':'PAST_MEDICAL','text':'Type 2 diabetes for 8 years','timeAgoValue':8,"
				+ "'timeAgoUnit':'Years','relation':null,'onset':'2018','status':'Chronic',"
				+ "'significance':'Raises infection risk'}]");
		same(draft, "comorbidities", "[{'name':'Hypertension','description':'On treatment','icdCode':'I10',"
				+ "'status':'Controlled','timeAgoValue':null,'timeAgoUnit':null}]");
		same(draft, "currentMedications", "[{'name':'Metformin','dose':'500 mg','frequency':'Twice daily',"
				+ "'timeAgoValue':null,'timeAgoUnit':null}]");
		same(draft, "allergies", "[{'allergen':'Penicillin','reaction':'Rash','severity':'Moderate'}]");
		same(draft, "investigationResults", "[{'name':'HbA1c','result':7.8,'unit':'%','referenceRange':'4.0-5.6',"
				+ "'flag':'HIGH','panel':'Diabetes panel','resultDate':'2026-11-20'}]");
		same(draft, "investigations", "[{'name':'Complete blood count','timeframe':'If fever lasts beyond 5 days',"
				+ "'reason':'Rule out bacterial infection'}]");
		same(draft, "followUp", "[{'type':'APPOINTMENT','text':'Review if fever persists','timeframe':'5 days',"
				+ "'timeframeValue':5,'timeframeUnit':'Days'}]");
		same(draft, "imaging", "[{'scanType':'Chest X-ray','bodyPart':'Chest','findings':'Clear lung fields',"
				+ "'impression':'Normal study'}]");
		same(draft, "clinicalScores", "[{'name':'CURB-65','value':0,'unit':'points','interpretation':'Low risk'}]");
		same(draft, "remarks", "[{'text':'Antibiotics not indicated','context':'Treatment plan'}]");
		same(draft, "other", "[{'type':'Negative Symptoms','text':'Denies chest pain and breathlessness'}]");
	}

	@Test
	void toleratesMissingListsUnknownFieldsAndPlaceholders() {
		JsonObject draft = map("{\"pregnancy\":[{\"lmp\":\"x\"}],\"findings\":null,\"remarks\":\"text\","
				+ "\"symptoms\":[{\"symptom_description\":\"fever\",\"severity\":\"Not mentioned\",\"new\":1},"
				+ "{\"symptom_description\":\"N/A\"},\"odd\"]}");

		assertThat(draft.keySet()).hasSize(16);
		assertThat(draft.getAsJsonArray("findings")).isEmpty();
		assertThat(draft.getAsJsonArray("remarks")).isEmpty();
		assertThat(draft.getAsJsonArray("chiefComplaints")).hasSize(1);
		assertThat(draft.getAsJsonArray("chiefComplaints").get(0).getAsJsonObject().get("severity").isJsonNull())
				.isTrue();
	}

	@ParameterizedTest
	@CsvSource({ "Temp,38,°C,TEMPERATURE,100.4,F", "Temperature,101,F,TEMPERATURE,101,F", "HR,88,bpm,PULSE_RATE,88,bpm",
			"RR,18,/min,RESPIRATORY_RATE,18,/min", "SpO2,97,%,SPO2,97,%", "Height,1.65,m,HEIGHT,165,cm",
			"Ht,65,inches,HEIGHT,165.1,cm", "Weight,2750,grams,WEIGHT,2.75,kg", "Wt,132,lbs,WEIGHT,59.87,kg",
			"Random Blood Sugar,7,mmol/L,RBS,126,mg/dL", "Systolic BP,130,mmHg,BP_SYSTOLIC,130,mmHg",
			"Blood Pressure (Diastolic),84,mmHg,BP_DIASTOLIC,84,mmHg", "Waist circumference,90,cm,OTHER,90,cm",
			"Fasting blood sugar,110,mg/dL,OTHER,110,mg/dL",
			// Units that cannot be converted safely must not reach a form field.
			"Height,5.6,feet,OTHER,5.6,feet", "Weight,9,stone,OTHER,9,stone" })
	void codesAndConvertsVitals(String name, String value, String unit, String code, String mapped, String formUnit) {
		JsonObject vital = first("{\"vital_signs\":[{\"vital_sign\":\"" + name + "\",\"value\":" + value
				+ ",\"unit\":\"" + unit + "\"}]}", "vitals");

		assertThat(vital.get("code").getAsString()).isEqualTo(code);
		assertThat(vital.get("value").getAsBigDecimal().toPlainString()).isEqualTo(mapped);
		assertThat(vital.get("unit").getAsString()).isEqualTo(formUnit);
	}

	@ParameterizedTest
	@CsvSource({ "Blood pressure 130/84,130,Normal", "BP,\"130/84\",Normal", "Blood pressure,130,130 over 84" })
	void splitsBloodPressureFromAnyField(String name, String value, String interpretation) {
		JsonObject draft = map("{\"vital_signs\":[{\"vital_sign\":\"" + name + "\",\"value\":" + value
				+ ",\"unit\":\"mmHg\",\"interpretation\":\"" + interpretation + "\"}]}");

		assertThat(draft.getAsJsonArray("vitals")).hasSize(2);
		JsonObject systolic = draft.getAsJsonArray("vitals").get(0).getAsJsonObject();
		JsonObject diastolic = draft.getAsJsonArray("vitals").get(1).getAsJsonObject();
		assertThat(systolic.get("code").getAsString()).isEqualTo("BP_SYSTOLIC");
		assertThat(systolic.get("value").getAsInt()).isEqualTo(130);
		assertThat(diastolic.get("code").getAsString()).isEqualTo("BP_DIASTOLIC");
		assertThat(diastolic.get("value").getAsInt()).isEqualTo(84);
	}

	@Test
	void keepsWhatDoesNotFitItsFieldAsText() {
		JsonObject draft = map("{\"vital_signs\":[{\"vital_sign\":\"Blood pressure\",\"value\":130,\"unit\":\"mmHg\","
				+ "\"interpretation\":\"on 10/12\"},{\"vital_sign\":\"Pulse\",\"value\":\"regular\"}],"
				+ "\"investigations\":[{\"investigation_name\":\"Dengue NS1\",\"result\":\"Positive\"}]}");

		assertThat(draft.getAsJsonArray("vitals")).isEmpty();
		same(draft, "other", "[{'type':'Vital sign','text':'Blood pressure 130 mmHg on 10/12'},"
				+ "{'type':'Vital sign','text':'Pulse regular'},"
				+ "{'type':'Investigation result','text':'Dengue NS1 Positive'}]");
	}

	@ParameterizedTest
	@CsvSource(nullValues = "none", value = { "Family History,Father has diabetes,FAMILY,Father",
			"Family History,Maternal grandmother had TB,FAMILY,Grandparent", "Family History,Wife has asthma,FAMILY,Spouse",
			"Family History,Mother's brother had a stroke,FAMILY,none", "Past Surgical History,Appendectomy,PAST_SURGICAL,none",
			"Social History,Smoker,PERSONAL,none", "Birth History,Normal delivery,OTHER,none",
			"Past Medical History,Father brought the patient,PAST_MEDICAL,none" })
	void sortsHistoryAndFindsTheRelative(String type, String details, String expectedType, String relation) {
		JsonObject item = first("{\"history\":[{\"history_type\":\"" + type + "\",\"details\":\"" + details + "\"}]}",
				"history");

		assertThat(item.get("type").getAsString()).isEqualTo(expectedType);
		assertThat(JsonFields.text(item, "relation")).isEqualTo(relation);
	}

	@Test
	void dropsUnknownEnumValues() {
		assertThat(first("{\"diagnoses\":[{\"diagnosis_description\":\"x\",\"diagnosis_type\":\"MAIN\"}]}", "diagnoses")
				.get("type").isJsonNull()).isTrue();
	}
}
