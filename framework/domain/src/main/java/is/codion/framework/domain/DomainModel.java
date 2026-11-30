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
 * Copyright (c) 2010 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.domain;

import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entities.Configurable;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.operation.DatabaseFunction;
import is.codion.framework.domain.operation.DatabaseProcedure;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.Report;
import is.codion.framework.domain.report.ReportType;

import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static java.util.Arrays.asList;
import static java.util.Collections.unmodifiableMap;
import static java.util.Objects.requireNonNull;

/**
 * A base {@link Domain} implementation. Extend to define a domain model.
 * @see #add(EntityDefinition...)
 * @see #add(ReportType, Report)
 * @see #add(ProcedureType, DatabaseProcedure)
 * @see #add(FunctionType, DatabaseFunction)
 */
public abstract class DomainModel implements Domain {

	private final DomainType domainType;
	private final Entities entities;
	private final Configurable configurable;
	private final DomainReports domainReports = new DomainReports();
	private final DomainProcedures domainProcedures = new DomainProcedures();
	private final DomainFunctions domainFunctions = new DomainFunctions();

	/**
	 * Instantiates a new DomainModel identified by the given {@link DomainType}.
	 * @param domainType the Domain model type to associate with this domain model
	 */
	protected DomainModel(DomainType domainType) {
		this.domainType = requireNonNull(domainType);
		this.configurable = Entities.configurable(domainType);
		this.entities = configurable.entities();
	}

	@Override
	public final DomainType type() {
		return domainType;
	}

	@Override
	public final Entities entities() {
		return entities;
	}

	@Override
	public final Map<ReportType<?, ?>, Report<?, ?, ?>> reports() {
		return unmodifiableMap(domainReports.reports);
	}

	@Override
	public final Map<ProcedureType<?, ?>, DatabaseProcedure<?, ?>> procedures() {
		return unmodifiableMap(domainProcedures.procedures);
	}

	@Override
	public final Map<FunctionType<?, ?, ?>, DatabaseFunction<?, ?, ?>> functions() {
		return unmodifiableMap(domainFunctions.functions);
	}

	@Override
	public final <P extends @Nullable Object, R> Report<?, P, R> report(ReportType<P, R> reportType) {
		return domainReports.report(reportType);
	}

	@Override
	public final <C, P extends @Nullable Object> DatabaseProcedure<C, P> procedure(ProcedureType<C, P> procedureType) {
		return domainProcedures.procedure(procedureType);
	}

	@Override
	public final <C, P extends @Nullable Object, R extends @Nullable Object> DatabaseFunction<C, P, R> function(FunctionType<C, P, R> functionType) {
		return domainFunctions.function(functionType);
	}

	/**
	 * Adds a new {@link EntityDefinition} to this domain model.
	 * @param definitions the definitions to add
	 * @throws IllegalArgumentException in case a entityType has already been used to define an entity
	 * @throws IllegalArgumentException in case no attribute definitions are specified for an entity
	 */
	protected final void add(EntityDefinition... definitions) {
		Arrays.stream(requireNonNull(definitions)).forEach(configurable::add);
	}

	/**
	 * Adds a report to this domain model.
	 * @param reportType the report to add
	 * @param report the actual report to associate with the report type
	 * @param <T> the type of the loaded report object
	 * @param <P> the report parameters type
	 * @param <R> the report result type
	 * @throws RuntimeException in case loading the report failed
	 * @throws IllegalArgumentException in case the report has already been added
	 */
	protected final <T, P extends @Nullable Object, R> void add(ReportType<P, R> reportType, Report<T, P, R> report) {
		domainReports.addReport(reportType, report);
	}

	/**
	 * Adds the given procedure to this domain
	 * @param procedureType the procedure type to identify the procedure
	 * @param procedure the procedure to add
	 * @param <C> the connection type
	 * @param <P> the parameter type
	 * @throws IllegalArgumentException in case a procedure has already been associated with the given type
	 */
	protected final <C, P extends @Nullable Object> void add(ProcedureType<C, P> procedureType, DatabaseProcedure<C, P> procedure) {
		domainProcedures.addProcedure(procedureType, procedure);
	}

	/**
	 * Adds the given function to this domain
	 * @param functionType the function type to identify the function
	 * @param function the function to add
	 * @param <C> the connection type
	 * @param <P> the parameter type
	 * @param <R> the result type
	 * @throws IllegalArgumentException in case a function has already been associated with the given type
	 */
	protected final <C, P extends @Nullable Object, R extends @Nullable Object> void add(FunctionType<C, P, R> functionType, DatabaseFunction<C, P, R> function) {
		domainFunctions.addFunction(functionType, function);
	}

	/**
	 * Specifies whether foreign keys are validated by asserting that the referenced entity has been defined.
	 * Disable this validation in cases where entities have circular references.
	 * @param validateForeignKeys true to enable foreign key validation, false to disable
	 */
	protected final void validateForeignKeys(boolean validateForeignKeys) {
		configurable.validateForeignKeys(validateForeignKeys);
	}

	/**
	 * Adds all non-existing entities, procedures, functions and reports from the given domain model.
	 * Entries that already exist are silently skipped. This means you can safely compose domains
	 * that may have already been composed - only the first occurrence of each type is included.
	 * Types cannot be overridden or replaced.
	 * <p>An entity added is the definition of the domain it comes from, shared with it, its foreign keys referencing
	 * the entities of that domain. Defining an entity type in this domain before adding a domain which defines the same
	 * type is therefore not a way to replace it: the entities added still reference the definition of their own domain,
	 * and an entity of that type is deserialized by whichever of the two definitions was defined last.
	 * @param domain the domain model to copy from
	 * @see #addEntities(Domain)
	 * @see #addProcedures(Domain)
	 * @see #addFunctions(Domain)
	 * @see #addReports(Domain)
	 */
	protected final void add(Domain domain) {
		addEntities(domain);
		addProcedures(domain);
		addFunctions(domain);
		addReports(domain);
	}

