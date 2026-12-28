# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository, the Codion framework itself.

## Project Overview

Codion is a full-stack Java rich client desktop CRUD application framework based solely on Java Standard Edition components. It follows Domain-Driven Design principles with Entity-Relationship concepts rather than ORM. The framework has been continuously refined for over 20 years and is designed for internal business/scientific applications with 1-10 users, though it can handle thousands of concurrent users (see `documentation/src/docs/asciidoc/images/monitoring`).

**Key Technologies:**
- Java 21 (the bytecode target), the Java Platform Module System, a `module-info.java` per module
- Gradle build system
- Swing UI framework
- JUnit 5 for testing, H2 for the test databases
- Multiple database support: Db2, Derby, H2, HSQLDB, MariaDB, MySQL, Oracle, PostgreSQL, SQLite and SQL Server

## Design Philosophy

- **Observable/Reactive Patterns Throughout** - Everything is observable (`Value<T>`, `State`, `Event`, `Signal<T>`)
- **Builders All the Way Down** - Fluent API configuration for consistency and discoverability
- **Continuous Refinement** - ~20 years of development, 3+ years of polishing (see `changelog.md` for a few years worth of mostly polishing, 700+ renames, 460+ removals)
- **Pragmatic Over Dogmatic** - Built for real internal business applications
- **Keyboard First** - Everything reachable without a mouse
- **Descending from Peak Complexity** - See `documentation/src/docs/asciidoc/images/complexity.png` for metrics showing decreasing complexity over time

## Essential Commands

```bash
./gradlew build                                  # Full build: compile, test, javadoc
./gradlew build -x test                          # Build without tests
./gradlew test                                   # Run all tests
./gradlew :codion-common-utilities:test          # Test a single module
./gradlew test --tests "ClassName.methodName"    # Run a single test class or method
./gradlew spotlessCheck                          # Check the license headers
./gradlew spotlessApply                          # Add missing license headers
./gradlew :demo-chinook:runClientLocal           # Run the Chinook demo with a local connection
```

- **Verify in proportion to the change.** An internal change: the module's tests. A public API or javadoc change: `./gradlew build -x test`, which compiles every dependent and runs javadoc, catching broken `{@link}`s, plus the touched modules' tests. The full `./gradlew build` before a release.
- **Spotless only checks license headers,** on Java sources including `package-info.java` and `module-info.java`. Formatting and import order are kept by hand, following the surrounding code.

## Modules

```
common/
  utilities/       Configuration and PropertyValue, Operator, User, text and formatting utilities
  reactive/        Sensor, Observer, Observable, Value, State, Event, Signal
  model/           UI-agnostic condition, filter, selection and table models, Worker
  db/              Database (dialect and JDBC plumbing), connection pools, database exceptions
  rmi/             Remote server and client base
  i18n/            Shared messages
framework/
  domain/          Entity modeling: entities, attributes, conditions, function, procedure and report types
  db/              EntityConnection, the connection API
  db-local/        JDBC based connection
  db-local-test/   Tests of the JDBC based connection on every supported database, not published
  db-rmi/          RMI based connection
  db-http/         HTTP based connection
  json-domain/     JSON serialization of entities and conditions
  json-db/         JSON serialization of the connection requests and errors
  server/          EntityServer
  servlet/         HTTP endpoint
  model/           UI-agnostic entity models: edit, table, condition, combo box and search models
  domain-db/       Domain models from database metadata
  domain-test/     Domain unit test support
  model-test/      Model unit test support
  i18n/            Shared framework messages
swing/
  common-model/    Swing adapters of the common models
  common-ui/       Standalone Swing toolkit: component builders, controls, tables, dialogs
  framework-model/ Swing entity models
  framework-ui/    Entity panels, edit and table panels, application frame
dbms/              One module per database
plugins/           Connection pools, JasperReports, FlatLaf and themes, logging proxies
tools/             Domain generator, load testing, server monitor, Swing robot and MCP
demos/             chinook, employees, petclinic, petstore, world, manual (the manual's examples), and more
documentation/     The asciidoc manual, technical docs and tutorials
```

Project names follow the directories, `framework/db-local` being `:codion-framework-db-local`, apart from the plugins (`:codion-plugin-hikari-pool`), `tools/loadtest/core` (`:codion-tools-loadtest`), `tools/logging/jul-classpath` (`:codion-tools-jul-classpath`) and the demos (`:demo-chinook`). `settings.gradle` has the full list.

## Architecture

- **Layering:** `common` → `framework` → `swing`. The model layers, `common/model` and `framework/model`, are UI-agnostic, the Swing modules adapting them.
- **Entities:**
  - `Entity` represents a row, `EntityDefinition` holds the metadata of its type.
  - `Attribute<T>` identifies a typed value, `Column<T>` and `ForeignKey` being the persistent ones, `AttributeDefinition<T>`, `ColumnDefinition<T>` and `ForeignKeyDefinition` their metadata.
  - A domain model extends `DomainModel`, defining entities via `EntityType.as()`. Domains are found via `ServiceLoader` (`META-INF/services/is.codion.framework.domain.Domain`), or instantiated directly.
