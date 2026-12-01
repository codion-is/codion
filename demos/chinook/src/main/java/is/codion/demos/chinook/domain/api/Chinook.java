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
 * Copyright (c) 2004 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.demos.chinook.domain.api;

import is.codion.common.utilities.TypeReference;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityFormatter;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.EntityValidator;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeDefinition.DefaultValue;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.DerivedValue;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.condition.ConditionType;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.ReportType;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.text.FieldPosition;
import java.text.Format;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.regex.Pattern;

import static is.codion.framework.domain.DomainType.domainType;
import static is.codion.framework.domain.operation.FunctionType.functionType;
import static is.codion.framework.domain.operation.ProcedureType.procedureType;
import static is.codion.framework.domain.report.ReportType.reportType;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;

public interface Chinook {

	DomainType DOMAIN = domainType(Chinook.class);

	interface Artist {
		EntityType TYPE = DOMAIN.entityType("chinook.artist", Artist.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<Integer> NUMBER_OF_ALBUMS = TYPE.integerColumn("number_of_albums");
		Column<Integer> NUMBER_OF_TRACKS = TYPE.integerColumn("number_of_tracks");
	}

	interface ArtistTag {
		EntityType TYPE = DOMAIN.entityType("chinook.artist_tag", ArtistTag.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> TAG = TYPE.stringColumn("tag");
		Column<Long> ARTIST_ID = TYPE.longColumn("artist_id");

		Column<LocalDateTime> INSERT_TIME = TYPE.localDateTimeColumn("insert_time");
		Column<String> INSERT_USER = TYPE.stringColumn("insert_user");

		ForeignKey ARTIST_FK = TYPE.foreignKey("artist_fk", ARTIST_ID, Artist.ID);
	}

	interface Album {
		EntityType TYPE = DOMAIN.entityType("chinook.album", Album.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> TITLE = TYPE.stringColumn("title");
		Column<Long> ARTIST_ID = TYPE.longColumn("artist_id");
		Column<byte[]> COVER = TYPE.byteArrayColumn("cover");
		Column<Integer> NUMBER_OF_TRACKS = TYPE.integerColumn("number_of_tracks");
		Column<List<String>> TAGS = TYPE.column("tags", new TypeReference<>() {});
		Column<Integer> RATING = TYPE.integerColumn("rating");

		Column<LocalDateTime> INSERT_TIME = TYPE.localDateTimeColumn("insert_time");
		Column<String> INSERT_USER = TYPE.stringColumn("insert_user");

		ForeignKey ARTIST_FK = TYPE.foreignKey("artist_fk", ARTIST_ID, Artist.ID);
	}

	interface Employee {
		EntityType TYPE = DOMAIN.entityType("chinook.employee", Employee.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> LASTNAME = TYPE.stringColumn("lastname");
		Column<String> FIRSTNAME = TYPE.stringColumn("firstname");
		Column<String> TITLE = TYPE.stringColumn("title");
		Column<Long> REPORTSTO = TYPE.longColumn("reportsto_id");
		Column<LocalDate> BIRTHDATE = TYPE.localDateColumn("birthdate");
		Column<LocalDate> HIREDATE = TYPE.localDateColumn("hiredate");
		Column<String> ADDRESS = TYPE.stringColumn("address");
		Column<String> CITY = TYPE.stringColumn("city");
		Column<String> STATE = TYPE.stringColumn("state");
		Column<String> COUNTRY = TYPE.stringColumn("country");
		Column<String> POSTALCODE = TYPE.stringColumn("postalcode");
		Column<String> PHONE = TYPE.stringColumn("phone");
		Column<String> FAX = TYPE.stringColumn("fax");
		Column<String> EMAIL = TYPE.stringColumn("email");

		Column<LocalDateTime> INSERT_TIME = TYPE.localDateTimeColumn("insert_time");
		Column<String> INSERT_USER = TYPE.stringColumn("insert_user");

		ForeignKey REPORTSTO_FK = TYPE.foreignKey("reportsto_fk", REPORTSTO, Employee.ID);
	}

