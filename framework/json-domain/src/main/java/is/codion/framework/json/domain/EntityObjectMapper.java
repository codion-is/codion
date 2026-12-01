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
 * Copyright (c) 2019 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.json.domain;

import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.framework.domain.DomainType;
import is.codion.framework.domain.entity.Entities;
import is.codion.framework.domain.entity.Entity;
import is.codion.framework.domain.entity.EntityDefinition;
import is.codion.framework.domain.entity.EntityType;
import is.codion.framework.domain.entity.condition.Condition;
import is.codion.framework.domain.operation.FunctionType;
import is.codion.framework.domain.operation.ProcedureType;
import is.codion.framework.domain.report.ReportType;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serial;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.function.Consumer;

import static java.util.Objects.requireNonNull;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;
import static java.util.stream.StreamSupport.stream;

/**
 * Entity object mapper for mapping {@link Entity} and {@link Entity.Key} to and from JSON.
 * <p>
 * For instances use the {@link #entityObjectMapper(Entities)} factory method or a {@link #builder()},
 * which starts from the configuration of the domain's {@link Configurer}, in case one is registered as a service.
 * <p>
 * A mapper is configured by its builder only, its configuration fixed once built. It is not to be reconfigured
 * through the methods it inherits from {@link ObjectMapper}, {@code registerModule()} and {@code configure()} for example.
 */
public final class EntityObjectMapper extends ObjectMapper {

	@Serial
	private static final long serialVersionUID = 1;

	private static final Logger LOG = LoggerFactory.getLogger(EntityObjectMapper.class);

	public static final TypeReference<List<Entity.Key>> KEY_LIST_REFERENCE = new TypeReference<List<Entity.Key>>() {};
	public static final TypeReference<List<Entity>> ENTITY_LIST_REFERENCE = new TypeReference<List<Entity>>() {};

	private final Entities entities;
	private final ConditionSerializer conditionSerializer;
	private final ConditionDeserializer conditionDeserializer;
	private final Map<ProcedureType<?, ?>, JavaType> procedureParameters;
	private final Map<FunctionType<?, ?, ?>, JavaType> functionParameters;
	private final Map<ReportType<?, ?>, JavaType> reportParameters;
	private final Map<FunctionType<?, ?, ?>, JavaType> functionReturnTypes;
	private final Map<ReportType<?, ?>, JavaType> reportReturnTypes;

