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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits spoken periods ("3 days", "5 years back", "since 2018") into a number and one of the units the forms offer.
 * Anything it is not sure about (ranges, "every 3 months", "since yesterday") gives null, for the clinician to fill.
 */
final class TimePhrases {

	/** A number and its unit: Hours, Days, Weeks, Months or Years. */
	record Period(BigDecimal value, String unit) {
	}

	private static final List<String> NUMBER_WORDS = List.of("zero", "one", "two", "three", "four", "five", "six",
			"seven", "eight", "nine", "ten", "eleven", "twelve");

	private static final Map<Character, String> UNITS = Map.of('h', "Hours", 'd', "Days", 'w', "Weeks", 'm', "Months",
			'y', "Years");

	private static final String PERIOD = "(\\d{1,3}(?:\\.\\d+)?|an?|one|two|three|four|five|six|seven|eight|nine|ten"
			+ "|eleven|twelve)[\\s-]*(h|hrs?|hours?|d|days?|w|wks?|weeks?|mos?|mths?|months?|y|yrs?|years?)\\b\\.?";

	private static final Pattern WHOLE = Pattern.compile("(?:(?:for|since|after|in|within|from|about|around|approximately"
			+ "|the|past|last)\\s+)*" + PERIOD + "(?:\\s*(?:ago|back|before|earlier|later|now|duration))?");

	private static final Pattern AGO = Pattern.compile("(?<![\\d.-])\\b" + PERIOD + "\\s*(?:ago|back)\\b");

	private static final Pattern SINCE = Pattern.compile("\\b(?:for|since|from)\\s+(?:(?:the|past|last)\\s+)*" + PERIOD);

	private static final Pattern YEAR = Pattern.compile("(?:(?:in|since|from)\\s+)?((?:19|20)\\d{2})");

	private TimePhrases() {
	}

	/** The period when the whole phrase is one, for example "3 days" or "for 2 wks". */
	static Period duration(String phrase) {
		if (phrase == null) {
			return null;
		}
		Matcher matcher = WHOLE.matcher(normalise(phrase));
		return matcher.matches() ? period(matcher) : null;
	}

	/** How long ago: a whole period, a calendar year, or "... 5 years back" inside a longer text. */
	static Period timeAgo(String phrase, int currentYear) {
		if (phrase == null) {
			return null;
		}
		Matcher year = YEAR.matcher(normalise(phrase));
		if (year.matches()) {
			int years = currentYear - Integer.parseInt(year.group(1));
			return years > 0 ? new Period(BigDecimal.valueOf(years), "Years") : null;
		}
		Period whole = duration(phrase);
		return whole != null ? whole : only(AGO.matcher(normalise(phrase)));
	}

	/** How long a medicine has been taken: "twice daily for 2 years", "started 5 years back". */
	static Period takenSince(String phrase) {
		if (phrase == null) {
			return null;
		}
		Period since = only(SINCE.matcher(normalise(phrase)));
		return since != null ? since : only(AGO.matcher(normalise(phrase)));
	}

	/** A follow-up period in the units of the revisit field: Days, Weeks or Months. */
	static Period followUp(String phrase) {
		Period period = duration(phrase);
		if (period == null) {
			return null;
		}
		if ("Years".equals(period.unit())) {
			return new Period(plain(period.value().multiply(BigDecimal.valueOf(12))), "Months");
		}
		if ("Hours".equals(period.unit())) {
			BigDecimal[] days = period.value().divideAndRemainder(BigDecimal.valueOf(24));
			return days[1].signum() == 0 && days[0].signum() > 0 ? new Period(plain(days[0]), "Days") : null;
		}
		return period;
	}

	/** The match when there is exactly one; two different periods in a text are ambiguous. */
	private static Period only(Matcher matcher) {
		if (!matcher.find()) {
			return null;
		}
		Period first = period(matcher);
		return matcher.find() ? null : first;
	}

	private static Period period(Matcher matcher) {
		String number = matcher.group(1);
		BigDecimal value;
		if (Character.isDigit(number.charAt(0))) {
			value = plain(new BigDecimal(number));
		} else {
			value = BigDecimal.valueOf(number.startsWith("a") ? 1 : NUMBER_WORDS.indexOf(number));
		}
		return new Period(value, UNITS.get(matcher.group(2).charAt(0)));
	}

	/** Without trailing zeros or an exponent: 38.0 becomes 38. */
	static BigDecimal plain(BigDecimal value) {
		BigDecimal stripped = value.stripTrailingZeros();
		return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
	}

	private static String normalise(String phrase) {
		return phrase.trim().toLowerCase(Locale.ENGLISH).replaceAll("\\s+", " ");
	}
}
