/*
 * This file is part of Codion.
 *
 * Codion is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Codion is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Codion.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Copyright (c) 2021 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.common.utilities.format;

import is.codion.common.utilities.property.PropertyValue;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.chrono.IsoChronology;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import static is.codion.common.utilities.Configuration.stringValue;
import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.toList;

/**
 * Specifies a locale sensitive numerical date format pattern.
 * Note that the time part is 24 hour based and is not locale sensitive.
 * <p>
 * Orders the year and month parts according to locale,
 * with two-digit month and day parts and two or four digit year.
 * {@snippet class = "is.codion.manual.javadoc.LocaleDateTimePatternSnippets" region = "usage":
 * LocaleDateTimePattern pattern = LocaleDateTimePattern.builder() // @start region=usage
 *         .delimiterDash()
 *         .yearFourDigits()
 *         .hoursMinutes()
 *         .build();
 *
 * Locale iceland = Locale.forLanguageTag("is-IS");
 * Locale us = Locale.forLanguageTag("en-US");
 *
 * pattern.datePattern(iceland);     // "dd-MM-yyyy"
 * pattern.datePattern(us);          // "MM-dd-yyyy"
 *
 * pattern.dateTimePattern(iceland); // "dd-MM-yyyy HH:mm"
 * pattern.dateTimePattern(us);      // "MM-dd-yyyy HH:mm" // @end}
 * @see #builder()
 */
public final class LocaleDateTimePattern implements Serializable {

	/**
	 * The default date format pattern
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: HH:mm
	 * </ul>
	 */
	public static final PropertyValue<String> TIME_PATTERN = stringValue(LocaleDateTimePattern.class.getName() + ".timePattern",
					LocaleDateTimePattern.builder()
									.hoursMinutes()
									.build()
									.timePattern()
									.orElseThrow(IllegalStateException::new));

	/**
	 * The default date format pattern
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: dd-MM-yyyy [month/day order is locale specific]
	 * </ul>
	 */
	public static final PropertyValue<String> DATE_PATTERN = stringValue(LocaleDateTimePattern.class.getName() + ".datePattern",
					LocaleDateTimePattern.builder()
									.delimiterDash()
									.yearFourDigits()
									.build()
									.datePattern());

	/**
	 * The default date/time format pattern
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: dd-MM-yyyy HH:mm [month/day order is locale specific]
	 * </ul>
	 */
	public static final PropertyValue<String> DATE_TIME_PATTERN = stringValue(LocaleDateTimePattern.class.getName() + ".dateTimePattern",
					LocaleDateTimePattern.builder()
									.delimiterDash()
									.yearFourDigits()
									.hoursMinutes()
									.build()
									.dateTimePattern());

	@Serial
	private static final long serialVersionUID = 1;

	private static final String FOUR_DIGIT_YEAR = "yyyy";
	private static final String TWO_DIGIT_YEAR = "yy";
	private static final String TWO_DIGIT_MONTH = "MM";
	private static final String TWO_DIGIT_DAY = "dd";
	private static final String HOURS_MINUTES = "HH:mm";
	private static final String HOURS_MINUTES_SECONDS = "HH:mm:ss";
	private static final String HOURS_MINUTES_SECONDS_MILLISECONDS = "HH:mm:ss.SSS";
	private static final String OFFSET_LETTERS = "XxOZ";

	private final String delimiter;
	private final boolean fourDigitYear;
	private final @Nullable String timePattern;

	private LocaleDateTimePattern(Builder builder) {
		this.delimiter = builder.delimiter;
		this.fourDigitYear = builder.fourDigitYear;
		this.timePattern = builder.timePattern;
	}

	/**
	 * @return the time part of this format, an empty Optional if none is available
	 */
	public Optional<String> timePattern() {
		return Optional.ofNullable(timePattern);
	}

	/**
	 * @return the date part of this format using the default Locale
	 */
	public String datePattern() {
		return datePattern(Locale.getDefault());
	}

	/**
	 * @return the date and time (if available) parts of this format using the default Locale
	 */
	public String dateTimePattern() {
		return dateTimePattern(Locale.getDefault());
	}

	/**
	 * @param locale the locale
	 * @return the date part of this format
	 */
	public String datePattern(Locale locale) {
		return datePattern(locale, delimiter, fourDigitYear);
	}

	/**
	 * @param locale the locale
	 * @return the date and time (if available) parts of this format
	 */
	public String dateTimePattern(Locale locale) {
		return dateTimePattern(locale, delimiter, fourDigitYear, timePattern);
	}

	/**
	 * @return a new {@link DateTimeFormatter} instance based on this pattern
	 */
	public DateTimeFormatter formatter() {
		return DateTimeFormatter.ofPattern(dateTimePattern());
	}

	/**
	 * @return a new Builder for a {@link LocaleDateTimePattern}.
	 */
	public static Builder builder() {
		return new Builder();
	}

