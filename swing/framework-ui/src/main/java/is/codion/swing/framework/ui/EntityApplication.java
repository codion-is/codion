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
package is.codion.swing.framework.ui;

import is.codion.common.i18n.Messages;
import is.codion.common.model.CancelException;
import is.codion.common.model.worker.ProgressWorker.ResultTaskHandler;
import is.codion.common.reactive.observable.Observable;
import is.codion.common.reactive.value.Value;
import is.codion.common.utilities.Text;
import is.codion.common.utilities.exceptions.Exceptions;
import is.codion.common.utilities.property.PropertyValue;
import is.codion.common.utilities.resource.MessageBundle;
import is.codion.common.utilities.user.User;
import is.codion.common.utilities.version.Version;
import is.codion.framework.db.EntityConnection;
import is.codion.framework.domain.DomainType;
import is.codion.framework.model.EntityApplicationModel;
import is.codion.swing.common.ui.ancestor.Ancestor;
import is.codion.swing.common.ui.dialog.Dialogs;
import is.codion.swing.common.ui.dialog.LoginDialogBuilder.LoginValidator;
import is.codion.swing.common.ui.laf.LookAndFeelProvider;
import is.codion.swing.common.ui.scaler.Scaler;
import is.codion.swing.common.ui.window.Windows;
import is.codion.swing.framework.model.SwingEntityApplicationModel;
import is.codion.swing.framework.ui.icon.FrameworkIcons;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager.LookAndFeelInfo;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.lang.reflect.InvocationTargetException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.prefs.Preferences;

import static is.codion.common.model.preferences.FilePreferences.filePreferences;
import static is.codion.common.model.preferences.JsonPreferences.jsonPreferences;
import static is.codion.common.utilities.Configuration.booleanValue;
import static is.codion.common.utilities.Configuration.stringValue;
import static is.codion.common.utilities.resource.MessageBundle.messageBundle;
import static is.codion.swing.common.ui.border.Borders.emptyBorder;
import static is.codion.swing.common.ui.laf.LookAndFeelEnabler.lookAndFeelEnabler;
import static is.codion.swing.common.ui.laf.LookAndFeelEnabler.systemLookAndFeelClassName;
import static is.codion.swing.common.ui.laf.LookAndFeelProvider.findLookAndFeel;
import static is.codion.swing.common.ui.window.Windows.screenSizeRatio;
import static java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager;
import static java.lang.System.currentTimeMillis;
import static java.lang.Thread.setDefaultUncaughtExceptionHandler;
import static java.util.Objects.requireNonNull;
import static java.util.ResourceBundle.getBundle;

/**
 * Builds and starts an application.
 * @param <M> the application model type
 * @param <P> the application panel type
 * @see #builder(Class, Class)
 * @see #start()
 */
public final class EntityApplication<M extends SwingEntityApplicationModel, P extends EntityApplicationPanel<M>> {

	private static final Logger LOG = LoggerFactory.getLogger(EntityApplication.class);

	private static final MessageBundle MESSAGES =
					messageBundle(EntityApplication.class, getBundle(EntityApplication.class.getName()));

	/**
	 * Specifies the user for logging into the application on the form {@code user:password}.
	 * If one is specified no login dialog is presented.
	 * <p>
	 * Initialized with the value of the CODION_CLIENT_USER environment variable.
	 * <p>
	 * <strong>Warning:</strong> System properties are visible in process listings.
	 * Use only for development/testing. In production, use secure credential management.
	 * <ul>
	 * <li>Value type: String
	 * <li>Default value: System.getenv("CODION_CLIENT_USER")
	 * </ul>
	 * @see User#parse(String)
	 */
	public static final PropertyValue<String> USER = stringValue("codion.client.user", System.getenv("CODION_CLIENT_USER"));

	/**
	 * Specifies whether the client saves the last successful login username,
	 * which is then displayed as the default username the next time the application is started
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> SAVE_DEFAULT_USERNAME = booleanValue("codion.client.saveDefaultUsername", true);

	/**
	 * Specifies whether a startup dialog should be shown
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> STARTUP_DIALOG = booleanValue("codion.client.startupDialog", true);

	/**
	 * <p>Specifies whether the connection information displayed in the frame title is automatically converted to upper case.
	 * <p>If not, the username as input via the login dialog is used along with the connection description as provided
	 * by the underlying {@link EntityConnection}. This may result in "Scott@DevDb" or "scott@DEVSERVER@hostname"
	 * instead of the default "SCOTT@DEVDB" or "SCOTT@DEVSERVER@HOSTNAME".
	 * <ul>
	 * <li>Value type: Boolean
	 * <li>Default value: true
	 * </ul>
	 */
	public static final PropertyValue<Boolean> CONNECTION_INFO_UPPER_CASE = booleanValue("codion.client.connectionInfoUpperCase", true);

	/**
	 * Map between FlatLaf IntelliJ theme look and feels and the codion plugin ones,
	 * in order for look and feel application preferences to work correctly when
	 * switching to the plugin based ones.
	 */
	private static final Map<String, String> INTELLIJ_THEMES = new LinkedHashMap<>();