- **Connections:** `EntityConnection` provides the same API whether local (JDBC), RMI or HTTP.
- **Models and panels:**
  - `SwingEntityModel` coordinates a `SwingEntityEditModel` and a `SwingEntityTableModel`.
  - `EntityPanel` coordinates an `EntityEditPanel` and an `EntityTablePanel`.
  - Both nest via `detail()`, the same master-detail pattern at every level.
- **Services:** pluggable parts are found via `ServiceLoader`: `Domain`, `DatabaseFactory`, `ConnectionPoolFactory` and the like.
- **Security:** authentication and authorization are delegated to the database by default, typically with `schema_read`/`schema_write` roles. An `Authenticator` on the server can authenticate the user instead (see `ChinookAuthenticator`). The RMI server belongs behind a VPN, with SSL and a deserialization filter.

## Conventions

These are established across the codebase. New code follows them, and code that doesn't is a finding.

- **Static factory methods are named after the type they return,** for clean static imports: `State.state()`, `ReportType.reportType("name")`.
- **Accessors use `name()`/`name(value)`,** no get/set/is prefixes, except where a contract requires bean names (JMX MXBeans). A class accessor is named `type()`.
- **Builder methods take parameters,** `enabled(true)` rather than `enable()`, which keeps them uniform and mechanically generatable.
- **A builder method named for a property sets it, calling it again replaces,** collections included: `exclude(a)` then `exclude(b)` excludes only `b`, and an explicit value replaces one seeded from a configuration property. Only methods whose names say they add (`add()`), take a single item (`authenticator(String)`, `condition(identifier, ...)`) or build a sequence (`OrderBy.Builder.ascending()`) accumulate. Where adding to the seeded values is useful too, a singular adder sits beside the setter: `domainClass(String)` and `domainClasses(Collection)`.
- **`Abstract*` names a public extension base.** Implementations are package-private wherever possible. The exception is a `ServiceLoader` provider, which must be public, so the only public `Default*` classes are providers, `DefaultLocalEntityConnectionBuilder` for example.
- **Composite input components are `*Input`, leaf components `*Field`,** for example `TemporalInput` wrapping a `TemporalField`.
- **Configure rather than extend** where a customization hook is needed. For example, `EntityConditions.Builder.condition(attribute, consumer)` hands out a builder initialized with the defaults.
- **Packages are strictly acyclic.** A method belongs with the type at the level of what it returns: a factory returning a higher-level type is a static method there, not an instance method on the lower type.
- **Nullability:** every module is `@NullMarked` (JSpecify), with `@Nullable` exactly where null is allowed.
- **Configuration properties** are `PropertyValue` constants on the owning type, listed in the package javadoc.
  - Framework-wide keys start with `codion.`; component-specific keys use the class name, for example `is.codion.swing.common.ui.component.text.NumberField.lenientDecimalSeparator`.
  - A dot ends a namespace, camelCase composes within one: `codion.db.pool.maximumSize`, `codion.server.connection.idleTimeout`.
- **Internationalization:** resource bundles are named after the class using them, `EntityTablePanel_is_IS.properties`, loaded via `MessageBundle` so they can be overridden. Shared messages live in the i18n modules.
- **Serializable classes** declare `@Serial private static final long serialVersionUID = 1;`. Versioning starts after 1.0.
- **No `@SuppressWarnings`.** Unchecked compiler notes are tolerated.
- **Changelog:** every API or behaviour change gets one terse line in `changelog.md`, under its package heading in the topmost, unreleased version. Documentation-only changes get none. A bug fix says so, `LogViewer bug fixed, ...`, the phrase counted for statistics.
- **Javadoc** states behaviour precisely, using `{@snippet}` for code. Keep the rationale short.
- **Check existing patterns in similar modules** before implementing something new.

## Testing

- Tests run against in-memory H2 databases. Each module with database tests has its schema and data in `src/test/sql/create_h2_db.sql`, the test user `scott:tiger` (`codion.test.user`), with `codion.db.url` set by the root build.
- Database or driver specific behaviour is verified against the real databases, not reasoned from documentation. When modifying database related code, test with more than H2.
- `framework/db-local-test`, project `:db-local-test`, runs the same tests on all ten databases: `./gradlew databaseTest`, about three minutes, six of them in containers so Docker is required, or `./gradlew embeddedDatabaseTest` for the other four, or one of them, `./gradlew oracleTest`. None is part of `build` or `check`.
  - What differs between the databases is declared in its enum `Difference`, listed for each in `TestDatabase`, and asserted both ways.
  - A test failing on a database for a bug is disabled for that one, by `@DisabledIfSystemProperty` with the reason, until fixed.
- A condition model means the same whether translated into a query condition or used as a table filter, and tests compare the two, row for row.
- Gradle runs the tests in the zone `America/St_Johns` and the locale `nb-NO`, so that nothing passes by being in UTC or en-US: a half-hour offset with daylight saving, a decimal comma, a no-break space for grouping, a minus sign which is not the hyphen, and `aa` sorted last. `-PtestZone` and `-PtestLocale` run them in another. An expected value takes its separators and minus sign from the format, or the test sets them.

