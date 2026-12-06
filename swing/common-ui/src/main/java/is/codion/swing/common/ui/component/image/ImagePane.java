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
 * Copyright (c) Slav Boleslawski.
 */
package is.codion.swing.common.ui.component.image;

import is.codion.common.model.worker.ProgressWorker;
import is.codion.common.model.worker.ProgressWorker.ResultTaskHandler;
import is.codion.common.reactive.observer.Observer;
import is.codion.common.reactive.signal.Signal;
import is.codion.common.reactive.state.ObservableState;
import is.codion.common.reactive.state.State;
import is.codion.common.reactive.value.AbstractValue;
import is.codion.common.reactive.value.Value;
import is.codion.common.reactive.value.Value.Validator;
import is.codion.common.utilities.dispatch.Dispatcher;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.swing.common.ui.component.builder.AbstractComponentValueBuilder;
import is.codion.swing.common.ui.component.builder.ComponentValueBuilder;
import is.codion.swing.common.ui.component.value.AbstractComponentValue;
import is.codion.swing.common.ui.component.value.ComponentValue;

import org.jspecify.annotations.Nullable;

import javax.imageio.ImageIO;
import javax.swing.CellRendererPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionListener;
import java.awt.event.MouseWheelEvent;
import java.awt.event.MouseWheelListener;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.awt.image.WritableRaster;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.enumValue;
import static java.nio.file.Files.readAllBytes;
import static java.util.Arrays.asList;
import static java.util.Arrays.copyOf;
import static java.util.Collections.emptyList;
import static java.util.Objects.requireNonNull;
import static javax.swing.SwingUtilities.isLeftMouseButton;

/**
 * {@code ImagePane} is a lightweight container displaying an image that can be zoomed in and out
 * and panned with ease and simplicity, using adaptive rendering for high quality display and satisfactory performance.
 * <p>
 * All configuration is done via an Observable/Value-based API, allowing reactive UI updates.
 * <b>Image</b>
 * <p>An image is loaded via the builder or controlled via the {@link #image()} Value:</p>
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "image":
 * ImagePane pane = ImagePane.builder() // @start region=image
 *         .image(bufferedImage)
 *         .build();
 *
 * // Or change the image reactively
 * pane.image().set(newImage); // @end}
 * When an image is set, it is initially painted centered in the component at the largest possible size,
 * fully visible, with its aspect ratio preserved. This is defined as 100% of the image size and
 * its corresponding zoom level is 1.0.
 * <b>Zooming</b>
 * Zooming can be controlled interactively using either the mouse scroll wheel (default) or mouse buttons,
 * or programmatically via the {@link #zoom()} Value. To change the zoom device:
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "zoomDevice":
 * ImagePane pane = ImagePane.builder() // @start region=zoomDevice
 *         .zoomDevice(ZoomDevice.MOUSE_BUTTON)
 *         .build();
 *
 * // Or change reactively
 * pane.zoomDevice().set(ZoomDevice.NONE); // @end}
 * When using {@code ZoomDevice.MOUSE_BUTTON}, the left mouse button zooms in and the right button zooms out.
 * Each step zooms by one increment (default 20%), zooming in multiplying the zoom level by 1 + increment and
 * zooming out dividing it, so zooming in and back out returns to the same level. The zoom increment can be controlled:
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "zoomIncrement":
 * // @start region=zoomIncrement
 * pane.zoomIncrement().set(0.3); // 30% increment // @end}
 * For programmatic zoom control, set the zoom device to {@code ZoomDevice.NONE} and use the {@link #zoom()} Value:
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "zoom":
 * // @start region=zoom
 * pane.zoom().set(2.0); // Zoom to 200% // @end}
 * The zoom level, like the coordinate translation, is available once an image is set and the pane has a size,
 * it need not have been painted.
 * Mouse wheel zooming is always around the point the mouse pointer is currently at, ensuring that
 * the area being zoomed into remains visible. Programmatic zooming via {@code zoom().set()} zooms
 * around the center of the pane.
 * <p>
 * There are no lower or upper zoom level limits.
 * <b>Auto-Resize</b>
 * When auto-resize is enabled, the image automatically re-fits to the pane whenever the pane is resized:
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "autoResize":
 * ImagePane pane = ImagePane.builder() // @start region=autoResize
 *         .autoResize(true)
 *         .build();
 *
 * // Or toggle reactively
 * pane.autoResize().set(true); // @end}
 * When auto-resize is enabled, the image will reset to fit the pane dimensions on every resize event,
 * regardless of the current zoom level. This is useful for responsive layouts where you want the image
 * to always fill the available space.
 * <b>Navigation</b>
 * {@code ImagePane} does not use scroll bars for navigation, but can optionally display a navigation image
 * in the upper left corner. The navigation image is a small replica of the main image. Clicking on any point
 * of the navigation image displays that part of the image in the pane, centered. The navigation image can
 * be enabled/disabled via the {@link #navigable()} State:
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "navigable":
 * ImagePane pane = ImagePane.builder() // @start region=navigable
 *         .navigable(true)
 *         .build();
 *
 * // Or toggle reactively
 * pane.navigable().set(false); // @end}
 * The image can be dragged with the left mouse button when {@link #movable()} is enabled (default):
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "movable":
 * // @start region=movable
 * pane.movable().set(false); // Disable dragging // @end}
 * For programmatic navigation, use {@link #center()}.
 * <b>Orientation</b>
 * Where enabled, an image set as bytes, a JPEG's, is displayed turned as its EXIF orientation says, as a camera records
 * a photo taken with the camera turned, which {@link ImageIO} ignores. For display only: the bytes, the component value,
 * are left as they are, while {@link #image()} and the image coordinates are those of the image as displayed. An image
 * set as a {@link BufferedImage} is displayed as it is. See {@link Builder#orient(boolean)} and {@link #ORIENT}.
 * <b>Decoding</b>
 * Image bytes set on the event dispatch thread are decoded in the background, a phone's photo taking the better part
 * of a second. The {@code byte[]} {@link ComponentValue} always sets them there, whichever thread it is set from, so
 * bytes set via an editor bound to an image column, or via the builder, are decoded in the background. The bytes are
 * the component value at once, while the image is cleared until decoded, the latest bytes winning. So code needing the
 * image does not belong after the bytes are set, where there is no image yet to zoom or translate coordinates on, but in
 * a callback, see {@link ImageValue#set(byte[], Consumer)}, or a listener on {@link #image()}. See also
 * {@link ImageValue#set(byte[])}, {@link #async()}, {@link #decoding()} and {@link #exception()}. Loading the bytes, from a database or over the network, remains the application's to do in
 * the background.
 * <b>Cell Renderers</b>
 * An {@link ImagePane} is made for viewing an image, zooming and panning, and makes a heavy cell renderer: each cell
 * painted copies its bytes and decodes them whole, the image then drawn scaled down without smoothing. For displaying
 * images in table, list or tree cells use {@link ImageView}, an {@link ImagePane} only where its features are what the
 * cells need, with the cost in mind. A pane used as a cell renderer, its parent a {@link CellRendererPane}, decodes the
 * bytes on the calling thread, a renderer being painted only right after its bytes are set.
 * <b>Coordinate Conversion</b>
 * The pane provides coordinate translation between pane and image coordinate spaces via {@link #coordinates()}.
 * Use this for overlay drawing or when working with mouse events on the image.
 * <b>Rendering</b>
 * {@code ImagePane} uses Nearest Neighbor interpolation for image rendering (default in Java).
 * When the scaled image becomes larger than the original image, Bilinear interpolation is applied,
 * but only to the part of the image displayed in the pane.
 * <b>Custom Overlays</b>
 * The pane supports custom overlay painting for drawing annotations, grids, highlights, or any custom
 * graphics on top of the image. See {@link Builder#overlay(BiConsumer)} for details.
 * <p>
 * The {@link #origin()} Value provides access to the current image origin (top-left corner position in pane coordinates),
 * which can be used to programmatically position the image to make specific regions visible:
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "origin":
 * // Move image to show a specific region // @start region=origin
 * pane.origin().set(new Point(-200, -100));
 *
 * // React to origin changes
 * pane.origin().addConsumer(origin ->
 *         System.out.println("Image origin: " + origin)); // @end}
 * <b>Example Usage</b>
 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "usage":
 * BufferedImage image = ImageIO.read(new File("photo.jpg")); // @start region=usage
 *
 * ImagePane pane = ImagePane.builder()
 *         .image(image)
 *         .zoomDevice(ZoomDevice.MOUSE_WHEEL)
 *         .autoResize(true)
 *         .navigable(true)
 *         .movable(true)
 *         .build();
 *
 * // Coordinate translation
 * Point2D.Double imagePoint = pane.coordinates().toImage(mouseEvent.getPoint());
 *
 * // Center image on a specific point
 * pane.center().onImage(new Point2D.Double(500, 300));
 *
 * // Programmatic zoom
 * pane.zoom().set(1.5);
 *
 * // React to zoom changes
 * pane.zoom().addConsumer(zoom ->
 *         System.out.println("Zoom level: " + zoom)); // @end}
 * <p>
 * Originally based on <a href="http://today.java.net/pub/a/today/2007/03/27/navigable-image-pane.html">http://today.java.net/pub/a/today/2007/03/27/navigable-image-pane.html</a>
 * Included with express permission from the author, 2019.
 * @author Slav Boleslawski
 * @author Björn Darri Sigurðsson
 */
