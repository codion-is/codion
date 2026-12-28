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
package is.codion.swing.common.ui.component.text;

import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.format.LocaleDateTimePattern;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.resource.MessageBundle;
import is.codion.swing.common.model.component.text.DocumentAdapter;
import is.codion.swing.common.ui.component.calendar.CalendarPanel;
import is.codion.swing.common.ui.component.value.ComponentValue;
import is.codion.swing.common.ui.control.CommandControl;
import is.codion.swing.common.ui.control.Control;
import is.codion.swing.common.ui.control.ControlKey;
import is.codion.swing.common.ui.control.ControlMap;
import is.codion.swing.common.ui.dialog.Dialogs;

import org.jspecify.annotations.Nullable;

import javax.swing.ImageIcon;
import javax.swing.JFormattedTextField;
import javax.swing.KeyStroke;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentEvent.EventType;
import javax.swing.text.MaskFormatter;
import java.text.ParseException;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.Optional;

import static is.codion.common.reactive.state.State.present;
import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.integerValue;
import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static is.codion.swing.common.ui.component.text.TemporalField.ControlKeys.*;
import static is.codion.swing.common.ui.control.ControlMap.controlMap;
import static is.codion.swing.common.ui.key.KeyEvents.keyStroke;
import static java.awt.event.KeyEvent.*;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;

/**
 * A JFormattedTextField for Temporal types.
 * <p>
 * Use {@link #get()} and {@link #set(Temporal)} for accessing and setting the value.
 * A value set reads back as itself, with what the pattern does not show, seconds for one, until the text is edited.
 * A date or time which does not exist, a day beyond the end of its month or 24:00, is no value.
 * A two-digit year is of 2000 to 2099, or the hundred years from {@link Builder#twoDigitYearBase(int)}, unless its
 * digits are those of the year of the value last set, the one being edited, the year then being that one.
 * <p>
 * An {@link OffsetDateTime} is shown in the JVM's zone, unless the pattern shows an offset, see
 * {@link is.codion.common.utilities.format.LocaleDateTimePattern#dateTimeFormatter(String, ZoneId, Class)}.
 * Typed without an offset, it is a local date and time in that zone, one the zone skips refused, and is
 * brought to the offset of the value last set, the one being edited, which the field can not show, a new value
 * getting the offset of the zone. A time in an hour the zone repeats is the earlier of the two, unless the value
 * being edited is in such an hour, which then reads back as itself, as does a time typed within the hour.
 * Adjusted, it is adjusted in that zone, a day keeping the time shown across a change of the zone's offset.
 * <p>
 * An {@link Instant} is shown, typed and adjusted in the JVM's zone the same way, an offset in the pattern showing
 * the zone's, an offset typed taken as typed.
 * <p>
 * The calendar of an {@link OffsetDateTime} or an {@link Instant} shows the date and time the field shows, and a date
 * and time selected is taken as if typed. With an offset in the pattern, an {@link OffsetDateTime} keeps its own,
 * and an {@link Instant} gets the zone's at the date and time selected, one the zone skips refused.
 * @param <T> the temporal type
 * @see #builder()
 */
public final class TemporalField<T extends Temporal> extends JFormattedTextField {

	private static final MessageBundle MESSAGES =
					messageBundle(TemporalField.class, getBundle(TemporalField.class.getName()));

	/**
	 * <p>Specifies whether {@link TemporalField}s are adjustable by default.
	 * <p>The dates of adjustable fields can be adjusted using the keyboard (UP/DOWN arrows by default)
	 * to increment/decrement the date component under the cursor
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see ControlKeys#INCREMENT
	 * @see ControlKeys#DECREMENT
	 */
	public static final PropertyValue<Boolean> ADJUSTABLE = booleanValue(TemporalField.class.getName() + ".adjustable", false);

	/**
	 * <p>Specifies the first of the hundred years a two-digit year typed in a {@link TemporalField} is of, by default.
	 * <p>With the default a two-digit year is of 2000 to 2099, with 1940 it is of 1940 to 2039.
	 * <ul>
	 * <li>Value type: Integer
	 * <li>Default value: 2000
	 * </ul>
	 * @see Builder#twoDigitYearBase(int)
	 */
	public static final PropertyValue<Integer> TWO_DIGIT_YEAR_BASE = integerValue(TemporalField.class.getName() + ".twoDigitYearBase", 2000);

	/**
	 * The controls.
	 */
	public static final class ControlKeys {

		/**
		 * Display a calendar for date/time input.<br>
		 * Default key stroke: INSERT
		 */
		public static final ControlKey<CommandControl> DISPLAY_CALENDAR = CommandControl.key("displayCalendar", keyStroke(VK_INSERT));
		/**
		 * Increments the date component under the cursor.<br>
		 * Default key stroke: UP ARROW
		 */
		public static final ControlKey<CommandControl> INCREMENT = CommandControl.key("increment", keyStroke(VK_UP));
		/**
		 * Decrements the date component under the cursor.<br>
		 * Default key stroke: DOWN ARROW
		 */
		public static final ControlKey<CommandControl> DECREMENT = CommandControl.key("decrement", keyStroke(VK_DOWN));

		private ControlKeys() {}
	}