	private static final String CODION_CLIENT_VERSION = "codion.client.version";
	private static final String CODION_VERSION = "codion.version";
	private static final String DASH = " - ";

	private final Class<M> applicationModelClass;
	private final Class<P> applicationPanelClass;
	private final DomainType domain;
	private @Nullable String preferencesLookAndFeel;

	private @Nullable Function<User, EntityConnection> connectionFunction;
	private @Nullable EntityConnection connection;
	private String clientType;
	private String name;
	private BiFunction<EntityConnection, User, ? extends M> model = new DefaultApplicationModelFactory();
	private Function<? super M, ? extends P> panel = new DefaultApplicationPanelFactory();
	private @Nullable Observable<String> frameTitle;
	private boolean connectionInfoUpperCase = CONNECTION_INFO_UPPER_CASE.getOrThrow();

	private Function<@Nullable User, Supplier<User>> userSupplier = new DefaultUserSupplier();
	private Supplier<JFrame> frameSupplier = new DefaultFrameSupplier();
	private boolean startupDialog = STARTUP_DIALOG.getOrThrow();
	private @Nullable ImageIcon icon;
	private @Nullable Version version;
	private boolean saveDefaultUsername = SAVE_DEFAULT_USERNAME.getOrThrow();
	private Supplier<JComponent> loginPanelSouthComponentSupplier = new DefaultSouthComponentSupplier();
	private @Nullable Runnable onStarting;
	private @Nullable Consumer<? super P> onStarted;

	private String defaultLookAndFeelClassName = systemLookAndFeelClassName();
	private @Nullable String lookAndFeelClassName;
	private boolean uncaughtExceptionHandler = true;
	private @Nullable Boolean maximizeFrame;
	private boolean displayFrame = true;
	private boolean mainMenu = true;
	private @Nullable Dimension frameSize;
	private @Nullable Dimension defaultFrameSize;
	private @Nullable User defaultUser;
	private @Nullable Preferences preferences;
	private @Nullable User user = USER.optional()
					.map(User::parse)
					.orElse(null);

	private EntityApplication(Class<M> applicationModelClass, Class<P> applicationPanelClass, DomainType domain) {
		this.applicationModelClass = applicationModelClass;
		this.applicationPanelClass = applicationPanelClass;
		this.domain = domain;
		this.clientType = domain.name();
		this.name = domain.name();
	}

	/**
	 * @param icon the application icon
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> icon(ImageIcon icon) {
		this.icon = requireNonNull(icon);
		return this;
	}

	/**
	 * Sets the default look and feel class, used in case no look and feel settings are found in user preferences.
	 * @param defaultLookAndFeelClass the default look and feel class
	 * @return this {@link EntityApplication} instance
	 * @see LookAndFeelProvider
	 */
	public EntityApplication<M, P> defaultLookAndFeel(Class<? extends LookAndFeel> defaultLookAndFeelClass) {
		return defaultLookAndFeel(requireNonNull(defaultLookAndFeelClass).getName());
	}

	/**
	 * Sets the default look and feel classname, used in case no look and feel settings are found in user preferences.
	 * @param defaultLookAndFeelClassName the default look and feel classname
	 * @return this {@link EntityApplication} instance
	 * @see LookAndFeelProvider
	 */
	public EntityApplication<M, P> defaultLookAndFeel(String defaultLookAndFeelClassName) {
		this.defaultLookAndFeelClassName = requireNonNull(defaultLookAndFeelClassName);
		return this;
	}

	/**
	 * Sets the look and feel class, overrides any look and feel settings found in user preferences.
	 * @param lookAndFeelClass the look and feel class
	 * @return this {@link EntityApplication} instance
	 * @see LookAndFeelProvider
	 */
	public EntityApplication<M, P> lookAndFeel(Class<? extends LookAndFeel> lookAndFeelClass) {
		return lookAndFeel(requireNonNull(lookAndFeelClass).getName());
	}

	/**
	 * Sets the look and feel classname, overrides any look and feel settings found in user preferences.
	 * @param lookAndFeelClassName the look and feel classname
	 * @return this {@link EntityApplication} instance
	 * @see LookAndFeelProvider
	 */
	public EntityApplication<M, P> lookAndFeel(String lookAndFeelClassName) {
		this.lookAndFeelClassName = requireNonNull(lookAndFeelClassName);
		return this;
	}

	/**
	 * <p>Sets the application name, shown to the user: in the titles of the login dialog and the startup dialog, and in
	 * the frame's default title, which {@link #frameTitle(String)} replaces.
	 * <p>{@link DomainType#name()} by default.
	 * @param name the application name
	 * @return this {@link EntityApplication} instance
	 * @throws IllegalArgumentException in case the name is empty
	 * @see #clientType(String)
	 */
	public EntityApplication<M, P> name(String name) {
		if (Text.nullOrEmpty(name)) {
			throw new IllegalArgumentException("Application name cannot be null or empty");
		}
		this.name = name;
		return this;
	}