public final class ImagePane extends JPanel {

	/**
	 * Specifies the default {@link ZoomDevice} for {@link ImagePane}s.
	 * <ul>
	 * <li>Value type: {@link ZoomDevice}
	 * <li>Default value: {@link ZoomDevice#NONE}
	 * </ul>
	 */
	public static final PropertyValue<ZoomDevice> ZOOM_DEVICE = enumValue(ImagePane.class.getName() + ".zoomDevice", ZoomDevice.class, ZoomDevice.NONE);

	/**
	 * Specifies the default {@link NavigationCorner} for {@link ImagePane}s.
	 * <ul>
	 * <li>Value type: {@link NavigationCorner}
	 * <li>Default value: {@link NavigationCorner#UPPER_LEFT}
	 * </ul>
	 */
	public static final PropertyValue<NavigationCorner> NAVIGATION_CORNER = enumValue(ImagePane.class.getName() + ".navigationCorner",
					NavigationCorner.class, NavigationCorner.UPPER_LEFT);

	/**
	 * Specifies the default auto-resize behaviour for {@link ImagePane}s.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 */
	public static final PropertyValue<Boolean> AUTO_RESIZE = booleanValue(ImagePane.class.getName() + ".autoResize", false);

	/**
	 * Specifies whether {@link ImagePane}s display an image set as bytes turned as its EXIF orientation says by default.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: false
	 * </ul>
	 * @see Builder#orient(boolean)
	 */
	public static final PropertyValue<Boolean> ORIENT = booleanValue(ImagePane.class.getName() + ".orient", false);

	/**
	 * Specifies whether {@link ImagePane}s decode image bytes set on the event dispatch thread in the background by default.
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 * @see #async()
	 */
	public static final PropertyValue<Boolean> ASYNC = booleanValue(ImagePane.class.getName() + ".async", true);

	private static final byte[] EMPTY_BYTES = new byte[0];

	private static final double SCREEN_NAV_IMAGE_FACTOR = 0.15; // 15% of pane's width
	private static final int NAV_IMAGE_HEADROOM = 2; // navigation image created at twice its displayed size
	private static final int NAV_IMAGE_MINIMUM_SIZE = 20; // pixels, the navigation image can not be zoomed out any smaller
	private static final double HIGH_QUALITY_RENDERING_SCALE_THRESHOLD = 1;
	private static final double DEFAULT_ZOOM_INCREMENT = 0.2;
	private static final Object INTERPOLATION_TYPE = RenderingHints.VALUE_INTERPOLATION_BILINEAR;
	private static final Validator<BufferedImage> IMAGE_VALIDATOR = new ImageValidator();
	private static final Validator<Double> NON_NEGATIVE = value -> {
		if (value < 0) {
			throw new IllegalArgumentException("Value must not be negative");
		}
	};

	private final List<BiConsumer<Graphics2D, ImagePane>> overlays;
	private final boolean orient;
	private final State async;
	private final State decoding = State.state();
	private final Signal<Exception> exceptionSignal = Signal.signal();
	private final Consumer<Exception> onException;
	private final DefaultImageValue image;
	private final Value<ZoomDevice> zoomDevice;
	private final State autoResize;
	private final State movable;
	private final State navigable;
	private final NavigationCorner navigationCorner;
	private final Value<Double> zoomIncrement = Value.builder()
					.nonNull(DEFAULT_ZOOM_INCREMENT)
					.validator(NON_NEGATIVE)
					.build();
	private final ImageOriginValue origin;
	private final ZoomValue zoom;
	private final CoordinateTranslator coordinates = new CoordinateTranslator();
	private final CenterImage centerImage = new CenterImage();

	private @Nullable BufferedImage navigationImage;
	private int navigationImageWidth;
	private int navigationImageHeight;
	private double initialScale = 0;
	private double scale = 0;
	private double navigationScale = 0;
	private Dimension previousPaneSize = getSize();

	private ImagePane(DefaultBuilder builder) {
		addComponentListener(new ImageComponentAdapter());
		addMouseListener(new ImageMouseAdapter());
		addMouseMotionListener(new ImageMouseMotionListener());
		overlays = builder.overlays.isEmpty() ? emptyList() : new ArrayList<>(builder.overlays);
		orient = builder.orient;
		async = State.state(builder.async);
		onException = builder.onException;
		image = new DefaultImageValue(builder.image);
		zoomDevice = new ZoomDeviceValue(builder.zoomDevice);
		autoResize = State.state(builder.autoResize);
		movable = State.state(builder.movable);
		navigable = State.state(builder.navigable);
		navigable.addListener(this::repaint);
		navigationCorner = builder.navigationCorner;
		origin = new ImageOriginValue();
		zoom = new ZoomValue();
		image.addListener(() -> zoom.notifyIfChanged(image.previousZoom));
	}

	/**
	 * Note that setting the image via this value without specifying the format does not populate the associated
	 * byte[] {@link ComponentValue}, for that to happen you must use {@link ImageValue#set(BufferedImage, String)}
	 * @return the {@link ImageValue} controlling the image
	 */
	public ImageValue image() {
		return image;
	}

	/**
	 * <p>Controls whether image bytes set on the event dispatch thread are decoded in the background, see
	 * {@link ImageValue#set(byte[])}, the {@code byte[]} {@link ComponentValue} always setting them there. Elsewhere they
	 * are decoded on the calling thread, as they are when this is disabled, or the pane is used as a cell renderer.
	 * <p>Disable it where code following a bytes set needs the image at once, rather than listening to {@link #image()}
	 * or {@link #decoding()}.
	 * @return the {@link State} controlling whether image bytes are decoded asynchronously
	 * @see #ASYNC
	 */
	public State async() {
		return async;
	}

	/**
	 * <p>Active from the moment image bytes are set until their image is set, or their decode fails, staying active
	 * across a burst of them rather than flickering, as when arrowing through rows bound to an image column.
	 * <p>Changes are notified on the event dispatch thread when decoding asynchronously, otherwise on the calling thread.
	 * @return an observable indicating that image bytes are being decoded
	 */
	public ObservableState decoding() {
		return decoding.observable();
	}

	/**
	 * Notified on the event dispatch thread when decoding asynchronously, otherwise on the calling thread, before the
	 * exception handler is called, see {@link Builder#onException(Consumer)}.
	 * @return an observer notified with an exception thrown decoding image bytes
	 */
	public Observer<Exception> exception() {
		return exceptionSignal.observer();
	}

	/**
	 * @return the {@link Value} controlling the active {@link ZoomDevice}
	 */
	public Value<ZoomDevice> zoomDevice() {
		return zoomDevice;
	}

	/**
	 * Returns the {@link State} controlling whether the image automatically re-fits to the pane on resize.
	 * When enabled, the image will reset to fit the pane dimensions whenever the pane is resized,
	 * regardless of the current zoom level.
	 * @return the {@link State} controlling the auto-resize behavior
	 */
	public State autoResize() {
		return autoResize;
	}

	/**
	 * @return the {@link State} controlling whether the image is movable within the pane
	 */
	public State movable() {
		return movable;
	}

	/**
	 * @return the {@link State} controlling whether the image is navigable via a navigation image
	 */
	public State navigable() {
		return navigable;
	}

