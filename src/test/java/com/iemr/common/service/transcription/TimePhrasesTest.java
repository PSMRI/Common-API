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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.iemr.common.service.transcription.TimePhrases.Period;

class TimePhrasesTest {

	private static String show(Period period) {
		return period == null ? "none" : period.value().toPlainString() + " " + period.unit();
	}

	@ParameterizedTest
	@CsvSource({ "3 days,3 Days", "6 hrs,6 Hours", "2 wks,2 Weeks", "1 month,1 Months", "for 2 years,2 Years",
			"10 days.,10 Days", "two weeks,2 Weeks", "a week,1 Weeks", "3-days,3 Days", "1.5 years,1.5 Years",
			"past 3 days,3 Days" })
	void splitsDurations(String phrase, String expected) {
		assertThat(show(TimePhrases.duration(phrase))).isEqualTo(expected);
	}

	@ParameterizedTest
	@ValueSource(strings = { "since yesterday", "3-4 days", "2 to 3 weeks", "every 3 months", "3 times a day",
			"10 minutes", "more than 3 days", "1 year 6 months", "" })
	void leavesUnclearDurationsToTheUser(String phrase) {
		assertThat(TimePhrases.duration(phrase)).isNull();
	}

	@ParameterizedTest
	@CsvSource({ "5 years back,5 Years", "5 years ago,5 Years", "2018,8 Years", "since 2018,8 Years", "2026,none",
			"2030,none", "Appendix removed 5 years back,5 Years", "typhoid 2 years ago and malaria 5 years ago,none",
			"had fever 2-3 years ago,none", "took tablets for 8 days,none" })
	void splitsTimeAgo(String phrase, String expected) {
		assertThat(show(TimePhrases.timeAgo(phrase, 2026))).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({ "twice daily for 2 years,2 Years", "once daily since 6 months,6 Months", "every 8 hours,none",
			"twice daily,none" })
	void splitsHowLongAMedicineIsTaken(String phrase, String expected) {
		assertThat(show(TimePhrases.takenSince(phrase))).isEqualTo(expected);
	}

	@ParameterizedTest
	@CsvSource({ "5 days,5 Days", "after 2 weeks,2 Weeks", "1 year,12 Months", "48 hours,2 Days", "6 hours,none",
			"If fever lasts beyond 5 days,none" })
	void splitsFollowUpIntoTheUnitsOfTheRevisitField(String phrase, String expected) {
		assertThat(show(TimePhrases.followUp(phrase))).isEqualTo(expected);
	}

	@Test
	void acceptsNoPhrase() {
		assertThat(TimePhrases.duration(null)).isNull();
		assertThat(TimePhrases.timeAgo(null, 2026)).isNull();
		assertThat(TimePhrases.takenSince(null)).isNull();
		assertThat(TimePhrases.followUp(null)).isNull();
	}
}
