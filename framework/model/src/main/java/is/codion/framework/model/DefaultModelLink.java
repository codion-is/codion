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
 * Copyright (c) 2022 - 2026, Björn Darri Sigurðsson.
 */
package is.codion.framework.model;

import is.codion.common.reactive.state.State;
import is.codion.framework.domain.entity.Entity;

import java.util.Collection;
import java.util.Map;
import java.util.function.Consumer;

import static java.util.Objects.requireNonNull;

final class DefaultModelLink<M extends EntityModel<M, E, T, R>, E extends EntityEditModel<R>,
				T extends EntityTableModel<E, R>, R extends EntityEditor<R>> implements ModelLink {

	private final M model;
	private final State active;

	private final Consumer<Collection<Entity>> onSelection;
	private final Consumer<Collection<Entity>> onInsert;
	private final Consumer<Map<Entity, Entity>> onUpdate;
	private final Consumer<Collection<Entity>> onDelete;

	private DefaultModelLink(DefaultBuilder<M, E, T, R, ?> builder) {
		this.model = builder.model;
		this.active = State.state(builder.active);
		this.onSelection = builder.onSelection;
		this.onInsert = builder.onInsert;
		this.onUpdate = builder.onUpdate;
		this.onDelete = builder.onDelete;
	}

	M model() {
		return model;
	}

	/**
	 * Configures the detail model, called when this link is added to a master model.
	 * <p>A required condition is one leg of the empty selection interlock: an empty master selection clears the
	 * detail's foreign key condition, which disables it, at which point the detail table shows no rows at all
	 * rather than every row in the table.
	 */
	void configure() {
		if (model.containsTableModel()) {
			model.tableModel().query().conditions().required().set(true);
		}
	}

	State active() {
		return active;
	}

	void onSelection(Collection<Entity> selectedEntities) {
		if (active.is()) {
			onSelection.accept(selectedEntities);
		}
	}

	void onInsert(Collection<Entity> insertedEntities) {
		onInsert.accept(insertedEntities);
	}

	void onUpdate(Map<Entity, Entity> updatedEntities) {
		onUpdate.accept(updatedEntities);
	}

	void onDelete(Collection<Entity> deletedEntities) {
		onDelete.accept(deletedEntities);
	}

	static final class DefaultModelStep implements Builder.ModelStep {

		@Override
		public <M extends EntityModel<M, E, T, R>, E extends EntityEditModel<R>, T extends EntityTableModel<E, R>,
						R extends EntityEditor<R>, B extends Builder<B>> Builder<B> model(M model) {
			return new DefaultBuilder<>(requireNonNull(model));
		}
	}

	static class DefaultBuilder<M extends EntityModel<M, E, T, R>, E extends EntityEditModel<R>,
					T extends EntityTableModel<E, R>, R extends EntityEditor<R>, B extends Builder<B>>
					implements Builder<B> {

		private static final Consumer<?> EMPTY_CONSUMER = new EmptyConsumer<>();

		static final ModelStep MODEL = new DefaultModelStep();

		private final M model;

		private Consumer<Collection<Entity>> onSelection = (Consumer<Collection<Entity>>) EMPTY_CONSUMER;
		private Consumer<Collection<Entity>> onInsert = (Consumer<Collection<Entity>>) EMPTY_CONSUMER;
		private Consumer<Map<Entity, Entity>> onUpdate = (Consumer<Map<Entity, Entity>>) EMPTY_CONSUMER;
		private Consumer<Collection<Entity>> onDelete = (Consumer<Collection<Entity>>) EMPTY_CONSUMER;
		private boolean active = false;

		DefaultBuilder(M model) {
			this.model = requireNonNull(model);
		}

		@Override
		public B onSelection(Consumer<Collection<Entity>> onSelection) {
			this.onSelection = requireNonNull(onSelection);
			return (B) this;
		}

		@Override
		public B onInsert(Consumer<Collection<Entity>> onInsert) {
			this.onInsert = requireNonNull(onInsert);
			return (B) this;
		}

		@Override
		public B onUpdate(Consumer<Map<Entity, Entity>> onUpdate) {
			this.onUpdate = requireNonNull(onUpdate);
			return (B) this;
		}

		@Override
		public B onDelete(Consumer<Collection<Entity>> onDelete) {
			this.onDelete = requireNonNull(onDelete);
			return (B) this;
		}

		@Override
		public B active(boolean active) {
			this.active = active;
			return (B) this;
		}

		@Override
		public ModelLink build() {
			return new DefaultModelLink<>(this);
		}
	}

	private static final class EmptyConsumer<T> implements Consumer<T> {

		@Override
		public void accept(T result) {}
	}
}