	/**
	 * <p>Sets the client type of the connection the application creates, identifying the application to a server, which
	 * may choose its authenticator, session contexts and idle connection timeout by it. Not shown in the application,
	 * see {@link #name(String)}.
	 * <p>Applies only to the connection created by default, not to one {@link #connection(EntityConnection) given} or
	 * created by a {@link #connection(Function) connection function}, which sets its own.
	 * <p>{@link DomainType#name()} by default, as with {@link EntityConnection.Builder#clientType(String)}.
	 * @param clientType the client type
	 * @return this {@link EntityApplication} instance
	 * @throws IllegalArgumentException in case the client type is empty
	 */
	public EntityApplication<M, P> clientType(String clientType) {
		if (Text.nullOrEmpty(clientType)) {
			throw new IllegalArgumentException("Application clientType cannot be null or empty");
		}
		this.clientType = clientType;
		return this;
	}

	/**
	 * <p>Sets the application version, shown in the frame title and the About panel.
	 * <p>Also identifies the application version to a server, via {@link EntityConnection.Builder#clientVersion(Version)}.
	 * This applies only to the connection created by default, not to one {@link #connection(EntityConnection) given} or
	 * created by a {@link #connection(Function) connection function}, which sets its own.
	 * @param version the application version
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> version(Version version) {
		this.version = requireNonNull(version);
		return this;
	}

	/**
	 * @param model the application model factory, receiving the connection
	 * @return this {@link EntityApplication} instance
	 * @see #model(BiFunction)
	 */
	public EntityApplication<M, P> model(Function<EntityConnection, ? extends M> model) {
		requireNonNull(model);
		this.model = (connection, user) -> model.apply(connection);
		return this;
	}

	/**
	 * <p>The application model factory, receiving the connection and the application user, the one logged in, for the
	 * model to hold, see {@link EntityApplicationModel#user()}.
	 * <p>The application user differs from the connection's user when the {@link #connection(Function) connection function}
	 * connects as another user. With a {@link #connection(EntityConnection) connection} given, no user is supplied and the
	 * application user is the connection's user.
	 * @param model the application model factory, receiving the connection and the application user
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> model(BiFunction<EntityConnection, User, ? extends M> model) {
		this.model = requireNonNull(model);
		return this;
	}

	/**
	 * @param panel the application panel factory
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> panel(Function<? super M, ? extends P> panel) {
		this.panel = requireNonNull(panel);
		return this;
	}

	/**
	 * @param defaultUser the default user credentials to display in a login dialog
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> defaultUser(@Nullable User defaultUser) {
		this.defaultUser = defaultUser;
		return this;
	}

	/**
	 * <p>The {@link Preferences} instance the application-level preferences (frame size, look and feel, default user,
	 * scaling) are read from at {@link #start()} and, on exit, written to — in place of the default file-based user
	 * preferences. Any explicit builder call (e.g. {@link #frameSize(Dimension)}) still takes precedence over a stored
	 * value.
	 * <p>This is the application-level half only; the model and its panels keep their own preferences (see the
	 * {@link Preferences} constructor of {@code AbstractEntityApplicationModel}). For a fully self-contained application
	 * (e.g. a test using {@code JsonPreferences.jsonPreferences()}), inject the same instance into both — here and via
	 * the {@link #model(Function) model} factory.
	 * @param preferences the preferences instance to use for the application-level preferences
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> preferences(Preferences preferences) {
		this.preferences = requireNonNull(preferences);
		return this;
	}

	/**
	 * <p>The application user, the one logging in, propagated to {@link #connection(Function)} and the
	 * {@link #model(BiFunction) model} factory.
	 * <p>If this user is null, {@link #user(Supplier)} is used to fetch a user.
	 * @param user the application user
	 * @return this {@link EntityApplication} instance
	 * @see #USER
	 */
	public EntityApplication<M, P> user(@Nullable User user) {
		this.user = user;
		return this;
	}