	private static final char DAY = 'd';
	private static final char MONTH = 'M';
	private static final char YEAR = 'y';
	private static final char HOUR = 'H';
	private static final char MINUTE = 'm';
	private static final char SECOND = 's';

	private final Class<T> type;
	private final DateTimeFormatter formatter;
	private final DateTimeParser<T> dateTimeParser;
	private final Value<T> value = Value.nullable();
	// the pattern as aligned with the text
	private final String textPattern;
	// true if the pattern shows an offset
	private final boolean offset;
	// true if the pattern shows two digits of the year
	private final boolean twoDigitYear;
	private final @Nullable ImageIcon calendarIcon;
	private final ControlMap controlMap;

	// the value last set, the one being edited
	private @Nullable T edited;

	private TemporalField(DefaultBuilder<T> builder) {
		super(createFormatter(builder.mask.mask));
		setToolTipText(builder.dateTimePattern);
		this.type = builder.type;
		this.formatter = inZone(builder.formatter(), builder.type, builder.mask.offset);
		this.dateTimeParser = builder.dateTimeParser();
		this.textPattern = builder.mask.textPattern;
		this.offset = builder.mask.offset;
		this.twoDigitYear = textPattern.contains("yy") && !textPattern.contains("yyy");
		this.calendarIcon = builder.calendarIcon;
		this.controlMap = builder.controlMap;
		ObservableState valuePresent = present(value);
		this.controlMap.control(INCREMENT).set(Control.builder()
						.command(this::increment)
						.enabled(valuePresent)
						.build());
		this.controlMap.control(DECREMENT).set(Control.builder()
						.command(this::decrement)
						.enabled(valuePresent)
						.build());
		this.controlMap.control(DISPLAY_CALENDAR).set(createCalendarControl());
		if (builder.adjustable) {
			this.controlMap.keyEvent(INCREMENT).ifPresent(keyEvent -> keyEvent.enable(this));
			this.controlMap.keyEvent(DECREMENT).ifPresent(keyEvent -> keyEvent.enable(this));
		}
		this.controlMap.keyEvent(DISPLAY_CALENDAR).ifPresent(keyEvent -> keyEvent.enable(this));
		setFocusLostBehavior(builder.focusLostBehaviour);
		getDocument().addDocumentListener(new TemporalDocumentListener());
	}

	/**
	 * Returns a Control for displaying a calendar, an empty Optional
	 * in case a Calendar is not supported for the given temporal type
	 * @return a Control for displaying a calendar
	 */
	public Optional<CommandControl> calendarControl() {
		return controlMap.control(DISPLAY_CALENDAR).optional();
	}

	/**
	 * @return the temporal type class this field is based on
	 */
	public Class<T> type() {
		return type;
	}

	/**
	 * @return the temporal value currently being displayed, an empty Optional in case of an incomplete/unparseable date
	 */
	public Optional<T> optional() {
		return value.optional();
	}

	/**
	 * @return the Temporal value currently being displayed, the value last set while the text is as it was set,
	 * null in case of an incomplete/unparseable date
	 */
	public @Nullable T get() {
		try {
			if (edited != null && getText().equals(formatter.format(edited))) {
				// with what the text does not show
				return edited;
			}
			if (dateTimeParser instanceof OffsetDateTimeParser) {
				return (T) OffsetDateTimeParser.parse(getText(), formatter,
								edited instanceof OffsetDateTime ? (OffsetDateTime) edited : null, twoDigitYear);
			}
			if (dateTimeParser instanceof InstantParser) {
				return (T) InstantParser.parse(getText(), formatter,
								edited instanceof Instant ? (Instant) edited : null, twoDigitYear);
			}
			T parsed = dateTimeParser.parse(getText(), formatter);
			if (twoDigitYear && edited != null && edited.isSupported(ChronoField.YEAR)) {
				parsed = inCentury(parsed, edited.get(ChronoField.YEAR));
			}

			return shown(parsed, getText(), formatter);
		}
		catch (DateTimeException e) {
			return null;
		}
	}

	/**
	 * Sets the temporal value in this field, clears the field if {@code temporal} is null.
	 * @param temporal the temporal value to set
	 */
	public void set(@Nullable T temporal) {
		String text = temporal == null ? "" : formatter.format(temporal);
		edited = temporal;
		setText(text);
	}

	/**
	 * @return an {@link Observable} notified each time the value changes
	 */
	public Observable<T> observable() {
		return value.observable();
	}

	/**
	 * @return a {@link Builder.TemporalTypeStep}
	 */
	public static Builder.TemporalTypeStep builder() {
		return DefaultBuilder.TEMPORAL_TYPE;
	}

	private void increment() {
		increment(1);
	}

	private void decrement() {
		increment(-1);
	}

	private void increment(int amount) {
		int caretPosition = getCaretPosition();
		T temporal = get();
		if (temporal != null && caretPosition <= textPattern.length()) {
			char patternCharacter = caretPosition == textPattern.length() ?
							textPattern.charAt(textPattern.length() - 1) :
							textPattern.charAt(caretPosition);
			ChronoUnit chronoUnit = chronoUnit(patternCharacter);
			if (chronoUnit != null) {
				set(plus(temporal, amount, chronoUnit));
				setCaretPosition(caretPosition);
			}
		}
	}