	/**
	 * Returns the {@link Value} controlling the zoom increment, a non-negative number, zooming in
	 * multiplying the zoom level by 1 + increment and zooming out dividing it.
	 * @return the {@link Value} controlling the zoom increment
	 */
	public Value<Double> zoomIncrement() {
		return zoomIncrement;
	}

	/**
	 * Returns the {@link Value} controlling the zoom level, 1.0 being the image fitted to the pane.
	 * The zoom level must be positive, setting it to null sets it to 1.0.
	 * The zoom level is 0 while no image is set or the pane has no size, and setting it then
	 * throws {@link IllegalStateException}.
	 * @return the {@link Value} controlling the current zoom level
	 */
	public Value<Double> zoom() {
		return zoom;
	}

	/**
	 * Returns the {@link Value} controlling the image origin (the position of the image's top-left corner
	 * in pane coordinates). This can be used to programmatically position the image within the pane.
	 * <p>
	 * The origin is typically negative when the image is zoomed in and larger than the pane,
	 * representing how much of the image is scrolled off the top-left edge of the pane.
	 * <b>Example Usage</b>
	 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "originUsage":
	 * // Center image coordinates (500, 300) in the pane, as center().onImage() does // @start region=originUsage
	 * Point2D.Double panePoint = pane.coordinates().toPane(new Point2D.Double(500, 300));
	 * Point origin = pane.origin().getOrThrow();
	 * pane.origin().set(new Point(
	 *         origin.x + pane.getWidth() / 2 - (int) panePoint.x,
	 *         origin.y + pane.getHeight() / 2 - (int) panePoint.y));
	 *
	 * // React to origin changes (e.g., when user drags the image)
	 * pane.origin().addConsumer(this::updateVisibleRegionIndicator); // @end}
	 * @return the {@link Value} controlling the image origin in pane coordinates
	 */
	public Value<Point> origin() {
		return origin;
	}

	/**
	 * @return the current scale, 0 while no image is set or the pane has no size
	 */
	public double scale() {
		return viewInitialized() ? scale : 0;
	}

	/**
	 * Resets the view so the image is centered and fits the pane
	 */
	public void reset() {
		double previousZoom = zoomLevel();
		scale = 0.0;
		repaint();
		zoom.notifyIfChanged(previousZoom);
	}

	/**
	 * @return the coordinate translator
	 */
	public CoordinateTranslator coordinates() {
		return coordinates;
	}

	/**
	 * @return image centerer
	 */
	public CenterImage center() {
		return centerImage;
	}

	/**
	 * @return a new {@link Builder} instance
	 */
	public static Builder builder() {
		return new DefaultBuilder();
	}

	/**
	 * <p>Controls the image displayed in an {@link ImagePane}.
	 * <p>Image bytes set on the event dispatch thread, where the pane's {@code byte[]} {@link ComponentValue} always sets
	 * them, are decoded in the background, unless {@link ImagePane#async()} is disabled, this value holding null until
	 * their image is set, see {@link #set(byte[])}.
	 */
	public interface ImageValue extends Value<BufferedImage> {

		/**
		 * <p>Sets the image bytes, the pane's {@code byte[]} {@link ComponentValue}, displayed turned as their EXIF
		 * orientation says where enabled, see {@link ImagePane.Builder#orient(boolean)}.
		 * <p>Set on the event dispatch thread, the bytes are decoded in the background, unless {@link ImagePane#async()}
		 * is disabled. The bytes are then the component value at once, while this value is cleared, null until the image
		 * is decoded, and notifies on the event dispatch thread when it is set. So code following this call, zooming or
		 * translating coordinates, finds no image: it belongs in a callback, see {@link #set(byte[], Consumer)}, or a
		 * listener on this value. Bytes set while a decode is under way supersede it, as does an image set directly, the
		 * latest winning, a superseded decode aborted and its image discarded.
		 * <p>Set elsewhere, with {@link ImagePane#async()} disabled, or on a pane used as a cell renderer, its parent a
		 * {@link javax.swing.CellRendererPane}, the bytes are decoded on the calling thread. The
		 * pane's {@code byte[]} {@link ComponentValue} sets them on the event dispatch thread, whichever thread it is set
		 * from, so they are decoded in the background whenever set via the component value, or the builder.
		 * <p>Null or empty bytes clear the image, one set directly included. Bytes no image reader can read result in no
		 * image. An exception decoding them clears the image and is
		 * passed to the exception handler, see {@link ImagePane.Builder#onException(Consumer)}, which by default rethrows
		 * it, from this method when decoding on the calling thread.
		 * @param imageBytes the image bytes
		 */
		void set(byte @Nullable [] imageBytes);

		/**
		 * <p>Sets the image bytes, see {@link #set(byte[])}, calling {@code onImage} with their image once it is set: on
		 * the event dispatch thread when decoded in the background, before this method returns when decoded on the calling
		 * thread, so code acting on the image works the same either way. Called once this value and
		 * {@link ImagePane#decoding()} have notified. Where the bytes equal those already set, it is called with their
		 * image, once set, there being nothing to decode again.
		 * <p>Not called where no image results, from empty bytes or bytes no image reader can read, where decoding fails,
		 * the exception handler's to handle, or where superseded before their image is set, by other bytes or an image set
		 * directly.
		 * @param imageBytes the image bytes
		 * @param onImage called with the image once it is set
		 */
		void set(byte @Nullable [] imageBytes, Consumer<BufferedImage> onImage);

		/**
		 * Reads the image bytes from the given file, on the calling thread, and sets them, see {@link #set(byte[])}.
		 * A file on a slow share is best read in the background, its bytes then set on the event dispatch thread.
		 * @param imagePath the path from which to load the image
		 * @throws IOException in case reading the file failed
		 */
		void set(String imagePath) throws IOException;

		/**
		 * Reads the image bytes from the given file, on the calling thread, and sets them, see
		 * {@link #set(byte[], Consumer)}.
		 * @param imagePath the path from which to load the image
		 * @param onImage called with the image once it is set
		 * @throws IOException in case reading the file failed
		 */
		void set(String imagePath, Consumer<BufferedImage> onImage) throws IOException;

		/**
		 * @param image the image
		 * @param format the format
		 * @throws IOException in case of an exception
		 * @throws IllegalArgumentException in case no writer was found for the given format
		 */
		void set(BufferedImage image, String format) throws IOException;
	}

	/**
	 * Builds an {@link ImagePane}
	 */
	public interface Builder extends ComponentValueBuilder<ImagePane, byte[], Builder> {

		/**
		 * Clears any image set via {@link #image(BufferedImage)}.
		 * @param imagePath the path to the image to initially display
		 * @return this builder
		 * @throws UncheckedIOException in case the image can't be read
		 */
		Builder image(String imagePath);

		/**
		 * Clears any value set via {@link #value(Object)}.
		 * @param image the image to initially display
		 * @return this builder
		 */
		Builder image(BufferedImage image);


		/**
		 * Clears any image set via {@link #image(BufferedImage)}.
		 * @param image the image to initially display
		 * @param format the format name
		 * @return this builder
		 * @throws IllegalArgumentException in case no image writer was found for the given format
		 * @throws UncheckedIOException in case the image can't be read
		 */
		Builder image(BufferedImage image, String format);