	interface Customer {
		EntityType TYPE = DOMAIN.entityType("chinook.customer", Customer.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> FIRSTNAME = TYPE.stringColumn("firstname");
		Column<String> LASTNAME = TYPE.stringColumn("lastname");
		Column<String> COMPANY = TYPE.stringColumn("company");
		Column<String> ADDRESS = TYPE.stringColumn("address");
		Column<String> CITY = TYPE.stringColumn("city");
		Column<String> STATE = TYPE.stringColumn("state");
		Column<String> COUNTRY = TYPE.stringColumn("country");
		Column<String> POSTALCODE = TYPE.stringColumn("postalcode");
		Column<String> PHONE = TYPE.stringColumn("phone");
		Column<String> FAX = TYPE.stringColumn("fax");
		Column<String> EMAIL = TYPE.stringColumn("email");
		Column<Long> SUPPORTREP_ID = TYPE.longColumn("supportrep_id");

		Column<LocalDateTime> INSERT_TIME = TYPE.localDateTimeColumn("insert_time");
		Column<String> INSERT_USER = TYPE.stringColumn("insert_user");

		ForeignKey SUPPORTREP_FK = TYPE.foreignKey("supportrep_fk", SUPPORTREP_ID, Employee.ID);

		ReportType<Map<String, ?>, byte[]> REPORT = reportType("customer_report");
	}

	interface Preferences {
		EntityType TYPE = DOMAIN.entityType("chinook.preferences", Preferences.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<Long> CUSTOMER_ID = TYPE.longColumn("customer_id");
		Column<Long> PREFERRED_GENRE_ID = TYPE.longColumn("preferred_genre_id");
		Column<Boolean> NEWSLETTER = TYPE.booleanColumn("newsletter");

		ForeignKey CUSTOMER_FK = TYPE.foreignKey("customer_fk", CUSTOMER_ID, Customer.ID);
		ForeignKey PREFERRED_GENRE_FK = TYPE.foreignKey("preferred_genre_fk", PREFERRED_GENRE_ID, Genre.ID);
	}