	/**
	 * An OffsetDateTime or Instant shown in the zone of the formatter is adjusted in that zone, a day keeping the time
	 * shown across a change of the zone's offset, an OffsetDateTime brought back to its own offset.
	 */
	private T plus(T temporal, int amount, ChronoUnit chronoUnit) {
		ZoneId zone = formatter.getZone();
		if (zone != null && temporal instanceof OffsetDateTime) {
			OffsetDateTime offsetDateTime = (OffsetDateTime) temporal;

			return (T) offsetDateTime.atZoneSameInstant(zone).plus(amount, chronoUnit)
							.toOffsetDateTime().withOffsetSameInstant(offsetDateTime.getOffset());
		}
		if (zone != null && temporal instanceof Instant) {
			return (T) ((Instant) temporal).atZone(zone).plus(amount, chronoUnit).toInstant();
		}

		return (T) temporal.plus(amount, chronoUnit);
	}

	/**
	 * A value holding an instant is shown in a zone, an OffsetDateTime in its own offset in case the pattern shows one.
	 * @return the formatter, in the zone of the JVM in case it has none and the type is one to be shown in a zone
	 */
	private static DateTimeFormatter inZone(DateTimeFormatter formatter, Class<?> type, boolean offset) {
		if (formatter.getZone() == null && (Instant.class.equals(type) || (OffsetDateTime.class.equals(type) && !offset))) {
			return formatter.withZone(ZoneId.systemDefault());
		}

		return formatter;
	}

	/**
	 * @param temporal a temporal parsed from a two-digit year
	 * @param year the year of the value being edited, as shown
	 * @return the temporal in the given year, in case the two digits of the years are the same
	 */
	private static <T extends Temporal> T inCentury(T temporal, int year) {
		if (temporal.isSupported(ChronoField.YEAR)) {
			int parsedYear = temporal.get(ChronoField.YEAR);
			// the digits shown are those of the year of the era, 45 for the year -44
			int yearOfEra = year > 0 ? year : 1 - year;
			if (parsedYear != year && (parsedYear - yearOfEra) % 100 == 0) {
				return (T) temporal.with(ChronoField.YEAR, year);
			}
		}

		return temporal;
	}

	/**
	 * A formatter takes a day beyond the end of a month as its last day, and 24:00 as the end of the day.
	 * @param temporal the temporal parsed from the text
	 * @param text the text
	 * @param formatter the formatter
	 * @return the temporal
	 * @throws DateTimeParseException in case the text is not the one the temporal is shown as
	 */
	private static <T extends Temporal> T shown(T temporal, CharSequence text, DateTimeFormatter formatter) {
		if (!formatter.format(temporal).contentEquals(text)) {
			throw new DateTimeParseException("Does not exist", text, 0);
		}

		return temporal;
	}

	private static @Nullable ChronoUnit chronoUnit(char patternCharacter) {
		switch (patternCharacter) {
			case DAY:
				return ChronoUnit.DAYS;
			case MONTH:
				return ChronoUnit.MONTHS;
			case YEAR:
				return ChronoUnit.YEARS;
			case HOUR:
				return ChronoUnit.HOURS;
			case MINUTE:
				return ChronoUnit.MINUTES;
			case SECOND:
				return ChronoUnit.SECONDS;
			default:
				return null;
		}
	}

	private @Nullable CommandControl createCalendarControl() {
		if (CalendarPanel.supports(type)) {
			return Control.builder()
							.command(this::displayCalendar)
							.caption(calendarIcon == null ? "..." : null)
							.smallIcon(calendarIcon)
							.description(MESSAGES.getString("display_calendar"))
							.enabled(calendarEnabledState())
							.build();
		}

		return null;
	}

	private ObservableState calendarEnabledState() {
		State enabledState = State.state(isEnabled());
		addPropertyChangeListener("enabled", event -> enabledState.set((Boolean) event.getNewValue()));

		return enabledState.observable();
	}

	private void displayCalendar() {
		if (LocalDate.class.equals(type())) {
			Dialogs.calendar()
							.owner(this)
							.icon(calendarIcon)
							.value((LocalDate) get())
							.selectLocalDate()
							.ifPresent(selected -> set((T) selected));
		}
		else if (LocalDateTime.class.equals(type()) || OffsetDateTime.class.equals(type()) || Instant.class.equals(type())) {
			Dialogs.calendar()
							.owner(this)
							.icon(calendarIcon)
							.value(calendarValue())
							.selectLocalDateTime()
							.ifPresent(this::calendarSelected);
		}
		else {
			throw new IllegalArgumentException("Unsupported temporal type: " + type());
		}
	}

	/**
	 * @return the date and time a LocalDateTime, an OffsetDateTime or an Instant is shown with, the latter two in the
	 * zone of the formatter, an OffsetDateTime in its own offset in case the formatter has none, null if there is no value
	 */
	@Nullable LocalDateTime calendarValue() {
		T temporal = get();
		if (temporal instanceof LocalDateTime) {
			return (LocalDateTime) temporal;
		}
		ZoneId zone = formatter.getZone();
		if (temporal instanceof OffsetDateTime) {
			OffsetDateTime offsetDateTime = (OffsetDateTime) temporal;

			return zone == null ? offsetDateTime.toLocalDateTime() : offsetDateTime.atZoneSameInstant(zone).toLocalDateTime();
		}
		if (temporal instanceof Instant) {
			return ((Instant) temporal).atZone(zone == null ? ZoneId.systemDefault() : zone).toLocalDateTime();
		}

		return null;
	}

