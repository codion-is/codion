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
package is.codion.swing.common.model.component.tree;

import is.codion.common.model.CancelException;
import is.codion.common.model.component.tree.FilterTreeModel;
import is.codion.common.model.component.tree.NodePath;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import javax.swing.event.TreeModelEvent;
import javax.swing.event.TreeModelListener;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import static is.codion.common.model.component.tree.NodePath.nodePath;
import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;
import static java.util.Comparator.naturalOrder;
import static java.util.concurrent.TimeUnit.SECONDS;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toSet;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests the Swing coat of {@link SwingFilterTreeModel}, the UI-agnostic logic being tested in
 * {@code is.codion.common.model.component.tree.DefaultFilterTreeModelTest}. The tree:
 * <pre>
 * a
 *   a1
 *   a2
 * b
 * </pre>
 */
final class DefaultSwingFilterTreeModelTest {

	private final Map<String, List<String>> data = new HashMap<>();
	private final List<String> events = new ArrayList<>();

	@BeforeEach
	void setUp() {
		data.put("", asList("a", "b"));
		data.put("a", asList("a1", "a2"));
	}

	@Test
	void treeModel() {
		SwingFilterTreeModel<String> model = model();
		NodePath<String> root = model.getRoot();
		assertTrue(root.root());
		assertSame(nodePath(), root);
		assertEquals(0, model.getChildCount(root));
		model.nodes().refresh();
		assertEquals(2, model.getChildCount(root));
		assertEquals(path("a"), model.getChild(root, 0));
		assertEquals(path("b"), model.getChild(root, 1));
		assertEquals(1, model.getIndexOfChild(root, path("b")));
		assertEquals(-1, model.getIndexOfChild(root, path("x")));
		assertEquals(-1, model.getIndexOfChild(null, path("b")));
		assertEquals(-1, model.getIndexOfChild(root, null));
		assertFalse(model.isLeaf(root));
		assertFalse(model.isLeaf(path("a")));
		assertEquals(0, model.getChildCount(path("a")));
		model.expansion().expand(path("a"));
		assertEquals(2, model.getChildCount(path("a")));
		assertEquals(path("a", "a2"), model.getChild(path("a"), 1));
		assertTrue(model.isLeaf(path("x")));
		assertThrows(UnsupportedOperationException.class, () -> model.valueForPathChanged(new TreePath(root), "x"));

		TreePath treePath = model.treePath(path("a", "a1"));
		assertEquals(3, treePath.getPathCount());
		assertSame(root, treePath.getPathComponent(0));
		assertEquals(path("a"), treePath.getPathComponent(1));
		assertEquals(path("a", "a1"), treePath.getLastPathComponent());
		assertEquals(new TreePath(new Object[] {root, path("a"), path("a", "a1")}), treePath);
		assertEquals(1, model.treePath(root).getPathCount());
	}

	@Test
	void treeModelEvents() {
		SwingFilterTreeModel<String> model = model();
		model.addTreeModelListener(new RecordingListener("first"));
		model.addTreeModelListener(new RecordingListener("second"));
		model.nodes().refresh();
		//in the order added
		assertEvents("first inserted [] [0, 1] [a, b]", "second inserted [] [0, 1] [a, b]");
		RecordingListener third = new RecordingListener("third");
		model.addTreeModelListener(third);
		model.removeTreeModelListener(third);
		model.expansion().expand(path("a"));
		assertEvents("first inserted [a] [0, 1] [a / a1, a / a2]", "second inserted [a] [0, 1] [a / a1, a / a2]");
		model.nodes().remove(singletonList(path("a", "a1")));
		assertEvents("first removed [a] [0] [a / a1]", "second removed [a] [0] [a / a1]");
		data.put("a", asList("a3", "a2"));
		model.nodes().refresh(path("a"));
		//inserted, the other refreshed
		assertEvents("first inserted [a] [0] [a / a3]", "second inserted [a] [0] [a / a3]",
						"first changed [a] [1] [a / a2]", "second changed [a] [1] [a / a2]");
		data.put("a", asList("a2", "a3"));
		model.nodes().refresh(path("a"));
		//reordered
		assertEvents("first structureChanged [a]", "second structureChanged [a]");
		data.put("a", asList("a3", "a2"));
		model.nodes().refresh(path("a"));
		events.clear();
		model.fireNodesChanged(asList(path("b"), path("a", "a2"), path("x"), path("a", "a3"), nodePath()));
		assertEvents("first changed [] [1] [b]", "second changed [] [1] [b]",
						"first changed [a] [0, 1] [a / a3, a / a2]", "second changed [a] [0, 1] [a / a3, a / a2]");
	}

	@Test
	void selection() {
		SwingFilterTreeModel<String> model = model();
		FilterTreeSelection<String> selection = model.selection();
		model.nodes().refresh();
		model.expansion().expand(path("a"));
		selection.paths().set(singletonList(path("b")));
		assertEquals(3, selection.index().get());
		assertTrue(selection.isPathSelected(model.treePath(path("b"))));
		assertEquals(1, selection.getSelectionCount());

		//collapsing shifts the row, the path stays selected
		List<List<Integer>> indexes = new ArrayList<>();
		List<NodePath<String>> items = new ArrayList<>();
		selection.indexes().addConsumer(indexes::add);
		selection.path().addConsumer(items::add);
		model.expansion().collapse(path("a"));
		assertEquals(1, selection.index().get());
		assertEquals(singletonList(singletonList(1)), indexes);
		assertTrue(items.isEmpty());
		assertTrue(selection.isPathSelected(model.treePath(path("b"))));

		//via the TreeSelectionModel
		selection.setSelectionPaths(new TreePath[] {model.treePath(path("a")), model.treePath(path("b"))});
		assertEquals(asList(path("a"), path("b")), selection.paths().get());
		assertEquals(asList(0, 1), selection.indexes().get());
		selection.removeSelectionPath(model.treePath(path("a")));
		assertEquals(singletonList(path("b")), selection.paths().get());
		selection.clearSelection();
		assertTrue(selection.paths().get().isEmpty());

		//collapsing a node with a selected descendant selects it
		model.expansion().expand(path("a"));
		selection.paths().set(singletonList(path("a", "a2")));
		model.expansion().collapse(path("a"));
		assertEquals(singletonList(path("a")), selection.paths().get());
		assertArrayEquals(new TreePath[] {model.treePath(path("a"))}, selection.getSelectionPaths());

		//refreshed instances
		model.expansion().expand(path("a"));
		selection.paths().set(singletonList(path("a", "a1")));
		NodePath<String> selected = selection.path().getOrThrow();
		items.clear();
		model.nodes().refresh();
		assertEquals(selected, selection.path().get());
		assertEquals(1, items.size());

		//by item, the items of the selected nodes
		selection.item().set("b");
		assertArrayEquals(new TreePath[] {model.treePath(path("b"))}, selection.getSelectionPaths());
		selection.addSelectionPath(model.treePath(path("a", "a1")));
		assertEquals(asList("a1", "b"), selection.items().get());
		selection.items().remove("b");
		assertArrayEquals(new TreePath[] {model.treePath(path("a", "a1"))}, selection.getSelectionPaths());
		assertEquals("a1", selection.item().get());
	}

