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
 * Copyright (c) 2023 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.demos.world.domain.api;

import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.EntityValidator;
import is.codion.framework.domain.entity.attribute.Attribute;
import is.codion.framework.domain.entity.attribute.AttributeValidator;
import is.codion.framework.domain.entity.attribute.Column;
import is.codion.framework.domain.entity.attribute.DerivedValue;
import is.codion.framework.domain.entity.attribute.ForeignKey;
import is.codion.framework.domain.entity.attribute.Property;
import is.codion.framework.domain.entity.exception.AttributeValidationException;
import is.codion.framework.domain.operation.FunctionType;

import java.io.Serial;
import java.io.Serializable;
import java.util.Comparator;

import static is.codion.framework.domain.operation.FunctionType.functionType;

/**
 * World domain api.
 */
public interface World {

	DomainType DOMAIN = DomainType.domainType(World.class);

	interface City {
		EntityType TYPE = DOMAIN.entityType("world.city");

		Column<Integer> ID = TYPE.integerColumn("id");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<String> COUNTRY_CODE = TYPE.stringColumn("countrycode");
		Column<String> DISTRICT = TYPE.stringColumn("district");
		Column<Integer> POPULATION = TYPE.integerColumn("population");
		// tag::customType[]
		Column<Location> LOCATION = TYPE.column("location", Location.class);
		// end::customType[]
		Column<String> CONTINENT = TYPE.stringColumn("continent");

		ForeignKey COUNTRY_FK = TYPE.foreignKey("country", COUNTRY_CODE, Country.CODE);
	}

	interface Country {
		EntityType TYPE = DOMAIN.entityType("world.country");

		Column<String> CODE = TYPE.stringColumn("code");
		Column<String> NAME = TYPE.stringColumn("name");
		Column<String> CONTINENT = TYPE.stringColumn("continent");
		Column<String> REGION = TYPE.stringColumn("region");
		Column<Double> SURFACEAREA = TYPE.doubleColumn("surfacearea");
		Column<Integer> INDEPYEAR = TYPE.integerColumn("indepyear");
		Column<String> INDEPYEAR_SEARCHABLE = TYPE.stringColumn("indepyear_searchable");
		Column<Integer> POPULATION = TYPE.integerColumn("population");
		Column<Double> LIFE_EXPECTANCY = TYPE.doubleColumn("lifeexpectancy");
		Column<Double> GNP = TYPE.doubleColumn("gnp");
		Column<Double> GNPOLD = TYPE.doubleColumn("gnpold");
		Column<String> LOCALNAME = TYPE.stringColumn("localname");
		Column<String> GOVERNMENTFORM = TYPE.stringColumn("governmentform");
		Column<String> HEADOFSTATE = TYPE.stringColumn("headofstate");
		Column<Integer> CAPITAL = TYPE.integerColumn("capital");
		Column<String> CODE_2 = TYPE.stringColumn("code2");
		Property<Integer> CAPITAL_POPULATION = TYPE.integerProperty("capital_population");
		Column<Integer> NO_OF_CITIES = TYPE.integerColumn("no_of_cities");
		Column<Integer> NO_OF_LANGUAGES = TYPE.integerColumn("no_of_languages");
		Column<byte[]> FLAG = TYPE.byteArrayColumn("flag");

		// tag::foreignKeyCapital[]
		ForeignKey CAPITAL_FK = TYPE.foreignKey("capital_fk", CAPITAL, City.ID);
		// end::foreignKeyCapital[]

		FunctionType<EntityConnection, String, Double> AVERAGE_CITY_POPULATION = functionType("average_city_population");
	}

	interface CountryLanguage {
		EntityType TYPE = DOMAIN.entityType("world.countrylanguage");

		Column<String> COUNTRY_CODE = TYPE.stringColumn("countrycode");
		Column<String> LANGUAGE = TYPE.stringColumn("language");
		Column<Boolean> IS_OFFICIAL = TYPE.booleanColumn("isofficial");
		Column<Double> PERCENTAGE = TYPE.doubleColumn("percentage");
		Property<Integer> NO_OF_SPEAKERS = TYPE.integerProperty("noOfSpeakers");

		ForeignKey COUNTRY_FK = TYPE.foreignKey("country_fk", COUNTRY_CODE, Country.CODE);
	}

	interface Continent {
		EntityType TYPE = DOMAIN.entityType("continent");