	/**
	 * Sets the date and time selected, with the seconds of the value, the calendar having hours and minutes only.
	 * For an OffsetDateTime or an Instant it is taken as if typed. With an offset in the pattern,
	 * an OffsetDateTime keeps its own, and an Instant, or a field without a value, gets the zone's at the
	 * date and time selected, as text without an offset is parsed, one the zone skips refused, its offset left out.
	 * @param selected the date and time selected
	 */
	void calendarSelected(LocalDateTime selected) {
		LocalDateTime shown = calendarValue();
		LocalDateTime dateTime = shown == null ? selected : selected.withSecond(shown.getSecond()).withNano(shown.getNano());
		if (LocalDateTime.class.equals(type())) {
			set((T) dateTime);
			return;
		}
		T temporal = get();
		if (offset && temporal instanceof OffsetDateTime) {
			OffsetDateTime inOffset = dateTime.atOffset(((OffsetDateTime) temporal).getOffset());
			// without the zone, which would convert the value to it
			selected(formatter.withZone(null).format(inOffset), inOffset);
			return;
		}
		ZoneId zone = formatter.getZone();
		if (zone == null) {
			zone = ZoneId.systemDefault();
		}
		// with an offset in the pattern a field without a value gets the zone's, not the one of the value last set
		OffsetDateTime inZone = OffsetDateTimeParser.inZone(dateTime, zone,
						offset && edited instanceof OffsetDateTime ? null : edited(zone));
		if (inZone != null) {
			// shown in the zone of the formatter
			selected(offset ? formatter.format(inZone) : formatter.format(dateTime), inZone);
		}
		else if (offset) {
			// the text before the offset, the rest left for the mask to fill
			String text = formatter.withZone(null).format(dateTime.atOffset(ZoneOffset.UTC));
			setText(text.substring(0, textPattern.indexOf(Mask.OFFSET)));
		}
		else {
			setText(formatter.format(dateTime));
		}
	}

	/**
	 * @param zone the zone an Instant is shown in
	 * @return the value being edited as an OffsetDateTime, null if there is none
	 */
	private @Nullable OffsetDateTime edited(ZoneId zone) {
		if (edited instanceof OffsetDateTime) {
			return (OffsetDateTime) edited;
		}

		return edited instanceof Instant ? ((Instant) edited).atZone(zone).toOffsetDateTime() : null;
	}

	/**
	 * Sets the value selected, with the seconds the text does not show, in case the formatter shows it as the given
	 * text, otherwise the text, which is then read without them.
	 * @param text the text the date and time selected is shown as
	 * @param selected the value selected
	 */
	private void selected(String text, OffsetDateTime selected) {
		T temporal = (T) (Instant.class.equals(type()) ? selected.toInstant() : selected);
		if (shownAs(temporal, text)) {
			set(temporal);
		}
		else {
			setText(text);
		}
	}

	private boolean shownAs(T temporal, String text) {
		try {
			return formatter.format(temporal).equals(text);
		}
		catch (DateTimeException e) {
			// a formatter without a zone can not show an Instant
			return false;
		}
	}

	private final class TemporalDocumentListener implements DocumentAdapter {

		@Override
		public void contentsChanged(DocumentEvent e) {
			T temporal = get();
			// preventing the value from becoming null on every single edit, since replace
			// is implemented as a remove and insert, the remove resulting in a null value,
			// so we only set the value to null on insert
			if (temporal != null || e.getType() == EventType.INSERT) {
				value.set(temporal);
			}
		}
	}

	/**
	 * A builder for {@link TemporalField}.
	 * <p>
	 * A {@link #validator(is.codion.common.reactive.value.Value.Validator)} validates a value being set. A value typed
	 * is not refused by the field, its text passing through other dates and times on the way: the field keeps showing one
	 * rejected, by this validator or a linked value, which is not notified, the linked value keeping the one it had, and
	 * the exception is rethrown on the Event Dispatch Thread once the edit has completed.
	 * @param <T> the temporal type
	 */
	public interface Builder<T extends Temporal> extends TextFieldBuilder<TemporalField<T>, T, Builder<T>> {

		/**
		 * Provides a {@link Builder}
		 */
		interface TemporalTypeStep {

			/**
			 * A builder for {@link TemporalField}.
			 * This builder supports: {@link LocalTime}, {@link LocalDate}, {@link LocalDateTime}, {@link OffsetDateTime}, {@link Instant},<br>
			 * for other {@link Temporal} types use {@link Builder#dateTimeParser} to supply a {@link DateTimeParser} instance,
			 * building one without it throwing an {@link IllegalStateException}.
			 * @param type the temporal type class
			 * @param <T> the temporal type
			 * @return a new builder
			 */
			<T extends Temporal> Builder<T> type(Class<T> type);
		}