		/**
		 * Sets the overlay painter that will be called after the image is painted but before the navigation image.
		 * This allows custom graphics to be drawn on top of the image, such as annotations, grids, highlights,
		 * or selection markers.
		 * <p>
		 * The overlay painter receives the Graphics2D context for drawing and the ImagePane for accessing
		 * coordinate conversion methods and pane state.
		 * <b>Example - Drawing Grid Lines</b>
		 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "gridOverlay":
		 * ImagePane imagePane = ImagePane.builder() // @start region=gridOverlay
		 *         .image(image)
		 *         .overlay((g2d, pane) -> {
		 *           g2d.setColor(new Color(255, 255, 255, 100));
		 *           // Draw grid lines every 100 image pixels
		 *           for (int x = 0; x < image.getWidth(); x += 100) {
		 *             Point2D.Double top = pane.coordinates().toPane(new Point2D.Double(x, 0));
		 *             Point2D.Double bottom = pane.coordinates().toPane(
		 *                     new Point2D.Double(x, image.getHeight()));
		 *             g2d.drawLine((int) top.x, (int) top.y, (int) bottom.x, (int) bottom.y);
		 *           }
		 *         })
		 *         .build(); // @end}
		 * <b>Example - Highlighting Regions</b>
		 * {@snippet class = "is.codion.manual.javadoc.ImagePaneSnippets" region = "regionOverlay":
		 * List<Rectangle> taggedRegions = taggedRegions(); // @start region=regionOverlay
		 *
		 * ImagePane imagePane = ImagePane.builder()
		 *         .image(image)
		 *         .overlay((g2d, pane) -> {
		 *           g2d.setColor(new Color(255, 0, 0, 128));
		 *           for (Rectangle region : taggedRegions) {
		 *             // Convert image coordinates to pane coordinates
		 *             Point2D.Double topLeft = pane.coordinates().toPane(
		 *                     new Point2D.Double(region.x, region.y));
		 *             Point2D.Double bottomRight = pane.coordinates().toPane(
		 *                     new Point2D.Double(region.x + region.width, region.y + region.height));
		 *
		 *             int width = (int) (bottomRight.x - topLeft.x);
		 *             int height = (int) (bottomRight.y - topLeft.y);
		 *             g2d.fillRect((int) topLeft.x, (int) topLeft.y, width, height);
		 *           }
		 *         })
		 *         .build(); // @end}
		 * The overlay is redrawn automatically whenever the pane repaints (e.g., when zooming, panning, or resizing).
		 * @param overlay the overlay painter, receives Graphics2D for drawing and ImagePane for coordinate conversion
		 * @return this builder
		 */
		Builder overlay(BiConsumer<Graphics2D, ImagePane> overlay);

		/**
		 * @param zoomDevice the initial zoom device
		 * @return this builder
		 * @see #ZOOM_DEVICE
		 */
		Builder zoomDevice(ZoomDevice zoomDevice);

		/**
		 * Sets whether the image should automatically re-fit to the pane when the pane is resized.
		 * When enabled, the image resets to fit the pane dimensions on every resize event,
		 * regardless of the current zoom level.
		 * @param autoResize true to enable auto-resize
		 * @return this builder
		 * @see #AUTO_RESIZE
		 */
		Builder autoResize(boolean autoResize);

		/**
		 * Default false
		 * @param navigable true if the image should be navigable with a navigation image
		 * @return this builder
		 */
		Builder navigable(boolean navigable);

		/**
		 * @param navigationCorner the location of the navigation image
		 * @return this builder
		 * @see #NAVIGATION_CORNER
		 */
		Builder navigationCorner(NavigationCorner navigationCorner);

		/**
		 * Default false
		 * @param movable true if the image should be movable within the pane
		 * @return this builder
		 */
		Builder movable(boolean movable);

		/**
		 * Whether an image set as bytes, a JPEG's, is displayed turned as its EXIF orientation says, as a camera records a
		 * photo taken with the camera turned, which {@link ImageIO} ignores. For display only: the bytes, the component
		 * value, are left as they are. An image set as a {@link BufferedImage} is displayed as it is.
		 * @param orient true if an image set as bytes should be displayed as its EXIF orientation says
		 * @return this builder
		 * @see #ORIENT
		 */
		Builder orient(boolean orient);

		/**
		 * @param async true if image bytes set on the event dispatch thread should be decoded in the background
		 * @return this builder
		 * @see ImagePane#async()
		 * @see #ASYNC
		 */
		Builder async(boolean async);

		/**
		 * Sets the handler for an exception thrown decoding image bytes, called on the event dispatch thread when decoding
		 * in the background, otherwise on the calling thread, after {@link ImagePane#exception()} is notified. By default
		 * the exception is rethrown, an {@link IOException} wrapped in an {@link UncheckedIOException}, reaching the
		 * event dispatch thread's exception handler when decoding in the background.
		 * @param onException the exception handler
		 * @return this builder
		 */
		Builder onException(Consumer<Exception> onException);

		/**
		 * Default true.
		 * <p>If false, the component value returns an empty byte array instead of null, when no image is present.
		 * @param nullable if true null is used to indicate no image, if false an empty byte array is used
		 * @return this builder
		 * @see #buildValue()
		 */
		Builder nullable(boolean nullable);
	}

	/**
	 * Provides coordinate translations.
	 */
	public final class CoordinateTranslator {

		private CoordinateTranslator() {}

		/**
		 * Converts this pane's point into the original image coordinates
		 * @param paneCoordinate the pane coordinates
		 * @return the image coordinates
		 * @throws IllegalStateException in case no image is set or the pane has no size
		 */
		public Point2D.Double toImage(Point paneCoordinate) {
			requireNonNull(paneCoordinate);
			requireViewInitialized();
			return new Point2D.Double((paneCoordinate.x - origin.x) / scale, (paneCoordinate.y - origin.y) / scale);
		}

		/**
		 * Converts the original image point into this pane's coordinates
		 * @param imageCoordinate the image coordinates
		 * @return the pane coordinates
		 * @throws IllegalStateException in case no image is set or the pane has no size
		 */
		public Point2D.Double toPane(Point2D.Double imageCoordinate) {
			requireNonNull(imageCoordinate);
			requireViewInitialized();
			return new Point2D.Double((imageCoordinate.x * scale) + origin.x, (imageCoordinate.y * scale) + origin.y);
		}


		/**
		 * Tests whether a given pane coordinate in the pane falls within the image boundaries.
		 * @param paneCoordinate the point on the pane
		 * @return true if an image is set, the pane has a size and the given point is within the image
		 */
		public boolean withinImage(Point paneCoordinate) {
			requireNonNull(paneCoordinate);
			if (viewInitialized()) {
				BufferedImage bufferedImage = image.getOrThrow();
				Point2D.Double imagePoint = coordinates.toImage(paneCoordinate);
				double width = bufferedImage.getWidth();
				double height = bufferedImage.getHeight();

				return imagePoint.getX() >= 0 && imagePoint.getX() <= width && imagePoint.getY() >= 0 && imagePoint.getY() <= height;
			}

			return false;
		}

		private void requireViewInitialized() {
			if (!viewInitialized()) {
				throw new IllegalStateException(image.isNull() ? "No image is set" : "The pane has no size");
			}
		}
	}

	/**
	 * Centers the image
	 */
	public final class CenterImage {

		private CenterImage() {}

		/**
		 * Centers the image on the given image coordinate
		 * @param coordinate the image coordinate on which to center the image
		 * @throws IllegalStateException in case no image is set or the pane has no size
		 */
		public void onImage(Point2D.Double coordinate) {
			onPane(toPoint(coordinates.toPane(requireNonNull(coordinate))));
		}

		/**
		 * Centers the image on the given coordinate on the pane, if it is within the image boundaries.
		 * @param coordinate the pane coordinate on which to center the image
		 */
		public void onPane(Point coordinate) {
			requireNonNull(coordinate);
			if (coordinates.withinImage(coordinate)) {
				Point currentCenter = new Point(getWidth() / 2, getHeight() / 2);
				origin.x += (int) (currentCenter.getX() - coordinate.getX());
				origin.y += (int) (currentCenter.getY() - coordinate.getY());
				origin.notifyChanged();
			}
		}
	}

	/**
	 * Initializes the view unless it has been initialized since the image was set or the view reset,
	 * fitting the image to the pane, centered.
	 * @return true if the view is initialized, false if no image is set or the pane has no size
	 */
	private boolean viewInitialized() {
		if (image.isNull()) {
			return false;
		}
		if (Double.compare(scale, 0) == 0) {
			if (getWidth() == 0 || getHeight() == 0) {
				return false;
			}
			initializeParams();
		}

		return true;
	}

	private void initializeParams() {
		BufferedImage bufferedImage = image.getOrThrow();
		initialScale = ImageFit.scale(bufferedImage.getWidth(), bufferedImage.getHeight(), getWidth(), getHeight(), true);
		scale = initialScale;
		//An image is initially centered
		centerImage();
		navigationImage = null;
	}

	private void centerImage() {
		origin.x = (getWidth() - getScreenImageWidth()) / 2;
		origin.y = (getHeight() - getScreenImageHeight()) / 2;
		origin.notifyChanged();
	}

	/**
	 * The navigation image depends on the image and the pane size, it is created when first painted
	 * and discarded when either changes, or when the view is reset.
	 * @return the navigation image, null in case the pane size or the image proportions leave no room for one
	 */
	private @Nullable BufferedImage navigationImage() {
		if (navigationImage == null) {
			navigationImage = createNavigationImage();
		}

		return navigationImage;
	}