	/**
	 * <p>Supplies the application user, the one logging in, propagated to {@link #connection(Function)} and the
	 * {@link #model(BiFunction) model} factory.
	 * <p>This may be via a login dialog or simply by returning a hardcoded instance.
	 * <p>Startup is silently cancelled in case the {@link Supplier#get()} throws a {@link CancelException}.
	 * @param userSupplier supplies the application user, for example via a login dialog
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> user(Supplier<User> userSupplier) {
		requireNonNull(userSupplier);
		this.userSupplier = u -> userSupplier;
		return this;
	}

	/**
	 * <p>Supplies the application user, the one logging in, propagated to {@link #connection(Function)} and the
	 * {@link #model(BiFunction) model} factory.
	 * <p>This may be via a login dialog or simply by returning a hardcoded instance.
	 * <p>This function receives the default user set via {@link #defaultUser(User)} or the one saved in application preferences, null if none is available.
	 * <p>Startup is silently cancelled in case the {@link Supplier#get()} throws a {@link CancelException}.
	 * @param userSupplier supplies the application user, for example via a login dialog
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> user(Function<@Nullable User, Supplier<User>> userSupplier) {
		this.userSupplier = requireNonNull(userSupplier);
		return this;
	}

	/**
	 * @param saveDefaultUsername true if the username should be saved in user preferences after a successful login
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> saveDefaultUsername(boolean saveDefaultUsername) {
		this.saveDefaultUsername = saveDefaultUsername;
		return this;
	}

	/**
	 * @param frame the supplies the frame to use
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> frame(Supplier<JFrame> frame) {
		this.frameSupplier = requireNonNull(frame);
		return this;
	}

	/**
	 * @param frameTitle the frame title
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> frameTitle(String frameTitle) {
		return frameTitle(Value.nullable(requireNonNull(frameTitle)));
	}

	/**
	 * For a dynamic frame title.
	 * @param frameTitle the observable controlling the frame title
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> frameTitle(Observable<String> frameTitle) {
		this.frameTitle = requireNonNull(frameTitle);
		return this;
	}

	/**
	 * @param connectionInfoUpperCase specifies whether the connection information displayed in the frame title is automatically converted to upper case
	 * @return this {@link EntityApplication} instance
	 * @see #CONNECTION_INFO_UPPER_CASE
	 */
	public EntityApplication<M, P> connectionInfoUpperCase(boolean connectionInfoUpperCase) {
		this.connectionInfoUpperCase = connectionInfoUpperCase;
		return this;
	}

	/**
	 * @param mainMenu if true then a main menu is included
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> mainMenu(boolean mainMenu) {
		this.mainMenu = mainMenu;
		return this;
	}

	/**
	 * @param maximizeFrame specifies whether the frame should be maximized or use its preferred size
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> maximizeFrame(boolean maximizeFrame) {
		this.maximizeFrame = maximizeFrame;
		return this;
	}

	/**
	 * @param displayFrame specifies whether the frame should be displayed or left invisible
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> displayFrame(boolean displayFrame) {
		this.displayFrame = displayFrame;
		return this;
	}

	/**
	 * Specifies whether to set the default uncaught exception handler when starting the application, true by default.
	 * <p>The handler displays the exception, or logs it in case the application has exited.
	 * @param uncaughtExceptionHandler if true the default uncaught exception handler is set on application start
	 * @return this {@link EntityApplication} instance
	 * @see Thread#setDefaultUncaughtExceptionHandler(Thread.UncaughtExceptionHandler)
	 */
	public EntityApplication<M, P> uncaughtExceptionHandler(boolean uncaughtExceptionHandler) {
		this.uncaughtExceptionHandler = uncaughtExceptionHandler;
		return this;
	}

	/**
	 * @param startupDialog if true then a progress dialog is displayed while the application is being initialized
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> startupDialog(boolean startupDialog) {
		this.startupDialog = startupDialog;
		return this;
	}

	/**
	 * @param frameSize the frame size when not maximized
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> frameSize(@Nullable Dimension frameSize) {
		this.frameSize = frameSize;
		return this;
	}

	/**
	 * @param defaultFrameSize the default frame size when no previous size is available in user preferences
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> defaultFrameSize(@Nullable Dimension defaultFrameSize) {
		this.defaultFrameSize = defaultFrameSize;
		return this;
	}

	/**
	 * Note that this does not apply when a custom {@link #user(Supplier)} has been specified.
	 * @param loginPanelSouthComponentSupplier supplies the component to add to the
	 * {@link BorderLayout#SOUTH} position of the default login panel
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> loginPanelSouthComponent(Supplier<JComponent> loginPanelSouthComponentSupplier) {
		this.loginPanelSouthComponentSupplier = requireNonNull(loginPanelSouthComponentSupplier);
		return this;
	}

	/**
	 * Runs as the application is starting, but after Look and Feel initialization.
	 * Throw {@link CancelException} in order to cancel the application startup.
	 * @param onStarting run before the application is started
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> onStarting(@Nullable Runnable onStarting) {
		this.onStarting = onStarting;
		return this;
	}

	/**
	 * @param onStarted called after a successful application start
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> onStarted(@Nullable Consumer<? super P> onStarted) {
		this.onStarted = onStarted;
		return this;
	}

	/**
	 * <p>Overrides {@link #connection(Function)}.
	 * <p>No user is then supplied, the connection's user being the application user.
	 * @param connection the connection for the application to use
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> connection(EntityConnection connection) {
		this.connection = requireNonNull(connection);
		return this;
	}

	/**
	 * <p>Note that the login dialog relies on the given function connecting eagerly, failing when
	 * given invalid credentials or an unreachable server. {@link EntityConnection#builder()} and the
	 * transport specific builders guarantee this, building establishes the connection - a function
	 * returning an unestablished hand-rolled {@link EntityConnection} would validate any credentials.
	 * <p>The function may connect as another user than the one it receives, the application user, a local database
	 * under a fixed user for example, the login meant for something else. The application user then reaches the model
	 * via {@link #model(BiFunction)}, and once the model holds it, it's the user shown in the frame title and saved as
	 * the default username, see {@link EntityApplicationModel#user()}.
	 * @param connection provides the application connection, receives the user provided by {@link #user(Supplier)}
	 * @return this {@link EntityApplication} instance
	 */
	public EntityApplication<M, P> connection(Function<User, EntityConnection> connection) {
		this.connectionFunction = requireNonNull(connection);
		return this;
	}

