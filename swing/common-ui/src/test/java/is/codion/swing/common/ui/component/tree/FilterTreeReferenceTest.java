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
 * Copyright (c) 2026, Björn Darri Sigurðsson.
 */
package is.codion.swing.common.ui.component.tree;

import is.codion.common.model.component.tree.FilterTreeModel;
import is.codion.common.model.component.tree.NodePath;
import is.codion.swing.common.model.component.tree.SwingFilterTreeModel;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import javax.swing.Action;
import javax.swing.SwingUtilities;
import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeModelListener;
import java.awt.event.ActionEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static is.codion.common.model.component.tree.NodePath.nodePath;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.Comparator.naturalOrder;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * What the listeners of a tree model are told: random sequences of operations on the common tree model, the Swing one,
 * and the Swing one under a {@link FilterTree}, checking after every step the visible nodes by their rule, the visible
 * nodes, the selection and the expansion notified once per mutation and after it is complete, the expansion events
 * matching the expansion, the {@link TreeModelEvent}s replayed into a mirror as a JTree replays them, matching the
 * model at every event and after every step, and the rows, selection and expanded rows of the {@link FilterTree}.
 * <p>Run {@link #main(String[])} for a longer run: {@code [sequences] [steps] [seed]}.
 */
public final class FilterTreeReferenceTest {

	private static final int SEQUENCES = 300;
	private static final int STEPS = 60;
	private static final long SEED = 1;

	@ParameterizedTest
	@EnumSource(Tier.class)
	void reference(Tier tier) throws Exception {
		String failure = onEDT(tier, SEQUENCES, STEPS, SEED);
		if (failure != null) {
			fail(failure);
		}
	}

	public static void main(String[] args) throws Exception {
		int sequences = args.length > 0 ? Integer.parseInt(args[0]) : 1_000;
		int steps = args.length > 1 ? Integer.parseInt(args[1]) : STEPS;
		long seed = args.length > 2 ? Long.parseLong(args[2]) : SEED;
		for (Tier tier : Tier.values()) {
			String failure = onEDT(tier, sequences, steps, seed);
			System.out.println(tier + ": " + (failure == null ? sequences + " sequences of " + steps + " steps" : failure));
		}
		System.exit(0);
	}

	private static String onEDT(Tier tier, int sequences, int steps, long seed) throws Exception {
		AtomicReference<String> failure = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> failure.set(run(tier, sequences, steps, seed)));

		return failure.get();
	}

	private static String run(Tier tier, int sequences, int steps, long seed) {
		for (int sequence = 0; sequence < sequences; sequence++) {
			Harness harness = new Harness(tier, seed * 1_000_003 + sequence);
			int step = 0;
			try {
				harness.initialize();
				for (; step < steps; step++) {
					harness.step();
				}
			}
			catch (RuntimeException | AssertionError e) {
				List<String> log = harness.log;
				return tier + ", seed " + seed + ", sequence " + sequence + ", step " + step + " [leaf function " + harness.leafFunction + "]: "
								+ e.getMessage() + "\nthe last steps:\n  " + String.join("\n  ", log.subList(Math.max(0, log.size() - 10), log.size()));
			}
		}

		return null;
	}

	enum Tier {
		/** {@link FilterTreeModel}, no view */
		COMMON,
		/** {@link SwingFilterTreeModel}, its tree model events replayed */
		SWING,
		/** {@link SwingFilterTreeModel} under a {@link FilterTree}, its rows, selection and expanded rows compared */
		FILTER_TREE
	}

	private static final class Harness {

		private final Tier tier;
		private final Random random;
		private final boolean leafFunction;
		private final Map<String, List<String>> nodes = new HashMap<>();
		private final AtomicInteger counter = new AtomicInteger();
		private final FilterTreeModel<String> model;
		private final SwingFilterTreeModel<String> swingModel;
		private final FilterTree<String> tree;
		private final List<String> log = new ArrayList<>();

		// the notifications of the current step, and what the listeners saw
		private int visibleNotified;
		private int paths;
		private int indexes;
		private int items;
		private int item;
		private int path;
		private int index;
		private int changing;
		private int loads;
		private final List<List<NodePath<String>>> visibleSawSelection = new ArrayList<>();
		private final List<List<NodePath<String>>> selectionSawVisible = new ArrayList<>();
		private final List<NodePath<String>> expandedNotified = new ArrayList<>();
		private final List<NodePath<String>> collapsedNotified = new ArrayList<>();
		private final List<String> errors = new ArrayList<>();

		// what the tree model events told, the children of each node read, as a JTree reads them
		private final Map<NodePath<String>, List<NodePath<String>>> mirror = new HashMap<>();

		private Harness(Tier tier, long seed) {
			this.tier = tier;
			//scrambled, consecutive seeds giving java.util.Random nearly the same first draws
			this.random = new Random(seed * 0x9E3779B97F4A7C15L);
			this.leafFunction = random.nextBoolean();
			nodes.put("", new ArrayList<>(asList(next(), next(), next())));
			if (tier == Tier.COMMON) {
				FilterTreeModel.Builder<String, ?> builder = FilterTreeModel.builder()
								.<String>roots(this::roots)
								.children(this::children)
								.comparator(naturalOrder());
				if (leafFunction) {
					builder.leaf(this::leaf);
				}
				model = builder.build();
				swingModel = null;
				tree = null;
			}
			else {
				SwingFilterTreeModel.Builder<String> builder = SwingFilterTreeModel.builder()
								.<String>roots(this::roots)
								.children(this::children)
								.comparator(naturalOrder());
				if (leafFunction) {
					builder.leaf(this::leaf);
				}
				swingModel = builder.build();
				swingModel.addTreeModelListener(new Mirror());
				model = swingModel;
				tree = tier == Tier.FILTER_TREE ? FilterTree.builder().model(swingModel).build() : null;
			}
			model.nodes().loader().async().set(false);
			model.sort().clear();
			model.visible().addListener(() -> {
				visibleNotified++;
				visibleSawSelection.add(model.selection().paths().get());
			});
			model.selection().paths().addListener(() -> {
				paths++;
				selectionSawVisible.add(model.visible().get());
			});
			model.selection().indexes().addListener(() -> indexes++);
			model.selection().items().addListener(() -> items++);
			model.selection().item().addListener(() -> item++);
			model.selection().path().addListener(() -> path++);
			model.selection().index().addListener(() -> index++);
			model.selection().changing().addListener(() -> changing++);
			model.expansion().expanded().addConsumer(expandedNotified::add);
			model.expansion().collapsed().addConsumer(collapsedNotified::add);
		}

		private void initialize() {
			perform("refresh", () -> model.nodes().refresh());
		}

		private String next() {
			return "n" + counter.incrementAndGet();
		}

		private Collection<String> roots() {
			loads++;
			return fresh(nodes.getOrDefault("", emptyList()));
		}

		private Collection<String> children(NodePath<String> parent) {
			loads++;
			return fresh(nodes.computeIfAbsent(parent.item(), key -> randomChildren()));
		}

		private boolean leaf(NodePath<String> node) {
			List<String> children = nodes.get(node.item());

			return children != null && children.isEmpty();
		}

		private List<String> randomChildren() {
			List<String> children = new ArrayList<>();
			int count = random.nextInt(4);
			for (int i = 0; i < count; i++) {
				children.add(next());
			}

			return children;
		}

		// new instances, equal to the given ones, as a query returns
		private static List<String> fresh(Collection<String> items) {
			List<String> fresh = new ArrayList<>(items.size());
			for (String item : items) {
				fresh.add(new String(item));
			}

			return fresh;
		}

		private void step() {
			List<NodePath<String>> visible = model.visible().get();
			NodePath<String> at = visible.isEmpty() ? nodePath() : visible.get(random.nextInt(visible.size()));
			int row = visible.indexOf(at);
			switch (random.nextInt(tier == Tier.FILTER_TREE ? 20 : 16)) {
				case 0:
					perform("expand " + at, () -> model.expansion().expand(at));
					break;
				case 1:
					perform("collapse " + at, () -> model.expansion().collapse(at));
					break;
				case 2:
					mutateAndRefresh(at);
					break;
				case 3:
					predicate();
					break;
				case 4:
					sort();
					break;
				case 5:
					add(at);
					break;
				case 6:
					remove(at);
					break;
				case 7:
					replace(at);
					break;
				case 8:
					selectRows(visible);
					break;
				case 9:
					pending();
					break;
				case 10:
					setExpansion();
					break;
				case 11:
					perform("filter", () -> model.nodes().filter());
					break;
				case 12:
					perform("select clear", () -> model.selection().clear());
					break;
				case 13:
					if (!at.root()) {
						perform("select path " + at, () -> model.selection().path().set(at));
					}
					break;
				case 14:
					perform("refresh unchanged", () -> model.nodes().refresh());
					break;
				case 15:
					if (!at.root()) {
						perform("select item " + at.item(), () -> model.selection().item().set(new String(at.item())));
					}
					break;
				case 16:
					expandOrCollapseRow(row);
					break;
				case 17:
					selectRow(row);
					break;
				case 18:
					key();
					break;
				default:
					perform("tree clear selection", tree::clearSelection);
			}
		}

		private void mutateAndRefresh(NodePath<String> at) {
			String parent = at.root() ? "" : at.item();
			List<String> children = nodes.get(parent);
			if (children != null) {
				switch (random.nextInt(3)) {
					case 0:
						children.add(random.nextInt(children.size() + 1), next());
						break;
					case 1:
						if (!children.isEmpty()) {
							children.remove(random.nextInt(children.size()));
						}
						break;
					default:
						Collections.shuffle(children, random);
				}
			}
			NodePath<String> refreshed = at.root() ? at : at.parent();
			if (random.nextBoolean()) {
				perform("mutate " + parent + ", refresh", () -> model.nodes().refresh());
			}
			else {
				perform("mutate " + parent + ", refresh " + refreshed, () -> model.nodes().refresh(refreshed));
			}
		}

		private void predicate() {
			if (random.nextInt(3) == 0) {
				perform("predicate clear", () -> model.nodes().predicate().clear());
			}
			else {
				String digit = String.valueOf(random.nextInt(10));
				perform("predicate " + digit, () -> model.nodes().predicate().set(nodePath -> nodePath.item().contains(digit)));
			}
		}

		private void sort() {
			int order = random.nextInt(3);
			perform("sort " + order, () -> {
				if (order == 0) {
					model.sort().ascending();
				}
				else if (order == 1) {
					model.sort().descending();
				}
				else {
					model.sort().clear();
				}
			});
		}

		private void add(NodePath<String> at) {
			if (model.nodes().loaded(at)) {
				String added = next();
				nodes.computeIfAbsent(at.root() ? "" : at.item(), key -> new ArrayList<>()).add(added);
				perform("add " + added + " to " + at, () -> model.nodes().add(at, singletonList(added)));
			}
		}

		private void remove(NodePath<String> at) {
			if (!at.root()) {
				nodes.getOrDefault(at.parent().root() ? "" : at.parent().item(), new ArrayList<>()).remove(at.item());
				perform("remove " + at, () -> model.nodes().remove(singletonList(at)));
			}
		}

		private void replace(NodePath<String> at) {
			if (at.root()) {
				return;
			}
			if (random.nextBoolean()) {
				perform("replace " + at + " by an equal instance", () -> model.nodes().replace(at, new String(at.item())));
			}
			else {
				String replacement = next();
				List<String> siblings = nodes.get(at.parent().root() ? "" : at.parent().item());
				if (siblings != null && siblings.contains(at.item())) {
					siblings.set(siblings.indexOf(at.item()), replacement);
					nodes.put(replacement, nodes.getOrDefault(at.item(), new ArrayList<>()));
				}
				perform("replace " + at + " with " + replacement, () -> model.nodes().replace(at, replacement));
			}
		}

		private void selectRows(List<NodePath<String>> visible) {
			List<Integer> rows = new ArrayList<>();
			for (int i = 0; i < visible.size(); i++) {
				if (random.nextInt(4) == 0) {
					rows.add(i);
				}
			}
			perform("select rows " + rows, () -> model.selection().indexes().set(rows));
		}

		// a pending selection down the generated nodes, loaded or not, sometimes one which does not exist
		private void pending() {
			List<String> targetItems = new ArrayList<>();
			String parent = "";
			int depth = 1 + random.nextInt(4);
			while (targetItems.size() < depth) {
				List<String> children = nodes.get(parent);
				if (children == null || children.isEmpty()) {
					break;
				}
				parent = children.get(random.nextInt(children.size()));
				targetItems.add(parent);
			}
			if (targetItems.isEmpty() || random.nextInt(4) == 0) {
				targetItems.add("missing");
			}
			NodePath<String> target = nodePath(targetItems);
			perform("pending " + target, () -> model.selection().pending().set(target));
		}

		private void setExpansion() {
			List<NodePath<String>> expanded = new ArrayList<>(model.expansion().get());
			Collections.shuffle(expanded, random);
			List<NodePath<String>> half = new ArrayList<>(expanded.subList(0, expanded.size() / 2));
			perform("set expansion " + half, () -> model.expansion().set(half));
		}

		private void expandOrCollapseRow(int row) {
			if (row >= 0) {
				if (random.nextBoolean()) {
					perform("tree expand row " + row, () -> tree.expandRow(row));
				}
				else {
					perform("tree collapse row " + row, () -> tree.collapseRow(row));
				}
			}
		}

		private void selectRow(int row) {
			if (row >= 0) {
				if (random.nextBoolean()) {
					perform("tree add row " + row, () -> tree.addSelectionRow(row));
				}
				else {
					perform("tree select row " + row, () -> tree.setSelectionRow(row));
				}
			}
		}

		private void key() {
			String action = asList("selectNext", "selectPrevious", "selectNextExtendSelection", "selectParent", "selectChild",
							"toggle", "expand", "collapse", "moveSelectionToParent", "selectLast", "selectAll").get(random.nextInt(11));
			perform("key " + action, () -> {
				Action treeAction = tree.getActionMap().get(action);
				if (treeAction != null) {
					treeAction.actionPerformed(new ActionEvent(tree, ActionEvent.ACTION_PERFORMED, action));
				}
			});
		}

		private void perform(String name, Runnable operation) {
			log.add(name);
			List<NodePath<String>> visibleBefore = model.visible().get();
			List<NodePath<String>> selectedBefore = model.selection().paths().get();
			List<Integer> indexesBefore = model.selection().indexes().get();
			Set<NodePath<String>> expansionBefore = new HashSet<>(model.expansion().get());
			visibleNotified = paths = indexes = items = item = path = index = changing = loads = 0;
			visibleSawSelection.clear();
			selectionSawVisible.clear();
			expandedNotified.clear();
			collapsedNotified.clear();
			errors.clear();
			operation.run();
			if (!errors.isEmpty()) {
				throw new AssertionError(errors.get(0));
			}
			//an operation selecting does so after the mutations it makes, expanding or loading
			boolean selects = name.startsWith("select") || name.startsWith("pending") || name.startsWith("tree") || name.startsWith("key");
			checkVisible(visibleBefore, selects);
			checkSelection(name, selectedBefore, indexesBefore, selects);
			checkExpansion(name, expansionBefore);
			if (swingModel != null) {
				checkMirror();
			}
			if (tree != null) {
				checkTree();
			}
		}

		// the included children, depth first, below the expanded nodes, notified once per mutation, a load being a
		// mutation of its own, and only when changed, with the selection restored
		private void checkVisible(List<NodePath<String>> visibleBefore, boolean selects) {
			List<NodePath<String>> visible = model.visible().get();
			List<NodePath<String>> expected = new ArrayList<>();
			collectVisible(nodePath(), expected);
			if (!expected.equals(visible)) {
				throw new AssertionError("visible " + visible + ", by the rule " + expected);
			}
			if (visibleNotified > 1 + loads) {
				throw new AssertionError("visible() notified " + visibleNotified + " times, " + loads + " loads");
			}
			if (!sameInstances(visibleBefore, visible) && visibleNotified == 0) {
				throw new AssertionError("visible() not notified, " + visibleBefore + " to " + visible);
			}
			List<NodePath<String>> selected = model.selection().paths().get();
			if (!selects) {
				for (List<NodePath<String>> saw : visibleSawSelection) {
					if (!saw.equals(selected)) {
						throw new AssertionError("visible() notified with the selection " + saw + ", then " + selected);
					}
				}
			}
		}

		private void collectVisible(NodePath<String> parent, List<NodePath<String>> visible) {
			for (NodePath<String> child : model.nodes().children(parent)) {
				visible.add(child);
				if (model.nodes().loaded(child) && model.expansion().get().contains(child)) {
					collectVisible(child, visible);
				}
			}
		}

		// among the visible nodes, its observers notified once per mutation and when changed, changing() only before a
		// change, the visible nodes complete when notified
		private void checkSelection(String name, List<NodePath<String>> selectedBefore, List<Integer> indexesBefore, boolean selects) {
			List<NodePath<String>> visible = model.visible().get();
			List<NodePath<String>> selected = model.selection().paths().get();
			if (!visible.containsAll(selected)) {
				throw new AssertionError("selected " + selected + ", not all visible " + visible);
			}
			List<Integer> expectedIndexes = new ArrayList<>();
			for (NodePath<String> selectedPath : selected) {
				expectedIndexes.add(visible.indexOf(selectedPath));
			}
			Collections.sort(expectedIndexes);
			if (!expectedIndexes.equals(model.selection().indexes().get())) {
				throw new AssertionError("indexes " + model.selection().indexes().get() + ", expected " + expectedIndexes);
			}
			//a pending selection may move the selected rows by expanding and loading, before selecting
			int allowed = 1 + loads + (name.startsWith("pending") ? 1 : 0);
			if (paths > allowed || indexes > allowed || items > allowed || item > allowed || path > allowed || index > allowed) {
				throw new AssertionError("a selection observer notified more than " + allowed + " times: paths " + paths + ", indexes " + indexes
								+ ", items " + items + ", item " + item + ", path " + path + ", index " + index);
			}
			if (!selected.equals(selectedBefore) && paths == 0) {
				throw new AssertionError("paths() not notified, " + selectedBefore + " to " + selected);
			}
			if (!model.selection().indexes().get().equals(indexesBefore) && indexes == 0) {
				throw new AssertionError("indexes() not notified, " + indexesBefore + " to " + model.selection().indexes().get());
			}
			if (changing > 0 && (selected.equals(selectedBefore) || !selects)) {
				throw new AssertionError("changing() notified " + changing + " times, " + selectedBefore + " to " + selected);
			}
			if (loads == 0) {
				for (List<NodePath<String>> saw : selectionSawVisible) {
					if (!sameInstances(saw, visible)) {
						throw new AssertionError("paths() notified with the visible " + saw + ", then " + visible);
					}
				}
			}
		}

		// each path expanded() notifies expanded after, ancestors first, once, each one collapsed() notifies not, and
		// every path entering the expansion notified
		private void checkExpansion(String name, Set<NodePath<String>> expansionBefore) {
			Set<NodePath<String>> expansion = new HashSet<>(model.expansion().get());
			for (int i = 1; i < expandedNotified.size(); i++) {
				if (expandedNotified.get(i).depth() < expandedNotified.get(i - 1).depth()) {
					throw new AssertionError("expanded() notified a descendant before an ancestor: " + expandedNotified);
				}
			}
			if (new HashSet<>(expandedNotified).size() != expandedNotified.size()) {
				throw new AssertionError("expanded() notified twice with a path: " + expandedNotified);
			}
			for (NodePath<String> expanded : expandedNotified) {
				if (!expansion.contains(expanded)) {
					throw new AssertionError("expanded() notified with " + expanded + ", not expanded after " + name);
				}
			}
			for (NodePath<String> collapsed : collapsedNotified) {
				if (expansion.contains(collapsed)) {
					throw new AssertionError("collapsed() notified with " + collapsed + ", expanded after " + name);
				}
			}
			for (NodePath<String> expanded : expansion) {
				if (!expansionBefore.contains(expanded) && !expandedNotified.contains(expanded)) {
					throw new AssertionError("expanded by " + name + " without expanded(): " + expanded);
				}
			}
		}

		// the children of every node read, as the events told them, the model's, the same instances
		private void checkMirror() {
			readMirror();
			for (Map.Entry<NodePath<String>, List<NodePath<String>>> entry : mirror.entrySet()) {
				List<NodePath<String>> children = model.nodes().children(entry.getKey());
				if (!sameInstances(entry.getValue(), children)) {
					throw new AssertionError("the events tell " + entry.getKey() + " has " + entry.getValue() + ", the model " + children);
				}
			}
		}

		// reads the children of the nodes a JTree would know: the loaded ones, below the ones it knows
		private void readMirror() {
			if (!mirror.containsKey(nodePath())) {
				mirror.put(nodePath(), new ArrayList<>(model.nodes().children(nodePath())));
			}
			Deque<NodePath<String>> queue = new ArrayDeque<>(mirror.get(nodePath()));
			while (!queue.isEmpty()) {
				NodePath<String> node = queue.poll();
				if (!mirror.containsKey(node) && model.nodes().loaded(node)) {
					mirror.put(node, new ArrayList<>(model.nodes().children(node)));
				}
				List<NodePath<String>> children = mirror.get(node);
				if (children != null) {
					queue.addAll(children);
				}
			}
		}

		private void checkTree() {
			List<NodePath<String>> visible = model.visible().get();
			List<Object> rows = new ArrayList<>();
			for (int row = 0; row < tree.getRowCount(); row++) {
				rows.add(tree.getPathForRow(row).getLastPathComponent());
			}
			if (!visible.equals(rows)) {
				throw new AssertionError("the tree's rows " + rows + ", the model's " + visible);
			}
			int[] selectionRows = tree.getSelectionRows();
			List<Integer> treeRows = new ArrayList<>();
			if (selectionRows != null) {
				for (int row : selectionRows) {
					treeRows.add(row);
				}
			}
			Collections.sort(treeRows);
			if (!treeRows.equals(model.selection().indexes().get())) {
				throw new AssertionError("the tree's selected rows " + treeRows + ", the model's " + model.selection().indexes().get());
			}
			for (int row = 0; row < visible.size(); row++) {
				NodePath<String> rowPath = visible.get(row);
				if (!model.nodes().children(rowPath).isEmpty()) {
					boolean expanded = model.expansion().get().contains(rowPath) && model.nodes().loaded(rowPath);
					if (tree.isExpanded(row) != expanded) {
						throw new AssertionError("row " + row + " " + rowPath + " expanded in the tree " + tree.isExpanded(row) + ", in the model " + expanded);
					}
				}
			}
		}

		private final class Mirror implements TreeModelListener {

			@Override
			public void treeNodesInserted(TreeModelEvent event) {
				NodePath<String> parent = parent(event);
				List<NodePath<String>> children = mirror.get(parent);
				if (children != null) {
					int[] childIndexes = event.getChildIndices();
					Object[] inserted = event.getChildren();
					for (int i = 0; i < childIndexes.length; i++) {
						if (childIndexes[i] > children.size()) {
							errors.add("inserted at " + childIndexes[i] + " beyond " + children.size() + " in " + parent);
							return;
						}
						children.add(childIndexes[i], (NodePath<String>) inserted[i]);
					}
					atEvent("inserted", parent, children);
				}
			}

			@Override
			public void treeNodesRemoved(TreeModelEvent event) {
				NodePath<String> parent = parent(event);
				List<NodePath<String>> children = mirror.get(parent);
				if (children != null) {
					int[] childIndexes = event.getChildIndices();
					Object[] removed = event.getChildren();
					for (int i = childIndexes.length - 1; i >= 0; i--) {
						if (childIndexes[i] >= children.size() || children.get(childIndexes[i]) != removed[i]) {
							errors.add("removed " + removed[i] + " at " + childIndexes[i] + ", the events told " + children + " in " + parent);
							return;
						}
						NodePath<String> child = children.remove(childIndexes[i]);
						dropBelow(child);
						mirror.remove(child);
					}
					atEvent("removed", parent, children);
				}
			}

			@Override
			public void treeNodesChanged(TreeModelEvent event) {
				NodePath<String> parent = parent(event);
				List<NodePath<String>> children = mirror.get(parent);
				if (children != null) {
					int[] childIndexes = event.getChildIndices();
					Object[] changed = event.getChildren();
					for (int i = 0; i < childIndexes.length; i++) {
						if (childIndexes[i] >= children.size() || !children.get(childIndexes[i]).equals(changed[i])) {
							errors.add("changed " + changed[i] + " at " + childIndexes[i] + ", the events told " + children + " in " + parent);
							return;
						}
						NodePath<String> before = children.set(childIndexes[i], (NodePath<String>) changed[i]);
						List<NodePath<String>> grandchildren = mirror.remove(before);
						if (grandchildren != null) {
							mirror.put((NodePath<String>) changed[i], grandchildren);
						}
					}
					atEvent("changed", parent, children);
				}
			}

			@Override
			public void treeStructureChanged(TreeModelEvent event) {
				NodePath<String> changedPath = parent(event);
				dropBelow(changedPath);
				if (mirror.containsKey(changedPath) || changedPath.root()) {
					mirror.put(changedPath, new ArrayList<>(model.nodes().children(changedPath)));
				}
			}

			private NodePath<String> parent(TreeModelEvent event) {
				return (NodePath<String>) event.getTreePath().getLastPathComponent();
			}

			private void dropBelow(NodePath<String> node) {
				mirror.keySet().removeIf(below -> !below.equals(node) && node.contains(below));
			}

			// at an event, the children told so far equal the model's, the instances checked after the step
			private void atEvent(String what, NodePath<String> parent, List<NodePath<String>> children) {
				if (!children.equals(model.nodes().children(parent))) {
					errors.add("after " + what + ", the events tell " + parent + " has " + children + ", the model " + model.nodes().children(parent));
				}
			}
		}
	}

	private static boolean sameInstances(List<?> first, List<?> second) {
		if (first.size() != second.size()) {
			return false;
		}
		for (int i = 0; i < first.size(); i++) {
			if (first.get(i) != second.get(i)) {
				return false;
			}
		}

		return true;
	}
}