	private @Nullable BufferedImage createNavigationImage() {
		return createNavigationImage((int) (getWidth() * SCREEN_NAV_IMAGE_FACTOR));
	}

	/**
	 * @param displayWidth the width the navigation image is displayed at
	 * @return the navigation image, null in case the pane size or the image proportions leave no room for one
	 */
	private @Nullable BufferedImage createNavigationImage(int displayWidth) {
		BufferedImage bufferedImage = image.getOrThrow();
		//We keep the navigation image larger than displayed, although no larger than the pane,
		//to allow for zooming into it without recreating it
		navigationImageWidth = Math.max(displayWidth, Math.min(displayWidth * NAV_IMAGE_HEADROOM, getWidth()));
		navigationImageHeight = navigationImageWidth * bufferedImage.getHeight() / bufferedImage.getWidth();
		if (navigationImageWidth == 0 || navigationImageHeight == 0) {
			return null;
		}
		navigationScale = (double) displayWidth / navigationImageWidth;
		ColorModel colorModel = bufferedImage.getColorModel();
		WritableRaster raster = colorModel.createCompatibleWritableRaster(navigationImageWidth, navigationImageHeight);
		BufferedImage navImage = new BufferedImage(colorModel, raster, false, getProperties(bufferedImage));
		navImage.getGraphics().drawImage(bufferedImage, 0, 0, navigationImageWidth, navigationImageHeight, null);

		return navImage;
	}

	/**
	 * Tests whether a given point in the pane falls within the navigation image boundaries.
	 * @param panePoint the point in the pane
	 * @return true if the given point is within the navigation image
	 */
	private boolean isInNavigationImage(Point panePoint) {
		if (!navigable.is() || navigationImage == null) {
			return false;
		}
		Point navOrigin = navigationImageOrigin();
		int navWidth = getScreenNavImageWidth();
		int navHeight = getScreenNavImageHeight();

		return panePoint.x >= navOrigin.x && panePoint.x < navOrigin.x + navWidth &&
						panePoint.y >= navOrigin.y && panePoint.y < navOrigin.y + navHeight;
	}

	private Point navigationImageOrigin() {
		int navWidth = getScreenNavImageWidth();
		int navHeight = getScreenNavImageHeight();

		return switch (navigationCorner) {
			case UPPER_LEFT -> new Point(0, 0);
			case LOWER_LEFT -> new Point(0, getHeight() - navHeight);
			case UPPER_RIGHT -> new Point(getWidth() - navWidth, 0);
			case LOWER_RIGHT -> new Point(getWidth() - navWidth, getHeight() - navHeight);
		};
	}

	/**
	 * Tests whether the image is displayed in its entirety in a pane of the given size.
	 * @param paneSize the pane size
	 * @return true if the image is fully within the pane bounds
	 */
	private boolean isFullImageInPane(Dimension paneSize) {
		return origin.x >= 0 && (origin.x + getScreenImageWidth()) <= paneSize.width &&
						origin.y >= 0 && (origin.y + getScreenImageHeight()) <= paneSize.height;
	}

	/**
	 * High quality rendering kicks in when a scaled image is larger
	 * than the original image. In other words,
	 * when image decimation stops and interpolation starts.
	 * @return true if high quality rendering is enabled
	 */
	private boolean isHighQualityRendering() {
		return scale > HIGH_QUALITY_RENDERING_SCALE_THRESHOLD;
	}

	private void zoomImage(Point point, boolean zoomIn) {
		zoom.zoom(zoomed(zoom.getOrThrow(), zoomIn), point);
	}

	/**
	 * Zooms the navigation image, no larger than the pane and not out below the minimum size,
	 * recreating it in case it would otherwise be displayed larger than it is, and stretched.
	 * @param zoomIn true to zoom in, false to zoom out
	 */
	private void zoomNavigationImage(boolean zoomIn) {
		double zoomedScale = zoomed(navigationScale, zoomIn);
		int displayWidth = (int) (zoomedScale * navigationImageWidth);
		int displayHeight = (int) (zoomedScale * navigationImageHeight);
		boolean tooLarge = displayWidth > getWidth() || displayHeight > getHeight();
		boolean tooSmall = displayWidth < NAV_IMAGE_MINIMUM_SIZE || displayHeight < NAV_IMAGE_MINIMUM_SIZE;
		if (zoomIn ? !tooLarge : !tooSmall) {
			if (zoomedScale > 1) {
				navigationImage = createNavigationImage(displayWidth);
			}
			else {
				navigationScale = zoomedScale;
			}
			repaint();
		}
	}

	/**
	 * Zooming out divides by the factor zooming in multiplies by, so zooming in and back out returns to the same level.
	 */
	private double zoomed(double value, boolean zoomIn) {
		double factor = 1 + zoomIncrement.getOrThrow();

		return zoomIn ? value * factor : value / factor;
	}

	/**
	 * @return the zoom level without initializing the view, 0 if not initialized
	 */
	private double zoomLevel() {
		return Double.compare(scale, 0) == 0 ? 0 : scale / initialScale;
	}

	/**
	 * @return the bounds of the image area currently displayed in the pane (in image coordinates).
	 */
	private @Nullable Rectangle getImageClipBounds() {
		Point2D.Double startPoint = coordinates.toImage(new Point(0, 0));
		Point2D.Double endPoint = coordinates.toImage(new Point(getWidth() - 1, getHeight() - 1));
		int paneX1 = (int) Math.round(startPoint.getX());
		int paneY1 = (int) Math.round(startPoint.getY());
		int paneX2 = (int) Math.round(endPoint.getX());
		int paneY2 = (int) Math.round(endPoint.getY());
		BufferedImage bufferedImage = image.getOrThrow();
		//No intersection?
		if (paneX1 >= bufferedImage.getWidth() || paneX2 < 0 || paneY1 >= bufferedImage.getHeight() || paneY2 < 0) {
			return null;
		}

		int x1 = Math.max(paneX1, 0);
		int y1 = Math.max(paneY1, 0);
		int x2 = (paneX2 >= bufferedImage.getWidth()) ? bufferedImage.getWidth() - 1 : paneX2;
		int y2 = (paneY2 >= bufferedImage.getHeight()) ? bufferedImage.getHeight() - 1 : paneY2;

		return new Rectangle(x1, y1, x2 - x1 + 1, y2 - y1 + 1);
	}

	/**
	 * Paints the pane and its image at the current zoom level, location, and
	 * interpolation method dependent on the image scale.
	 * @param g the {@code Graphics} context for painting
	 */
	@Override
	protected void paintComponent(Graphics g) {
		super.paintComponent(g);
		if (renderer()) {
			// its first bytes set before it was added to the renderer pane, so decoding in the background
			image.decodeNow();
		}
		if (!viewInitialized()) {
			return;
		}

		paintImage(g);

		// Paint overlays last, but not over the navigation image and zoom area outline
		if (!overlays.isEmpty()) {
			overlays.forEach(overlay -> overlay.accept((Graphics2D) g, this));
		}
		if (navigable.is()) {
			paintNavigationImage(g);
		}
	}

	// A cell renderer is painted only right after its bytes are set, never again to show an image decoded later
	private boolean renderer() {
		return getParent() instanceof CellRendererPane;
	}