	/**
	 * Starts the application on the Event Dispatch Thread.
	 */
	public void start() {
		start(true);
	}

	/**
	 * Starts the application.
	 * @param onEventDispatchThread if true then startup is performed on the Event Dispatch Thread
	 */
	public void start(boolean onEventDispatchThread) {
		if (onEventDispatchThread) {
			SwingUtilities.invokeLater(new ApplicationStarter());
		}
		else {
			startApplication();
		}
	}

	/**
	 * @param <M> the application model type
	 * @param <P> the application panel type
	 * @param applicationModelClass the application model class
	 * @param applicationPanelClass the application panel class
	 * @return a {@link EntityApplication}
	 */
	public static <M extends SwingEntityApplicationModel, P extends EntityApplicationPanel<M>> DomainStep<M, P> builder(
					Class<M> applicationModelClass, Class<P> applicationPanelClass) {
		return new DomainStep<>(requireNonNull(applicationModelClass), requireNonNull(applicationPanelClass));
	}

	private void startApplication() {
		LOG.debug("{} application starting", name);
		applyPreferences();
		if (uncaughtExceptionHandler) {
			setDefaultUncaughtExceptionHandler(new DisplayUncaughtExceptionAndExit());
		}
		setVersionProperty();
		enableLookAndFeel();
		configureIcons();
		if (onStarting != null) {
			onStarting.run();
		}
		//user prompts happen here, on the EDT, the connect itself in the startup progress worker
		Supplier<M> applicationModel = initializeApplicationModel();
		long initializationStarted = currentTimeMillis();
		if (startupDialog) {
			Dialogs.progressWorker()
							.task(new InitializeApplicationModel(applicationModel, initializationStarted))
							.title(name)
							.icon(icon)
							.border(emptyBorder())
							.westComponent(createStartupIconLabel())
							.execute();
		}
		else {
			startApplication(applicationModel.get(), initializationStarted);
		}
	}

	// Applies the stored application-level preferences as fallbacks — each only fills in a value no explicit builder call
	// set, so a builder override always wins. Run at start(), so a preferences(Preferences) call is in effect.
	private void applyPreferences() {
		ApplicationPreferences applicationPreferences = applicationPreferences();
		if (defaultUser == null) {
			defaultUser = applicationPreferences.defaultLoginUser();
		}
		if (frameSize == null) {
			frameSize = applicationPreferences.frameSize();
		}
		if (maximizeFrame == null) {
			maximizeFrame = applicationPreferences.frameMaximized();
		}
		if (preferencesLookAndFeel == null) {
			preferencesLookAndFeel = applicationPreferences.lookAndFeel();
		}
		Scaler.SCALING.set(applicationPreferences.scaling());
	}

	private ApplicationPreferences applicationPreferences() {
		return ApplicationPreferences.load(preferences());
	}

	// Resolves the preferences root once: the injected node, else the default file based root, else an empty in-memory
	// root when user preferences are disabled.
	private Preferences preferences() {
		if (preferences == null) {
			preferences = EntityApplicationModel.USER_PREFERENCES.getOrThrow()
							? filePreferences(EntityApplicationModel.PREFERENCES_KEY.optional().orElse(domain.name()))
							: jsonPreferences();
		}

		return preferences;
	}

	private void enableLookAndFeel() {
		try {
			Class<LookAndFeel> lookAndFeelClass = (Class<LookAndFeel>) Class.forName(lookAndFeelClassName());
			findLookAndFeel(lookAndFeelClass)
							.orElse(lookAndFeelEnabler(new LookAndFeelInfo(lookAndFeelClass.getSimpleName(), lookAndFeelClass.getName())))
							.enable();
		}
		catch (Exception e) {
			LOG.error("Exception while enabling Look and Feel", e);
		}
	}

	private String lookAndFeelClassName() {
		if (lookAndFeelClassName != null) {
			return lookAndFeelClassName;
		}

		String userPreference = fromFlatLaf(preferencesLookAndFeel);

		return userPreference == null ? defaultLookAndFeelClassName : userPreference;
	}

	/**
	 * Specifies the application domain model type.
	 * @param <M> the application model class
	 * @param <P> the application panel class
	 */
	public static final class DomainStep<M extends SwingEntityApplicationModel, P extends EntityApplicationPanel<M>> {

		private final Class<M> modelClass;
		private final Class<P> panelClass;

		DomainStep(Class<M> applicationModelClass, Class<P> applicationPanelClass) {
			modelClass = applicationModelClass;
			panelClass = applicationPanelClass;
		}

		/**
		 * @param domain the domain type
		 * @return a {@link EntityApplication} instance
		 */
		public EntityApplication<M, P> domain(DomainType domain) {
			return new EntityApplication<>(modelClass, panelClass, requireNonNull(domain));
		}
	}