	interface Genre {
		EntityType TYPE = DOMAIN.entityType("chinook.genre", Genre.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	interface MediaType {
		EntityType TYPE = DOMAIN.entityType("chinook.mediatype", MediaType.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
	}

	interface Track {
		EntityType TYPE = DOMAIN.entityType("chinook.track", Track.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<Long> ALBUM_ID = TYPE.longColumn("album_id");
		Column<String> ARTIST_NAME = TYPE.stringColumn("artist_name");
		Column<Long> MEDIATYPE_ID = TYPE.longColumn("mediatype_id");
		Column<Long> GENRE_ID = TYPE.longColumn("genre_id");
		Column<String> COMPOSER = TYPE.stringColumn("composer");
		Column<Integer> MILLISECONDS = TYPE.integerColumn("milliseconds");
		Column<Integer> BYTES = TYPE.integerColumn("bytes");
		Column<Integer> RATING = TYPE.integerColumn("rating");
		Column<BigDecimal> UNITPRICE = TYPE.bigDecimalColumn("unitprice");
		Column<Integer> PLAY_COUNT = TYPE.integerColumn("play_count");
		Column<Void> RANDOM = TYPE.column("random()", Void.class);

		Column<LocalDateTime> INSERT_TIME = TYPE.localDateTimeColumn("insert_time");
		Column<String> INSERT_USER = TYPE.stringColumn("insert_user");

		ForeignKey ALBUM_FK = TYPE.foreignKey("album_fk", ALBUM_ID, Album.ID);
		ForeignKey MEDIATYPE_FK = TYPE.foreignKey("mediatype_fk", MEDIATYPE_ID, MediaType.ID);
		ForeignKey GENRE_FK = TYPE.foreignKey("genre_fk", GENRE_ID, Genre.ID);

		// tag::raisePrice[]
		FunctionType<EntityConnection, RaisePriceParameters, Collection<Entity>> RAISE_PRICE = functionType("chinook.raise_price");
		// end::raisePrice[]

		ConditionType NOT_IN_PLAYLIST = TYPE.conditionType("not_in_playlist");

		record RaisePriceParameters(Collection<Long> trackIds, BigDecimal priceIncrease) implements Serializable {

			public RaisePriceParameters {
				requireNonNull(trackIds);
				requireNonNull(priceIncrease);
			}
		}
	}

	interface Invoice {
		EntityType TYPE = DOMAIN.entityType("chinook.invoice", Invoice.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<Long> CUSTOMER_ID = TYPE.longColumn("customer_id");
		Column<LocalDate> DATE = TYPE.localDateColumn("invoicedate");
		Column<String> BILLINGADDRESS = TYPE.stringColumn("billingaddress");
		Column<String> BILLINGCITY = TYPE.stringColumn("billingcity");
		Column<String> BILLINGSTATE = TYPE.stringColumn("billingstate");
		Column<String> BILLINGCOUNTRY = TYPE.stringColumn("billingcountry");
		Column<String> BILLINGPOSTALCODE = TYPE.stringColumn("billingpostalcode");
		Column<BigDecimal> TOTAL = TYPE.bigDecimalColumn("total");
		Column<BigDecimal> CALCULATED_TOTAL = TYPE.bigDecimalColumn("calculated_total");

		Column<LocalDateTime> INSERT_TIME = TYPE.localDateTimeColumn("insert_time");
		Column<String> INSERT_USER = TYPE.stringColumn("insert_user");

		ForeignKey CUSTOMER_FK = TYPE.foreignKey("customer_fk", CUSTOMER_ID, Customer.ID);

		ReportType<Map<String, ?>, byte[]> REPORT = reportType("invoice_report");

		// tag::updateTotals[]
		ProcedureType<EntityConnection, Collection<Long>> UPDATE_TOTALS = procedureType("chinook.update_totals");
		// end::updateTotals[]

		DefaultValue<LocalDate> TODAY = LocalDate::now;
	}

	interface InvoiceLine {
		EntityType TYPE = DOMAIN.entityType("chinook.invoiceline", InvoiceLine.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<Long> INVOICE_ID = TYPE.longColumn("invoice_id");
		Column<Long> TRACK_ID = TYPE.longColumn("track_id");
		Column<BigDecimal> UNITPRICE = TYPE.bigDecimalColumn("unitprice");
		Column<Integer> QUANTITY = TYPE.integerColumn("quantity");
		Property<BigDecimal> TOTAL = TYPE.bigDecimalProperty("total");

		Column<LocalDateTime> INSERT_TIME = TYPE.localDateTimeColumn("insert_time");
		Column<String> INSERT_USER = TYPE.stringColumn("insert_user");

		ForeignKey INVOICE_FK = TYPE.foreignKey("invoice_fk", INVOICE_ID, Invoice.ID);
		ForeignKey TRACK_FK = TYPE.foreignKey("track_fk", TRACK_ID, Track.ID);
	}

	interface Playlist {
		EntityType TYPE = DOMAIN.entityType("chinook.playlist", Playlist.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");

		// tag::randomPlaylist[]
		FunctionType<EntityConnection, RandomPlaylistParameters, Entity> RANDOM_PLAYLIST = functionType("chinook.random_playlist");
		// end::randomPlaylist[]

		record RandomPlaylistParameters(String playlistName, Integer noOfTracks, Collection<Entity> genres) implements Serializable {}
	}

	interface PlaylistTrack {
		EntityType TYPE = DOMAIN.entityType("chinook.playlisttrack", PlaylistTrack.class);

		Column<Long> ID = TYPE.longColumn("id");
		Column<Long> PLAYLIST_ID = TYPE.longColumn("playlist_id");
		Column<Long> TRACK_ID = TYPE.longColumn("track_id");
		Property<Entity> ALBUM = TYPE.entityProperty("album");
		Property<Entity> ARTIST = TYPE.entityProperty("artist");

		ForeignKey PLAYLIST_FK = TYPE.foreignKey("playlist_fk", PLAYLIST_ID, Playlist.ID);
		ForeignKey TRACK_FK = TYPE.foreignKey("track_fk", TRACK_ID, Track.ID);
	}

	interface ArtistRevenue {
		EntityType TYPE = DOMAIN.entityType("chinook.artist_revenue");

		Column<Long> ARTIST_ID = TYPE.longColumn("artist_id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<BigDecimal> TOTAL_REVENUE = TYPE.bigDecimalColumn("total_revenue");
	}

	final class InvoiceLineTotal
					implements DerivedValue<BigDecimal> {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public BigDecimal from(SourceValues values) {
			Integer quantity = values.get(InvoiceLine.QUANTITY);
			BigDecimal unitPrice = values.get(InvoiceLine.UNITPRICE);
			if (unitPrice == null || quantity == null) {
				return null;
			}

			return unitPrice.multiply(BigDecimal.valueOf(quantity));
		}
	}

	final class CustomerFormatter
					implements EntityFormatter {

		@Serial
		private static final long serialVersionUID = 1;

		private static final String LANGUAGE = Locale.getDefault().getLanguage();

		@Override
		public String apply(Entity customer) {
			return switch (LANGUAGE) {
				case "en" -> new StringBuilder()
								.append(customer.get(Customer.LASTNAME))
								.append(", ")
								.append(customer.get(Customer.FIRSTNAME))
								.toString();
				case "is" -> new StringBuilder()
								.append(customer.get(Customer.FIRSTNAME))
								.append(" ")
								.append(customer.get(Customer.LASTNAME))
								.toString();
				default -> throw new IllegalArgumentException("Unsupported language: " + LANGUAGE);
			};
		}
	}

	final class InvoiceFormatter
					implements EntityFormatter {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public String apply(Entity invoice) {
			return "Invoice [" + invoice.formatted(Invoice.ID) + "]";
		}
	}

	final class CoverFormat extends Format {

		private final NumberFormat kbFormat = NumberFormat.getIntegerInstance();

		@Override
		public StringBuffer format(Object value, StringBuffer toAppendTo, FieldPosition pos) {
			if (value != null) {
				toAppendTo.append(kbFormat.format(((byte[]) value).length / 1024) + " Kb");
			}

			return toAppendTo;
		}

		@Override
		public Object parseObject(String source, ParsePosition pos) {
			throw new UnsupportedOperationException();
		}
	}

	/**
	 * A soft constraint: a quantity this large is legal, and occasionally real, so it is not rejected — it is flagged.
	 * The hard tier on this attribute is its {@code minimum(1)}, which no order can be below; there is no ceiling an
	 * order can not be above, only one worth asking about. See {@link EntityValidator#warning(Entity, Attribute)}.
	 */
	final class QuantityValidator implements EntityValidator, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private static final String QUANTITY_WARNING = getBundle(Chinook.class.getName()).getString("large_quantity");
		private static final int LARGE_QUANTITY = 20;

		@Override
		public Optional<String> warning(Entity invoiceLine, Attribute<?> attribute) {
			if (attribute.equals(InvoiceLine.QUANTITY)) {
				Integer quantity = invoiceLine.get(InvoiceLine.QUANTITY);
				if (quantity != null && quantity > LARGE_QUANTITY) {
					return Optional.of(QUANTITY_WARNING);
				}
			}

			return Optional.empty();
		}
	}

	final class EmailValidator implements EntityValidator, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		private static final Pattern EMAIL_PATTERN = Pattern.compile("^(.+)@(.+)$");
		private static final ResourceBundle BUNDLE = getBundle(Chinook.class.getName());

		private final Column<String> emailColumn;

		public EmailValidator(Column<String> emailColumn) {
			this.emailColumn = emailColumn;
		}

		@Override
		public void validate(Entity entity, Attribute<?> attribute) throws AttributeValidationException {
			EntityValidator.super.validate(entity, attribute);
			if (attribute.equals(emailColumn)) {
				validateEmail(entity.get(emailColumn));
			}
		}

		private void validateEmail(String email) throws AttributeValidationException {
			if (!EMAIL_PATTERN.matcher(email).matches()) {
				throw new AttributeValidationException(emailColumn, email, BUNDLE.getString("invalid_email"));
			}
		}
	}
}
