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
 * Copyright (c) 2024 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.control;

import is.codion.common.reactive.value.Value;
import is.codion.swing.common.ui.control.Controls.ControlsKey;
import is.codion.swing.common.ui.key.KeyEvents;

import org.jspecify.annotations.Nullable;

import javax.swing.KeyStroke;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static is.codion.swing.common.ui.control.DefaultControlsKey.noKeyStroke;
import static java.lang.reflect.Modifier.*;
import static java.util.Collections.unmodifiableCollection;
import static java.util.Objects.requireNonNull;

final class DefaultControlMap implements ControlMap {

	private final Class<?> controlKeysClass;
	private final Map<ControlKey<?>, Value<Control>> controls = new LinkedHashMap<>();
	private final Map<ControlKey<?>, Value<KeyStroke>> keyStrokes = new LinkedHashMap<>();

	DefaultControlMap(Class<?> controlKeysClass) {
		this.controlKeysClass = controlKeysClass;
		Stream.of(controlKeysClass.getFields())
						.filter(DefaultControlMap::publicStaticFinalControlKey)
						.map(DefaultControlMap::controlKey)
						.forEach(controlKey -> {
							controls.put(controlKey, Value.nullable());
							keyStrokes.put(controlKey, keyStrokeValue(controlKey, controlKey.defaultKeystroke().get()));
						});
	}

	private DefaultControlMap(DefaultControlMap controlMap) {
		controlKeysClass = controlMap.controlKeysClass;
		controlMap.controls.forEach((controlKey, controlValue) ->
						controls.put(controlKey, Value.nullable(controlValue.get())));
		controlMap.keyStrokes.forEach((controlKey, keyStrokeValue) ->
						keyStrokes.put(controlKey, keyStrokeValue(controlKey, keyStrokeValue.get())));
	}

	@Override
	public Collection<ControlKey<?>> keys() {
		return unmodifiableCollection(controls.keySet());
	}

	@Override
	public <T extends Control> Value<T> control(ControlKey<T> controlKey) {
		Value<Control> value = controls.get(requireNonNull(controlKey));
		if (value == null) {
			throw unknownControlKey(controlKey);
		}

		return (Value<T>) value;
	}

	@Override
	public Collection<Value<Control>> controls() {
		return unmodifiableCollection(controls.values());
	}

	@Override
	public Value<KeyStroke> keyStroke(ControlKey<?> controlKey) {
		Value<KeyStroke> keyStroke = keyStrokes.get(requireNonNull(controlKey));
		if (keyStroke == null) {
			throw unknownControlKey(controlKey);
		}

		return keyStroke;
	}

	@Override
	public Optional<KeyEvents.Builder> keyEvent(ControlKey<?> controlKey) {
		Optional<KeyStroke> keyStroke = keyStroke(controlKey).optional();
		Optional<? extends Control> control = control(controlKey).optional();
		if (keyStroke.isPresent() && control.isPresent()) {
			return Optional.of(KeyEvents.builder()
							.keyStroke(keyStroke.get())
							.action(control.get()));
		}

		return Optional.empty();
	}

	@Override
	public ControlMap copy() {
		return new DefaultControlMap(this);
	}

	private IllegalArgumentException unknownControlKey(ControlKey<?> controlKey) {
		return new IllegalArgumentException("Unknown controlKey: " + controlKey +
						", not among the public static final fields of " + controlKeysClass.getName());
	}

	private static Value<KeyStroke> keyStrokeValue(ControlKey<?> controlKey, @Nullable KeyStroke keyStroke) {
		Value<KeyStroke> value = Value.nullable(keyStroke);
		if (controlKey instanceof ControlsKey) {
			value.addValidator(noKeyStroke((ControlsKey) controlKey));
		}

		return value;
	}

	private static boolean publicStaticFinalControlKey(Field field) {
		return isPublic(field.getModifiers())
						&& isStatic(field.getModifiers())
						&& isFinal(field.getModifiers())
						&& ControlKey.class.isAssignableFrom(field.getType());
	}

	private static ControlKey<?> controlKey(Field field) {
		try {
			return (ControlKey<?>) field.get(null);
		}
		catch (IllegalAccessException e) {
			throw new RuntimeException(e);
		}
	}
}