		/**
		 * Sets the date time pattern, of a plain numerical format. An offset in the pattern is of a fixed width,
		 * {@code +HHMM} for {@code xx}, {@code Z}, {@code ZZ} and {@code ZZZ}, {@code +HH:MM} for {@code xxx},
		 * {@code XX} and {@code XXX} being taken as {@code xx} and {@code xxx}, which show UTC as {@code +00:00}
		 * where they show it as {@code Z}. Replaces the formatter with one for the pattern, so call this
		 * before {@link #dateTimeFormatter(DateTimeFormatter)}.
		 * @param dateTimePattern the date time pattern
		 * @return this builder instance
		 * @throws IllegalArgumentException in case the pattern shows an offset of another form
		 */
		Builder<T> dateTimePattern(String dateTimePattern);

		/**
		 * Sets the {@link DateTimeFormatter} for this field, this formatter must
		 * be able to parse the date time pattern this field is based on.
		 * {@link #dateTimePattern(String)} called after this replaces the formatter.
		 * A formatter without a zone is given the zone of the JVM for an {@link Instant}, and for an
		 * {@link OffsetDateTime} unless the pattern shows an offset, the field showing and reading the value in it.
		 * @param dateTimeFormatter the date/time formatter
		 * @return this builder instance
		 */
		Builder<T> dateTimeFormatter(DateTimeFormatter dateTimeFormatter);

		/**
		 * Sets the first of the hundred years a two-digit year typed is of: with 1940 a two-digit year is of 1940 to
		 * 2039, {@code 85} being 1985. A year the pattern shows with two digits is shown the same whatever this is.
		 * The year of a value being edited is kept when its digits are the ones shown, a value of 2085 edited staying
		 * in 2085. Applies to the formatter of {@link #dateTimePattern(String)}, not to one set with
		 * {@link #dateTimeFormatter(DateTimeFormatter)}.
		 * @param twoDigitYearBase the first of the hundred years a two-digit year is of
		 * @return this builder instance
		 * @throws IllegalArgumentException in case the year is less than 1
		 * @see #TWO_DIGIT_YEAR_BASE
		 */
		Builder<T> twoDigitYearBase(int twoDigitYearBase);

		/**
		 * @param dateTimeParser the date/time parser
		 * @return this builder instance
		 */
		Builder<T> dateTimeParser(DateTimeParser<T> dateTimeParser);

		/**
		 * @param focusLostBehaviour the focus lost behaviour, JFormattedTextField.COMMIT by default
		 * @return this builder instance
		 * @see JFormattedTextField#COMMIT
		 * @see JFormattedTextField#COMMIT_OR_REVERT
		 * @see JFormattedTextField#REVERT
		 * @see JFormattedTextField#PERSIST
		 */
		Builder<T> focusLostBehaviour(int focusLostBehaviour);

		/**
		 * @param calendarIcon the calendar icon, null for none
		 * @return this builder instance
		 */
		Builder<T> calendarIcon(@Nullable ImageIcon calendarIcon);

		/**
		 * @param adjustable whether the date can be adjusted using the keyboard
		 * (UP/DOWN arrows by default) to increment/decrement the date component under cursor
		 * @return this builder instance
		 * @see #ADJUSTABLE
		 */
		Builder<T> adjustable(boolean adjustable);

		/**
		 * @param controlKey the control key
		 * @param keyStroke the keyStroke to assign to the given control, null for none
		 * @return this builder instance
		 */
		Builder<T> keyStroke(ControlKey<?> controlKey, @Nullable KeyStroke keyStroke);
	}

	/**
	 * Parses a Temporal value from text with a provided formatter
	 * @param <T> the Temporal type
	 */
	@FunctionalInterface
	public interface DateTimeParser<T extends Temporal> {

		/**
		 * Parses the given text with the given formatter
		 * @param text the text to parse
		 * @param formatter the formatter to use
		 * @return the Temporal value
		 * @throws DateTimeParseException if unable to parse the text
		 */
		T parse(CharSequence text, DateTimeFormatter formatter);
	}

	private static final class DefaultTemporalTypeStep implements Builder.TemporalTypeStep {

		@Override
		public <T extends Temporal> Builder<T> type(Class<T> type) {
			return new DefaultBuilder<>(type);
		}
	}