		Column<String> NAME = TYPE.stringColumn("continent");
		Column<Integer> SURFACE_AREA = TYPE.integerColumn("surface_area");
		Column<Long> POPULATION = TYPE.longColumn("population");
		Column<Double> MIN_LIFE_EXPECTANCY = TYPE.doubleColumn("min_life_expectancy");
		Column<Double> MAX_LIFE_EXPECTANCY = TYPE.doubleColumn("max_life_expectancy");
		Column<Integer> MIN_INDEPENDENCE_YEAR = TYPE.integerColumn("min_indep_year");
		Column<Integer> MAX_INDEPENDENCE_YEAR = TYPE.integerColumn("max_indep_year");
		Column<Double> GNP = TYPE.doubleColumn("gnp");
	}

	interface Lookup {
		EntityType TYPE = DOMAIN.entityType("world.country_city_lookup");

		Column<String> COUNTRY_CODE = TYPE.stringColumn("country.code");
		Column<String> COUNTRY_NAME = TYPE.stringColumn("country.name");
		Column<String> COUNTRY_CONTINENT = TYPE.stringColumn("country.continent");
		Column<String> COUNTRY_REGION = TYPE.stringColumn("country.region");
		Column<Double> COUNTRY_SURFACEAREA = TYPE.doubleColumn("country.surfacearea");
		Column<Integer> COUNTRY_INDEPYEAR = TYPE.integerColumn("country.indepyear");
		Column<Integer> COUNTRY_POPULATION = TYPE.integerColumn("country.population");
		Column<Double> COUNTRY_LIFEEXPECTANCY = TYPE.doubleColumn("country.lifeexpectancy");
		Column<Double> COUNTRY_GNP = TYPE.doubleColumn("country.gnp");
		Column<Double> COUNTRY_GNPOLD = TYPE.doubleColumn("country.gnpold");
		Column<String> COUNTRY_LOCALNAME = TYPE.stringColumn("country.localname");
		Column<String> COUNTRY_GOVERNMENTFORM = TYPE.stringColumn("country.governmentform");
		Column<String> COUNTRY_HEADOFSTATE = TYPE.stringColumn("country.headofstate");
		Column<String> COUNTRY_CODE2 = TYPE.stringColumn("country.code2");
		Column<byte[]> COUNTRY_FLAG = TYPE.byteArrayColumn("country.flag");
		Column<Integer> CITY_ID = TYPE.integerColumn("city.id");
		Column<String> CITY_NAME = TYPE.stringColumn("city.name");
		Column<String> CITY_DISTRICT = TYPE.stringColumn("city.district");
		Column<Integer> CITY_POPULATION = TYPE.integerColumn("city.population");
		Column<Location> CITY_LOCATION = TYPE.column("city.location", Location.class);
	}

	// tag::customTypeClass[]
	record Location(double latitude, double longitude) implements Serializable {

		@Override
		public String toString() {
			return "[" + latitude + "," + longitude + "]";
		}
	}
	// end::customTypeClass[]

	// tag::validator[]
	final class CityValidator implements EntityValidator, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public void validate(Entity city, Attribute<?> attribute, Operation operation) throws AttributeValidationException {
			EntityValidator.super.validate(city, attribute, operation);
			if (attribute.equals(City.POPULATION)) {
				// population is guaranteed to be non-null after the call to super.validate()
				Integer cityPopulation = city.get(City.POPULATION);
				if (city.present(City.COUNTRY_FK)) {
					Entity country = city.get(City.COUNTRY_FK);
					Integer countryPopulation = country.get(Country.POPULATION);
					if (countryPopulation != null && cityPopulation > countryPopulation) {
						throw new AttributeValidationException(City.POPULATION,
										cityPopulation, "City population can not exceed country population");
					}
				}
			}
		}
	}
	// end::validator[]

	// tag::derivedValue[]
	final class NoOfSpeakers implements DerivedValue<Integer> {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public Integer from(SourceValues values) {
			Double percentage = values.get(CountryLanguage.PERCENTAGE);
			Entity country = values.get(CountryLanguage.COUNTRY_FK);
			if (percentage != null && country != null && country.present(Country.POPULATION)) {
				return Double.valueOf(country.get(Country.POPULATION) * (percentage / 100)).intValue();
			}

			return null;
		}
	}
	// end::derivedValue[]

	final class LocationComparator implements Comparator<Location>, Serializable {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public int compare(Location l1, Location l2) {
			int result = Double.compare(l1.latitude(), l2.latitude());
			if (result == 0) {
				return Double.compare(l1.longitude(), l2.longitude());
			}

			return result;
		}
	}
	// tag::attributeValidator[]
	final class LocationValidator implements AttributeValidator<Location> {

		@Serial
		private static final long serialVersionUID = 1;

		@Override
		public void validate(Location value) {
			if (value.latitude < -90 || value.latitude > 90 || value.longitude < -180 || value.longitude > 180) {
				throw new IllegalArgumentException("Invalid location coordinate: " + value);
			}
		}
	}
	// end::attributeValidator[]
}