	private static @Nullable String fromFlatLaf(@Nullable String lookAndFeelClassName) {
		if (lookAndFeelClassName == null) {
			return null;
		}
		if (lookAndFeelClassName.startsWith("com.formdev.flatlaf.intellijthemes")) {
			return INTELLIJ_THEMES.get(lookAndFeelClassName);
		}

		return lookAndFeelClassName;
	}

	private void configureIcons() {
		if (icon == null) {
			icon = FrameworkIcons.instance().logo().large();
		}
	}

	/**
	 * Sets the application and framework versions as a system properties, so that they appear automatically in exception dialogs.
	 */
	private void setVersionProperty() {
		if (version != null) {
			System.setProperty(CODION_CLIENT_VERSION, version.toString());
		}
		System.setProperty(CODION_VERSION, Version.versionAndMetadataString());
	}

	private void startApplication(M applicationModel, long initializationStarted) {
		JFrame applicationFrame = createFrame();
		if (uncaughtExceptionHandler) {
			setDefaultUncaughtExceptionHandler(new DisplayUncaughtExceptionHandler(applicationFrame));
		}
		if (displayFrame) {
			applicationFrame.setTitle(MESSAGES.getString("initializing") + " " + name);
			applicationFrame.setVisible(true);
		}
		try {
			P panel = initializeApplicationPanel(applicationModel);
			panel.setSaveDefaultUsername(saveDefaultUsername);
			configureFrame(applicationFrame, panel);
			LOG.info("{}, application started successfully: {} ms", applicationFrame.getTitle(), currentTimeMillis() - initializationStarted);
			if (displayFrame) {
				applicationFrame.setVisible(true);
			}
			panel.requestInitialFocus();
			if (onStarted != null) {
				onStarted.accept(panel);
			}
		}
		catch (Exception e) {
			displayExceptionAndExit(e, applicationFrame);
		}
	}

	private JFrame createFrame() {
		JFrame frame = frameSupplier.get();
		frame.getContentPane().setLayout(new BorderLayout());
		frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
		if (icon != null) {
			frame.setIconImage(icon.getImage());
		}
		if (frameSize != null) {
			frame.setSize(frameSize);
		}
		else if (defaultFrameSize != null) {
			frame.setSize(defaultFrameSize);
		}
		else {
			frame.setSize(screenSizeRatio(0.5));
		}
		Windows.resizeToFitScreen(frame);
		frame.setLocationRelativeTo(null);
		if (Boolean.TRUE.equals(maximizeFrame)) {
			frame.setExtendedState(Frame.MAXIMIZED_BOTH);
		}

		return frame;
	}

	private P initializeApplicationPanel(M applicationModel) {
		P applicationPanel = panel.apply(applicationModel);
		applicationPanel.preferences(preferences());
		applicationPanel.version(version);
		applicationPanel.initialize();

		return applicationPanel;
	}

	private void configureFrame(JFrame frame, P applicationPanel) {
		frame.addWindowListener(new ExitOnClose(applicationPanel));
		if (frameTitle != null) {
			frame.setTitle(frameTitle.get());
			frameTitle.addConsumer(new FrameTitleConsumer(frame));
		}
		else {
			frame.setTitle(createDefaultFrameTitle(applicationPanel.model()));
		}
		if (mainMenu) {
			applicationPanel.createMenuBar().ifPresent(frame::setJMenuBar);
		}
		frame.setAlwaysOnTop(applicationPanel.alwaysOnTop().is());
		frame.getContentPane().add(applicationPanel, BorderLayout.CENTER);
		if (frameSize == null && defaultFrameSize == null) {
			frame.pack();
			frame.setLocationRelativeTo(null);
		}
		Windows.resizeToFitScreen(frame);
	}

	private String createDefaultFrameTitle(M applicationModel) {
		StringBuilder builder = new StringBuilder(name);
		if (version != null) {
			if (builder.length() > 0) {
				builder.append(DASH);
			}
			builder.append(version);
		}
		if (builder.length() > 0) {
			builder.append(DASH);
		}
		builder.append(connectionInfo(applicationModel));

		return builder.toString();
	}

	private @Nullable JLabel createStartupIconLabel() {
		if (icon != null) {
			return new JLabel(icon);
		}

		return null;
	}

	/**
	 * Resolves the application user, prompting for one as needed. Any dialogs happen here, on the EDT,
	 * while the connect itself, and the model's creation, is deferred to the returned supplier, for the
	 * startup progress worker to perform off the EDT. Building a connection establishes it, so an unreachable
	 * database or server is then reported through the worker's exception handling instead of freezing the EDT.
	 * @return a supplier providing the application model, created with the connection and the application user
	 */
	private Supplier<M> initializeApplicationModel() {
		if (connection != null) {
			EntityConnection configured = connection;

			return () -> model.apply(configured, configured.user());
		}
		User applicationUser = user == null ? userSupplier.apply(defaultUser).get() : user;
		//the default login validator connects when validating, reuse that connection instead of connecting again
		if (userSupplier instanceof EntityApplication.DefaultUserSupplier &&
						((DefaultUserSupplier) userSupplier).loginValidator.connection != null) {
			EntityConnection validated = ((DefaultUserSupplier) userSupplier).loginValidator.connection;

			return () -> model.apply(validated, applicationUser);
		}
		if (connectionFunction != null) {
			return () -> model.apply(connectionFunction.apply(applicationUser), applicationUser);
		}

		return () -> model.apply(createConnection(applicationUser), applicationUser);
	}