	private static final class DefaultBuilder<T extends Temporal>
					extends DefaultTextFieldBuilder<TemporalField<T>, T, Builder<T>> implements Builder<T> {

		private static final TemporalTypeStep TEMPORAL_TYPE = new DefaultTemporalTypeStep();
		// the first year a formatter takes a two-digit year in a pattern to be of
		private static final int DEFAULT_TWO_DIGIT_YEAR_BASE = 2000;

		private final Class<T> type;
		private final ControlMap controlMap = controlMap(ControlKeys.class);

		private String dateTimePattern;
		private DateTimeFormatter dateTimeFormatter;
		// false if the formatter was set, replacing the one of the pattern
		private boolean patternFormatter = true;
		private int twoDigitYearBase = TWO_DIGIT_YEAR_BASE.getOrThrow();
		private Mask mask;
		private @Nullable DateTimeParser<T> dateTimeParser;
		private int focusLostBehaviour = JFormattedTextField.COMMIT;
		private @Nullable ImageIcon calendarIcon;
		private boolean adjustable = ADJUSTABLE.getOrThrow();

		private DefaultBuilder(Class<T> type) {
			super(type);
			this.type = requireNonNull(type);
			this.dateTimeParser = defaultDateTimeParser(type);
			dateTimePattern(defaultDateTimePattern());
			// The mask overwrites, typing from the start replaces the value, or only the part typed
			caretPositionOnFocusGained(CaretPosition.START);
		}

		@Override
		public Builder<T> maximumLength(int maximumLength) {
			throw new UnsupportedOperationException("TemporalField uses a date time pattern, not text length, to restrict its input");
		}

		@Override
		public Builder<T> dateTimePattern(String dateTimePattern) {
			Mask patternMask = new Mask(requireNonNull(dateTimePattern));
			this.dateTimeFormatter = LocaleDateTimePattern.dateTimeFormatter(patternMask.pattern, ZoneId.systemDefault(), type);
			this.patternFormatter = true;
			this.dateTimePattern = patternMask.pattern;
			this.mask = patternMask;
			return this;
		}

		@Override
		public Builder<T> dateTimeFormatter(DateTimeFormatter dateTimeFormatter) {
			this.dateTimeFormatter = requireNonNull(dateTimeFormatter);
			this.patternFormatter = false;
			return this;
		}

		@Override
		public Builder<T> twoDigitYearBase(int twoDigitYearBase) {
			if (twoDigitYearBase < 1) {
				throw new IllegalArgumentException("The base of a two-digit year must be a year of the common era: " + twoDigitYearBase);
			}
			this.twoDigitYearBase = twoDigitYearBase;
			return this;
		}

		@Override
		public Builder<T> dateTimeParser(DateTimeParser<T> dateTimeParser) {
			this.dateTimeParser = requireNonNull(dateTimeParser);
			return this;
		}

		@Override
		public Builder<T> focusLostBehaviour(int focusLostBehaviour) {
			this.focusLostBehaviour = focusLostBehaviour;
			return this;
		}

		@Override
		public Builder<T> calendarIcon(@Nullable ImageIcon calendarIcon) {
			this.calendarIcon = calendarIcon;
			return this;
		}

		@Override
		public Builder<T> adjustable(boolean adjustable) {
			this.adjustable = adjustable;
			return this;
		}

		@Override
		public Builder<T> keyStroke(ControlKey<?> controlKey, @Nullable KeyStroke keyStroke) {
			controlMap.keyStroke(controlKey).set(keyStroke);
			return this;
		}

		@Override
		protected TemporalField<T> createTextField() {
			return new TemporalField<>(this);
		}

		@Override
		protected ComponentValue<TemporalField<T>, T> createValue(TemporalField<T> component) {
			return new TemporalValue<>(component, component);
		}

		private DateTimeParser<T> dateTimeParser() {
			if (dateTimeParser == null) {
				throw new IllegalStateException("A DateTimeParser must be specified for a TemporalField of type: " + type);
			}

			return dateTimeParser;
		}

		/**
		 * @return the formatter set, or the one of the pattern, with its two-digit year, if any, from the base
		 */
		private DateTimeFormatter formatter() {
			if (patternFormatter && twoDigitYearBase != DEFAULT_TWO_DIGIT_YEAR_BASE) {
				return mask.formatter(twoDigitYearBase);
			}

			return dateTimeFormatter;
		}

		private String defaultDateTimePattern() {
			if (type.equals(LocalTime.class)) {
				return LocaleDateTimePattern.TIME_PATTERN.getOrThrow();
			}
			else if (type.equals(LocalDate.class)) {
				return LocaleDateTimePattern.DATE_PATTERN.getOrThrow();
			}

			return LocaleDateTimePattern.DATE_TIME_PATTERN.getOrThrow();
		}

		private static <T extends Temporal> @Nullable DateTimeParser<T> defaultDateTimeParser(Class<T> type) {
			if (type.equals(LocalTime.class)) {
				return (DateTimeParser<T>) new LocalTimeParser();
			}
			else if (type.equals(LocalDate.class)) {
				return (DateTimeParser<T>) new LocalDateParser();
			}
			else if (type.equals(LocalDateTime.class)) {
				return (DateTimeParser<T>) new LocalDateTimeParser();
			}
			else if (type.equals(OffsetDateTime.class)) {
				return (DateTimeParser<T>) new OffsetDateTimeParser();
			}
			else if (type.equals(Instant.class)) {
				return (DateTimeParser<T>) new InstantParser();
			}

			return null;
		}

	}

	/**
	 * The mask of a date/time pattern, a digit for each pattern letter, which only works with plain numerical formats,
	 * and a literal for each character of a literal, escaped, a quoted one included, two quotes being one quote,
	 * as {@link DateTimeFormatter} reads them. An offset of a fixed width is a sign and its digits, {@code +HHMM}
	 * for {@code xx}, {@code Z}, {@code ZZ} and {@code ZZZ}, {@code +HH:MM} for {@code xxx}, {@code XX} and {@code XXX}
	 * being taken as {@code xx} and {@code xxx}, which format UTC as {@code +00:00} where they format it as {@code Z},
	 * for which a mask has no room. Along with the pattern as aligned with the text, a letter for each character of
	 * a field and a space for each one of a literal, for adjusting the field under the caret.
	 */
	private static final class Mask {