	private void paintImage(Graphics g) {
		BufferedImage bufferedImage = image.getOrThrow();
		if (isHighQualityRendering()) {
			Rectangle rect = getImageClipBounds();
			if (rect == null || rect.width == 0 || rect.height == 0) { // no part of image is displayed in the pane
				return;
			}
			BufferedImage subimage = bufferedImage.getSubimage(rect.x, rect.y, rect.width, rect.height);
			Graphics2D g2 = (Graphics2D) g;
			g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, INTERPOLATION_TYPE);
			g2.drawImage(subimage, Math.max(0, origin.x), Math.max(0, origin.y),
							Math.min((int) (subimage.getWidth() * scale), getWidth()),
							Math.min((int) (subimage.getHeight() * scale), getHeight()), null);
		}
		else {
			g.drawImage(bufferedImage, origin.x, origin.y, getScreenImageWidth(), getScreenImageHeight(), null);
		}
	}

	private void paintNavigationImage(Graphics g) {
		BufferedImage navImage = navigationImage();
		if (navImage != null) {
			Point navOrigin = navigationImageOrigin();
			g.drawImage(navImage, navOrigin.x, navOrigin.y, getScreenNavImageWidth(), getScreenNavImageHeight(), null);
			drawZoomAreaOutline(g, navOrigin);
		}
	}

	/**
	 * Paints a white outline over the navigation image indicating
	 * the area of the image currently displayed in the pane.
	 * @param graphics the graphics
	 * @param navOrigin the navigation image origin
	 */
	private void drawZoomAreaOutline(Graphics graphics, Point navOrigin) {
		int screenImageWidth = getScreenImageWidth();
		int screenImageHeight = getScreenImageHeight();
		if (isFullImageInPane(getSize()) || screenImageHeight == 0 || screenImageWidth == 0) {
			return;
		}

		int x = navOrigin.x + (-origin.x * getScreenNavImageWidth() / screenImageWidth);
		int y = navOrigin.y + (-origin.y * getScreenNavImageHeight() / screenImageHeight);
		int width = getWidth() * getScreenNavImageWidth() / screenImageWidth;
		int height = getHeight() * getScreenNavImageHeight() / screenImageHeight;
		graphics.setColor(Color.white);
		graphics.drawRect(x, y, width, height);
	}

	private int getScreenImageWidth() {
		return (int) (scale * image.getOrThrow().getWidth());
	}

	private int getScreenImageHeight() {
		return (int) (scale * image.getOrThrow().getHeight());
	}

	private int getScreenNavImageWidth() {
		return (int) (navigationScale * navigationImageWidth);
	}

	private int getScreenNavImageHeight() {
		return (int) (navigationScale * navigationImageHeight);
	}

	private static Hashtable<String, Object> getProperties(BufferedImage image) {
		Hashtable<String, Object> properties = new Hashtable<>();
		String[] propertyNames = image.getPropertyNames();
		if (propertyNames != null && propertyNames.length > 0) {
			asList(propertyNames).forEach(propertyName -> properties.put(propertyName, image.getProperty(propertyName)));
		}

		return properties;
	}

	private static Point toPoint(Point2D.Double doublePoint) {
		return new Point((int) Math.round(doublePoint.x), (int) Math.round(doublePoint.y));
	}

	/**
	 * <p>Defines zoom devices.</p>
	 */
	public enum ZoomDevice {

		/**
		 * <p>Identifies that the pane does not implement zooming,
		 * but the component using the pane does (programmatic zooming method).</p>
		 */
		NONE,

		/**
		 * <p>Identifies the left and right mouse buttons as the zooming device.</p>
		 */
		MOUSE_BUTTON,

		/**
		 * <p>Identifies the mouse scroll wheel as the zooming device.</p>
		 */
		MOUSE_WHEEL
	}

	/**
	 * Specifies the location of the navigation image within the pane.
	 */
	public enum NavigationCorner {
		/**
		 * Navigation image in the upper left corner.
		 */
		UPPER_LEFT,
		/**
		 * Navigation image in the lower left corner.
		 */
		LOWER_LEFT,
		/**
		 * Navigation image in the upper right corner.
		 */
		UPPER_RIGHT,
		/**
		 * Navigation image in the lower right corner.
		 */
		LOWER_RIGHT
	}

	private final class WheelZoomDevice implements MouseWheelListener {

		@Override
		public void mouseWheelMoved(MouseWheelEvent event) {
			int rotation = event.getWheelRotation();
			if (rotation == 0) {
				// precise scrolling, less than a full notch
				return;
			}
			Point point = event.getPoint();
			boolean zoomIn = rotation < 0;
			if (isInNavigationImage(point)) {
				zoomNavigationImage(zoomIn);
			}
			else if (coordinates.withinImage(point)) {
				zoomImage(point, zoomIn);
			}
		}
	}

	private final class ButtonZoomDevice extends MouseAdapter {

		@Override
		public void mouseClicked(MouseEvent event) {
			Point point = event.getPoint();
			boolean zoomIn = !SwingUtilities.isRightMouseButton(event);
			if (isInNavigationImage(point)) {
				zoomNavigationImage(zoomIn);
			}
			else if (coordinates.withinImage(point)) {
				zoomImage(point, zoomIn);
			}
		}
	}

	private final class DefaultImageValue extends AbstractValue<BufferedImage> implements ImageValue {

		private final ImageBytes bytes;

		private @Nullable BufferedImage bufferedImage;
		private boolean settingBytesFromImage = false;
		private boolean settingImageFromBytes = false;
		// the zoom level before the image changed, the zoom value being created after this one
		private double previousZoom = 0;
		// the latest decode asked for, running or waiting for the one running to end, null once done or superseded,
		// confined to the event dispatch thread, as is whether a decode is running, the latest or one superseded
		private @Nullable Decode decode;
		private boolean decodeRunning = false;
		// the callback given with bytes being set, taken by the decode they result in
		private @Nullable Consumer<BufferedImage> pendingOnImage;

		private DefaultImageValue(@Nullable BufferedImage image) {
			super(Notify.SET);
			this.bytes = new ImageBytes();
			addListener(this::onImageChanged);
			addValidator(IMAGE_VALIDATOR);
			set(image);
		}

		@Override
		public void set(byte[] imageBytes) {
			setBytes(imageBytes);
		}

		@Override
		public void set(byte @Nullable [] imageBytes, Consumer<BufferedImage> onImage) {
			requireNonNull(onImage);
			pendingOnImage = onImage;
			boolean unchanged;
			try {
				setBytes(imageBytes);
			}
			finally {
				// not taken where the bytes equal those already set, their image set or being decoded
				unchanged = pendingOnImage != null;
				pendingOnImage = null;
			}
			if (unchanged && imageBytes != null && imageBytes.length > 0) {
				Decode current = decode;
				if (current != null) {
					current.addOnImage(onImage);
				}
				else if (bufferedImage != null) {
					onImage.accept(bufferedImage);
				}
			}
		}

		// Empty bytes also clear an image set directly, the bytes then already empty, so unchanged
		private void setBytes(byte @Nullable [] imageBytes) {
			bytes.set(imageBytes);
			if ((imageBytes == null || imageBytes.length == 0) && bufferedImage != null) {
				clear();
			}
		}

		@Override
		public void set(String imagePath) throws IOException {
			bytes.set(readAllBytes(Path.of(requireNonNull(imagePath))));
		}

		@Override
		public void set(String imagePath, Consumer<BufferedImage> onImage) throws IOException {
			set(readAllBytes(Path.of(requireNonNull(imagePath))), onImage);
		}

		@Override
		public void set(BufferedImage image, String format) throws IOException {
			requireNonNull(image);
			requireNonNull(format);
			settingBytesFromImage = true;
			set(image);
			try {
				bytes.set(readImage(image, format));
			}
			finally {
				settingBytesFromImage = false;
			}
		}

		@Override
		protected @Nullable BufferedImage getValue() {
			return bufferedImage;
		}

		@Override
		protected void setValue(@Nullable BufferedImage bufferedImage) {
			previousZoom = zoomLevel();
			this.bufferedImage = bufferedImage;
			navigationImage = null;
			//Reset scale so that the view is initialized for the new image when next needed.
			scale = 0d;
			repaint();
		}

		private void onImageChanged() {
			if (!settingImageFromBytes) {
				// set directly, superseding any decode under way
				supersede();
				decoding.set(false);
				if (!settingBytesFromImage) {
					settingBytesFromImage = true;
					try {
						bytes.clear();
					}
					finally {
						settingBytesFromImage = false;
					}
				}
			}
		}

		private void onBytesChanged(byte[] imageBytes) {
			if (!settingBytesFromImage) {
				Consumer<BufferedImage> onImage = pendingOnImage;
				pendingOnImage = null;
				supersede();
				if (imageBytes.length == 0) {
					decoding.set(false);
					setFromBytes(null);
				}
				else if (async.is() && Dispatcher.instance().bound() && !renderer()) {
					decodeAsync(imageBytes, onImage);
				}
				else {
					decodeSync(imageBytes, onImage);
				}
			}
		}

		// Decodes the bytes of the decode under way, if any, on the calling thread, superseding it
		private void decodeNow() {
			Decode current = decode;
			if (current != null) {
				supersede();
				decodeSync(current.bytes, current.onImage);
			}
		}

		private void decodeSync(byte[] imageBytes, @Nullable Consumer<BufferedImage> onImage) {
			decoding.set(true);
			BufferedImage decoded;
			try {
				decoded = ImageDecoder.decode(imageBytes, orient, () -> false);
			}
			catch (Exception e) {
				failed(e);
				return;
			}
			decoded(decoded, onImage);
		}

		private void decodeAsync(byte[] imageBytes, @Nullable Consumer<BufferedImage> onImage) {
			Decode request = new Decode(imageBytes, onImage);
			decode = request;
			decoding.set(true);
			// cleared until decoded, rather than left displaying the previous image beside the new bytes
			if (bufferedImage != null) {
				setFromBytes(null);
			}
			if (!decodeRunning) {
				// otherwise started when the one running ends, unless superseded by then
				start(request);
			}
		}

		private void start(Decode request) {
			decodeRunning = true;
			ProgressWorker.builder()
							.task(request)
							.execute();
		}

		// Flags the decode under way, if any, as superseded, aborting it if running, its result discarded either way
		private void supersede() {
			Decode current = decode;
			if (current != null) {
				current.superseded = true;
				decode = null;
			}
		}

		private void failed(Exception exception) {
			if (bufferedImage != null) {
				setFromBytes(null);
			}
			decoding.set(false);
			exceptionSignal.accept(exception);
			onException.accept(exception);
		}

		// Sets the decoded image, then calls onImage with it, unless none resulted, or a listener replaced it meanwhile
		private void decoded(@Nullable BufferedImage image, @Nullable Consumer<BufferedImage> onImage) {
			try {
				setFromBytes(image);
			}
			finally {
				decoding.set(false);
			}
			if (onImage != null && image != null && bufferedImage == image) {
				onImage.accept(image);
			}
		}

		// Sets the image decoded from the bytes, leaving the bytes as they are
		private void setFromBytes(@Nullable BufferedImage decoded) {
			settingImageFromBytes = true;
			try {
				set(decoded);
			}
			finally {
				settingImageFromBytes = false;
			}
		}

		/**
		 * Decodes image bytes in the background, its image set unless superseded by the time it is done. A token, the
		 * latest decode asked for being the only one applied, aborting a superseded one an economy only.
		 */
		private final class Decode implements ResultTaskHandler<@Nullable BufferedImage> {

			private final byte[] bytes;

			// set on the event dispatch thread, read on the decoding thread, which aborts once it is set
			private volatile boolean superseded = false;
			// confined to the event dispatch thread
			private @Nullable Consumer<BufferedImage> onImage;

			private Decode(byte[] bytes, @Nullable Consumer<BufferedImage> onImage) {
				this.bytes = bytes;
				this.onImage = onImage;
			}

			@Override
			public @Nullable BufferedImage execute() throws IOException {
				// superseded while waiting for the one before to end, in which case there is nothing to decode
				return superseded ? null : ImageDecoder.decode(bytes, orient, () -> superseded);
			}

			@Override
			public void onDone() {
				decodeRunning = false;
				Decode latest = decode;
				if (latest != null && latest != this) {
					start(latest);
				}
			}

			@Override
			public void onResult(@Nullable BufferedImage image) {
				if (decode == this) {
					decode = null;
					decoded(image, onImage);
				}
			}

			@Override
			public void onException(Exception exception) {
				if (decode == this) {
					decode = null;
					failed(exception);
				}
			}

			// the same bytes set again while this decodes them
			private void addOnImage(Consumer<BufferedImage> added) {
				Consumer<BufferedImage> current = onImage;
				onImage = current == null ? added : current.andThen(added);
			}
		}

		private final class ImageBytes extends AbstractValue<byte[]> {

			private byte[] bytes = EMPTY_BYTES;

			private ImageBytes() {
				super(EMPTY_BYTES, Notify.CHANGED);
				addConsumer(DefaultImageValue.this::onBytesChanged);
			}

			@Override
			protected byte[] getValue() {
				return bytes;
			}

			@Override
			protected void setValue(byte[] value) {
				bytes = value;
			}
		}
	}

	private final class ZoomValue extends AbstractValue<Double> {

		private @Nullable Point zoomingCenter;

		private ZoomValue() {
			super(1d, Notify.CHANGED);
		}

		@Override
		protected Double getValue() {
			return viewInitialized() ? zoomLevel() : 0d;
		}

		@Override
		protected void setValue(Double value) {
			// not a validator, since the zoom level is 0 while no image is displayed
			if (value <= 0) {
				throw new IllegalArgumentException("Zoom must be a positive number");
			}
			if (Double.compare(value, getOrThrow()) != 0) {
				setZoom(value, zoomingCenter == null ? new Point(getWidth() / 2, getHeight() / 2) : zoomingCenter);
			}
		}

		/**
		 * Zooms around the given pane coordinate instead of the pane center.
		 * @param newZoom the zoom level
		 * @param center the pane coordinate to zoom around
		 */
		private void zoom(double newZoom, Point center) {
			zoomingCenter = center;
			try {
				set(newZoom);
			}
			finally {
				zoomingCenter = null;
			}
		}

		/**
		 * Notifies listeners in case the zoom level differs from the given one, following a change of image or a view reset.
		 * @param previousZoom the zoom level before the change
		 */
		private void notifyIfChanged(double previousZoom) {
			if (Double.compare(previousZoom, getOrThrow()) != 0) {
				notifyObserver();
			}
		}

		/**
		 * Sets the zoom level used to display the image, zooming around the given pane coordinate,
		 * which keeps its position in case it is within the image.
		 * @param newZoom the zoom level used to display this pane's image.
		 * @param zoomingCenter the zooming center
		 */
		private void setZoom(double newZoom, Point zoomingCenter) {
			Point2D.Double imageP = coordinates.toImage(zoomingCenter);
			if (imageP.x < 0.0) {
				imageP = new Point2D.Double(0.0, imageP.getY());
			}
			if (imageP.y < 0.0) {
				imageP = new Point2D.Double(imageP.getX(), 0.0);
			}
			BufferedImage bufferedImage = image.getOrThrow();
			if (imageP.x >= bufferedImage.getWidth()) {
				imageP = new Point2D.Double(bufferedImage.getWidth() - 1d, imageP.getY());
			}
			if (imageP.y >= bufferedImage.getHeight()) {
				imageP = new Point2D.Double(imageP.getX(), bufferedImage.getHeight() - 1d);
			}

			Point2D.Double correctedP = coordinates.toPane(imageP);
			scale = zoomToScale(newZoom);
			Point2D.Double paneP = coordinates.toPane(imageP);

			origin.x += (int) Math.round(correctedP.getX() - paneP.getX());
			origin.y += (int) Math.round(correctedP.getY() - paneP.getY());
			origin.notifyChanged();
		}

		private double zoomToScale(double zoom) {
			return initialScale * zoom;
		}
	}

	private final class ImageOriginValue extends AbstractValue<Point> {

		private int x = 0;
		private int y = 0;

		private ImageOriginValue() {
			super(new Point(0, 0), Notify.CHANGED);
		}

		@Override
		protected Point getValue() {
			return new Point(x, y);
		}

		@Override
		protected void setValue(Point value) {
			x = value.x;
			y = value.y;
			repaint();
		}

		private void notifyChanged() {
			notifyObserver();
			repaint();
		}
	}

	private final class ZoomDeviceValue extends AbstractValue<ZoomDevice> {

		private ZoomDevice zoomDevice;

		private @Nullable WheelZoomDevice wheelZoomDevice;
		private @Nullable ButtonZoomDevice buttonZoomDevice;

		private ZoomDeviceValue(ZoomDevice zoomDevice) {
			super(zoomDevice, Notify.CHANGED);
			setValue(zoomDevice);
		}

		@Override
		protected ZoomDevice getValue() {
			return zoomDevice;
		}

		@Override
		protected void setValue(ZoomDevice zoomDevice) {
			this.zoomDevice = zoomDevice;
			if (zoomDevice == ZoomDevice.NONE) {
				removeWheelZoomDevice();
				removeButtonZoomDevice();
			}
			else if (zoomDevice == ZoomDevice.MOUSE_BUTTON) {
				removeWheelZoomDevice();
				addButtonZoomDevice();
			}
			else if (zoomDevice == ZoomDevice.MOUSE_WHEEL) {
				removeButtonZoomDevice();
				addWheelZoomDevice();
			}
		}

		private void addWheelZoomDevice() {
			if (wheelZoomDevice == null) {
				wheelZoomDevice = new WheelZoomDevice();
				addMouseWheelListener(wheelZoomDevice);
			}
		}

		private void addButtonZoomDevice() {
			if (buttonZoomDevice == null) {
				buttonZoomDevice = new ButtonZoomDevice();
				addMouseListener(buttonZoomDevice);
			}
		}

		private void removeWheelZoomDevice() {
			if (wheelZoomDevice != null) {
				removeMouseWheelListener(wheelZoomDevice);
				wheelZoomDevice = null;
			}
		}

		private void removeButtonZoomDevice() {
			if (buttonZoomDevice != null) {
				removeMouseListener(buttonZoomDevice);
				buttonZoomDevice = null;
			}
		}
	}

	private final class ImageComponentAdapter extends ComponentAdapter {

		@Override
		public void componentResized(ComponentEvent e) {
			if (scale > 0.0) {
				if (autoResize.is()) {
					reset(); // Fit to new pane size
				}
				else {
					// the origin is still the one from before the resize
					if (isFullImageInPane(previousPaneSize)) {
						centerImage();
					}
					else if (isImageEdgeInPane()) {
						scaleOrigin();
					}
				}
				navigationImage = null;
				repaint();
			}
			previousPaneSize = getSize();
		}

		private boolean isImageEdgeInPane() {
			boolean originXOK = origin.x > 0 && origin.x < previousPaneSize.width;
			boolean originYOK = origin.y > 0 && origin.y < previousPaneSize.height;

			return previousPaneSize != null && (originXOK || originYOK);
		}

		private void scaleOrigin() {
			origin.x = origin.x * getWidth() / previousPaneSize.width;
			origin.y = origin.y * getHeight() / previousPaneSize.height;
			origin.notifyChanged();
		}
	}

	private final class ImageMouseAdapter extends MouseAdapter {

		@Override
		public void mousePressed(MouseEvent e) {
			if (isLeftMouseButton(e) && isInNavigationImage(e.getPoint())) {
				displayImageAt(e.getPoint());
			}
		}

		private void displayImageAt(Point panePoint) {
			Point scrImagePoint = navigationToZoomedImagePoint(panePoint);
			origin.x = -(scrImagePoint.x - getWidth() / 2);
			origin.y = -(scrImagePoint.y - getHeight() / 2);
			origin.notifyChanged();
		}

		private Point navigationToZoomedImagePoint(Point panePoint) {
			Point navOrigin = navigationImageOrigin();
			int x = (panePoint.x - navOrigin.x) * getScreenImageWidth() / getScreenNavImageWidth();
			int y = (panePoint.y - navOrigin.y) * getScreenImageHeight() / getScreenNavImageHeight();

			return new Point(x, y);
		}
	}

	private final class ImageMouseMotionListener implements MouseMotionListener {

		private @Nullable Point mousePosition;

		@Override
		public void mouseDragged(MouseEvent e) {
			if (movable.is() && isLeftMouseButton(e) && !isInNavigationImage(e.getPoint())) {
				moveImage(e.getPoint());
			}
		}

		@Override
		public void mouseMoved(MouseEvent e) {
			//we need the mouse position so that after zooming
			//that position of the image is maintained
			mousePosition = e.getPoint();
		}

		/**
		 * Moves te image (by dragging with the mouse) to a new mouse position p.
		 * @param panePoint the point
		 */
		private void moveImage(Point panePoint) {
			if (mousePosition != null) {
				int xDelta = panePoint.x - mousePosition.x;
				int yDelta = panePoint.y - mousePosition.y;
				mousePosition = panePoint;
				origin.x += xDelta;
				origin.y += yDelta;
				origin.notifyChanged();
			}
		}
	}

	private static final class RethrowExceptionHandler implements Consumer<Exception> {

		@Override
		public void accept(Exception exception) {
			if (exception instanceof IOException) {
				throw new UncheckedIOException((IOException) exception);
			}

			throw Exceptions.runtime(exception);
		}
	}

	private static final class ImageValidator implements Validator<BufferedImage> {

		@Override
		public void validate(@Nullable BufferedImage image) {
			if (image != null && (image.getHeight() == 0 || image.getWidth() == 0)) {
				throw new IllegalArgumentException("Only images of non-zero size can be viewed");
			}
		}
	}

	private static final class DefaultBuilder extends AbstractComponentValueBuilder<ImagePane, byte[], Builder> implements Builder {

		private final List<BiConsumer<Graphics2D, ImagePane>> overlays = new ArrayList<>(1);

		private @Nullable BufferedImage image;
		private ZoomDevice zoomDevice = ZOOM_DEVICE.getOrThrow();
		private boolean autoResize = AUTO_RESIZE.getOrThrow();
		private boolean navigable = false;
		private NavigationCorner navigationCorner = NAVIGATION_CORNER.getOrThrow();
		private boolean movable = false;
		private boolean orient = ORIENT.getOrThrow();
		private boolean async = ASYNC.getOrThrow();
		private Consumer<Exception> onException = new RethrowExceptionHandler();
		private boolean nullable = true;

		@Override
		public Builder image(String imagePath) {
			try {
				return value(readAllBytes(Path.of(requireNonNull(imagePath))));
			}
			catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		@Override
		public Builder image(BufferedImage image) {
			this.image = requireNonNull(image);
			return value(null);
		}

		@Override
		public Builder image(BufferedImage image, String format) {
			try {
				value(readImage(requireNonNull(image), requireNonNull(format)));
				this.image = null;
				return this;
			}
			catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		@Override
		public Builder overlay(BiConsumer<Graphics2D, ImagePane> overlay) {
			this.overlays.add(requireNonNull(overlay));
			return this;
		}

		@Override
		public Builder zoomDevice(ZoomDevice zoomDevice) {
			this.zoomDevice = requireNonNull(zoomDevice);
			return this;
		}

		@Override
		public Builder autoResize(boolean autoResize) {
			this.autoResize = autoResize;
			return this;
		}

		@Override
		public Builder navigable(boolean navigable) {
			this.navigable = navigable;
			return this;
		}

		@Override
		public Builder navigationCorner(NavigationCorner navigationCorner) {
			this.navigationCorner = requireNonNull(navigationCorner);
			return this;
		}

		@Override
		public Builder movable(boolean movable) {
			this.movable = movable;
			return this;
		}

		@Override
		public Builder orient(boolean orient) {
			this.orient = orient;
			return this;
		}

		@Override
		public Builder async(boolean async) {
			this.async = async;
			return this;
		}

		@Override
		public Builder onException(Consumer<Exception> onException) {
			this.onException = requireNonNull(onException);
			return this;
		}

		@Override
		public Builder nullable(boolean nullable) {
			this.nullable = nullable;
			return this;
		}

		@Override
		protected ImagePane createComponent() {
			return new ImagePane(this);
		}

		@Override
		protected ComponentValue<ImagePane, byte[]> createValue(ImagePane component) {
			return new ByteArrayComponentValue(requireNonNull(component), nullable);
		}
	}

	private static byte[] readImage(BufferedImage image, String format) throws IOException {
		ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
		if (!ImageIO.write(image, format, outputStream)) {
			throw new IllegalArgumentException("No image writer found for format: " + format);
		}

		return outputStream.toByteArray();
	}

	private static final class ByteArrayComponentValue extends AbstractComponentValue<ImagePane, byte[]> {

		private final boolean nullable;

		private ByteArrayComponentValue(ImagePane component, boolean nullable) {
			super(component);
			this.nullable = nullable;
			component.image.bytes.addListener(this::notifyObserver);
		}

		@Override
		public Optional<byte[]> optional() {
			byte[] bytes = component().image.bytes.getOrThrow();

			return bytes.length > 0 ? Optional.of(bytes) : Optional.empty();
		}

		@Override
		protected byte @Nullable [] getComponentValue() {
			byte[] bytes = component().image.bytes.getOrThrow();
			if (bytes.length > 0) {
				return copyOf(bytes, bytes.length);
			}

			return nullable ? null : EMPTY_BYTES;
		}

		@Override
		protected void setComponentValue(byte @Nullable [] value) {
			component().image.bytes.set(value == null ? null : copyOf(value, value.length));
		}
	}
}