	private EntityConnection createConnection(User user) {
		return EntityConnection.builder()
						.user(user)
						.domain(domain)
						.clientType(clientType)
						.clientVersion(version)
						.build();
	}

	// The application user, at the connection's description
	private String connectionInfo(M applicationModel) {
		String username = applicationModel.user().username();
		String connectionInfo = applicationModel.connection().description()
						.map(connectionDescription -> username + (connectionDescription.isEmpty() ? "" : "@" + connectionDescription))
						.orElse(username);
		if (connectionInfoUpperCase) {
			connectionInfo = connectionInfo.toUpperCase();
		}

		return connectionInfo;
	}

	private static void displayExceptionAndExit(Throwable exception, @Nullable JFrame applicationFrame) {
		if (exception instanceof CancelException) {
			System.exit(0);
		}
		else {
			displayException(exception, applicationFrame);
			System.exit(1);
		}
	}

	private static void displayException(Throwable exception, @Nullable JFrame applicationFrame) {
		if (!(exception instanceof CancelException)) {
			Window focusOwnerParentWindow = Ancestor.window().of(getCurrentKeyboardFocusManager().getFocusOwner()).get();
			Dialogs.exception()
							.owner(Ancestor.window().of(focusOwnerParentWindow == null ? applicationFrame : focusOwnerParentWindow).get())
							.show(exception);
		}
	}

	private final class DefaultUserSupplier implements Function<@Nullable User, Supplier<User>> {

		private final DefaultLoginValidator loginValidator = new DefaultLoginValidator();

		@Override
		public Supplier<User> apply(@Nullable User user) {
			return Dialogs.login()
							.defaultUser(user)
							.validator(loginValidator)
							.title(loginDialogTitle())
							.icon(icon)
							.southComponent(loginPanelSouthComponentSupplier.get())
							::show;
		}

		private String loginDialogTitle() {
			StringBuilder builder = new StringBuilder(name);
			if (builder.length() > 0 && version != null) {
				builder.append(DASH).append(version);
			}
			if (builder.length() > 0) {
				builder.append(DASH);
			}

			return builder.append(Messages.login()).toString();
		}
	}

	private final class DefaultLoginValidator implements LoginValidator {

		private @Nullable EntityConnection connection;

		@Override
		public void validate(User user) {
			//a connection validated earlier must not linger, should this validation fail
			connection = null;
			//validate through the configured connection function when present, so the validated
			//connection is the one the application actually uses, see initializeConnection().
			//Building it establishes it, throwing if the server is not reachable
			connection = connectionFunction == null ?
							createConnection(user) : connectionFunction.apply(user);
		}
	}

	// The application model's (EntityConnection) constructor, its user the connection's
	private final class DefaultApplicationModelFactory implements BiFunction<EntityConnection, User, M> {

		@Override
		public M apply(EntityConnection connection, User user) {
			try {
				return applicationModelClass.getConstructor(EntityConnection.class).newInstance(connection);
			}
			catch (Exception e) {
				throw Exceptions.runtime(e, InvocationTargetException.class);
			}
		}
	}

	private final class DefaultApplicationPanelFactory implements Function<M, P> {

		@Override
		public P apply(M model) {
			try {
				return applicationPanelClass.getConstructor(applicationModelClass).newInstance(model);
			}
			catch (Exception e) {
				throw Exceptions.runtime(e, InvocationTargetException.class);
			}
		}
	}

	private final class ApplicationStarter implements Runnable {

		@Override
		public void run() {
			startApplication();
		}
	}

	private final class InitializeApplicationModel implements ResultTaskHandler<M> {

		private final Supplier<M> applicationModel;
		private final long initializationStarted;

		private InitializeApplicationModel(Supplier<M> applicationModel, long initializationStarted) {
			this.applicationModel = applicationModel;
			this.initializationStarted = initializationStarted;
		}

		@Override
		public M execute() throws Exception {
			//the connect happens here, off the EDT, unless the login validator already connected
			return applicationModel.get();
		}

		@Override
		public void onResult(M applicationModel) {
			startApplication(applicationModel, initializationStarted);
		}

		@Override
		public void onException(Exception exception) {
			displayExceptionAndExit(exception, null);
		}
	}

	private static final class DefaultSouthComponentSupplier implements Supplier<JComponent> {

		@Override
		public @Nullable JComponent get() {
			return null;
		}
	}

	private static final class DefaultFrameSupplier implements Supplier<JFrame> {