		private static final char QUOTE = '\'';
		private static final char DIGIT = '#';
		private static final char SIGN = '*';
		private static final char LITERAL = ' ';
		private static final char OFFSET = 'x';
		private static final String OFFSET_LETTERS = "XxZO";
		private static final int TWO_DIGITS = 2;

		// the pattern as the field formats and parses with it
		private final String pattern;
		private final String mask;
		private final String textPattern;
		// true if the pattern shows an offset
		private final boolean offset;

		private Mask(String dateTimePattern) {
			StringBuilder patternBuilder = new StringBuilder();
			StringBuilder maskBuilder = new StringBuilder();
			StringBuilder textPatternBuilder = new StringBuilder();
			boolean quoted = false;
			boolean showsOffset = false;
			int index = 0;
			while (index < dateTimePattern.length()) {
				char character = dateTimePattern.charAt(index);
				if (character == QUOTE && !(index + 1 < dateTimePattern.length() && dateTimePattern.charAt(index + 1) == QUOTE)) {
					quoted = !quoted;
					patternBuilder.append(QUOTE);
					index++;
				}
				else if (!quoted && OFFSET_LETTERS.indexOf(character) >= 0) {
					int count = count(dateTimePattern, index);
					offset(patternBuilder, maskBuilder, textPatternBuilder, dateTimePattern, character, count);
					showsOffset = true;
					index += count;
				}
				else if (!quoted && Character.isLetter(character)) {
					patternBuilder.append(character);
					maskBuilder.append(DIGIT);
					textPatternBuilder.append(character);
					index++;
				}
				else {
					if (character == QUOTE) {
						// two quotes, one quote
						patternBuilder.append(QUOTE);
						index++;
					}
					patternBuilder.append(character);
					// the mask's escape character being a quote as well
					maskBuilder.append(QUOTE).append(character);
					textPatternBuilder.append(LITERAL);
					index++;
				}
			}
			this.pattern = patternBuilder.toString();
			this.mask = maskBuilder.toString();
			this.textPattern = textPatternBuilder.toString();
			this.offset = showsOffset;
		}

		private static void offset(StringBuilder patternBuilder, StringBuilder maskBuilder, StringBuilder textPatternBuilder,
															 String dateTimePattern, char letter, int count) {
			if (letter == 'Z' && count <= 3) {
				append(patternBuilder, letter, count);
				offset(maskBuilder, textPatternBuilder, false);
			}
			else if ((letter == 'x' || letter == 'X') && (count == 2 || count == 3)) {
				append(patternBuilder, OFFSET, count);
				offset(maskBuilder, textPatternBuilder, count == 3);
			}
			else {
				throw new IllegalArgumentException("TemporalField supports an offset of a fixed width, xx, xxx, Z, ZZ, ZZZ, XX or XXX: " + dateTimePattern);
			}
		}

		private static void offset(StringBuilder maskBuilder, StringBuilder textPatternBuilder, boolean colon) {
			maskBuilder.append(SIGN).append(DIGIT).append(DIGIT);
			if (colon) {
				maskBuilder.append(QUOTE).append(':');
			}
			maskBuilder.append(DIGIT).append(DIGIT);
			int width = colon ? 6 : 5;
			append(textPatternBuilder, OFFSET, width);
		}

		/**
		 * @param twoDigitYearBase the first of the hundred years a two-digit year is of
		 * @return a formatter for the pattern, as {@link DateTimeFormatter#ofPattern(String)} returns,
		 * with a two-digit year from the given base, where that one has it from 2000
		 */
		private DateTimeFormatter formatter(int twoDigitYearBase) {
			DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder();
			StringBuilder part = new StringBuilder();
			boolean quoted = false;
			int index = 0;
			while (index < pattern.length()) {
				char character = pattern.charAt(index);
				int count = !quoted && character == YEAR ? count(pattern, index) : 1;
				if (count == TWO_DIGITS) {
					builder.appendPattern(part.toString());
					builder.appendValueReduced(ChronoField.YEAR_OF_ERA, TWO_DIGITS, TWO_DIGITS, twoDigitYearBase);
					part.setLength(0);
				}
				else {
					// two quotes, one quote, quoted or not
					quoted = (character == QUOTE) != quoted;
					append(part, character, count);
				}
				index += count;
			}

			return builder.appendPattern(part.toString()).toFormatter();
		}

		private static int count(String dateTimePattern, int index) {
			char letter = dateTimePattern.charAt(index);
			int count = 0;
			while (index + count < dateTimePattern.length() && dateTimePattern.charAt(index + count) == letter) {
				count++;
			}

			return count;
		}

		private static void append(StringBuilder builder, char character, int count) {
			for (int i = 0; i < count; i++) {
				builder.append(character);
			}
		}
	}

	private static MaskFormatter createFormatter(String mask) {
		try {
			return MaskFormatterBuilder.builder()
							.mask(mask)
							.placeholderCharacter('_')
							.valueContainsLiteralCharacters(true)
							.commitsOnValidEdit(true)
							.build();
		}
		catch (ParseException e) {
			throw new RuntimeException(e);
		}
	}