## Documentation

- The manual is in `documentation/src/docs/asciidoc/manual/`, starting from `manual.adoc`, with technical docs in `technical/` and tutorials in `tutorials/`.
- **Never embed Java code in the asciidoc.** Code examples are tagged regions of compiled sources, included with `include::...[tags=name]`, so they are refactored and compiled along with the framework:
  - most live in `demos/manual` (`is.codion.manual.*`, following the manual's structure) and `demos/chinook` (`is.codion.demos.chinook.manual`);
  - examples take their dependencies as parameters, an `EntityConnection connection` for example, keeping setup out of the example;
  - they use the real demo entities, never artificial ones.
- Javadoc links in the asciidoc use module placeholders, `{url-javadoc}{framework-model}/is/codion/framework/model/EntityModel.html`, defined in `documentation/build.gradle.kts`.
- **Javadoc code examples are hybrid snippets.** The code stays inline, and javadoc checks it against a region of compiled demo code. A copy that has drifted is a javadoc error, failing the build:
  - **Where the regions live:** in the demos' `javadoc` packages, one class per documented type, `is.codion.demos.chinook.javadoc.EntityConnectionSnippets` for example, using the real demo entities. They're on the snippet path set in `build.gradle.kts` and `documentation/build.gradle.kts`.
  - **Spaces, not tabs, in those packages,** kept by an `.editorconfig` in each. IntelliJ's quick documentation shows a tab as 8 columns, and javadoc requires the inline copies to match the regions exactly, whitespace included.
  - **Region markup** goes on the code lines:
    - `// @start region=name` at the end of the first line, a comment line included;
    - `// @end` at the end of the last line, after any comment of its own: `customer.modified(Customer.FIRSTNAME); // false // @end`;
    - a one-line region starts on a line of its own, `// @start region=name`, since IntelliJ renders `@start … @end` in one comment as an empty region.
  - **The inline copy** is the region's lines verbatim, markup included, and closes on its last code line: `...; // @end}`. IntelliJ removes the space in a closing ` * }` on a line of its own, which javadoc then reads as indentation.
  - **The attributes are spaced and quoted, with no space before the colon:** `{@snippet class = "is.codion.demos.chinook.javadoc.EntityConnectionSnippets" region = "select":`. IntelliJ's formatter removes a space there. IntelliJ cuts an unquoted value off at its first dot, so the snippet doesn't render. It also filters a hybrid snippet's inline body by the region, which is why the copy keeps the markup. IntelliJ shows the snippets from the sources jars this way, to everyone using the jars.
  - **Javadoc formatting is off** in the project code style, as IntelliJ's javadoc formatter trims the line holding the closing brace.

## Where to Find Working Examples

| Topic | Where |
|---|---|
| Domain modeling: entities, foreign keys, converters, derived and denormalized attributes, custom conditions, functions and procedures, reports | `demos/chinook/.../chinook/domain` (API in `api/Chinook.java`), `demos/world`, manual `framework-domain-model.adoc` |
| Queries and conditions | manual `framework-conditions.adoc`, `framework-entity-connection.adoc`; `ConditionDemo`, `EntityConnectionDemo` in `.../chinook/manual` |
| Entity models and panels, master-detail | `FrameworkModelDemo`, `FrameworkUIDemo` in `.../chinook/manual`; `demos/chinook/.../chinook/ui` |
| The Swing toolkit without entities | manual `swing-common-ui*.adoc`, `demos/manual/.../manual/swing/common`; SDKBOY (github.com/codion-is/sdkboy) |
| Minimal entity usage with a custom UI | Llemmy (github.com/codion-is/llemmy) |
| Server, authentication, remote connections | `demos/server`, `ChinookAuthenticator`, technical `server.adoc` |
| Load testing | `ChinookLoadTest`, `EmployeesLoadTest` in the demos' `testing` packages |

## API Refinement Window

**IMPORTANT**: Codion is in its final API refinement phase before promotion, and version 1.0 freezes the public API, [Semantic Versioning](https://semver.org/) following. Until then, breaking changes are welcome: every suboptimal name or behaviour fixed now is one we won't be stuck with.

If you spot any of these while working with Codion, **speak up immediately**:

1. **Redundant context** - `modifiesEntity()` in an attribute class → `modifies()`
2. **Unnecessary prefixes/suffixes** - `Notify.WHEN_SET` → `SET`
3. **Verbose names** where shorter would be clearer
4. **Inconsistencies** with the conventions above
5. **Confusing method or parameter names**
6. **Behaviour that would be awkward to keep forever** - operator semantics, null handling, defaults and customization hooks are API too

Recent examples: `valueClass()`/`columnClass()` → `type()`, `codion.configurationFile` → `codion.config.file`, subclassing the condition model factory → `EntityConditions.Builder.condition()`, and `NOT_BETWEEN` made the exact complement of `BETWEEN`, null values included.

Remember: Once the API freezes, these names are forever. Help make Codion something we'll all be happy using and maintaining for the next 20 years!