	/**
	 * Adds all non-existing entities from the given domain to this domain.
	 * Entities that already exist are silently skipped, see {@link #add(Domain)} on an entity type defined in both.
	 * @param domain the domain model which entities to add
	 * @see EntityType#name()
	 * @see Entities#contains(EntityType)
	 */
	protected final void addEntities(Domain domain) {
		configurable.add(requireNonNull(domain).entities());
	}

	/**
	 * Adds the specified entities and their required dependencies from the given domain to this domain.
	 * Entities that already exist are silently skipped, see {@link #add(Domain)} on an entity type defined in both.
	 * @param domain the domain model
	 * @param entityTypes the entity types from the given domain to add
	 * @see EntityType#name()
	 * @see Entities#contains(EntityType)
	 */
	protected final void addEntities(Domain domain, EntityType... entityTypes) {
		addEntities(domain, asList(entityTypes));
	}

	/**
	 * Adds the specified entities and their required dependencies from the given domain to this domain.
	 * Entities that already exist are silently skipped, see {@link #add(Domain)} on an entity type defined in both.
	 * @param domain the domain model
	 * @param entityTypes the entity types from the given domain to add
	 * @see EntityType#name()
	 * @see Entities#contains(EntityType)
	 */
	protected final void addEntities(Domain domain, Collection<EntityType> entityTypes) {
		configurable.add(requireNonNull(domain).entities(), new HashSet<>(requireNonNull(entityTypes)));
	}

	/**
	 * Adds all non-existing procedures from the given domain to this domain.
	 * Procedures that already exist are silently skipped.
	 * @param domain the domain model which procedures to add
	 */
	protected final void addProcedures(Domain domain) {
		requireNonNull(domain).procedures().entrySet().stream()
						.filter(entry -> !domainProcedures.procedures.containsKey(entry.getKey()))
						.forEach(entry -> domainProcedures.procedures.put(entry.getKey(), entry.getValue()));
	}

	/**
	 * Adds all non-existing functions from the given domain to this domain.
	 * Functions that already exist are silently skipped.
	 * @param domain the domain model which functions to add
	 */
	protected final void addFunctions(Domain domain) {
		requireNonNull(domain).functions().entrySet().stream()
						.filter(entry -> !domainFunctions.functions.containsKey(entry.getKey()))
						.forEach(entry -> domainFunctions.functions.put(entry.getKey(), entry.getValue()));
	}

	/**
	 * Adds all non-existing reports from the given domain to this domain.
	 * Reports that already exist are silently skipped.
	 * @param domain the domain model which reports to add
	 */
	protected final void addReports(Domain domain) {
		requireNonNull(domain).reports().entrySet().stream()
						.filter(entry -> !domainReports.reports.containsKey(entry.getKey()))
						.forEach(entry -> domainReports.reports.put(entry.getKey(), entry.getValue()));
	}

	private static final class DomainProcedures {

		private final Map<ProcedureType<?, ?>, DatabaseProcedure<?, ?>> procedures = new HashMap<>();

		private void addProcedure(ProcedureType<?, ?> procedureType, DatabaseProcedure<?, ?> procedure) {
			if (procedures.containsKey(requireNonNull(procedureType))) {
				throw new IllegalArgumentException("Procedure already defined: " + procedureType);
			}

			procedures.put(procedureType, requireNonNull(procedure));
		}

		private <C, P extends @Nullable Object> DatabaseProcedure<C, P> procedure(ProcedureType<C, P> procedureType) {
			DatabaseProcedure<C, P> operation = (DatabaseProcedure<C, P>) procedures.get(requireNonNull(procedureType));
			if (operation == null) {
				throw new IllegalArgumentException("Procedure not found: " + procedureType);
			}

			return operation;
		}
	}

	private static final class DomainFunctions {

		private final Map<FunctionType<?, ?, ?>, DatabaseFunction<?, ?, ?>> functions = new HashMap<>();

		private void addFunction(FunctionType<?, ?, ?> functionType, DatabaseFunction<?, ?, ?> function) {
			if (functions.containsKey(requireNonNull(functionType))) {
				throw new IllegalArgumentException("Function already defined: " + functionType);
			}

			functions.put(functionType, requireNonNull(function));
		}

		private <C, P extends @Nullable Object, R extends @Nullable Object> DatabaseFunction<C, P, R> function(FunctionType<C, P, R> functionType) {
			DatabaseFunction<C, P, R> operation = (DatabaseFunction<C, P, R>) functions.get(requireNonNull(functionType));
			if (operation == null) {
				throw new IllegalArgumentException("Function not found: " + functionType);
			}

			return operation;
		}
	}

	private static final class DomainReports {

		private final Map<ReportType<?, ?>, Report<?, ?, ?>> reports = new HashMap<>();

		private <T, P extends @Nullable Object, R> void addReport(ReportType<P, R> reportType, Report<T, P, R> report) {
			if (reports.containsKey(requireNonNull(reportType))) {
				throw new IllegalArgumentException("Report already defined: " + reportType);
			}
			requireNonNull(report).load();
			reports.put(reportType, report);
		}

		private <P extends @Nullable Object, R> Report<?, P, R> report(ReportType<P, R> reportType) {
			Report<?, P, R> report = (Report<?, P, R>) reports.get(requireNonNull(reportType));
			if (report == null) {
				throw new IllegalArgumentException("Report not found: " + reportType);
			}

			return report;
		}
	}
}