	private static final class LocalTimeParser implements DateTimeParser<LocalTime> {

		@Override
		public LocalTime parse(CharSequence text, DateTimeFormatter formatter) {
			return LocalTime.parse(text, formatter);
		}
	}

	private static final class LocalDateParser implements DateTimeParser<LocalDate> {

		@Override
		public LocalDate parse(CharSequence text, DateTimeFormatter formatter) {
			return LocalDate.parse(text, formatter);
		}
	}

	private static final class LocalDateTimeParser implements DateTimeParser<LocalDateTime> {

		@Override
		public LocalDateTime parse(CharSequence text, DateTimeFormatter formatter) {
			return LocalDateTime.parse(text, formatter);
		}
	}

	private static final class OffsetDateTimeParser implements DateTimeParser<OffsetDateTime> {

		@Override
		public OffsetDateTime parse(CharSequence text, DateTimeFormatter formatter) {
			return parse(text, formatter, null, false);
		}

		/**
		 * Text without an offset is a local date and time in the zone of the formatter, the system default if it has none,
		 * one the zone skips refused. In the hour a zone repeats, the earlier one, unless the edited value is in such an
		 * hour, its offset in the zone then preferred, so that the second one reads back as itself. The value is brought
		 * to the offset of the edited value, which the text could not show. A two-digit year with the digits of the year
		 * the edited value is shown with is that year.
		 */
		private static OffsetDateTime parse(CharSequence text, DateTimeFormatter formatter, @Nullable OffsetDateTime edited,
																				boolean twoDigitYear) {
			ZoneId zone = formatter.getZone();
			OffsetDateTime typed = withOffset(text, formatter);
			if (typed != null) {
				if (twoDigitYear && edited != null) {
					// the edited value shown in the zone of the formatter or its own offset
					typed = inCentury(typed, zone == null ? edited.getYear() : edited.atZoneSameInstant(zone).getYear());
				}
				// in the offset typed, not the one of the zone
				return shown(typed, text, formatter.withZone(null));
			}
			if (zone == null) {
				zone = ZoneId.systemDefault();
			}
			LocalDateTime localDateTime = LocalDateTime.parse(text, formatter);
			if (twoDigitYear && edited != null) {
				localDateTime = inCentury(localDateTime, edited.atZoneSameInstant(zone).getYear());
			}
			shown(localDateTime, text, formatter.withZone(null));
			OffsetDateTime offsetDateTime = inZone(localDateTime, zone, edited);
			if (offsetDateTime == null) {
				throw new DateTimeParseException("Skipped in " + zone + ": " + localDateTime, text, 0);
			}

			return offsetDateTime;
		}

		/**
		 * @return the text parsed with the offset it shows, null in case it shows none
		 */
		private static @Nullable OffsetDateTime withOffset(CharSequence text, DateTimeFormatter formatter) {
			try {
				// without the zone of the formatter, which gives an offset of its own in case it is one
				return OffsetDateTime.parse(text, formatter.withZone(null));
			}
			catch (DateTimeException e) {
				//assuming 'Unable to obtain OffsetDateTime from TemporalAccessor', the text has no offset
				return null;
			}
		}

		/**
		 * @param localDateTime the local date and time
		 * @param zone the zone
		 * @param edited the value being edited, if any
		 * @return the local date and time in the zone, in the offset of the edited value, null if the zone skips it
		 */
		private static @Nullable OffsetDateTime inZone(LocalDateTime localDateTime, ZoneId zone, @Nullable OffsetDateTime edited) {
			if (zone.getRules().getValidOffsets(localDateTime).isEmpty()) {
				return null;
			}
			OffsetDateTime offsetDateTime = ZonedDateTime.ofLocal(localDateTime, zone, preferred(edited, zone)).toOffsetDateTime();

			return edited == null ? offsetDateTime : offsetDateTime.withOffsetSameInstant(edited.getOffset());
		}

		/**
		 * @return the offset the edited value has in the zone, in case it is in an hour the zone repeats, otherwise null
		 */
		private static @Nullable ZoneOffset preferred(@Nullable OffsetDateTime edited, ZoneId zone) {
			if (edited == null) {
				return null;
			}
			ZonedDateTime zoned = edited.atZoneSameInstant(zone);
			if (zone.getRules().getValidOffsets(zoned.toLocalDateTime()).size() > 1) {
				return zoned.getOffset();
			}

			return null;
		}
	}

	private static final class InstantParser implements DateTimeParser<Instant> {

		@Override
		public Instant parse(CharSequence text, DateTimeFormatter formatter) {
			return parse(text, formatter, null, false);
		}

		/**
		 * Parsed as an OffsetDateTime, the edited value being the edited instant in the zone of the formatter,
		 * so that in the hour a zone repeats it reads back as itself.
		 */
		private static Instant parse(CharSequence text, DateTimeFormatter formatter, @Nullable Instant edited,
																 boolean twoDigitYear) {
			ZoneId zone = formatter.getZone();
			if (zone == null) {
				zone = ZoneId.systemDefault();
			}

			return OffsetDateTimeParser.parse(text, formatter,
							edited == null ? null : edited.atZone(zone).toOffsetDateTime(), twoDigitYear).toInstant();
		}
	}
}