	/**
	 * Returns a formatter for the given pattern and the type of the values it formats, showing a value holding an
	 * instant in the given zone: an {@link Instant} always, an offset in the pattern showing the zone's, it having none
	 * of its own, and an {@link OffsetDateTime} or a {@link ZonedDateTime} unless the pattern shows an offset, with
	 * {@code X}, {@code x}, {@code O} or {@code Z}, the value then being shown in its own offset, the one it was
	 * recorded with. A value of another type, holding no instant, a {@link java.time.LocalDateTime} or an
	 * {@link java.time.OffsetTime} for example, is shown as it is.
	 * @param pattern the pattern
	 * @param zone the zone to show a value holding an instant in
	 * @param type the type of the values formatted
	 * @return a new {@link DateTimeFormatter}
	 * @throws IllegalArgumentException in case the pattern is invalid
	 */
	public static DateTimeFormatter dateTimeFormatter(String pattern, ZoneId zone, Class<?> type) {
		DateTimeFormatter formatter = DateTimeFormatter.ofPattern(requireNonNull(pattern));
		requireNonNull(zone);
		if (requireNonNull(type).equals(Instant.class) || (type.equals(OffsetDateTime.class)
						|| type.equals(ZonedDateTime.class)) && !showsOffset(pattern)) {
			return formatter.withZone(zone);
		}

		return formatter;
	}

	// a letter outside a quoted literal, two quotes being one quote, either way
	private static boolean showsOffset(String pattern) {
		boolean quoted = false;
		for (int i = 0; i < pattern.length(); i++) {
			char character = pattern.charAt(i);
			if (character == '\'') {
				quoted = !quoted;
			}
			else if (!quoted && OFFSET_LETTERS.indexOf(character) >= 0) {
				return true;
			}
		}

		return false;
	}

	/**
	 * A Builder for {@link LocaleDateTimePattern}.
	 */
	public static final class Builder {

		private String delimiter = ".";
		private boolean fourDigitYear = true;
		private @Nullable String timePattern;

		private Builder() {}

		/**
		 * Default "."
		 * @param delimiter the date delimiter
		 * @return this Builder instance
		 */
		public Builder delimiter(String delimiter) {
			this.delimiter = requireNonNull(delimiter);
			return this;
		}

		/**
		 * @return this Builder instance
		 */
		public Builder delimiterDash() {
			return delimiter("-");
		}

		/**
		 * @return this Builder instance
		 */
		public Builder delimiterDot() {
			return delimiter(".");
		}

		/**
		 * @return this Builder instance
		 */
		public Builder delimiterSlash() {
			return delimiter("/");
		}

		/**
		 * @return this Builder instance
		 */
		public Builder yearTwoDigits() {
			this.fourDigitYear = false;
			return this;
		}

		/**
		 * @return this Builder instance
		 */
		public Builder yearFourDigits() {
			this.fourDigitYear = true;
			return this;
		}

		/**
		 * @return this Builder instance
		 */
		public Builder hoursMinutes() {
			this.timePattern = HOURS_MINUTES;
			return this;
		}

		/**
		 * @return this Builder instance
		 */
		public Builder hoursMinutesSeconds() {
			this.timePattern = HOURS_MINUTES_SECONDS;
			return this;
		}

		/**
		 * @return this Builder instance
		 */
		public Builder hoursMinutesSecondsMilliseconds() {
			this.timePattern = HOURS_MINUTES_SECONDS_MILLISECONDS;
			return this;
		}

		/**
		 * @return a new {@link LocaleDateTimePattern} based on this builder.
		 */
		public LocaleDateTimePattern build() {
			return new LocaleDateTimePattern(this);
		}
	}

	private static String datePattern(Locale locale, String delimiter, boolean fourDigitYear) {
		return dateTimePattern(locale, delimiter, fourDigitYear, null);
	}

	private static String dateTimePattern(Locale locale, String delimiter, boolean fourDigitYear,
																				@Nullable String timePattern) {
		requireNonNull(locale);
		String datePattern = DateTimeFormatterBuilder.
						getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale).toLowerCase(locale);
		List<String> pattern = new ArrayList<>(Arrays.asList(null, null, null));
		pattern.set(indexOf(datePattern, Element.YEAR), fourDigitYear ? FOUR_DIGIT_YEAR : TWO_DIGIT_YEAR);
		pattern.set(indexOf(datePattern, Element.MONTH), TWO_DIGIT_MONTH);
		pattern.set(indexOf(datePattern, Element.DAY), TWO_DIGIT_DAY);
		StringBuilder builder = new StringBuilder(String.join(delimiter, pattern));
		if (timePattern != null) {
			builder.append(" ").append(timePattern);
		}

		return builder.toString();
	}

	private static int indexOf(String pattern, Element element) {
		return Stream.of(pattern.indexOf('y'), pattern.indexOf('m'), pattern.indexOf('d'))
						.sorted()
						.collect(toList())
						.indexOf(pattern.indexOf(element.character()));
	}

	private enum Element {
		YEAR {
			@Override
			char character() {
				return 'y';
			}
		},
		MONTH {
			@Override
			char character() {
				return 'm';
			}
		},
		DAY {
			@Override
			char character() {
				return 'd';
			}
		};

		abstract char character();
	}
}