	@Test
	void singleSelection() {
		SwingFilterTreeModel<String> model = model();
		FilterTreeSelection<String> selection = model.selection();
		model.nodes().refresh();
		assertEquals(TreeSelectionModel.DISCONTIGUOUS_TREE_SELECTION, selection.getSelectionMode());
		selection.selectAll();
		assertEquals(2, selection.count());
		selection.singleSelection().set(true);
		assertEquals(TreeSelectionModel.SINGLE_TREE_SELECTION, selection.getSelectionMode());
		//the highest row kept on switching to single selection
		assertEquals(singletonList(1), selection.indexes().get());
		selection.indexes().set(asList(0, 1));
		assertEquals(singletonList(1), selection.indexes().get());
		selection.setSelectionMode(TreeSelectionModel.DISCONTIGUOUS_TREE_SELECTION);
		assertFalse(selection.singleSelection().is());
		//the selection as is on switching back
		assertEquals(singletonList(1), selection.indexes().get());
	}

	@Test
	void changingSingleSelection() {
		SwingFilterTreeModel<String> model = model();
		FilterTreeSelection<String> selection = model.selection();
		model.nodes().refresh();
		selection.singleSelection().set(true);
		AtomicInteger changing = new AtomicInteger();
		selection.changing().addListener(changing::incrementAndGet);
		//a path is added by setting it when in single selection mode, a single change
		selection.addSelectionPath(model.treePath(path("a")));
		assertEquals(1, changing.get());
		selection.addSelectionPath(model.treePath(path("b")));
		assertEquals(2, changing.get());
		assertEquals(singletonList(path("b")), selection.paths().get());
		//a change made by a listener in response is a change of its own
		selection.paths().addConsumer(items -> {
			if (items.equals(singletonList(path("a")))) {
				selection.setSelectionPath(model.treePath(path("b")));
			}
		});
		selection.setSelectionPath(model.treePath(path("a")));
		assertEquals(4, changing.get());
		assertEquals(singletonList(path("b")), selection.paths().get());
	}

	@Test
	void changingOnlyForChanges() {
		SwingFilterTreeModel<String> model = model();
		FilterTreeSelection<String> selection = model.selection();
		model.nodes().refresh();
		AtomicInteger changing = new AtomicInteger();
		selection.changing().addListener(changing::incrementAndGet);
		TreePath a = model.treePath(path("a"));
		TreePath b = model.treePath(path("b"));
		//as a JTree does on every click and arrow key, a change of the selected paths only
		selection.clearSelection();
		selection.clear();
		assertEquals(0, changing.get());
		selection.setSelectionPath(a);
		assertEquals(1, changing.get());
		selection.setSelectionPath(a);
		selection.addSelectionPath(a);
		selection.removeSelectionPath(b);
		assertEquals(1, changing.get());
		selection.addSelectionPath(b);
		assertEquals(2, changing.get());
		selection.setSelectionPaths(new TreePath[] {b, a});
		assertEquals(2, changing.get());
		selection.removeSelectionPath(a);
		assertEquals(3, changing.get());
		selection.clearSelection();
		assertEquals(4, changing.get());
		selection.clearSelection();
		assertEquals(4, changing.get());
		//in single selection, only the first path given is selected
		selection.singleSelection().set(true);
		selection.setSelectionPath(a);
		assertEquals(5, changing.get());
		selection.setSelectionPaths(new TreePath[] {a, b});
		selection.addSelectionPaths(new TreePath[] {a, b});
		assertEquals(5, changing.get());
		selection.addSelectionPath(b);
		assertEquals(6, changing.get());
		assertEquals(singletonList(path("b")), selection.paths().get());
	}

	@Test
	void changing() {
		SwingFilterTreeModel<String> model = model();
		FilterTreeSelection<String> selection = model.selection();
		model.nodes().refresh();
		model.expansion().expand(path("a"));
		selection.paths().set(singletonList(path("a", "a1")));
		AtomicBoolean veto = new AtomicBoolean(true);
		List<Object> changing = new ArrayList<>();
		selection.changing().addListener(() -> {
			changing.add(1);
			if (veto.get()) {
				throw new CancelException();
			}
		});
		assertThrows(CancelException.class, () -> selection.setSelectionPath(model.treePath(path("b"))));
		assertEquals(singletonList(path("a", "a1")), selection.paths().get());
		assertThrows(CancelException.class, () -> selection.paths().set(singletonList(path("b"))));
		assertThrows(CancelException.class, selection::clearSelection);
		assertEquals(singletonList(path("a", "a1")), selection.paths().get());
		veto.set(false);
		changing.clear();
		//structural changes do not pass the veto point
		model.addTreeModelListener(new TreeModelListener() {
			@Override
			public void treeNodesChanged(TreeModelEvent e) {}

			@Override
			public void treeNodesInserted(TreeModelEvent e) {}

			@Override
			public void treeNodesRemoved(TreeModelEvent e) {}

			@Override
			public void treeStructureChanged(TreeModelEvent e) {
				//as a JTree does
				selection.removeSelectionPath(model.treePath(path("a", "a1")));
			}
		});
		data.put("a", asList("a2", "a1"));
		model.nodes().refresh(path("a"));
		assertTrue(changing.isEmpty());
		//restored
		assertEquals(singletonList(path("a", "a1")), selection.paths().get());
		//nor does the model restoring the selection, here replacing the selected node with the ancestor collapsed
		model.expansion().collapse(path("a"));
		assertEquals(singletonList(path("a")), selection.paths().get());
		assertTrue(changing.isEmpty());
	}