	private EntityObjectMapper(DefaultBuilder builder) {
		this.entities = builder.entities;
		this.conditionSerializer = new ConditionSerializer(this);
		this.conditionDeserializer = new ConditionDeserializer(this);
		this.procedureParameters = new HashMap<>(builder.procedureParameters);
		this.functionParameters = new HashMap<>(builder.functionParameters);
		this.reportParameters = new HashMap<>(builder.reportParameters);
		this.functionReturnTypes = new HashMap<>(builder.functionReturnTypes);
		this.reportReturnTypes = new HashMap<>(builder.reportReturnTypes);
		SimpleModule module = new SimpleModule();
		module.addSerializer(Entity.class, new EntitySerializer(this, builder.includeForeignKeyValues, builder.includeNullValues));
		module.addDeserializer(Entity.class, new EntityDeserializer(entities, this));
		module.addSerializer(Entity.Key.class, new EntityKeySerializer(this));
		module.addDeserializer(Entity.Key.class, new EntityKeyDeserializer(this));
		module.addKeyDeserializer(EntityType.class, new EntityTypeKeyDeserializer(entities));
		module.addSerializer(Condition.class, conditionSerializer);
		module.addDeserializer(Condition.class, conditionDeserializer);
		builder.serializers.values().forEach(serializer -> serializer.accept(module));
		builder.deserializers.values().forEach(deserializer -> deserializer.accept(module));
		registerModule(module);
		registerModule(new JavaTimeModule());
		disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		disable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE);
		// a decimal otherwise read through a double, losing the digits a double doesn't hold
		enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
	}

	/**
	 * @return the underlying domain model entities
	 */
	public Entities entities() {
		return entities;
	}

	/**
	 * Serializes the given condition
	 * @param condition the condition to serialize
	 * @param generator the json generator
	 * @throws IOException in case of an exception
	 */
	public void serializeCondition(Condition condition, JsonGenerator generator) throws IOException {
		conditionSerializer.serialize(condition, generator);
	}

	/**
	 * Deserializes the given condition
	 * @param definition the entity definition
	 * @param conditionNode the condition node to deserialize
	 * @return the deserialized Condition instance
	 * @throws IOException in case of an exception
	 */
	public Condition deserializeCondition(EntityDefinition definition, JsonNode conditionNode) throws IOException {
		return conditionDeserializer.deserialize(definition, conditionNode);
	}

	/**
	 * Deserializes the given JSON string into a list of Entity instances
	 * @param jsonString the JSON string to parse
	 * @return a List containing the Entity instances represented by the given JSON string
	 * @throws JsonProcessingException in case of an exception
	 */
	public List<Entity> deserializeEntities(String jsonString) throws JsonProcessingException {
		return readValue(jsonString, ENTITY_LIST_REFERENCE);
	}

	/**
	 * Deserializes the given JSON input stream into a list of Entity instances
	 * @param inputStream the JSON input stream to parse
	 * @return a List containing the Entity instances represented by the given JSON input stream
	 * @throws IOException in case of an exception
	 */
	public List<Entity> deserializeEntities(InputStream inputStream) throws IOException {
		return readValue(inputStream, ENTITY_LIST_REFERENCE);
	}

	/**
	 * Deserializes the given JSON string into a list of Key instances
	 * @param jsonString the JSON string to parse
	 * @return a List containing the Key instances represented by the given JSON string
	 * @throws JsonProcessingException in case of an exception
	 */
	public List<Entity.Key> deserializeKeys(String jsonString) throws JsonProcessingException {
		return readValue(jsonString, KEY_LIST_REFERENCE);
	}

	/**
	 * Deserializes the given JSON input stream into a list of Key instances
	 * @param inputStream the JSON input stream to parse
	 * @return a List containing the Key instances represented by the given JSON input stream
	 * @throws IOException in case of an exception
	 */
	public List<Entity.Key> deserializeKeys(InputStream inputStream) throws IOException {
		return readValue(inputStream, KEY_LIST_REFERENCE);
	}

	/**
	 * Returns the type the given procedure's parameter is deserialized as, when the procedure is called over a JSON connection.
	 * @param procedureType the procedure type
	 * @return the parameter type registered for the given procedure
	 * @throws IllegalStateException in case no parameter type has been registered for the procedure
	 * @see Builder#parameter(ProcedureType, Class)
	 */
	public JavaType parameter(ProcedureType<?, ?> procedureType) {
		JavaType type = procedureParameters.get(requireNonNull(procedureType));
		if (type == null) {
			throw notRegistered("parameter type for procedure: " + procedureType.name(), "parameter(procedureType, type)");
		}

		return type;
	}

	/**
	 * Returns the type the given function's parameter is deserialized as, when the function is called over a JSON connection.
	 * @param functionType the function type
	 * @return the parameter type registered for the given function
	 * @throws IllegalStateException in case no parameter type has been registered for the function
	 * @see Builder#parameter(FunctionType, Class)
	 */
	public JavaType parameter(FunctionType<?, ?, ?> functionType) {
		JavaType type = functionParameters.get(requireNonNull(functionType));
		if (type == null) {
			throw notRegistered("parameter type for function: " + functionType.name(), "parameter(functionType, type)");
		}

		return type;
	}

	/**
	 * Returns the type the given report's parameter is deserialized as, when the report is filled over a JSON connection.
	 * @param reportType the report type
	 * @return the parameter type registered for the given report
	 * @throws IllegalStateException in case no parameter type has been registered for the report
	 * @see Builder#parameter(ReportType, Class)
	 */
	public JavaType parameter(ReportType<?, ?> reportType) {
		JavaType type = reportParameters.get(requireNonNull(reportType));
		if (type == null) {
			throw notRegistered("parameter type for report: " + reportType.name(), "parameter(reportType, type)");
		}

		return type;
	}

	/**
	 * Returns the type the given function's return value is serialized as and deserialized from,
	 * when the function is called over a JSON connection.
	 * @param functionType the function type
	 * @return the return type registered for the given function
	 * @throws IllegalStateException in case no return type has been registered for the function
	 * @see Builder#returnType(FunctionType, Class)
	 */
	public JavaType returnType(FunctionType<?, ?, ?> functionType) {
		JavaType type = functionReturnTypes.get(requireNonNull(functionType));
		if (type == null) {
			throw notRegistered("return type for function: " + functionType.name(), "returnType(functionType, type)");
		}

		return type;
	}

	/**
	 * Returns the type the given report's result is serialized as and deserialized from,
	 * when the report is filled over a JSON connection.
	 * @param reportType the report type
	 * @return the return type registered for the given report
	 * @throws IllegalStateException in case no return type has been registered for the report
	 * @see Builder#returnType(ReportType, Class)
	 */
	public JavaType returnType(ReportType<?, ?> reportType) {
		JavaType type = reportReturnTypes.get(requireNonNull(reportType));
		if (type == null) {
			throw notRegistered("return type for report: " + reportType.name(), "returnType(reportType, type)");
		}

		return type;
	}

	/**
	 * A factory method for {@link EntityObjectMapper} instances, configured by the domain's {@link Configurer},
	 * in case one is registered as a service.
	 * @param entities the domain entities
	 * @return a new {@link EntityObjectMapper} instance based on the given entities
	 * @throws IllegalStateException in case more than one {@link Configurer} is registered for the domain
	 * @see #builder()
	 */
	public static EntityObjectMapper entityObjectMapper(Entities entities) {
		return builder().entities(entities).build();
	}

	/**
	 * @return a {@link Builder.EntitiesStep}
	 */
	public static Builder.EntitiesStep builder() {
		return DefaultBuilder.ENTITIES_STEP;
	}

	/**
	 * Builds a {@link EntityObjectMapper}.
	 * <p>
	 * The parameter and return types of functions, procedures and reports are registered for the
	 * ones called or filled over a JSON connection, their type parameters erased at runtime, leaving
	 * nothing to deserialize a value as, and a type name on the wire would be a type name the client
	 * resolves, which is what JSON avoids. A generic type is registered via a {@link TypeReference},
	 * {@code new TypeReference<List<Track>>() {}}, whose type arguments, unlike those of a {@link Class},
	 * survive to the deserialization site.
	 * @see #builder()
	 */
	public interface Builder {

		/**
		 * The first step in building a {@link EntityObjectMapper}
		 */
		interface EntitiesStep {

			/**
			 * Returns a new {@link Builder}, configured by the domain's {@link Configurer},
			 * in case one is registered as a service.
			 * @param entities the domain entities
			 * @return a new {@link Builder} instance based on the given entities
			 * @throws IllegalStateException in case more than one {@link Configurer} is registered for the domain
			 * @see Configurer#configure(Builder)
			 */
			Builder entities(Entities entities);
		}

		/**
		 * @param includeForeignKeyValues true if the entities referenced via foreign keys should be included in serialized entities
		 * @return this builder instance
		 */
		Builder includeForeignKeyValues(boolean includeForeignKeyValues);

		/**
		 * @param includeNullValues true if null values should be included in serialized entities
		 * @return this builder instance
		 */
		Builder includeNullValues(boolean includeNullValues);

		/**
		 * Adds a serializer for the given type, replacing any previously added one.
		 * @param type the type
		 * @param serializer the serializer
		 * @param <T> the type
		 * @return this builder instance
		 */
		<T> Builder serializer(Class<? extends T> type, StdSerializer<T> serializer);

		/**
		 * Adds a deserializer for the given type, replacing any previously added one.
		 * @param type the type
		 * @param deserializer the deserializer
		 * @param <T> the type
		 * @return this builder instance
		 */
		<T> Builder deserializer(Class<T> type, StdDeserializer<? extends T> deserializer);

		/**
		 * Registers the type the given procedure's parameter is deserialized as,
		 * replacing any previously registered one.
		 * @param procedureType the procedure type
		 * @param type the parameter type, that of the non-null value
		 * @param <P> the procedure parameter type
		 * @return this builder instance
		 */
		<P extends @Nullable Object> Builder parameter(ProcedureType<?, P> procedureType, Class<@NonNull P> type);

		/**
		 * Registers the generic type the given procedure's parameter is deserialized as,
		 * replacing any previously registered one.
		 * @param procedureType the procedure type
		 * @param type the parameter type, that of the non-null value
		 * @param <P> the procedure parameter type
		 * @return this builder instance
		 */
		<P extends @Nullable Object> Builder parameter(ProcedureType<?, P> procedureType, TypeReference<@NonNull P> type);

		/**
		 * Registers the type the given function's parameter is deserialized as,
		 * replacing any previously registered one.
		 * @param functionType the function type
		 * @param type the parameter type, that of the non-null value
		 * @param <P> the function parameter type
		 * @return this builder instance
		 * @see #returnType(FunctionType, Class)
		 */
		<P extends @Nullable Object> Builder parameter(FunctionType<?, P, ?> functionType, Class<@NonNull P> type);

		/**
		 * Registers the generic type the given function's parameter is deserialized as,
		 * replacing any previously registered one.
		 * @param functionType the function type
		 * @param type the parameter type, that of the non-null value
		 * @param <P> the function parameter type
		 * @return this builder instance
		 * @see #returnType(FunctionType, TypeReference)
		 */
		<P extends @Nullable Object> Builder parameter(FunctionType<?, P, ?> functionType, TypeReference<@NonNull P> type);

		/**
		 * Registers the type the given report's parameter is deserialized as,
		 * replacing any previously registered one.
		 * @param reportType the report type
		 * @param type the parameter type, that of the non-null value
		 * @param <P> the report parameter type
		 * @return this builder instance
		 * @see #returnType(ReportType, Class)
		 */
		<P extends @Nullable Object> Builder parameter(ReportType<P, ?> reportType, Class<@NonNull P> type);

		/**
		 * Registers the generic type the given report's parameter is deserialized as,
		 * replacing any previously registered one.
		 * @param reportType the report type
		 * @param type the parameter type, that of the non-null value
		 * @param <P> the report parameter type
		 * @return this builder instance
		 * @see #returnType(ReportType, TypeReference)
		 */
		<P extends @Nullable Object> Builder parameter(ReportType<P, ?> reportType, TypeReference<@NonNull P> type);

		/**
		 * Registers the type the given function's return value is serialized as and deserialized from,
		 * replacing any previously registered one. A function called over a JSON connection requires one.
		 * @param functionType the function type
		 * @param type the return type, that of the non-null value
		 * @param <R> the function return type
		 * @return this builder instance
		 * @see #parameter(FunctionType, Class)
		 */
		<R extends @Nullable Object> Builder returnType(FunctionType<?, ?, R> functionType, Class<@NonNull R> type);

		/**
		 * Registers the generic type the given function's return value is serialized as and deserialized from,
		 * replacing any previously registered one. A function called over a JSON connection requires one.
		 * @param functionType the function type
		 * @param type the return type, that of the non-null value
		 * @param <R> the function return type
		 * @return this builder instance
		 * @see #parameter(FunctionType, TypeReference)
		 */
		<R extends @Nullable Object> Builder returnType(FunctionType<?, ?, R> functionType, TypeReference<@NonNull R> type);

		/**
		 * Registers the type the given report's result is serialized as and deserialized from,
		 * replacing any previously registered one. A report filled over a JSON connection requires one,
		 * a report exported to a {@code byte[]}, a PDF for example, registering {@code byte[].class}.
		 * @param reportType the report type
		 * @param type the result type
		 * @param <R> the report result type
		 * @return this builder instance
		 * @see #parameter(ReportType, Class)
		 */
		<R> Builder returnType(ReportType<?, R> reportType, Class<R> type);

		/**
		 * Registers the generic type the given report's result is serialized as and deserialized from,
		 * replacing any previously registered one. A report filled over a JSON connection requires one.
		 * @param reportType the report type
		 * @param type the result type
		 * @param <R> the report result type
		 * @return this builder instance
		 * @see #parameter(ReportType, TypeReference)
		 */
		<R> Builder returnType(ReportType<?, R> reportType, TypeReference<R> type);

		/**
		 * @return a new {@link EntityObjectMapper} instance based on this builder
		 */
		EntityObjectMapper build();
	}

	/**
	 * Configures the {@link EntityObjectMapper} instances of a domain: the serializers and deserializers of its
	 * custom types, and the parameter and return types of its procedures, functions and reports.
	 * Applied by {@link Builder.EntitiesStep#entities(Entities)} for its {@link #domainType()}, a single one registered per domain.
	 * <p>
	 * Exposed as a service, {@link AbstractConfigurer} provided for extension.
	 */
	public interface Configurer {

		/**
		 * @return the type of the domain whose mappers this configurer configures
		 */
		DomainType domainType();

		/**
		 * Configures the given builder, called by {@link Builder.EntitiesStep#entities(Entities)}
		 * before the builder is returned.
		 * @param builder the builder to configure
		 */
		void configure(Builder builder);
	}

	/**
	 * An abstract {@link Configurer} implementation, extend to configure the mappers of a domain.
	 * <p>
	 * Subclasses should be exposed as a service.
	 */
	public abstract static class AbstractConfigurer implements Configurer {

		private final DomainType domainType;

		/**
		 * Instantiates a new instance, configuring the mappers of the given domain.
		 * @param domainType the domain type
		 */
		protected AbstractConfigurer(DomainType domainType) {
			this.domainType = requireNonNull(domainType);
		}

		@Override
		public final DomainType domainType() {
			return domainType;
		}
	}

	private static IllegalStateException notRegistered(String identifier, String registration) {
		return new IllegalStateException("No json " + identifier + " registered, register one via EntityObjectMapper.Builder." + registration);
	}

	private static final class DefaultBuilder implements Builder {

		private static final EntitiesStep ENTITIES_STEP = new DefaultEntitiesStep();

		private final Entities entities;
		private final Map<Class<?>, Consumer<SimpleModule>> serializers = new LinkedHashMap<>();
		private final Map<Class<?>, Consumer<SimpleModule>> deserializers = new LinkedHashMap<>();
		private final Map<ProcedureType<?, ?>, JavaType> procedureParameters = new HashMap<>();
		private final Map<FunctionType<?, ?, ?>, JavaType> functionParameters = new HashMap<>();
		private final Map<ReportType<?, ?>, JavaType> reportParameters = new HashMap<>();
		private final Map<FunctionType<?, ?, ?>, JavaType> functionReturnTypes = new HashMap<>();
		private final Map<ReportType<?, ?>, JavaType> reportReturnTypes = new HashMap<>();

		private boolean includeForeignKeyValues = true;
		private boolean includeNullValues = true;

		private DefaultBuilder(Entities entities) {
			this.entities = requireNonNull(entities);
		}

		@Override
		public Builder includeForeignKeyValues(boolean includeForeignKeyValues) {
			this.includeForeignKeyValues = includeForeignKeyValues;
			return this;
		}

		@Override
		public Builder includeNullValues(boolean includeNullValues) {
			this.includeNullValues = includeNullValues;
			return this;
		}

		@Override
		public <T> Builder serializer(Class<? extends T> type, StdSerializer<T> serializer) {
			requireNonNull(type);
			requireNonNull(serializer);
			serializers.put(type, module -> module.addSerializer(type, serializer));
			return this;
		}

		@Override
		public <T> Builder deserializer(Class<T> type, StdDeserializer<? extends T> deserializer) {
			requireNonNull(type);
			requireNonNull(deserializer);
			deserializers.put(type, module -> module.addDeserializer(type, deserializer));
			return this;
		}

		@Override
		public <P extends @Nullable Object> Builder parameter(ProcedureType<?, P> procedureType, Class<@NonNull P> type) {
			procedureParameters.put(requireNonNull(procedureType), javaType(type));
			return this;
		}

		@Override
		public <P extends @Nullable Object> Builder parameter(ProcedureType<?, P> procedureType, TypeReference<@NonNull P> type) {
			procedureParameters.put(requireNonNull(procedureType), javaType(type));
			return this;
		}

		@Override
		public <P extends @Nullable Object> Builder parameter(FunctionType<?, P, ?> functionType, Class<@NonNull P> type) {
			functionParameters.put(requireNonNull(functionType), javaType(type));
			return this;
		}

		@Override
		public <P extends @Nullable Object> Builder parameter(FunctionType<?, P, ?> functionType, TypeReference<@NonNull P> type) {
			functionParameters.put(requireNonNull(functionType), javaType(type));
			return this;
		}

		@Override
		public <P extends @Nullable Object> Builder parameter(ReportType<P, ?> reportType, Class<@NonNull P> type) {
			reportParameters.put(requireNonNull(reportType), javaType(type));
			return this;
		}

		@Override
		public <P extends @Nullable Object> Builder parameter(ReportType<P, ?> reportType, TypeReference<@NonNull P> type) {
			reportParameters.put(requireNonNull(reportType), javaType(type));
			return this;
		}

		@Override
		public <R extends @Nullable Object> Builder returnType(FunctionType<?, ?, R> functionType, Class<@NonNull R> type) {
			functionReturnTypes.put(requireNonNull(functionType), javaType(type));
			return this;
		}

		@Override
		public <R extends @Nullable Object> Builder returnType(FunctionType<?, ?, R> functionType, TypeReference<@NonNull R> type) {
			functionReturnTypes.put(requireNonNull(functionType), javaType(type));
			return this;
		}

		@Override
		public <R> Builder returnType(ReportType<?, R> reportType, Class<R> type) {
			reportReturnTypes.put(requireNonNull(reportType), javaType(type));
			return this;
		}

		@Override
		public <R> Builder returnType(ReportType<?, R> reportType, TypeReference<R> type) {
			reportReturnTypes.put(requireNonNull(reportType), javaType(type));
			return this;
		}

		@Override
		public EntityObjectMapper build() {
			return new EntityObjectMapper(this);
		}

		private static JavaType javaType(Class<?> type) {
			return TypeFactory.defaultInstance().constructType(requireNonNull(type));
		}

		private static JavaType javaType(TypeReference<?> type) {
			//the type reference, not its raw type, a List<Track> deserialized as a
			//List leaves the caller holding a List<LinkedHashMap>
			return TypeFactory.defaultInstance().constructType(requireNonNull(type));
		}

		private static final class DefaultEntitiesStep implements EntitiesStep {

			@Override
			public Builder entities(Entities entities) {
				DefaultBuilder builder = new DefaultBuilder(entities);
				configurer(entities.domainType()).ifPresent(configurer -> configurer.configure(builder));

				return builder;
			}

			private static Optional<Configurer> configurer(DomainType domainType) {
				try {
					List<Configurer> configurers = stream(ServiceLoader.load(Configurer.class).spliterator(), false)
									.filter(configurer -> configurer.domainType().equals(domainType))
									.collect(toList());
					if (configurers.size() > 1) {
						throw new IllegalStateException("More than one EntityObjectMapper.Configurer registered for domain: " + domainType + ", "
										+ configurers.stream()
										.map(configurer -> configurer.getClass().getName())
										.collect(joining(", ")));
					}
					if (configurers.isEmpty()) {
						LOG.debug("No EntityObjectMapper.Configurer registered for domain: {}", domainType);

						return Optional.empty();
					}

					return Optional.of(configurers.get(0));
				}
				catch (ServiceConfigurationError e) {
					throw Exceptions.runtime(e, ServiceConfigurationError.class);
				}
			}
		}
	}
}