		@Override
		public JFrame get() {
			return new JFrame();
		}
	}

	private static class DisplayUncaughtExceptionHandler implements Thread.UncaughtExceptionHandler {

		private final JFrame applicationFrame;

		private DisplayUncaughtExceptionHandler(JFrame applicationFrame) {
			this.applicationFrame = applicationFrame;
		}

		@Override
		public void uncaughtException(Thread thread, Throwable exception) {
			if (SwingUtilities.isEventDispatchThread()) {
				handleException(exception);
			}
			else {
				SwingUtilities.invokeLater(() -> handleException(exception));
			}
		}

		private void handleException(Throwable exception) {
			if (applicationFrame.isDisplayable()) {
				displayException(exception, applicationFrame);
			}
			else {
				//disposed when the application exited, a dialog would keep the JVM running
				LOG.error("Exception after the application exited", exception);
			}
		}
	}

	private static class DisplayUncaughtExceptionAndExit implements Thread.UncaughtExceptionHandler {

		@Override
		public void uncaughtException(Thread thread, Throwable e) {
			displayExceptionAndExit(e, null);
		}
	}

	private static final class ExitOnClose extends WindowAdapter {

		private final EntityApplicationPanel<?> applicationPanel;

		private ExitOnClose(EntityApplicationPanel<?> applicationPanel) {
			this.applicationPanel = applicationPanel;
		}

		@Override
		public void windowClosing(WindowEvent e) {
			try {
				applicationPanel.exit();
			}
			catch (CancelException ignored) {/*ignored*/}
		}
	}

	private static final class FrameTitleConsumer implements Consumer<String> {

		private final JFrame frame;

		public FrameTitleConsumer(JFrame frame) {
			this.frame = frame;
		}

		@Override
		public void accept(String title) {
			SwingUtilities.invokeLater(new SetFrameTitle(frame, title));
		}
	}

	private static class SetFrameTitle implements Runnable {

		private final JFrame frame;
		private final String title;

		private SetFrameTitle(JFrame frame, String title) {
			this.frame = frame;
			this.title = title;
		}

		@Override
		public void run() {
			frame.setTitle(title);
		}
	}

	static {
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatArcDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.ArcDarkMaterial");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatAtomOneDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.AtomOneDark");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatAtomOneLightIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.AtomOneLight");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatDraculaIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.DraculaMaterial");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatGitHubIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.GitHubMaterial");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatGitHubDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.GitHubDarkMaterial");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatLightOwlIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.LightOwl");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialDarkerIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.MaterialDarker");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialDeepOceanIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.MaterialDeepOcean");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialLighterIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.MaterialLighter");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialOceanicIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.MaterialOceanic");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMaterialPalenightIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.MaterialPalenight");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMonokaiProIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.MonokaiProMaterial");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatMoonlightIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.Moonlight");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatNightOwlIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.NightOwl");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatSolarizedDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.SolarizedDarkMaterial");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.materialthemeuilite.FlatSolarizedLightIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.material.SolarizedLightMaterial");

		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatArcOrangeIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.arc.ArcOrange");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatArcDarkOrangeIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.arc.ArcDarkOrange");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatArcDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.arc.ArcDark");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatArcIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.arc.Arc");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatCarbonIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.carbon.Carbon");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatCobalt2IJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.cobalt2.Cobalt2");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatCyanLightIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.cyan.Cyan");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatDarkFlatIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.darkflat.DarkFlat");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatDarkPurpleIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.darkpurple.DarkPurple");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatDraculaIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.dracula.Dracula");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatGradiantoDarkFuchsiaIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.gradianto.GradiantoDarkFuchsia");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatGradiantoDeepOceanIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.gradianto.GradiantoDeepOcean");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatGradiantoMidnightBlueIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.gradianto.GradiantoMidnightBlue");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatGradiantoNatureGreenIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.gradianto.GradiantoNatureGreen");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatGrayIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.gray.Gray");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatGruvboxDarkHardIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.gruvbox.GruvboxDarkHard");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatGruvboxDarkMediumIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.gruvbox.GruvboxDarkMedium");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatGruvboxDarkSoftIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.gruvbox.GruvboxDarkSoft");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatHiberbeeDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.hiberbee.HiberbeeDark");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatHighContrastIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.highcontrast.HighContrast");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatLightFlatIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.lightflat.LightFlat");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatMaterialDesignDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.materialtheme.MaterialTheme");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatMonocaiIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.monocai.Monocai");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatMonokaiProIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.monokaipro.MonokaiPro");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatNordIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.nord.Nord");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatOneDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.onedark.OneDark");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatSolarizedDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.solarized.SolarizedDark");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatSolarizedLightIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.solarized.SolarizedLight");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatSpacegrayIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.spacegray.Spacegray");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatVuesionIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.vuesion.Vuesion");
		INTELLIJ_THEMES.put(
						"com.formdev.flatlaf.intellijthemes.FlatXcodeDarkIJTheme",
						"is.codion.plugin.flatlaf.intellij.themes.xcodedark.XcodeDark");
	}
}