	@Test
	void async() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		AtomicBoolean block = new AtomicBoolean(false);
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> {
							if (path.item().equals("a") && block.getAndSet(false)) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
								return asList("old");
							}
							return fetch(path.item());
						})
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		assertTrue(model.nodes().loader().async().is());
		List<Boolean> active = new ArrayList<>();
		model.nodes().loader().active().addConsumer(active::add);
		CountDownLatch loaded = new CountDownLatch(1);
		model.visible().addListener(loaded::countDown);
		SwingUtilities.invokeAndWait(() -> {
			model.nodes().refresh();
			//not yet
			assertFalse(model.nodes().loaded(nodePath()));
			assertTrue(model.nodes().loader().active().is());
			assertTrue(model.nodes().loader().active(nodePath()));
		});
		assertTrue(loaded.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			assertTrue(model.nodes().loaded(nodePath()));
			assertFalse(model.nodes().loader().active().is());
		});
		assertEquals(asList(true, false), active);

		//expand, loading the children
		CountDownLatch expanded = new CountDownLatch(1);
		model.visible().addListener(expanded::countDown);
		SwingUtilities.invokeAndWait(() -> model.expansion().expand(path("a")));
		assertTrue(expanded.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> assertEquals(asList(path("a"), path("a", "a1"), path("a", "a2"), path("b")),
						model.visible().get()));

		//an older refresh arriving after a newer load of a node it covers does not overwrite it
		block.set(true);
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		assertTrue(blocked.await(10, SECONDS));
		data.put("a", asList("new"));
		CountDownLatch reloaded = new CountDownLatch(1);
		model.visible().addListener(reloaded::countDown);
		SwingUtilities.invokeAndWait(() -> model.nodes().refresh(path("a")));
		assertTrue(reloaded.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(singletonList(path("a", "new")), model.nodes().children(path("a")));
			//the refresh of the root still in progress
			assertTrue(model.nodes().loader().active().is());
		});
		CountDownLatch refreshed = new CountDownLatch(1);
		model.nodes().loader().active().addConsumer(value -> {
			if (!value) {
				refreshed.countDown();
			}
		});
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() ->
						assertEquals(singletonList(path("a", "new")), model.nodes().children(path("a"))));
	}

	@Test
	void asyncLeaf() throws Exception {
		Set<String> leaves = ConcurrentHashMap.newKeySet();
		leaves.add("b");
		List<Boolean> dispatchThread = new CopyOnWriteArrayList<>();
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		AtomicBoolean block = new AtomicBoolean(false);
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> fetch(path.item()))
						.leaf(path -> {
							dispatchThread.add(SwingUtilities.isEventDispatchThread());
							boolean leaf = leaves.contains(path.item());
							if (path.item().equals("b") && block.getAndSet(false)) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
							}
							return leaf;
						})
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		CountDownLatch loaded = new CountDownLatch(1);
		model.visible().addListener(loaded::countDown);
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		assertTrue(loaded.await(10, SECONDS));
		//called off the dispatch thread, along with the children function, not when asked whether a node is a leaf
		SwingUtilities.invokeAndWait(() -> {
			assertFalse(model.nodes().leaf(path("a")));
			assertTrue(model.nodes().leaf(path("b")));
			assertTrue(model.isLeaf(path("b")));
		});
		assertEquals(asList(false, false), dispatchThread);

		//an older refresh arriving after a newer refresh of a node it covers does not overwrite its leaf status
		block.set(true);
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		assertTrue(blocked.await(10, SECONDS));
		leaves.remove("b");
		data.put("b", asList("b1"));
		CountDownLatch reloaded = new CountDownLatch(1);
		model.addTreeModelListener(new TreeModelListener() {
			@Override
			public void treeNodesChanged(TreeModelEvent event) {}

			@Override
			public void treeNodesInserted(TreeModelEvent event) {
				if (event.getTreePath().getLastPathComponent().equals(path("b"))) {
					reloaded.countDown();
				}
			}

			@Override
			public void treeNodesRemoved(TreeModelEvent event) {}

			@Override
			public void treeStructureChanged(TreeModelEvent event) {}
		});
		SwingUtilities.invokeAndWait(() -> model.nodes().refresh(path("b")));
		assertTrue(reloaded.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			assertFalse(model.nodes().leaf(path("b")));
			//the refresh of the root still in progress
			assertTrue(model.nodes().loader().active().is());
		});
		CountDownLatch refreshed = new CountDownLatch(1);
		model.nodes().loader().active().addConsumer(value -> {
			if (!value) {
				refreshed.countDown();
			}
		});
		release.countDown();
		assertTrue(refreshed.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			assertFalse(model.nodes().leaf(path("b")));
			assertEquals(singletonList(path("b", "b1")), model.nodes().children(path("b")));
		});
	}

	@Test
	void asyncLeavesAddReplace() throws Exception {
		BlockingLeaf leaf = new BlockingLeaf();
		List<Exception> exceptions = new CopyOnWriteArrayList<>();
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> fetch(path.item()))
						.leaf(leaf)
						.onLoadException(exceptions::add)
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		awaitIdle(model);
		SwingUtilities.invokeAndWait(() -> model.expansion().expand(path("a")));
		awaitIdle(model);

		//added, a leaf until the leaves function, called off the dispatch thread, reports otherwise
		data.put("x", singletonList("x1"));
		leaf.block("x");
		SwingUtilities.invokeAndWait(() -> {
			model.nodes().add(path("a"), singletonList("x"));
			assertTrue(model.nodes().contains(path("a", "x")));
			assertTrue(model.nodes().leaf(path("a", "x")));
			assertTrue(model.nodes().loader().active().is());
		});
		leaf.awaitBlocked();
		leaf.release();
		awaitIdle(model);
		SwingUtilities.invokeAndWait(() -> assertFalse(model.nodes().leaf(path("a", "x"))));

		//replaced, keeping its leaf status until the leaves function reports
		data.remove("x");
		leaf.block("x");
		SwingUtilities.invokeAndWait(() -> {
			model.nodes().replace(path("a", "x"), "x");
			assertFalse(model.nodes().leaf(path("a", "x")));
		});
		leaf.awaitBlocked();
		leaf.release();
		awaitIdle(model);
		SwingUtilities.invokeAndWait(() -> assertTrue(model.nodes().leaf(path("a", "x"))));
		assertFalse(leaf.dispatchThread.contains(true));

		//a refresh meanwhile, cancelling the call, its result never applied
		leaf.block("y");
		SwingUtilities.invokeAndWait(() -> model.nodes().add(path("a"), singletonList("y")));
		leaf.awaitBlocked();
		data.put("a", asList("a1", "a2", "y"));
		data.put("y", singletonList("y1"));
		SwingUtilities.invokeAndWait(() -> model.nodes().refresh(path("a")));
		CountDownLatch reported = new CountDownLatch(1);
		long timeout = System.currentTimeMillis() + 10_000;
		while (reported.getCount() > 0 && System.currentTimeMillis() < timeout) {
			SwingUtilities.invokeAndWait(() -> {
				if (!model.nodes().leaf(path("a", "y"))) {
					reported.countDown();
				}
			});
			Thread.sleep(10);
		}
		assertTrue(reported.await(1, SECONDS));
		//the blocked call reports a leaf, as it was when called
		leaf.release();
		awaitIdle(model);
		SwingUtilities.invokeAndWait(() -> assertFalse(model.nodes().leaf(path("a", "y"))));

		//a replace reporting meanwhile, the older add reporting last, its stale result dropped
		leaf.block("v");
		SwingUtilities.invokeAndWait(() -> model.nodes().add(path("a"), singletonList("v")));
		leaf.awaitBlocked();
		data.put("v", singletonList("v1"));
		SwingUtilities.invokeAndWait(() -> model.nodes().replace(path("a", "v"), "v"));
		CountDownLatch replaced = new CountDownLatch(1);
		timeout = System.currentTimeMillis() + 10_000;
		while (replaced.getCount() > 0 && System.currentTimeMillis() < timeout) {
			SwingUtilities.invokeAndWait(() -> {
				if (!model.nodes().leaf(path("a", "v"))) {
					replaced.countDown();
				}
			});
			Thread.sleep(10);
		}
		assertTrue(replaced.await(1, SECONDS));
		leaf.release();
		awaitIdle(model);
		SwingUtilities.invokeAndWait(() -> assertFalse(model.nodes().leaf(path("a", "v"))));

		//a failure, the item staying a leaf
		leaf.fail("z");
		SwingUtilities.invokeAndWait(() -> model.nodes().add(path("a"), singletonList("z")));
		awaitIdle(model);
		assertEquals(1, exceptions.size());
		SwingUtilities.invokeAndWait(() -> assertTrue(model.nodes().leaf(path("a", "z"))));

		//synchronously, on the calling thread
		data.put("w", singletonList("w1"));
		leaf.dispatchThread.clear();
		SwingUtilities.invokeAndWait(() -> {
			model.nodes().loader().async().set(false);
			model.nodes().add(path("a"), singletonList("w"));
			assertFalse(model.nodes().leaf(path("a", "w")));
		});
		assertEquals(singletonList(true), leaf.dispatchThread);
	}

	/**
	 * An edit made while a refresh of the parent is in flight, the refresh having fetched the children before the edit,
	 * which its result would undo once applied, so it is started again.
	 */
	@Test
	void asyncEditDuringRefresh() throws Exception {
		//a removed node not brought back, the refresh still bringing the others
		SwingFilterTreeModel<String> model = editDuringRefresh(asList("a2", "a3"), model1 ->
						model1.nodes().remove(singletonList(path("a", "a1"))));
		SwingUtilities.invokeAndWait(() -> assertEquals(asList(path("a", "a2"), path("a", "a3")), model.nodes().children(path("a"))));
		//an added node not removed
		SwingFilterTreeModel<String> added = editDuringRefresh(asList("a1", "a2", "a4"), model1 ->
						model1.nodes().add(path("a"), singletonList("a4")));
		SwingUtilities.invokeAndWait(() -> assertEquals(asList(path("a", "a1"), path("a", "a2"), path("a", "a4")), added.nodes().children(path("a"))));
		//a replaced node not reverted
		SwingFilterTreeModel<String> replaced = editDuringRefresh(asList("a1", "a5"), model1 ->
						model1.nodes().replace(path("a", "a2"), "a5"));
		SwingUtilities.invokeAndWait(() -> assertEquals(asList(path("a", "a1"), path("a", "a5")), replaced.nodes().children(path("a"))));
	}

	/**
	 * Refreshes the expanded a, blocking once it has fetched the children, while the data changes to the given children
	 * of a and the edit mirrors that change in the model, then releases the refresh and waits until idle.
	 */
	private SwingFilterTreeModel<String> editDuringRefresh(List<String> children, Consumer<SwingFilterTreeModel<String>> edit) throws Exception {
		data.put("a", asList("a1", "a2"));
		BlockingLeaf leaf = new BlockingLeaf();
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> fetch(path.item()))
						.leaf(leaf)
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		awaitIdle(model);
		SwingUtilities.invokeAndWait(() -> model.expansion().expand(path("a")));
		awaitIdle(model);
		leaf.block("a1");
		SwingUtilities.invokeAndWait(() -> model.nodes().refresh(path("a")));
		leaf.awaitBlocked();
		data.put("a", children);
		SwingUtilities.invokeAndWait(() -> edit.accept(model));
		leaf.release();
		awaitIdle(model);

		return model;
	}

	/**
	 * Random adds, replaces, refreshes, expansions and removals, the leaves function called off the dispatch thread,
	 * taking a while, so that the calls overlap. Once idle, every node not yet loaded must be a leaf exactly when it has
	 * no children, the stale results of the calls overtaken dropped, and every node loaded must have the children it
	 * has in the data, edits made while loading not undone by the loads overtaken.
	 */
	@Test
	void asyncLeavesInvariant() throws Exception {
		for (long seed = 1; seed <= 20; seed++) {
			asyncLeavesInvariant(seed, 60);
		}
	}

	private void asyncLeavesInvariant(long seed, int operations) throws Exception {
		Random random = new Random(seed);
		Map<String, List<String>> tree = new ConcurrentHashMap<>();
		AtomicInteger counter = new AtomicInteger();
		tree.put("", asList("n" + counter.incrementAndGet(), "n" + counter.incrementAndGet()));
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> new ArrayList<>(tree.getOrDefault("", emptyList())))
						.children(path -> new ArrayList<>(tree.getOrDefault(path.item(), emptyList())))
						.leaf(path -> {
							boolean leaf = tree.getOrDefault(path.item(), emptyList()).isEmpty();
							try {
								Thread.sleep(ThreadLocalRandom.current().nextInt(3));
							}
							catch (InterruptedException e) {
								Thread.currentThread().interrupt();
							}

							return leaf;
						})
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		awaitIdle(model);
		List<String> operationsLog = new ArrayList<>();
		for (int i = 0; i < operations; i++) {
			AtomicReference<String> operation = new AtomicReference<>();
			SwingUtilities.invokeAndWait(() -> operation.set(asyncLeavesOperation(random, model, tree, counter)));
			operationsLog.add(operation.get());
			if (random.nextInt(4) == 0 || i == operations - 1) {
				awaitIdle(model);
				SwingUtilities.invokeAndWait(() -> {
					List<NodePath<String>> loaded = new ArrayList<>();
					collectLoaded(model, nodePath(), loaded);
					for (NodePath<String> path : loaded) {
						Set<String> children = model.nodes().children(path).stream()
										.map(NodePath::item)
										.collect(toSet());
						Set<String> expected = new HashSet<>(tree.getOrDefault(path.root() ? "" : path.item(), emptyList()));
						if (!children.equals(expected)) {
							throw new AssertionError("Seed " + seed + ", " + path + " children " + children +
											", expected " + expected + ", after " + operationsLog.subList(Math.max(0, operationsLog.size() - 8), operationsLog.size()));
						}
					}
					List<NodePath<String>> unloaded = new ArrayList<>();
					collectUnloaded(model, nodePath(), unloaded);
					for (NodePath<String> path : unloaded) {
						boolean leaf = tree.getOrDefault(path.item(), emptyList()).isEmpty();
						if (model.nodes().leaf(path) != leaf) {
							throw new AssertionError("Seed " + seed + ", " + path + " leaf " + model.nodes().leaf(path) +
											", expected " + leaf + ", after " + operationsLog.subList(Math.max(0, operationsLog.size() - 8), operationsLog.size()));
						}
					}
				});
			}
		}
	}

	private static String asyncLeavesOperation(Random random, SwingFilterTreeModel<String> model,
																						 Map<String, List<String>> tree, AtomicInteger counter) {
		List<NodePath<String>> visible = model.visible().get();
		NodePath<String> path = visible.isEmpty() ? nodePath() : visible.get(random.nextInt(visible.size()));
		switch (random.nextInt(6)) {
			case 0: {
				//add below a loaded node, the new item having children or not
				NodePath<String> parent = random.nextInt(4) == 0 || !model.nodes().loaded(path) ? nodePath() : path;
				String item = "n" + counter.incrementAndGet();
				if (random.nextBoolean()) {
					tree.put(item, singletonList("n" + counter.incrementAndGet()));
				}
				List<String> siblings = new ArrayList<>(tree.getOrDefault(parent.root() ? "" : parent.item(), emptyList()));
				siblings.add(item);
				tree.put(parent.root() ? "" : parent.item(), siblings);
				model.nodes().add(parent, singletonList(item));
				return "add " + parent.child(item);
			}
			case 1: {
				//replace, an item not yet loaded gaining or losing its children, deciding its leaf status, while replacing
				//the item of a loaded node does not change its children
				if (path.root()) {
					return "no replace";
				}
				if (!model.nodes().loaded(path)) {
					if (tree.getOrDefault(path.item(), emptyList()).isEmpty()) {
						tree.put(path.item(), singletonList("n" + counter.incrementAndGet()));
					}
					else {
						tree.remove(path.item());
					}
				}
				model.nodes().replace(path, path.item());
				return "replace " + path;
			}
			case 2:
				model.nodes().refresh(path);
				return "refresh " + path;
			case 3:
				model.expansion().expand(path);
				return "expand " + path;
			case 4:
				model.expansion().collapse(path);
				return "collapse " + path;
			default: {
				if (path.root()) {
					return "no remove";
				}
				String parent = path.parent().root() ? "" : path.parent().item();
				List<String> siblings = new ArrayList<>(tree.getOrDefault(parent, emptyList()));
				siblings.remove(path.item());
				tree.put(parent, siblings);
				model.nodes().remove(singletonList(path));
				return "remove " + path;
			}
		}
	}

	private static void collectLoaded(SwingFilterTreeModel<String> model, NodePath<String> path,
																		List<NodePath<String>> loaded) {
		loaded.add(path);
		for (NodePath<String> child : model.nodes().children(path)) {
			if (model.nodes().loaded(child)) {
				collectLoaded(model, child, loaded);
			}
		}
	}

	private static void collectUnloaded(SwingFilterTreeModel<String> model, NodePath<String> parent,
																			List<NodePath<String>> unloaded) {
		for (NodePath<String> child : model.nodes().children(parent)) {
			if (model.nodes().loaded(child)) {
				collectUnloaded(model, child, unloaded);
			}
			else {
				unloaded.add(child);
			}
		}
	}

	@Test
	void asyncSelectionSet() throws Exception {
		//pending until the path is loaded
		BlockingChildren children = new BlockingChildren();
		SwingFilterTreeModel<String> model = asyncModel(children);
		children.block("a");
		SwingUtilities.invokeAndWait(() -> model.selection().pending().set(path("a", "a1")));
		children.awaitBlocked();
		SwingUtilities.invokeAndWait(() -> assertFalse(model.selection().present().is()));
		children.release();
		awaitIdle(model);
		SwingUtilities.invokeAndWait(() -> assertEquals(path("a", "a1"), model.selection().path().get()));

		//cancelled by a selection change from outside
		SwingFilterTreeModel<String> cancelled = asyncModel(children);
		children.block("a");
		SwingUtilities.invokeAndWait(() -> cancelled.selection().pending().set(path("a", "a1")));
		children.awaitBlocked();
		SwingUtilities.invokeAndWait(() -> cancelled.selection().paths().set(singletonList(path("b"))));
		children.release();
		awaitIdle(cancelled);
		SwingUtilities.invokeAndWait(() -> assertEquals(singletonList(path("b")), cancelled.selection().paths().get()));

		//replaced by another reveal
		SwingFilterTreeModel<String> replaced = asyncModel(children);
		children.block("a");
		SwingUtilities.invokeAndWait(() -> replaced.selection().pending().set(path("a", "a1")));
		children.awaitBlocked();
		SwingUtilities.invokeAndWait(() -> replaced.selection().pending().set(path("b")));
		children.release();
		awaitIdle(replaced);
		SwingUtilities.invokeAndWait(() -> assertEquals(singletonList(path("b")), replaced.selection().paths().get()));

		//a failed load, the deepest node on the path which exists
		SwingFilterTreeModel<String> failed = asyncModel(children);
		children.block("a");
		children.fail = true;
		SwingUtilities.invokeAndWait(() -> failed.selection().pending().set(path("a", "a1")));
		children.awaitBlocked();
		children.release();
		awaitIdle(failed);
		children.fail = false;
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(path("a"), failed.selection().path().get());
			assertFalse(failed.nodes().loaded(path("a")));
		});

		//not cancelled by a refresh, which restarts the load
		SwingFilterTreeModel<String> refreshed = asyncModel(children);
		children.block("a");
		SwingUtilities.invokeAndWait(() -> refreshed.selection().pending().set(path("a", "a1")));
		children.awaitBlocked();
		SwingUtilities.invokeAndWait(() -> refreshed.nodes().refresh(path("a")));
		children.release();
		awaitIdle(refreshed);
		SwingUtilities.invokeAndWait(() -> assertEquals(path("a", "a1"), refreshed.selection().path().get()));

		//an ancestor collapsed while pending, its nearest visible ancestor
		SwingFilterTreeModel<String> collapsed = asyncModel(children);
		children.block("a");
		SwingUtilities.invokeAndWait(() -> collapsed.selection().pending().set(path("a", "a1")));
		children.awaitBlocked();
		SwingUtilities.invokeAndWait(() -> collapsed.expansion().collapse(path("a")));
		children.release();
		awaitIdle(collapsed);
		SwingUtilities.invokeAndWait(() -> {
			assertTrue(collapsed.nodes().loaded(path("a")));
			assertEquals(path("a"), collapsed.selection().path().get());
		});

		//a node on the path removed while pending, nothing left to select
		SwingFilterTreeModel<String> removed = asyncModel(children);
		children.block("a");
		SwingUtilities.invokeAndWait(() -> removed.selection().pending().set(path("a", "a1")));
		children.awaitBlocked();
		SwingUtilities.invokeAndWait(() -> removed.nodes().remove(singletonList(path("a"))));
		children.release();
		awaitIdle(removed);
		SwingUtilities.invokeAndWait(() -> {
			assertFalse(removed.nodes().contains(path("a")));
			assertFalse(removed.selection().present().is());
		});
	}

	@Test
	void asyncCancelled() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		CountDownLatch finished = new CountDownLatch(1);
		AtomicBoolean block = new AtomicBoolean(true);
		AtomicBoolean interrupted = new AtomicBoolean();
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> {
							if (block.getAndSet(false)) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									interrupted.set(true);
								}
								finished.countDown();
								return asList("old");
							}
							return fetch("");
						})
						.children(path -> fetch(path.item()))
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		assertTrue(blocked.await(10, SECONDS));
		CountDownLatch loaded = new CountDownLatch(1);
		model.visible().addListener(loaded::countDown);
		//supersedes the one blocked, cancelling it
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		assertTrue(loaded.await(10, SECONDS));
		release.countDown();
		assertTrue(finished.await(10, SECONDS));
		//left to finish, its result discarded
		assertFalse(interrupted.get());
		//let a late result arrive, if it were to
		Thread.sleep(100);
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(asList(path("a"), path("b")), model.visible().get());
			assertFalse(model.nodes().loader().active().is());
		});
	}

	@Test
	void asyncCancelledStopsBeforeItsNextFetch() throws Exception {
		data.put("b", asList("b1"));
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		AtomicBoolean block = new AtomicBoolean(false);
		AtomicReference<Thread> cancelled = new AtomicReference<>();
		List<String> fetchedOnceCancelled = new CopyOnWriteArrayList<>();
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> {
							if (Thread.currentThread() == cancelled.get()) {
								fetchedOnceCancelled.add(path.item());
							}
							if (block.getAndSet(false)) {
								cancelled.set(Thread.currentThread());
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
							}
							return fetch(path.item());
						})
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		awaitIdle(model, model.nodes()::refresh);
		awaitIdle(model, () -> model.expansion().expand(path("a")));
		awaitIdle(model, () -> model.expansion().expand(path("b")));
		//a refresh fetching the root, then each node expanded, in turn, held at the first
		block.set(true);
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		assertTrue(blocked.await(10, SECONDS));
		//superseded by another
		awaitIdle(model, model.nodes()::refresh);
		release.countDown();
		//let it carry on, if it were to
		Thread.sleep(100);
		assertEquals(emptyList(), fetchedOnceCancelled);
	}

	private static void awaitIdle(SwingFilterTreeModel<String> model, Runnable action) throws Exception {
		CountDownLatch idle = new CountDownLatch(1);
		model.nodes().loader().active().addConsumer(active -> {
			if (!active) {
				idle.countDown();
			}
		});
		SwingUtilities.invokeAndWait(action);
		assertTrue(idle.await(10, SECONDS));
	}

	@Test
	void asyncReplaced() throws Exception {
		CountDownLatch blocked = new CountDownLatch(1);
		CountDownLatch release = new CountDownLatch(1);
		data.put("x", asList("x1"));
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> {
							if (path.item().equals("a")) {
								blocked.countDown();
								try {
									release.await(10, SECONDS);
								}
								catch (InterruptedException e) {
									Thread.currentThread().interrupt();
								}
							}
							return fetch(path.item());
						})
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		CountDownLatch loaded = new CountDownLatch(1);
		model.visible().addListener(loaded::countDown);
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		assertTrue(loaded.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> model.expansion().expand(path("a")));
		assertTrue(blocked.await(10, SECONDS));
		CountDownLatch replacementLoaded = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> {
			assertTrue(model.nodes().loader().active(path("a")));
			model.visible().addListener(() -> {
				if (model.nodes().loaded(path("x"))) {
					replacementLoaded.countDown();
				}
			});
			//replaced while loading, the load cancelled and the node loaded by its new path, being expanded
			model.nodes().replace(path("a"), "x");
			assertFalse(model.nodes().loader().active(path("a")));
			assertTrue(model.nodes().loader().active(path("x")));
		});
		assertTrue(replacementLoaded.await(10, SECONDS));
		release.countDown();
		SwingUtilities.invokeAndWait(() -> {
			assertEquals(asList(path("x"), path("x", "x1"), path("b")), model.visible().get());
			assertFalse(model.nodes().loader().active().is());
		});
	}

	@Test
	void asyncActive() throws Exception {
		data.put("a1", singletonList("a11"));
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> fetch(path.item()))
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		List<Boolean> active = new ArrayList<>();
		CountDownLatch inactive = new CountDownLatch(1);
		model.nodes().loader().active().addConsumer(value -> {
			active.add(value);
			if (!value) {
				inactive.countDown();
			}
		});
		SwingUtilities.invokeAndWait(() -> {
			model.expansion().set(asList(path("a"), path("a", "a1")));
			//each superseding the previous one
			model.nodes().refresh();
			model.nodes().refresh();
			model.nodes().refresh();
		});
		assertTrue(inactive.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			//active throughout, the superseded refreshes and the loading of the expanded nodes, level by level, included
			assertTrue(model.nodes().loaded(path("a", "a1")));
			assertEquals(asList(true, false), active);
		});
	}

	@Test
	void asyncLoadedAgainOnceActive() throws Exception {
		AtomicInteger fetches = new AtomicInteger();
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> {
							fetches.incrementAndGet();

							return fetch("");
						})
						.children(path -> fetch(path.item()))
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		//superseding the load as it begins
		model.nodes().loader().active().addConsumer(active -> {
			if (active) {
				model.nodes().refresh();
			}
		});
		awaitIdle(model, model.nodes()::refresh);
		SwingUtilities.invokeAndWait(() -> assertEquals(asList(path("a"), path("b")), model.visible().get()));
		assertEquals(1, fetches.get());
	}

	@Test
	void asyncFailed() throws Exception {
		AtomicBoolean fail = new AtomicBoolean(true);
		CountDownLatch failed = new CountDownLatch(1);
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> {
							if (fail.get()) {
								throw new IllegalStateException("Failed to load " + path);
							}
							return fetch(path.item());
						})
						.onLoadException(exception -> failed.countDown())
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		CountDownLatch loaded = new CountDownLatch(1);
		model.visible().addListener(loaded::countDown);
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		assertTrue(loaded.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> {
			model.expansion().expand(path("a"));
			assertTrue(model.expansion().expanded(path("a")));
			assertTrue(model.nodes().loader().active(path("a")));
		});
		assertTrue(failed.await(10, SECONDS));
		CountDownLatch expanded = new CountDownLatch(1);
		SwingUtilities.invokeAndWait(() -> {
			//collapsed, not loaded again by other mutations
			assertFalse(model.expansion().expanded(path("a")));
			assertFalse(model.nodes().loader().active().is());
			model.nodes().filter();
			assertFalse(model.nodes().loader().active().is());
			//until expanded again
			fail.set(false);
			model.visible().addListener(expanded::countDown);
			model.expansion().expand(path("a"));
		});
		assertTrue(expanded.await(10, SECONDS));
		SwingUtilities.invokeAndWait(() -> assertEquals(asList(path("a"), path("a", "a1"), path("a", "a2"), path("b")),
						model.visible().get()));
	}

	@Test
	void invariantWithoutTree() {
		for (long seed = 1; seed <= 60; seed++) {
			invariantWithoutTree(seed, 300);
		}
	}

	/**
	 * Performs random operations on the model, with no {@code JTree} attached, and on a UI-agnostic model, asserting
	 * that the visible nodes and the selection of the two are equal after each one, and that the paths of the
	 * {@link javax.swing.tree.TreeSelectionModel} are the selected ones.
	 */
	private static void invariantWithoutTree(long seed, int count) {
		Random random = new Random(seed);
		Map<String, List<String>> nodes = new HashMap<>();
		AtomicInteger counter = new AtomicInteger();
		nodes.put("", new ArrayList<>(asList("n" + counter.incrementAndGet(), "n" + counter.incrementAndGet(), "n" + counter.incrementAndGet())));
		Supplier<Collection<String>> roots = () -> fresh(nodes.getOrDefault("", emptyList()));
		Function<NodePath<String>, Collection<String>> children = path ->
						fresh(nodes.computeIfAbsent(path.item(), item -> randomChildren(random, counter)));
		FilterTreeModel<String> common = FilterTreeModel.builder()
						.roots(roots)
						.children(children)
						.comparator(naturalOrder())
						.build();
		SwingFilterTreeModel<String> swing = SwingFilterTreeModel.builder()
						.roots(roots)
						.children(children)
						.comparator(naturalOrder())
						.build();
		List<String> operations = new ArrayList<>();
		for (FilterTreeModel<String> model : asList(common, swing)) {
			model.nodes().loader().async().set(false);
			model.sort().clear();
			model.nodes().refresh();
		}
		for (int i = 0; i < count; i++) {
			operations.add(operation(random, common, swing, nodes, counter));
			String message = "Seed " + seed + ", after: " + operations.subList(Math.max(0, operations.size() - 8), operations.size());
			assertEquals(common.visible().get(), swing.visible().get(), message);
			assertEquals(common.selection().indexes().get(), swing.selection().indexes().get(), message);
			assertEquals(common.selection().paths().get(), swing.selection().paths().get(), message);
			assertEquals(common.selection().count(), swing.selection().count(), message);
			TreePath[] selectionPaths = swing.selection().getSelectionPaths();
			Set<Object> selected = new HashSet<>();
			if (selectionPaths != null) {
				for (TreePath selectionPath : selectionPaths) {
					selected.add(selectionPath.getLastPathComponent());
				}
			}
			assertEquals(new HashSet<>(swing.selection().paths().get()), selected, message);
		}
	}

	private static String operation(Random random, FilterTreeModel<String> common, SwingFilterTreeModel<String> swing,
																	Map<String, List<String>> nodes, AtomicInteger counter) {
		List<FilterTreeModel<String>> models = asList(common, swing);
		List<NodePath<String>> visible = common.visible().get();
		NodePath<String> path = visible.isEmpty() ? nodePath() : visible.get(random.nextInt(visible.size()));
		switch (random.nextInt(14)) {
			case 0:
				models.forEach(model -> model.expansion().expand(path));
				return "expand " + path;
			case 1:
				models.forEach(model -> model.expansion().collapse(path));
				return "collapse " + path;
			case 2: {
				String parent = path.root() ? "" : path.item();
				List<String> children = nodes.get(parent);
				if (children != null) {
					switch (random.nextInt(3)) {
						case 0:
							children.add(random.nextInt(children.size() + 1), "n" + counter.incrementAndGet());
							break;
						case 1:
							if (!children.isEmpty()) {
								children.remove(random.nextInt(children.size()));
							}
							break;
						default:
							Collections.shuffle(children, random);
							break;
					}
				}
				NodePath<String> refresh = path.root() || random.nextBoolean() ? nodePath() : path.parent();
				models.forEach(model -> model.nodes().refresh(refresh));
				return "mutate " + parent + ", refresh " + refresh;
			}
			case 3: {
				if (random.nextInt(3) == 0) {
					models.forEach(model -> model.nodes().predicate().clear());
					return "clear predicate";
				}
				String digit = String.valueOf(random.nextInt(10));
				models.forEach(model -> model.nodes().predicate().set(nodePath -> nodePath.item().contains(digit)));
				return "predicate " + digit;
			}
			case 4: {
				int order = random.nextInt(3);
				models.forEach(model -> {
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
				return "sort " + common.sort().order();
			}
			case 5:
				if (common.nodes().loaded(path)) {
					String item = "n" + counter.incrementAndGet();
					nodes.computeIfAbsent(path.root() ? "" : path.item(), key -> new ArrayList<>()).add(item);
					models.forEach(model -> model.nodes().add(path, singletonList(item)));
					return "add " + item + " to " + path;
				}
				return "add to unloaded " + path;
			case 6:
				if (!path.root()) {
					nodes.getOrDefault(path.parent().root() ? "" : path.parent().item(), new ArrayList<>()).remove(path.item());
					models.forEach(model -> model.nodes().remove(singletonList(path)));
				}
				return "remove " + path;
			case 7:
				if (!path.root()) {
					String item = "n" + counter.incrementAndGet();
					List<String> siblings = nodes.get(path.parent().root() ? "" : path.parent().item());
					if (siblings != null && siblings.contains(path.item())) {
						siblings.set(siblings.indexOf(path.item()), item);
						nodes.put(item, nodes.getOrDefault(path.item(), new ArrayList<>()));
					}
					models.forEach(model -> model.nodes().replace(path, item));
					return "replace " + path + " with " + item;
				}
				return "replace root";
			case 8: {
				List<Integer> rows = new ArrayList<>();
				for (int j = 0; j < visible.size(); j++) {
					if (random.nextInt(4) == 0) {
						rows.add(j);
					}
				}
				models.forEach(model -> model.selection().indexes().set(rows));
				return "select rows " + rows;
			}
			case 9:
				if (!path.root()) {
					//via the TreeSelectionModel
					if (random.nextBoolean()) {
						common.selection().paths().set(singletonList(path));
						swing.selection().setSelectionPath(swing.treePath(path));
					}
					else {
						common.selection().paths().add(path);
						swing.selection().addSelectionPath(swing.treePath(path));
					}
				}
				return "select path " + path;
			case 10: {
				List<NodePath<String>> expanded = new ArrayList<>(common.expansion().get());
				Collections.shuffle(expanded, random);
				List<NodePath<String>> toExpand = expanded.subList(0, expanded.size() / 2);
				models.forEach(model -> model.expansion().set(toExpand));
				return "set expansion " + toExpand;
			}
			case 11:
				if (!path.root()) {
					models.forEach(model -> model.nodes().replace(path, new String(path.item())));
				}
				return "replace equal " + path;
			case 12:
				models.forEach(model -> model.nodes().refresh(path));
				return "refresh " + path;
			default:
				common.selection().clear();
				swing.selection().clearSelection();
				return "clear selection";
		}
	}

	private static List<String> randomChildren(Random random, AtomicInteger counter) {
		List<String> children = new ArrayList<>();
		int count = random.nextInt(4);
		for (int i = 0; i < count; i++) {
			children.add("n" + counter.incrementAndGet());
		}

		return children;
	}

	/**
	 * @return new String instances, equal to the given ones, as a query returns fresh instances
	 */
	private static List<String> fresh(Collection<String> items) {
		return items.stream()
						.map(String::new)
						.collect(toList());
	}

	private SwingFilterTreeModel<String> model() {
		SwingFilterTreeModel<String> model = SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(path -> fetch(path.item()))
						.build();
		model.nodes().loader().async().set(false);

		return model;
	}

	/**
	 * @return fresh instances, equal by {@code equals()}, as a query returns
	 */
	private Collection<String> fetch(String parent) {
		return data.getOrDefault(parent, emptyList()).stream()
						.map(String::new)
						.collect(toList());
	}

	private void assertEvents(String... expected) {
		assertEquals(asList(expected), events);
		events.clear();
	}

	/**
	 * @return a model loading asynchronously, its roots loaded
	 */
	private SwingFilterTreeModel<String> asyncModel(BlockingChildren children) throws Exception {
		AtomicReference<SwingFilterTreeModel<String>> reference = new AtomicReference<>();
		SwingUtilities.invokeAndWait(() -> reference.set(SwingFilterTreeModel.builder()
						.roots(() -> fetch(""))
						.children(children)
						.onLoadException(exception -> {})
						.build()));
		SwingFilterTreeModel<String> model = reference.get();
		SwingUtilities.invokeAndWait(model.nodes()::refresh);
		awaitIdle(model);

		return model;
	}

	/**
	 * Waits until no load is in progress, the results applied on the dispatch thread.
	 */
	private static void awaitIdle(SwingFilterTreeModel<String> model) throws Exception {
		AtomicBoolean active = new AtomicBoolean(true);
		long timeout = System.currentTimeMillis() + 10_000;
		while (active.get() && System.currentTimeMillis() < timeout) {
			SwingUtilities.invokeAndWait(() -> active.set(model.nodes().loader().active().is()));
			if (active.get()) {
				Thread.sleep(10);
			}
		}
		assertFalse(active.get(), "Loading did not finish");
	}

	/**
	 * A leaf when it has no children, as when called, blocking until released for an item, once, or failing for an item,
	 * recording whether it was called on the dispatch thread.
	 */
	private final class BlockingLeaf implements Predicate<NodePath<String>> {

		private final List<Boolean> dispatchThread = new CopyOnWriteArrayList<>();

		private volatile @Nullable String blocking;
		private volatile @Nullable String failing;
		private volatile CountDownLatch blocked = new CountDownLatch(1);
		private volatile CountDownLatch release = new CountDownLatch(1);

		@Override
		public boolean test(NodePath<String> path) {
			dispatchThread.add(SwingUtilities.isEventDispatchThread());
			if (path.item().equals(failing)) {
				failing = null;
				throw new IllegalStateException("Failed for " + path);
			}
			boolean leaf = !data.containsKey(path.item());
			if (path.item().equals(blocking)) {
				blocking = null;
				blocked.countDown();
				try {
					release.await(10, SECONDS);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			}

			return leaf;
		}

		private void block(String item) {
			blocked = new CountDownLatch(1);
			release = new CountDownLatch(1);
			blocking = item;
		}

		private void fail(String item) {
			failing = item;
		}

		private void awaitBlocked() throws InterruptedException {
			assertTrue(blocked.await(10, SECONDS));
		}

		private void release() {
			release.countDown();
		}
	}

	/**
	 * Loads the children of an item, blocking until released, once, and failing then when told to.
	 */
	private final class BlockingChildren implements Function<NodePath<String>, Collection<String>> {

		private volatile @Nullable String blocking;
		private volatile CountDownLatch blocked = new CountDownLatch(1);
		private volatile CountDownLatch release = new CountDownLatch(1);
		private volatile boolean fail = false;

		@Override
		public Collection<String> apply(NodePath<String> path) {
			if (path.item().equals(blocking)) {
				blocking = null;
				blocked.countDown();
				try {
					release.await(10, SECONDS);
				}
				catch (InterruptedException e) {
					Thread.currentThread().interrupt();
				}
				if (fail) {
					throw new IllegalStateException("Failed to load " + path);
				}
			}

			return fetch(path.item());
		}

		private void block(String item) {
			blocked = new CountDownLatch(1);
			release = new CountDownLatch(1);
			blocking = item;
		}

		private void awaitBlocked() throws InterruptedException {
			assertTrue(blocked.await(10, SECONDS));
		}

		private void release() {
			release.countDown();
		}
	}

	private static NodePath<String> path(String... items) {
		return nodePath(asList(items));
	}

	private final class RecordingListener implements TreeModelListener {

		private final String name;

		private RecordingListener(String name) {
			this.name = name;
		}

		@Override
		public void treeNodesChanged(TreeModelEvent e) {
			record("changed", e);
		}

		@Override
		public void treeNodesInserted(TreeModelEvent e) {
			record("inserted", e);
		}

		@Override
		public void treeNodesRemoved(TreeModelEvent e) {
			record("removed", e);
		}

		@Override
		public void treeStructureChanged(TreeModelEvent e) {
			events.add(name + " structureChanged [" + e.getTreePath().getLastPathComponent() + "]");
		}

		private void record(String type, TreeModelEvent e) {
			events.add(name + " " + type + " [" + e.getTreePath().getLastPathComponent() + "] "
							+ Arrays.toString(e.getChildIndices()) + " " + Arrays.toString(e.getChildren()));
		}
	}
}
