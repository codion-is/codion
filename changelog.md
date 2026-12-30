Codion Change Log
=================

## 0.18.100
### is.codion.dbms.db2
- Db2Database.maximumCompositeKeys() implemented, 50, selecting or deleting by 5,000 keys of two columns in a table of 100,000 rows, or selecting rows referencing as many, taking over three seconds as statements of two thousand keys, a fraction of a second as statements of fifty.
- Db2Database bug fixed, a LocalDate from before the Gregorian calendar is no longer stored days off, 1500-06-15 as 1500-06-05, nor is one the zone of the JVM skipped, 2011-12-30 in Samoa.
### is.codion.dbms.h2
- H2Database.maximumParameters() now 1,000, where it was 100,000, selecting or deleting by more than 1,000 keys, or selecting rows referencing as many, reading the whole table instead of using an index.
### is.codion.dbms.hsqldb
- HSQLDatabase bug fixed, a query timeout is now reported as ErrorType.TIMEOUT, a QueryTimeoutException, where the message was the one from the database.
- HSQLDatabase bug fixed, the message of an unrecognized error no longer includes the SQL statement.
- HSQLDatabase bug fixed, a LocalDate, LocalDateTime or OffsetDateTime from before the Gregorian calendar is no longer stored days off, 1500-06-15 as 1500-06-05.
### is.codion.dbms.mysql
- MySQLDatabase bug fixed, an OffsetDateTime or an Instant in the first of the two hours repeated when the clocks go back is no longer stored an hour late.
### is.codion.dbms.oracle
- OracleDatabase bug fixed, a missing privilege on a table is now reported as ErrorType.MISSING_PRIVILEGES on Oracle 23, which reports it as ORA-41900, where the message was the one from the database.
- OracleDatabase bug fixed, a text longer than 32,766 chars is no longer damaged where a character of two chars, an emoji for example, spans a multiple of 8,192 chars, where it was replaced.
- OracleDatabase bug fixed, the message of a constraint violation now names the constraint, and that of a value too large its column, when Oracle's messages are not in English.
### is.codion.dbms.sqlite
- SQLiteDatabase bug fixed, a BigDecimal of 14 or 15 digits with a fraction is now read as it was written, where it could gain a digit or more, updating it then failing, the row seemingly modified.
### is.codion.common.reactive
- DefaultStateCombination bug fixed, is() now reads the states combined, where it returned the value last notified, a combination of combinations going off and on again when two of the states changed at once, although it was satisfied before and after.
- AbstractObservable added, a base implementation of Observable for one holding its own value.
- Observable.changed() no longer has a default implementation, which returned a new instance on each call, a listener added via one not removed via another.
- ChangeObserver.previous() and current() are now notified in the order they were first listened to, along with the listeners and consumers of the ChangeObserver itself, as when() is, where those of the ChangeObserver were always notified first, then those of previous() and last those of current().
### is.codion.common.utilities
- TaskScheduler bug fixed, stopping it, or changing its interval, no longer interrupts the task when running, which could close a file based H2 database for every connection, nor does a restart have it running twice at once.
- TaskScheduler bug fixed, an exception thrown by the task now stops the scheduler and is passed on to the uncaught exception handler of its thread, where the task was never run again without a word, the scheduler seemingly still running.
- TaskScheduler.Task added, replacing Runnable, a task now able to throw a checked exception.
- TaskScheduler.Builder.onException() added, for handling an exception thrown by the task, the scheduler carrying on unless the handler stops it.
### is.codion.common.model
- SingleSelection.empty() added.
- FilterTableModel.TableColumns.builder() added, for specifying the columns one at a time, by identifier, type, caption and value, instead of implementing TableColumns.
- FilterTableModel.TableColumns.Builder.description(), formatter() and comparator() added, for the columns where the defaults do not suffice.
- ProgressWorker bug fixed, a worker cancelled before its onStarted handlers are called no longer calls them, nor runs its task, onWorking(true) otherwise possibly arriving after onDone, a state following it left on.
- ProgressWorker.cancel() now cancels a task which has completed, until its outcome is handled, where it was too late once the task had completed, its result handled anyway.
- ProgressReporter.cancellable(false) now refuses a cancel, where it only informed the progress dialog.
- FilterModel.Refresher bug fixed, an asynchronous refresh is no longer active once its fetch has thrown a CancelException, where it stayed active until the next refresh.
- FilterModel.Refresher.restart() added, for fetching again when what the refresh under way is based on has changed since it was fetched.
- ProgressWorker.cancel(boolean) replaced by cancel(), ProgressWorker.Builder.interruptible() added, whether a cancel interrupts the task's thread now decided for the task, no by default, rather than by whoever cancels it.
- ProgressWorker now reusable, performing one task at a time, the latest, executing one cancelling the one before, its result not handled, and waiting for it to end, those between not performed, so that one keeping the result of the latest task only no longer has to keep track of it; progressWorker() replaces builder(), each worker its own, active() added, build(), execute(), get(), done(), cancelled(), BuilderFactory and the type parameters removed.
- ProgressWorker, a task now always starts once the event executing it has ended, where it started at once without onStarted or onWorking handlers, and no thread waits for it to, one being left waiting for good when the dispatch context was gone, a browser tab closed for example.
- ProgressWorker renamed Worker.
- FilterModel.Refresher.delay() and FilterModel.REFRESH_DELAY removed.
- DefaultFilterTreeModel bug fixed, a load superseded as it begins, by a listener notified of the loader being active, is now cancelled, where it was performed as well, its result discarded.
- Worker.DEFAULT_MAXIMUM moved to Worker.Progress.
- Worker.Builder bug fixed, a handler added once the task has been executed, for executing it again, is no longer called for the one already executed.
- Worker bug fixed, an onWorking or onStarted handler throwing an exception, which fails the task, no longer prevents the remaining ones from being called, one otherwise called when done without having been called when started.
- Worker.cancel() now cancels a task until its onDone handlers are called, where it did until its outcome was handled, so that the outcome is no longer discarded when an onDone or onWorking handler executes the next task.
- FilterModel.IncludedItems, FilterModel.ExcludedItems and FilterTreeModel.VisibleNodes bug fixed, a listener or consumer changing them again now supersedes the notification in progress, as for Value, those after it hearing the current items alone, where the items replaced were the last ones they heard.
- FilterTableModel.TableColumns.Builder.column() caption parameter moved last.
### is.codion.common.db
- ErrorType.EXCLUSION_CONSTRAINT added, a row conflicting with an existing one according to an exclusion constraint on PostgreSQL, overlapping it for example, where the message was the one from the database.
- Database.quotedGeneratedKeys() added, true for Oracle and Db2.
- Database.defaultValuesClause() added, for inserting a row without values.
- Database.transactionEnded() added, whether a failure other than a deadlock has ended the transaction, the database having rolled it back.
- Database.nullOrderClause() added, for ordering nulls first or last.
- Database.ordersBySubquery() added, false for Db2.
### is.codion.swing.common.ui
- DefaultNumberSpinnerBuilder bug fixed, a number typed into a double spinner is now a Double, where it was an Integer, never valid in a spinner with a minimum or a maximum, reverting to the previous value, and losing its decimals in one without.
- AbstractSpinnerBuilder bug fixed, an editable spinner now gives its text field the focus when requested, where it was the panel containing it, receiving no input, when used as a table cell editor for example.
- FilterTable bug fixed, what is typed into a cell while the table keeps the focus now reaches the text field of a cell editor component containing one, such as a spinner, TextInput or TemporalInput, the default ones for text and dates in an entity table, where it was lost.
- FilterTable bug fixed, typing into a cell now replaces its value, where what was typed ended up in front of it in a spinner, was ignored in a date, and was added to it in a text or number field.
- CompletionDocument bug fixed, typing right after an item is selected now completes from the first key, where its text was selected after that key, the next one starting over, the wrong item being selected when typing into a table cell with a combo box.
- DefaultFilterTableCellEditor bug fixed, ending an edit now sets what has been typed into a list spinner, a number spinner not committing on valid edit, or an editable combo box, where the previous value was kept, text which is no number in a number spinner now keeping the edit going.
- AbstractSpinnerBuilder bug fixed, an item spinner, and a list spinner based on something other than strings, now accepts what is typed, where it reverted to the previous value.
- LogLevelPanel bug fixed, typing a level into the table now selects it, where the first letter was lost, DE selecting ERROR.
- FilterTable.Builder.surrendersFocusOnKeystroke() removed.
- ProgressWorkerDialogBuilder.build() removed.
- ImagePane bug fixed, decoding() is no longer active once an image reader has thrown a CancelException while decoding in the background, where it stayed active until the next image was set.
- DefaultProgressWorkerDialogBuilder bug fixed, input is now blocked as soon as the task is executed, where it was once it started, a key pressed twice in quick succession otherwise possibly executing it twice.
- DefaultProgressWorkerDialogBuilder bug fixed, may now be executed again, where doing so showed another dialog for each previous execution, with a Cancel button for each, and handled an exception as many times.
- DefaultProgressWorkerDialogBuilder bug fixed, location(), undecorated(), keyEvent() and windowFocusListener() are now passed on to the dialog.
- ProgressDialog.Builder bug fixed, location() no longer ignored.
- UIManagerDefaults bug fixed, Swing's own texts are now only replaced where there is a translation, where English ones replaced the German, Japanese and Chinese ones Swing comes with.
- UIManagerDefaults bug fixed, the option pane mnemonics are now translated along with the button texts, Yes otherwise answering to Alt+Y in Icelandic.
- UIManagerDefaults now initialized by the component and dialog builders, each text looked up when first used, so that an application no longer has to initialize it, nor set the default locale before it is.
- UIManagerDefaults bug fixed, what the application has already set in the UIManager is no longer replaced.
- UIManagerDefaults, the Icelandic translation completed, the rest of the file chooser, along with its label mnemonics, the color chooser, the progress monitor and the split pane and tabbed pane tooltips of FlatLaf added.
- SwingMessages removed, its messages now those of UIManagerDefaults.
- UIManagerDefaults, the dialog shown while printing, by JTable.print() for example, translated to Icelandic.
- ControlMap.control() and keyStroke(), the message for an unknown control key now names the class the control keys are from.
- DefaultProgressWorkerDialogBuilder bug fixed, the mouse is now blocked in every window until the dialog shows, where it was in its owner only, a modal dialog in front of it, for example, still taking clicks.
- FilterTableColumnModel.hidden() and FilterTableSearchModel.results() bug fixed, changed() now notifies, where it never did, get() returning a view of the current contents, always equal to itself.
- FilterTableColumnModel.visible() bug fixed, a listener or consumer changing the visible columns again now supersedes the notification in progress, as for Value, where those after it heard the columns replaced last.
- CalendarPanel, FilterTableColumnModel.ColumnSelection.anchor() and lead(), and FilterTableSearchModel.Results.current() bug fixed, changed() now returns the same instance on each call, where a listener added via one could not be removed via another.
- TemporalField, TemporalInput bug fixed, a date rejected by a validator while being typed no longer interrupts the edit, the exception rethrown once it has completed, where the caret did not move on, typing 2019 where dates before 2021 are rejected giving 2093.
- ComponentValueBuilder.onBuildValue() bug fixed, the consumer is now called by build() as well, where only buildValue() called it.
- Dialogs.ControlKeys added, CTRL-F6 and CTRL-SHIFT-F6 now move the focus between a window and the dialogs it owns.
- FilterTable.Builder.startEditing() no longer accumulates, parameter now varargs.
### is.codion.framework.domain
- Condition.string() now takes Entities instead of EntityDefinition, so a condition may involve other entities than its own.
- ConditionType.get(List) removed, a custom condition now requires a column for each value, one without was never bound to the statement, and failed over json.
- ForeignKeyConditions.in(Condition) and notIn(Condition) added, along with SubqueryCondition and ForeignKeySubqueryCondition, a condition on the entities referenced, without selecting them first.
- DefaultConditionCombination bug fixed, a custom condition is now in parentheses when combined, one containing an or returning the wrong rows otherwise.
- ColumnConditions.in(Column, Condition) and notIn(Column, Condition) added, along with ColumnSubqueryCondition, a condition on the values of another column, without selecting them first.
- ForeignKeyConditions.notEqualTo() and notIn() bug fixed, for a foreign key based on more than one column, an entity missing one of them, referencing nothing according to isNull(), is no longer included when another differs.
- DefaultConditionCombination bug fixed, a combination using or, one of its conditions being all(), or a custom one with an empty string, now specifies all entities, where that one was left out.
- MultiValueColumnCondition, a list of values is now divided at 1,000 values, where it was divided at 100, for which H2 read the whole table instead of using an index.
- Column.ColumnDefiner.subquery(ForeignKey, Column) added, a subquery column containing a value from the row a foreign key references, without SQL.
- UncheckedEntityValidationException added, wrapping an EntityValidationException for throwing where a checked exception can not be.
- DefaultColumnDefinition bug fixed, a BigInteger column is now read and written as a BigDecimal, where selecting one failed on Db2, Derby, HSQLDB, PostgreSQL, SQLite and SQL Server, their drivers not supporting a BigInteger, Db2's not for writing either.
- Column.Generator.generatedKeys() now receives the column definition, Generator.defaulting() bug fixed, a column which is not a key is no longer asked for from the insert, which failed on Derby, Oracle and SQL Server.
- DefaultColumnDefinition bug fixed, a key generated by Generator.defaulting(), or one of more than one generated column, can now be read on Oracle, which does not find generated keys by name, only its metadata naming them.
- EntityValidator.Operation added, a parameter of validate(), valid() and validated(), specifying whether an entity is being validated in order to insert or update it, where that was decided by Entity.exists().
### is.codion.framework.domain.db
- SchemaDomain bug fixed, a domain can now be generated from an Oracle schema with a default value on a column, where it failed, the driver having closed the default once a column following it was read.
- SchemaDomain bug fixed, a table or schema with an underscore in its name no longer includes the columns or tables of others with names differing only by the character there, the name being a pattern to the metadata.
- SchemaDomain bug fixed, a column with null for a default is no longer defined as having one, every nullable column without a default on MariaDB, its driver reporting those so.
- SchemaDomain bug fixed, a domain can now be generated from a Db2 schema where a table referenced by a foreign key has an alias, where it failed, the driver reporting the foreign key for the alias as well.
- SchemaDomain bug fixed, two foreign keys of more than one column to the same table no longer have their columns mixed up, on every database but PostgreSQL.
- SchemaDomain bug fixed, a table or column name which is a reserved word, or has a space or another character a plain name does not, is now quoted in SQL, where only one not in the case the database folds names to was, selecting from the table failing, or silently returning the name of the user for a column named user.
- SchemaDomain bug fixed, a table with an upper case letter in its name on MySQL or MariaDB on Linux, where table names are case sensitive, now keeps its case in SQL and in the entity type name, where it was in lower case and not found.
- SchemaDomain, a whole number of 20 digits or more is now a BigInteger, where it was a Long, selecting a larger one failing, or silently returning another number on Db2 and SQL Server, 38 digits on Oracle, those of an integer, still a Long.
- SchemaDomain bug fixed, a decfloat column is now a BigDecimal, where it was a whole number on H2, its fraction lost, and an Object on Db2.
### is.codion.framework.db
- EntityConnection.transaction() and savepoint() now wrap an EntityValidationException in an UncheckedEntityValidationException, where it was wrapped in a RuntimeException.
### is.codion.framework.db.local
- SelectQueries bug fixed, the where clause of an EntitySelectQuery and the condition are now each in parentheses, a clause containing an or returning the wrong rows otherwise.
- SelectQueries bug fixed, distinct values are now ordered by the position of the column, where a subquery column was repeated in the order by, EntityConnection.values() failing for one on Db2, Derby, HSQLDB, MySQL, Oracle and SQL Server.
- DefaultLocalEntityConnection bug fixed, a deadlock now fails the open transaction, as does a failed rollback to a savepoint, everything but rollbackTransaction() throwing it again, where catching it and carrying on committed what followed without what came before, most databases having rolled that back.
- DefaultLocalEntityConnection.commitTransaction() bug fixed, now throws the failure which aborted the transaction on PostgreSQL, where, the failure having been caught, the transaction was rolled back without an exception.
- DefaultLocalEntityConnection bug fixed, an entity with a generated key with a quoted name can now be inserted on Oracle and Db2, where the insert failed, asking for the key by its name without the quotes.
- SelectQueries bug fixed, OrderBy.NullOrder can now be used on MariaDB, MySQL and SQL Server, where the select failed, NULLS FIRST and NULLS LAST being a syntax error, and NULLS_FIRST on Derby when the rows are distinct or grouped, where it was ignored.
- DefaultLocalEntityConnection bug fixed, an entity whose only value is generated can now be inserted on every database, where it could on H2, MariaDB and MySQL only.
- DefaultLocalEntityConnection bug fixed, a lock timeout on Db2 and Derby, and a failed conversion or an error in a trigger on SQL Server, now fails the open transaction, as a deadlock does, where catching it and carrying on committed what followed without what came before, the database having rolled that back.
- SelectQueries bug fixed, a select can now be ordered by a subquery column on Db2, where it failed.
### is.codion.framework.json.domain
- CustomConditionSerializer, CustomConditionDeserializer bug fixed, the columns of a custom condition now carry their entity type, where they were taken for columns of the condition's entity, one on another entity's column failing, or getting a column of the same name.
- ConditionSerializer, ConditionDeserializer, support for ForeignKeySubqueryCondition added.
- ConditionSerializer, ConditionDeserializer, support for ColumnSubqueryCondition added.
### is.codion.framework.server
- LocalConnectionHandler bug fixed, a connection is now idle from when its last call ended, where it was from when it started, a call taking longer than the idle timeout possibly getting the connection disconnected as soon as it was done, a transaction open on it rolled back.
- LocalConnectionHandler bug fixed, without a connection pool, the connection replacing one which has gone bad now has its auto-commit disabled, where a transaction was not rolled back on H2, each statement already committed, and every operation failed on PostgreSQL.
### is.codion.framework.model
- DefaultEntityConditions, an additional condition is no longer combined with all() while no condition model is enabled, being the only one, whatever its conjunction.
- AbstractEntityEditor bug fixed, a persistent value now gets its default value in a new or cleared editor, there being none to persist, where it got null, a default value given to a foreign key, those being persistent by default, never applying.
- AbstractEntityEditor bug fixed, every state is now up to date before the first one is notified, where one combined from two of them, exists() and present() of a value for example, could go off and on again when an entity was set or a value edited, a focused component enabled by it losing the focus, as modified() could with a detail editor.
- AbstractEntityEditor bug fixed, modified() no longer goes on and off again as an existing entity with a detail editor is replaced by its defaults, cleared or deleted, the detail being present by its default values, or always.
- AbstractEntityEditor bug fixed, a detail editor whose detail is deleted when its master is updated is now emptied as when no detail is found on load, according to EditorLink.Builder.clearEmpty(), the persisted values excluded, where it got its default and persisted values, which could make the detail present again, leaving the master modified, the next update inserting it.
- AbstractEntityEditor bug fixed, an asynchronous detail load throwing a CancelException now clears the detail editors, as one which fails does, where they kept the details of the previous entity.
- AbstractEntityTableModel bug fixed, an insert, update or delete made while the table is being refreshed is no longer undone in the table once refreshed, an update reverting to the previous values, in the editor as well.
- DefaultEntityComboBoxModel bug fixed, an insert, update or delete made while the model is being refreshed is no longer undone in the model once refreshed.
- AbstractEntityEditor bug fixed, a detail load which fails now clears the detail editors when executed by an editor overriding execute(), as when a listener throws an exception while the details are being set asynchronously, where they kept the details of the previous entity.
- AbstractEntityEditor, details are now loaded one at a time, a superseded load left to finish and those between not performed, where each was, queueing up on the connection as the selection moved.
- AbstractEntityTableModel bug fixed, refreshing the entity in the editor now updates the selected row as well, where it kept the previous values, putting them back into the editor once selected again.
- EntityPersistence may now refuse an operation by throwing an UncheckedEntityValidationException, EntityEditor.insert() and update() throwing the EntityValidationException it wraps.
- DefaultPersistenceEvents, inserted(), updated(), deleted() and persisted() no longer notified when there are no entities.
- EntityEditor.EditorEntity bug fixed, a listener or consumer setting another entity now supersedes the notification in progress, as for Value, where those after it heard the entity replaced last.
- EditorValue.set() now throws an exception for an existing entity which does not hold the value, a column not selected by default for example, see populate(), where the value was taken for the one loaded, not saved, or reported as modified by someone else and dropped when merging.
- AbstractEntityEditor bug fixed, all the values of an entity being inserted are now validated, whether it exists or not, where only the modified ones were for one which does, one created with a primary key value, or an existing one being copied into a new row.
- AbstractEntityTableModel bug fixed, an entity in the editor without being selected, a newly inserted one for example, is now given the fresher values its row receives, where updating it was refused as modified by someone else, an invoice whose total had changed by adding a line for example.
- AbstractEntityTableModel bug fixed, refreshing no longer sets the selected entity in an editor holding another one, a newly inserted copy of it for example, discarding an edit of that one in progress.
- AbstractEntityTableModel bug fixed, the selection is now restored when the editor refuses another entity, the user choosing not to lose unsaved modifications for example, where the entity refused stayed selected, its details then displayed along with the one being edited.
- EntityEditor.insert(boolean) and EditorTasks.insert(boolean) added, specifying whether the editor is reset once the entity has been inserted, which is before the after insert events are fired, as when deleting.
- AbstractEntityTableModel bug fixed, an entity inserted is now selected if the editor still holds it, where the detail models did not notice the editor being cleared later on, still displaying its details, those entered for the next one added to it.
### is.codion.swing.framework.ui
- EntityApplication bug fixed, an uncaught exception is now logged once the application has exited, where it was displayed, a table being refreshed while exiting leaving an error dialog and the application running.
- EntityEditPanel.InputFocus bug fixed, a spinner now receives the focus when requested, as the initial component or after insert for example, where the focus stayed where it was.
- EntityTableCellEditors bug fixed, the items of a foreign key combo box are now available as the first edit of its column begins, where they were still being refreshed when the key beginning it was typed, that key being lost and the wrong item possibly selected.
- EntitySearchField.pending() added.
- EntityTableCellEditors bug fixed, text typed into a table cell with a search field is now searched for before the edit ends, where the edit ended with the previous value.
- EntityTablePanel.Config.surrendersFocusOnKeystroke() removed.
- EntityTablePanel, typing in an editable cell no longer begins an edit by default, FilterTable.Builder.autoStartsEdit(true) bringing it back, F2 and a double click still doing so.
- EntityMergePanel bug fixed, the columns are now wide enough for their values, up to a maximum, where a date and time, for example, was cut off.
- EntityEditPanel bug fixed, Use theirs, when an update fails, the entity modified by someone else, now updates the row in the table as well, where the next edit could be refused for the same reason.
- EntityEditPanel, EditAttributePanel and EntityTablePanel, an UncheckedEntityValidationException is now handled as an invalid entity is, its message displayed, where an exception dialog was displayed and an error logged.
- EntityEditPanel.insert(), update() and their commands now handle a validation failure, as they do any other, where they threw an EntityValidationException.
- EntityEditPanel.InsertCommand.Builder.onInsert() now called after the panel is cleared, where what it put into the editor was cleared, unless persisted.
- EditorComponents bug fixed, text which is no value yet, a date half typed or a search not performed for example, is now cleared when the entity being edited changes, where it was still there for the next one, or a new one.
- EntityDialogs.editEntityDialog() bug fixed, an entity without all its values, a combo box or search model selecting some of the attributes only for example, or without the entities it references, one from a foreign key value for example, is now refreshed, where the fields showed no value, an edit of one not saved.
- EntitySearchField bug fixed, a search being performed is now cancelled when the value of the field is set, the entity being edited changing for example, where what it found was then selected for the next one.
- EntityPanel.initialFocus() added, the component receiving the initial focus, the table instead of the edit panel for example, or a component displayed in place of a table.
- EntityEditPanel bug fixed, now cleared after insert before the after insert events are fired, where inserting a copy of the selected entity also cleared the reference to the one inserted from the detail panels, ForeignKeyModelLink.clearValueOnEmptySelection() being true.
### is.codion.tools.generator.domain
- DomainSource bug fixed, a table or column name which is no Java identifier, having a space or a hyphen, starting with a digit or a Java keyword, no longer fails the generation, now PER_CENT, _2nd and package_ for example, and the column is no longer excluded.
- DomainSource bug fixed, the description of an entity type in the i18n properties no longer starts with an equals sign.
### is.codion.tools.generator.model
- DomainGeneratorModel.SchemaColumns and EntityColumns no longer implement TableColumns, containing the column identifiers only.
### is.codion.tools.loadtest.model
- DefaultLoadTestModel bug fixed, searching for or copying a value in the Created column of the application table now uses the one displayed, now being formatted by the table model, where only the cell renderer did so.
### is.codion.tools.loadtest.ui
- ScenarioPanel bug fixed, typing a weight into the table now sets it, where the first digit was lost.
### is.codion.tools.monitor.model
- ServerMonitor.DomainColumns, ReportColumns and OperationColumns, SessionMonitor.RemoteSessionColumns and SessionUserMonitor.UserHistoryColumns no longer implement TableColumns, containing the column identifiers only.
- SessionMonitor bug fixed, searching for or copying a value in the Created column now uses the one displayed, now being formatted by the table model, where only the cell renderer did so.
- ConnectionPoolMonitor bug fixed, a failed reading, the server being unreachable for a moment for example, no longer stops the statistics from being updated.
### is.codion.tools.swing.mcp
- SwingMcpServer bug fixed, now listens on the loopback address only, where it listened on every network interface, without authentication.
- SwingMcpServer bug fixed, the requests of web pages are now refused, where a page open in a browser could control the application.

## 0.18.99
### is.codion.common.model
- ProgressReporter.maximum() and message() added, a task setting its maximum as it goes, 0 rendering its progress indeterminate, so it may move through stages, each with its message, where the maximum was the task's own, fixed before it ran, and a message was published as an intermediate result; ProgressWorker.Progress added, the onProgress() handlers now getting the progress, its maximum and its message as a whole, where they got the progress alone; ProgressTask.maximum() and ProgressResultTask.maximum() removed.
- ProgressReporter.cancelled() added, for a task to notice a cancel between its steps without being interrupted, which a task using a database connection must not be.
- ProgressReporter.cancellable() added, a task declaring whether it may be cancelled now, false for a stage it must finish once begun, Progress.cancellable() carrying it.
- FilterTableModel.TableColumns.formatted() now formats LocalTime, LocalDate, LocalDateTime, OffsetDateTime and Instant by the LocaleDateTimePattern patterns by default, the offset ones in the JVM's zone, where it used toString().
- DefaultFilterModelItems, DefaultFilterComboBoxModel, add(), remove() and replace() no longer process empty collections.
- TableConditions.enabled() removed.
- ProgressWorker.Progress.message() now returns Optional.
### is.codion.common.rmi
- Server.Locator no longer asks a server for its information, a round trip, where no port is required, connectionsAvailable() proving the server reachable.
- AbstractServer bug fixed, connect() now creates a connection outside the monitor guarding the connections, where a connection being created, waiting for a pooled database connection, kept every http request waiting for it, a client in a transaction holding the last pooled connection included, the server then stalled until the pool's check out timeout, for each connection created.
### is.codion.framework.domain
- Column.Generator.columnDefault() renamed defaulting().
### is.codion.framework.db
- AbstractEntityConnection.close() no longer checks the underlying connection before closing it, a round trip over RMI, asking only when closing it fails.
- AbstractEntityConnection.validates() and retryable() added, a transport which tells an operation failing for its connection having gone bad without having run, running it again once on a new connection, outside a transaction, rather than validating the connection before an operation.
### is.codion.framework.db.http
- HttpEntityConnection now connects with one request, where it made two, both asking the server whether a transaction is open.
- HttpEntityConnection bug fixed, a request interrupted is no longer logged as an error with its stack trace, the interrupt now reported as an InterruptedIOException, where an IOException hid it.
- HttpEntityConnection no longer validates the underlying connection before an operation, which never goes bad, the server replacing a session lost from the request itself.
- HttpEntityConnection, an exception the server answers a request with, a database refusing a write for example, is now logged at DEBUG, the server having logged it where it failed, where it was logged as an error with its stack trace.
- HttpEntityConnection, a request the server does not answer, refused, not routing, an unknown host or a timeout, is now logged at WARN, naming the server, without its stack trace, where it was logged as an error, the JDK's ConnectException with no message.
- HttpEntityConnection now reads a response as it arrives rather than whole into memory first, a response carrying 30.8 MB of images read in 56 MB of heap, where it needed 160 MB, an interrupt or a timeout while reading it recognized as one, wrapped by the parser.
- HttpEntityConnection bug fixed, on Android an interrupt reaching the thread while it waits for an answer, which HttpURLConnection does not notice there, now fails the next request, not sending it, where checking its pooled connection cleared the interrupt and sent the request after all; on a desktop JVM, whose HttpURLConnection ignores an interrupt, likewise.
- HttpEntityConnection bug fixed, close() on an interrupted thread, a cancel, no longer fails, closing without a request, the session left to the server's idle timeout, where it failed at once, the request refused, the connection left open.
- HttpEntityConnection bug fixed, on Android an interrupt, a cancel, now aborts a request waiting for an answer or reading one, where it waited for data, until the socket timeout where none came, a stalled download for example, and closing a response on an interrupted thread now keeps the interrupt, where reading off the rest of the response cleared it; on a desktop JVM without java.net.http, an interrupt now aborts a request waiting for an answer.
- HttpEntityConnection bug fixed, in serialized mode an error answer without a body, a proxy's 502 say, now fails with a DatabaseException naming the status, as in json mode, where it failed with a NullPointerException.
- HttpEntityConnection bug fixed, on JDK 26 and later the socket timeout no longer bounds the response as a whole, which HttpClient's request timeout came to cover, a download outlasting it failing every time, bounding the wait for the response, as up to JDK 25.
- HttpEntityConnection bug fixed, where java.net.http is present, a desktop JVM, the socket timeout no longer bounds sending a request as a whole, an upload outlasting it failing every time, bounding each pause in sending it, the wait for the response timed from its end.
- HttpEntityConnection, where java.net.http is present, a desktop JVM, a response stalled midway now fails as a timeout once nothing more of it has arrived within the socket timeout, as on HttpURLConnection, where it waited for as long as the connection stayed open.
- HttpEntityConnection, on Android, or where java.net.http is absent, a request stalled midway now fails as a timeout once nothing more of it has been sent within the socket timeout, where it waited for as long as the connection stayed open.
- HttpEntityConnection now serializes a request into one buffer, its bytes no longer copied out, a json request no longer becoming a String first, nor a tree for a function, procedure or report, a 16 MB function parameter costing the calling thread 78 MB as json, where it cost 96 MB, and 59 MB serialized, where it cost 75 MB.
- HttpEntityConnection, on Android, or where java.net.http is absent, a request is now sent as it is serialized, one outgrowing its first 64 KB in chunks, rather than whole from memory, a 24 MB request costing the calling thread under 1 MB to send, where it cost 65 MB; a request failing to serialize midway is broken off, the server never taking it for whole.
- HttpEntityConnection, where java.net.http is present, a desktop JVM, a request is now sent as it is serialized, one outgrowing its first 64 KB streamed, rather than whole from memory, a 24 MB request costing the calling thread 24 MB to send in short-lived parts, where it cost 89 MB, and a 256 MB one sent within a 32 MB heap; a request failing to serialize midway is broken off, the server never taking it for whole.
- HttpEntityConnection bug fixed, where java.net.http is absent, a request with a body refused for its credentials, a session the server lost re-created with a password since changed say, now fails with an AuthenticationException, where it failed with a DatabaseException naming the status, HttpURLConnection dropping the body of a 401 for a request it streams.
- HttpEntityConnection bug fixed, in serialized mode an error answer that is not a serialized exception, a proxy's error page, a 413 or 502 say, now fails with a DatabaseException naming the status and carrying the page, as in json mode, where it failed with a StreamCorruptedException, "invalid stream header".
- HttpEntityConnection.close() after a request the server left unanswered, out of reach or not answering in time, no longer sends a request of its own, which waited as long, the session left to the server's idle timeout as on an interrupted thread, a phone's stalled sync failing after 146 s where it failed after up to 270 s.
- HttpEntityConnection, where java.net.http is present, an interrupt while waiting for the response now fails with an InterruptedIOException naming the url, "Interrupted: url", as where it is absent, where its message was null.
- HttpEntityConnection bug fixed, where java.net.http is present, a desktop JVM, a server not reached, refused, now fails naming the server, "Unable to connect: http://localhost:8080", or the JDK's own reason from JDK 26, "Connection refused: http://localhost:8080", where on JDK 25 and earlier it failed with a message-less ConnectException, a client showing "RuntimeException"; a connect timeout names the server as well.
- HttpEntityConnection bug fixed, in json mode dependencies() now looks up the entity types it returns among the definitions, where it defined the ones not yet defined, the domain class defining one, initialized later, then failing, the entity type already defined without a resource bundle; the columns of an EntityModifiedException likewise.
### is.codion.framework.db.rmi
- RemoteEntityConnection no longer validates the connection with a round trip before an operation, an operation failing for the server no longer knowing the connection, or not being reachable, running again on a new one instead, the failure no longer logged as an error.
- RemoteEntityConnection, an exception a remote call fails with on the server, a database refusing a write for example, is now logged at DEBUG, the server having logged it where it failed, where it was logged as an error with its stack trace.
### is.codion.framework.json.domain
- EntityObjectMapper bug fixed, a byte array over 15 MB, or a string over 20,000,000 characters, is now read, where Jackson's default limit to the length of a string refused it, the base64 of a 24 MB image failing a device's push, and would have failed every pull of it.
- EntityObjectMapper now reads an entity as it arrives, each value deserialized from the stream rather than through a tree, a byte array decoded from its base64 rather than read into a String first, an entity with a 24 MB byte array allocating 48 MB to read where it allocated 176 MB, a phone now pulling a 40 MB image, which ran it out of memory; values arriving before the entity type are read through a tree as before, and an entity without its type now fails as a MismatchedInputException, where it failed with a NullPointerException.
- EntityObjectMapper bug fixed, a condition naming an entity type the domain lacks no longer defines it, where the domain type kept every such name, a server one for each such condition it received.
- EntityObjectMapper now recycles Jackson's buffers through a pool shared by the threads, JsonRecyclerPools.sharedBoundedPool(), where Jackson's default kept them for each thread, a server handling each request on a virtual thread allocating them anew for every request, an eighth of what it allocated over json http under load, now nothing.
### is.codion.framework.model
- AbstractEntityTableModel.onUpdate() now excludes entities of different types when replacing.
- EntityQueryModel.conditionRequired() and conditionEnabled() replaced by EntityConditions.required(), its predicate() deciding which condition is required, tested as each query is prepared.
### is.codion.framework.server
- EntityServer, entities() and transactionOpen() are no longer counted as requests, nor their latencies recorded, the http service asking for both with every json request, where a client counted three requests for each operation over json http, two over serialized http, and one over rmi.
### is.codion.framework.servlet
- EntityService bug fixed, a response failing to be serialized as json, a value it has no serializer for for example, is now answered as the server's internal error and logged as one, where it was taken for the client's bad request, logged at DEBUG.
- EntityService now writes a response as it is serialized, rather than whole in memory first, a response carrying 31.6 MB of images allocating nothing more to write, where it allocated about 210 MB as json and 140 MB serialized; a response failing to serialize after its first 32 KB has been sent is broken off, which the client fails to read, where it was answered with the exception.
- EntityService now reads a json function, procedure or report request as it arrives, the parameter deserialized from the stream rather than through a tree and a String, a 16 MB parameter allocating about 80 MB where it allocated about 210 MB; a request naming no operation is refused as the client's bad request, where it failed as an internal error.
- EntityService bug fixed, a request the client stopped sending, broken off or cancelled, is now logged at DEBUG as the client gone and answered with a bare 400, where it was logged as an internal error with its stack trace in serialized mode, and as the client's bad request in json mode, Jackson wrapping it.
- EntityService, the part of a response held back now grows as it is written, up to 32 KB, where 32 KB were allocated for every response, however small, a tenth of what the server allocated over json http under load, now under 4%.
- EntityService, Jetty's request header cache is now disabled, which held 96 KB for each open connection, 290 MB of a server's heap with 3000 clients connected, now 16 KB a client all told, where it was 119 KB.
### is.codion.swing.common.ui
- ProgressWorkerDialogBuilder, the progress bar now follows the task's progress, its maximum and its message, and no longer shows what the task publishes as its message, indeterminate() and maximum() removed; ProgressDialog.setMaximum() added, 0 rendering the progress bar indeterminate, as ProgressDialog.Builder.maximum(0) now does, where it rendered it determinate.
- ProgressWorkerDialogBuilder.cancellable() and interruptible() added, a cancel button enabled while the task's progress is cancellable, interrupting the task's thread where interruptible.
- FilterTable.ScrollTo bug fixed, centring on the row or the column alone, CenterOnScroll.ROW or COLUMN, now leaves the cell in view, where the axis not centred scrolled as far again past the cell, out of view.
- FilterTableColumnModel.ColumnSelection bug fixed, identifiers() now names the selected columns after a column is hidden, where those right of it were named by the columns left of them, FilterTable.Copy.rows() copying the wrong columns where columns are selectable.
- FilterTableCellRenderer bug fixed, a tool tip function now applies to a wrapped renderer or component, where it was set on the renderer's own label, unused, and the cell had no tool tip.
- FilterTableCellEditor bug fixed, a key typed with Shift now begins an edit by default, where it did not, 'Anna' typed into a cell giving 'nna' and 'ANNA' nothing.
- FilterTableSearchModel.Results.contains() now looks the cell up in a set, where it scanned all the results for each cell painted, a search notifying its results once, where it notified once per result, DefaultRowColumn.hashCode() no longer the sum of the row and column.
- FilterTable.ScrollTo bug fixed, scrolling to the rows added to the selection now tests and moves by the rows alone, where a view scrolled sideways was pulled back to the lead column, or the first, when a filter or a sort moved the selected row, even one in view; a header click no longer selects its column, which worked around it.
- FilterTableCellEditor bug fixed, an edit no longer stops while its text component holds text and no value, a date half typed or a number's sign alone, where it stopped with null, written to the database in an entity table where the column is nullable; a press outside the table cancels such an edit.
- FilterTableCellRenderer bug fixed, a cell now shows the value as the table model formats it by default, TableColumns.formatted(), where the temporal types were formatted by the locale patterns while the search, the copy, the export and a String filter read the model's toString(), a search for what a date cell showed finding nothing.
- FilterTableColumnModel bug fixed, a hidden column now keeps its place, one order kept of all the columns, where it was shown before the first column still visible of those right of it when hidden, columns hidden and shown in the same order coming back swapped, and a column moved meanwhile misplacing it.
- FilterTable bug fixed, a press or a key ending an edit which moves or filters out its row, the column sorted or filtered, now ends it before the row pressed or the focused cell is read, where a click selected, and a double click edited, the row moved into the place of the one clicked, and Tab went to the first column, a key typed then written there.
- FilterTable bug fixed, a column resized from the keyboard is no longer left the header's resizing column, the next change of the table's width going to the columns after it alone in an auto resize mode, and a headerless table no longer throws NullPointerException, its column resized by the preferred width.
- FilterTableColumnModel bug fixed, the column selection has no lead or anchor once every column is hidden, where the JDK left both at 0, the copy cell control enabled and FilterTable.Copy.cell() and column() throwing ArrayIndexOutOfBoundsException.
- FilterTable bug fixed, Escape no longer begins an edit when nothing is being edited, where the JTable, its cancel action disabled, took it as a key not bound, a second Escape after a cancel opening an editor.
- FilterTable.Copy bug fixed, cell() now copies the focused cell, where it copied the cell of the first row selected in the focused column.
- FilterTable bug fixed, typing in the search field now scrolls to the first result as it makes it the current one, where the view stayed put, Enter then going to the second result unseen.
- FilterTable bug fixed, a column moved from the keyboard now scrolls the view sideways only, as when its header is dragged, where the view also jumped to the first selected row, or to the top with none selected.
- FilterTable.ScrollTo bug fixed, column() now scrolls sideways only, where it also scrolled the row cut at the top of the view into it, each time a filter field gained the focus.
- FilterTableCellRenderer bug fixed, with SET_BORDER disabled, a check box or wrapped component given a search result border now gets its own border back for the cells after it, where the search result border stayed on every cell rendered after a result.
- FilterTableHeaderRenderer bug fixed, the header of a column whose cell renderer is neither a label nor a button is now centered, where it took the alignment of the header rendered before it.
- FilterTable bug fixed, createToggleAutoResizeModeControls() no longer adds a listener to the table each time it is called, its controls sharing states created on first use, where each call's controls were held by the table for its lifetime.
- FilterTable bug fixed, the selection mode now applies to the columns as well, set via setSelectionMode() or the single selection state, as in a JTable, where single selection with cell selection let Shift select several columns.
- FilterTable.Builder, the cell renderer factory is no longer asked for a column given a renderer of its own, as with the cell editors, where it was asked for every column and its renderers discarded.
- FilterTable bug fixed, a row resized to fit its editor is now set back once the edit ends wherever the row has moved, every row set to the table row height, where the row at its former index was, a row inserted above it leaving it tall.
- FilterTable bug fixed, the rows painted to fill the viewport now start below the last row, where they were placed by the table row height, painted over the last row while a taller one was being edited.
- FilterTable bug fixed, the preferred viewport height for Builder.visibleRows() is now the height of that many rows, where it added a row margin to each row, the row height including it already, under Metal one pixel a row.
- FilterTable bug fixed, a header click now sorts the column clicked in a right to left table, where it sorted the column at the mirrored position, the first column's header sorting the last.
- FilterTable.Builder.cellEditor() type parameter removed, unused, the identifier not typed.
- FilterTableColumnModel bug fixed, a locked model's visible().set() and reset() now reorder the columns, as locked() allows, where they threw for a change of order alone, a change of visibility refused before anything is moved.
- FilterTableColumnModel.VisibleColumns.set() and reset() now leave the column selection as it was, the anchor and the lead kept on their columns, where the first column was selected, replacing the selection.
### is.codion.swing.framework.ui
- EntityTablePanel no longer allows editing of non-selected columns by default, the current value required for both modified() and optimistic locking.
- EntityTablePanel bug fixed, the reset columns control now returns to the arrangement the panel came with, before any preferences were applied, where it showed every column in the domain's order, those hidden in code included; a column new since the preferences were stored stays hidden where the panel came with it hidden, where it was shown first regardless.
### is.codion.tools.monitor.model
- ConnectionPoolMonitor, pool snapshot graph caption fixed.

## 0.18.98
### is.codion.common.i18n
- Hreinsa mnemonic changed from E to H, conflicted with Eyða.
### is.codion.common.model
- Refresher.Builder, Items.Builder and the builders of the filter table, list and combo box models, their Swing counterparts included, items(ItemSource) renamed source(), a Kotlin lambda being ambiguous between it and items(Supplier).
- FilterModel.Items.filter() bug fixed, the rows removed or added and the rows updated are now reported, where a change of all rows was, which a JTable answered by clearing the selection before it was restored, notifying the selection listeners twice, an entity table model resetting its editor, losing an edit in progress, and refreshing its details twice. IncludedItems.ItemsListener.changed() removed.
- FilterModel.Items.clear() bug fixed, the selection is now cleared with the items, where the common selection, with no view removing the indexes deleted, was left holding them.
- FilterModel.Items.set() bug fixed, the items are now validated before the current ones are cleared, where an invalid item left the model empty.
- FilterModel.Items.add() bug fixed, in a sorted model the included items now notify once, sorted, where they notified twice, first with the items appended unsorted.
- FilterModel.IncludedItems.set(int, Object) bug fixed, a selected item replaced now stays selected as its replacement, the selection notified with it, where the selection was not notified, and in a JList the row was deselected. The included items are now sorted after, and a replacement not included is excluded, where it was refused.
- FilterModel.Items bug fixed, items equal by the sort are now in the order of the items, where they kept the order they were in, a previous sort's until a filter or a refresh.
- FilterTableSort bug fixed, ColumnSortOrder.priority() is now the position among the columns sorted, where a column added again or set unsorted left the priorities of the ones after it as they were, the table header sizing their arrows by them.
- FilterComboBoxModel bug fixed, removing the selected item now moves the selection before the included items notify, and replace() now sorts the items before the selection notifies, where a listener saw the removed item still selected, or the replacement not yet in place.
- FilterComboBoxModel bug fixed, replace() now clears the selection when the selected item is replaced by one excluded with filterSelected enabled, as filtering does, and leaves items equal by the sort in the order of the items, where the excluded replacement stayed selected, and ties kept the order a previous sort left them in.
- FilterComboBoxModel bug fixed, a refresh now selects the refreshed instance of a selected item which is excluded, as it does an included one, where the selection kept the instance from before the refresh.
- FilterComboBoxModel bug fixed, a refresh or a replace() leaving the same item selected, another instance of it, no longer notifies changing(), the selection not changing, where a listener vetoing a change made the refresh throw, leaving the selection empty but present and the items unnotified.
- FilterComboBoxModel bug fixed, set(), filter(), remove() and replace() now notify the included and excluded items when a listener vetoes the selection change following them, where the items changed unnotified, a combo box still listing an item removed.
- FilterComboBoxModel bug fixed, add(Collection) and remove(Collection) now add and remove the items in one pass, sorting and notifying once, where each item was added or removed on its own, adding 1,000 items to 10,000 taking 20 seconds and the selection moving through items being removed, and add() of an item equal to one in the model now replaces it, as replace() does, where it was ignored, or replaced and moved in case the predicate excluded one of them.
- FilterComboBoxModel.ItemComboBoxModelBuilder bug fixed, an item model now selects among its current items, where it selected among the items it was built with, an item added later selecting none, and an item replaced selecting the one it replaced.
- FilterTreeModel.Nodes.replace() bug fixed, replacing a node with a different item now notifies Expansion.expanded() of the expanded paths it carries over to, where they were expanded silently.
- FilterComboBoxModel bug fixed, replace() now refuses a replacement which would leave two equal items with IllegalArgumentException, the items being distinct, where both were kept, the excluded items holding only one of them and a removal leaving the included items and the items disagreeing.
- FilterComboBoxModel.ItemFinder removed, selector() now takes a Function returning the value of an item, setting a value selecting the first item with an equal one.
### is.codion.swing.common.model
- FilterListSelection bug fixed, changing() is now notified only when the selected indexes are to change, and once, where a click on a selected row, moving across its cells and clearing an empty selection notified it, and an addition in single selection notified it twice.
- FilterListSelection bug fixed, under single selection only the highest of the indexes given is now selected, as by the common selection, where the last one added was, depending on what was selected before, and a restore no longer notifies changing().
- SwingFilterListModel bug fixed, items updated are now reported as contents changed, where they were reported as removed and added again, a JList deselecting them, and the size not matching the events in between.
- FilterListSelection bug fixed, setSelectionMode(SINGLE_INTERVAL_SELECTION) under single selection now sets that mode, where it ended in MULTIPLE_INTERVAL_SELECTION.
- FilterTreeSelection bug fixed, changing() is now notified only when the selected paths are to change, where a click on a selected node, adding a selected path and clearing an empty selection notified it.
### is.codion.swing.common.ui
- FilterTable bug fixed, an edit in progress is now cancelled once a change of the rows leaves another row at its index, or none, where the value was set in whichever row was there, an entity table updating the wrong entity.
- ComboBoxBuilder and ItemComboBoxBuilder bug fixed, the popup of a combo box over a SwingFilterComboBoxModel now keeps highlighting the selected item when the items change, where it kept highlighting the row, then holding another item, which Enter selected.
- NumberField bug fixed, a fraction digit typed beyond the maximum is now dropped leaving the text as it was, where it removed the trailing zeros before it, 1.00 becoming 1 and the next digit typed an integer digit, 1.005 typed ending as 15.
- NumberField bug fixed, the exponent symbol is now refused unless the format writes it, where E typed between the digits of 51 left 50, and a pasted 1E200000 was formatted as a number of that many digits, on the Event Dispatch Thread.
- TemporalField bug fixed, a value set now reads back as itself while the text is as it was set, where it was read from the text, without what the pattern does not show, the seconds of a timestamp or the century of a two-digit year, which a field updating on focus lost then wrote back when left, nothing typed.
- TemporalField bug fixed, a two-digit year with the digits of the year of the value being edited is now that year, where it was always of 2000 to 2099, the day of a date in 1985 typed over moving it to 2085, the text the same.
- TemporalField bug fixed, a date or time which does not exist, a day beyond the end of its month or 24:00, is now no value, as day 32 is, where 31-02 was read as the last day of February and 24:00 as 00:00, of the next day in a date and time, the text left as typed.
- CalendarPanel bug fixed, a double-click on a day of the previous or next month now moves to that day, where the second click selected the day then under the mouse, in the month moved to or the one beyond it, closing a calendar dialog with that date.
- CalendarPanel bug fixed, a LocalDateTime in an hour the zone of the JVM skips is now shown as it is, where it was moved an hour on, a calendar dialog confirmed returning that time.
- NumberField bug fixed, the caret now stays by the digits it was by after an edit, where it was moved by the change in the number of grouping separators, those after it included, and not by a zero added or removed in front, a digit typed next then refused or landing a place off.
- NumberField bug fixed, a text pasted or set with a grouping separator out of place, not between a digit and a group of digits of the integer part, is now refused, throwing IllegalArgumentException, where the separator was ignored, a pasted 1234.56 becoming 123456 where the grouping separator is a period, and 1,5 becoming 15 where it is a comma.
- NumberField bug fixed, a deletion leaving a grouping separator last, or last before the decimal separator, is now applied, where it was refused, the text being parsed without its grouping separators.
- NumberField bug fixed, a period or a comma typed is now taken as the decimal separator whatever the separators of the format, with convertGroupingToDecimalSeparator, the default, where only the grouping separator was, the period of a numeric keypad being refused where the format groups with a space or an apostrophe, 1234.5 typed becoming 12 345.
- NumberField bug fixed, a minus sign can now be typed where the negative prefix of the format is a minus sign with direction marks, in Hebrew, Arabic and Persian locales among others, and the sign is removed along with its marks, where the minus sign was refused, and a negative number could not be emptied with backspace.
- NumberField bug fixed, set() of a Double which is not a number or is infinite now shows no text, where the text was left as it was, the field showing the number set before.
- TemporalInput bug fixed, Builder.updateOn() now specifies when its value is updated, UpdateOn.FOCUS_LOST updating it when the field loses the focus, where it was always updated when the value changed.
- TemporalField.set() and TemporalInput.set() now take the temporal type of the field, as get() returns it and NumberField.set() takes its number type, where they took any Temporal.
- TemporalField bug fixed, a date and time selected in the calendar now keeps the seconds of the value, where they were set to zero, the calendar having hours and minutes only.
- CalendarPanel bug fixed, date().set() now leaves the time as it is, as selecting today does, where it set the time to 00:00.
- NumberField.Builder.convertGroupingToDecimalSeparator() renamed lenientDecimalSeparator(), NumberField.CONVERT_GROUPING_TO_DECIMAL_SEPARATOR renamed LENIENT_DECIMAL_SEPARATOR, its key now is.codion.swing.common.ui.component.text.NumberField.lenientDecimalSeparator, a period and a comma being converted along with the grouping separator.
- UpdateOn removed, along with TextComponentBuilder.updateOn(), TextInput.Builder.updateOn(), TemporalInput.Builder.updateOn() and the AbstractTextComponentValue constructor taking it, the value of a text component now always updated when its text changes, a field updating on focus lost having written back what it showed when left, nothing typed, a number rounded to the fraction digits shown, and a value set through its component value not notified until then.
- TemporalField bug fixed, an OffsetDateTime or an Instant now keeps the seconds its pattern does not show when another date and time is selected in the calendar, as a LocalDateTime does, where they were set to zero.
- CalendarPanel bug fixed, a change of more than one of the year, month, day, hour, minute and zone, when a value is set, a key moves it or a day of another month is clicked, is now notified once, where each was notified on its own, with dates never set, the 31st of January 2025 and the 28th of February on the way from the 31st of January 2024 to the 10th of February 2025.
- CalendarPanel bug fixed, the focus now follows the selected day only when it is within the panel, or a day is clicked, where a date set took the focus from wherever it was, and building a panel cleared the focus owner of the application.
- TemporalField bug fixed, a value of a year before the common era shown with a two-digit year now keeps its year when edited, where it became a year of 2000 to 2099, its two digits being those of the year of the era, 45 for the year -44.
- NumberField bug fixed, an exponent typed or pasted into the number is now refused where the format has the exponent symbol in its prefix or suffix only, a currency code for one, where it was read, 1E2 becoming 100.
- TemporalField bug fixed, a formatter without a zone, set with Builder.dateTimeFormatter(), is now given the zone of the JVM for an Instant, and for an OffsetDateTime unless the pattern shows an offset, as the formatter of a pattern has, where set() threw for an Instant and an OffsetDateTime was shown in its own offset and read in the zone of the JVM, an edit moving it by the difference.
- TemporalField.Builder.twoDigitYearBase(), TemporalInput.Builder.twoDigitYearBase() and TemporalField.TWO_DIGIT_YEAR_BASE added, the first of the hundred years a two-digit year typed is of, 2000 by default, 1940 for 1940 to 2039.
- NumberField bug fixed, a minus sign typed in place of the zero before a decimal separator with nothing after it now gives a negative zero, where it was refused in the locales where the minus sign has direction marks.
- NumberField bug fixed, a zero typed last in the fraction is now shown as the format writes it where a locale has digits of its own, Arabic and Persian among others, and a zero of those digits typed there is kept, where the zero of the keyboard stayed as typed until another digit followed, and the zero of the locale was dropped.
- NumberField now reads and writes its text itself, the format supplying the symbols and settings, where the text was parsed by the format, formatted and what that lost put back; a Double typed with more digits than it holds is now shown as typed, where its digits were replaced by those of the Double.
- NumberField now writes the prefix and suffix of its format, as it does the grouping separators, a percent or a currency format now being typed into from empty, where only a value set could be edited.
- NumberField.set() now rounds a number to the maximum fraction digits with the rounding mode of the format, as the format does, where the digits beyond them were dropped, and shows it with the minimum fraction digits of the format, which are no longer added while typing, where 12.5 typed became 125.
- NumberField.Builder.build() now throws IllegalArgumentException for a scientific format, which was read and written with the exponent as typed, and for a format which is not a DecimalFormat, where it threw UnsupportedOperationException or ClassCastException.
- Parser no longer public, nothing public having taken or returned it.
- TemporalField bug fixed, an OffsetDateTime typed in a field whose formatter has an offset for its zone, ZoneOffset.UTC for one, is now brought to the offset of the value being edited, as in any other zone, where it got the offset of the zone.
- NumberField bug fixed, the caret is now kept before or after a minus sign which has direction marks, in Hebrew, Arabic, Persian and Pashto locales among others, the arrow keys stepping over it as one, where the caret stopped among the marks, without seeming to move, and a digit typed there was refused.
- NumberField refactored, the caret is now placed as the text is read and written, in one pass, where the edited and the written text were compared afterwards.
- NumberField.Builder.errorFeedback() and NumberField.ERROR_FEEDBACK added, true by default: a character typed which is refused, or which leaves the text as it was, a decimal separator in a field without fraction digits or a fraction digit beyond the maximum, 12.5 typed then being 125, and a text pasted which is refused without an exception, now give the error feedback of the look and feel, a beep by default, as a TemporalField does, where a NumberField gave no sign.
### is.codion.framework.db
- EntityConnection.select(Column), select(Column, Condition), select(Column, Select) and select(Column, Supplier) replaced by values(Column), values(Column, Condition), values(Values) and values(Supplier), Values added, specifying the WHERE and HAVING conditions, distinct(), nulls(), orderBy(), limit(), offset() and timeout(), where a Select carried options which did not apply. The values are now those of the column in the rows selecting the entities returns, the entity's GROUP BY kept, where it was replaced by the column's, so aggregate columns are supported, where they threw UnsupportedOperationException.
- EntityConnection.value() added, selecting the value of a column in a single row, throwing EntityNotFoundException or MultipleEntitiesFoundException as selectSingle() does, so a null value is told apart from a missing row.
- EntityConnection.value(Values) and value(Supplier) added, the single value of the Values values() takes, the HAVING condition included. Values.distinct() and nulls() now empty unless specified, values() then selecting distinct values without nulls, value() the value in each row, null included, and values ordered by another column are no longer made distinct unless specified, where Values.Builder.build() threw IllegalStateException.
### is.codion.framework.db.rmi
- ServerEntityConnection, the default methods mirroring those of EntityConnection removed, its convenience overloads, description() and clientVersion(), never called, the client running those of EntityConnection.
### is.codion.framework.json.domain
- is.codion.framework.json.domain module now requires is.codion.framework.domain transitively, its API using the entities, and has it as an api dependency.
### is.codion.framework.server
- is.codion.framework.server module now requires is.codion.common.rmi and is.codion.framework.db transitively, its API using both, and has them as api dependencies, where a module starting an EntityServer did not compile without requiring them as well.
- The modules of the connection pool, logging proxy and JasperReports plugins, the domain and model test support, the domain generator and the server monitor's model now likewise require the modules their API uses transitively.
### is.codion.framework.servlet
- is.codion.framework.servlet module now requires is.codion.framework.db.rmi transitively, its API using it, and has it as an api dependency.
### is.codion.framework.model
- EntityQueryModel.dataSource() renamed source().
- AbstractEntityEditor bug fixed, a detail editor which a load finds empty no longer gets the persisted values, which could make the missing detail present, leaving the master modified as loaded.
- EntityComboBoxModel, an entity updated to the primary key of another entity in the model now replaces that one too, it being stale, the key unique.
### is.codion.swing.framework.ui
- EntityComboBox.Selector, integerField(ItemFinder) and stringField(ItemFinder) removed, the Attribute based ones covering every value of an entity.
- EntityComboBoxInput and EntitySearchInput bug fixed, the enabled state and the tool tip now reach the combo box and the search field, the buttons following, where only the panel was disabled and the tool tip, the foreign key description by default, was set on the panel. EntitySearchField.searchControl() now disabled along with the field, where a pending search kept it enabled.
- EntityComboBoxInput and EntitySearchInput, the edit panel now optional, Builder.EditPanelStep removed, editPanel() now a builder method, EntityComponents and EditorComponents comboBoxInput() and searchInput() without an edit panel added.
- EntityComboBoxInput.Builder.selector() added, a field before the combo box selecting the item by a value typed into it, such as a code, the focus going to the field. EntityComboBoxInput.selector() added.
### is.codion.tools.loadtest
- ItemRandomizer bug fixed, an item is now chosen in proportion to its weight, where the first one with a weight was chosen too often, two thirds of the time when one of two with equal weights, skewing the scenarios run by a load test.
- LoadTest bug fixed, an Error in a scenario or when creating an application, and an exception from beforeRun() or afterRun(), now fail the run, an Error wrapped in an ExecutionException and logged, and one from a result consumer is logged, where the application silently stopped running, still counted and never closed. Scenario.run() no longer throws these, an exception from afterRun() now suppressed by the performer's.
- LoadTest bug fixed, each application running a scenario now does so on a thread of its own, threads added as needed, where a fixed number of threads, 12 or twice the number of processors, limited how many ran at a time, the rest waiting for a thread, lowering the load on the server and the durations measured.
- LoadTest bug fixed, an application stopped is now closed right away, or once the scenario it is running has finished, where it was closed when its think time had passed, shutdown() giving up after a minute, leaving the applications waiting longer open. An exception when closing an application is now logged.
- LoadTest.result() now reports the creation of an application as well, LoadTest.INITIALIZATION added.
- Scenario.Result.duration() is now the time until the run failed in case of failure, where it was -1, failure() now takes the duration.
- LoadTest.Applications.running() added, the number of applications running a scenario or being created, zero once the load test has been paused and every run has finished.
- LoadTest.statistics() added, returning the number and durations, percentiles included, of the successful and the failed runs of each scenario, along with the last failures, LoadTest.Statistics.since() returning those of the runs finished since an earlier time.
- LoadTest.Statistics.elapsed() added, the time the statistics cover.
- LoadTest.Builder bug fixed, the minimum and maximum think time are now compared by build(), where setting one compared it to the other, or its default, refusing a valid pair depending on which was set first.
- LoadTest.Builder bug fixed, applicationBatchSize() now refuses a batch size below one, where it checked the login delay factor.
- LoadTest.Builder.scenarios() now replaces the scenarios specified before, where it added to them.
- Scenario.defaultWeight() renamed weight().
### is.codion.tools.loadtest.model
- LoadTestModel bug fixed, the scenario charts now plot the average, minimum and maximum duration of the successful runs, none without any, where a failed run counted as -1 microseconds and no runs as zero, the runs per second as a fraction, where it was cut to a whole number, and the failures per second, where it was their number since the last update. The time paused or without chart statistics no longer counts as a part of the time measured.
- LoadTestModel bug fixed, the run counts and exceptions are now kept until reset or cleared, where they were cleared every few seconds with chart statistics enabled.
- LoadTestModel.numberOfApplicationsDataset() now includes the number of applications running.
- LoadTestModel.totalRunCount(), successfulRunCount(), unsuccessfulRunCount(), resetStatistics(), exceptions(), clearExceptions() and ExceptionTimestamp removed, replaced by LoadTest.statistics().
- LoadTestModel.scenarioDurationDataset() now includes the 95th percentile.

## 0.18.97
### is.codion.common.utilities
- LocaleDateTimePattern.dateTimeFormatter(String, ZoneId) added, a formatter showing a value holding an instant in the given zone, unless the pattern shows an offset, the value then shown in its own offset.
- LocaleDateTimePattern.dateTimeFormatter() now takes the type of the values formatted, an Instant always shown in the zone, an offset in the pattern showing the zone's, an OffsetDateTime or a ZonedDateTime unless the pattern shows an offset, a value of another type, an OffsetTime for example, shown as it is.
### is.codion.common.model
- ConditionModel.accepts() bug fixed, an OffsetDateTime is now compared by its instant, as a query condition compares it, where equal, in and the between operators refused a value of the same instant in another offset, a filter on a value typed in a time zone other than the one the database returns its values in accepting nothing.
- ConditionModel.change() added, performing changes to the operator, the operands and the states as a single change to the condition, changed() notified once, the condition not enabled or disabled automatically by them.
- TableConditions.clear() bug fixed, a locked condition model is now left as it is, as a persistent one, where clearing threw IllegalStateException on reaching it, the condition models after it left as they were, which the Clear control of a condition panel ran into.
- ConditionModel.SetCondition bug fixed, a method setting an operator which is not available now leaves the condition as it was, where the operand was set before the operator was refused, set().isNotNull() on a boolean condition leaving it as is null.
- ConditionModel.locked() bug fixed, the wildcard and autoEnable() are now locked with the rest of the condition, where setting the wildcard changed a locked condition, and setting autoEnable() threw IllegalStateException after it had changed, when the condition had an operand to be enabled by.
- ConditionModel.accepts() bug fixed, the in operators now accept a BigDecimal of the same value in another scale, 1.5 for an operand of 1.50, as the other operators do and as a query condition does. The in operands as compared are now kept until they change, where they were created for each value, filtering 200,000 rows by 1,000 operands taking 4 seconds.
- ConditionModel.accepts() bug fixed, a wildcard now matches line breaks, as it does in a query condition, where a value of more than one line was never accepted by an equal operand with a wildcard, nor refused by a not equal one. The pattern is now kept until the operand changes, where it was compiled for each value.
- ConditionModel.accepts() bug fixed, the bounds of the less than, greater than and between operators are now compared in lower case when the condition is not case sensitive, as the value is, where less than an upper case bound accepted no value starting with a letter, and greater than it accepted all of them.
- ConditionModel.Builder bug fixed, the date/time pattern now defaults to the one its type is displayed in by default, LocaleDateTimePattern.DATE_PATTERN, TIME_PATTERN or DATE_TIME_PATTERN, and to none for other types, where it was a date and time to the second for every type, a filter on a LocalDate column of a FilterTableModel throwing UnsupportedTemporalTypeException, one on a LocalDateTime column comparing to the second what is displayed to the minute.
- ConditionModel.accepts(), a date/time operand is now compared at the precision of the pattern, as the value is, an operand of 10:15:30 with a pattern to the minute accepting the values of that minute, where it accepted none. A date and time with a pattern displaying a date alone is now compared as a date. The precision is now read from the pattern letters, single ones and those of a twelve hour clock included, quoted text left out.
- ConditionModel.Builder.operators() bug fixed, the operators are now copied, where the list given was kept, a change to it afterwards changing the operators available.
- ConditionModel.Builder, the initial operator now defaults to the first of the operators specified, as it does in ColumnConditionModel.Builder and ForeignKeyConditionModel.Builder, where it was EQUAL, operators without it requiring an initial operator to be specified as well.
- TableConditions.clear() now notifies changed() once, when the condition models have all been cleared, where it notified once for each condition model cleared, a table then filtering, and a query condition being evaluated, as many times.
- ConditionModel.accepts() now takes a value of the type of the condition, where it took a Comparable of that type, which a LocalDate and a LocalDateTime are not, each being Comparable to a supertype. A value which has to be compared to an operand and is not Comparable now throws IllegalStateException.
- FilterModel.ItemSource added, providing the items in two steps: prepare() is called by refresh() on the thread refreshing, before it returns, where what the fetch is based on is read, and returns the fetch, performed in the background when refreshing asynchronously, a delay or not. Refresher.Builder, Items.Builder and the builders of the filter table, list and combo box models, their Swing counterparts included, take one via items(ItemSource), beside items(Supplier). A prepare which throws is a failed refresh.
- ConditionModel.accepts() bug fixed, an OffsetDateTime is now compared at the precision of its pattern as it is displayed, in the JVM's zone, where the value and the operand were each truncated in their own offset, a filter disagreeing with the query across offsets, a value in the hour or the day displayed not accepted.
- ConditionModel, an Instant is now compared at the precision of its pattern as it is displayed, in the JVM's zone, as an OffsetDateTime is, its pattern LocaleDateTimePattern.DATE_TIME_PATTERN by default.
### is.codion.common.rmi
- ServerAdmin.ServerStatistics.requestsPerSecond() replaced by requestCount(), the number of service requests served since the server started, each reader deriving the rate over its own interval, where the rate was computed every 2.5 seconds, a monitor polling every 5 seconds seeing only every other window. AbstractServerAdmin.requestsPerSecond() replaced by requestCount().
### is.codion.common.db
- Database.instance() now compares the URL configured with the one its instance was created from, not the instance's url(), which the database implementation may add parameters to.
- ConnectionPoolStatistics.created(), destroyed(), requests() and failedRequests() now return long, where an int, counting since the last reset, overflowed in a pool running long enough, at a thousand requests a second in under four weeks.
- ConnectionPoolStatistics.averageTime() bug fixed, the check-out times are now summed in a long, where an int overflowed once the average exceeded about 215 ms, the average then negative.
- ConnectionPoolStatistics and Database.Statistics bug fixed, a rate per second is now counted in a long between collections, where an int overflowed in a pool or a database whose statistics nothing collected for long enough.
- ConnectionPoolState.size() bug fixed, a snapshot state now holds the number of connections in the pool, where it held the number available.
- ConnectionPoolWrapper.statistics() no longer changes anything, the counts running from the pool's creation, each reader deriving its rates and averages over its own interval, where reading reset the rates and consumed the check-out times, two readers, the server monitor and a JMX scrape for example, each seeing whatever window the other left. ConnectionPoolStatistics.requestsPerSecond(), failedRequestsPerSecond(), averageTime(), minimumTime(), maximumTime() and resetTime() removed, checkOutTime() added, the total check-out time. ConnectionPoolWrapper.resetStatistics() and collectCheckOutTimes() removed, check-out times now always collected.
- Database.statistics() no longer changes anything, the counts running from the database's creation, each reader deriving its rates over its own interval, where reading reset them, two readers each seeing whatever window the other left. Database.Statistics now holds the counts, queries(), selects(), inserts(), updates() and deletes(), where it held rates per second. Database.QueryCounter.other() removed, nothing counting through it. Database.COUNT_QUERIES removed, queries now always counted.
- ConnectionPoolWrapper.collectSnapshotStatistics() bug fixed, enabling it when already enabled now does nothing, where it added another thousand states to the snapshot and restarted its collection, two monitors enabling it doubling the time the snapshot covered.
### is.codion.swing.common.ui
- SVGIcons bug fixed, icons now start with the Button.foreground color of the look and feel current when they are created, where they started with that of the look and feel current when SVGIcons was first used, until the next look and feel change. SVGIcons.COLOR no longer has a default value.
- ImagePane.Builder.image() now throws UncheckedIOException instead of IOException.
- FilterTableCellRenderer bug fixed, an OffsetDateTime is now shown in the JVM's zone by default, as TemporalField shows it, where it was shown in its own offset.
- TemporalField bug fixed, an OffsetDateTime typed without an offset now keeps the offset of the value being edited, the instant being what was typed, where it took the JVM's offset, a value recorded in another offset modified by being retyped as it was. A local time the zone skips is now refused, where it was moved forward, and the second of an hour the zone repeats now reads back as itself, where it read back as the first.
- TemporalField bug fixed, a quoted literal in the pattern, yyyy-MM-dd'T'HH:mm for example, is now part of the mask as it is, where its quotes were taken as the mask's escape characters and its letters as digits, the field showing nothing and its value null.
- TemporalField bug fixed, an offset in the pattern is now shown, the value in its own offset, and typed, where the field showed nothing and its value was null. An offset of a fixed width, +HHMM for xx, Z, ZZ and ZZZ, +HH:MM for xxx, XX and XXX taken as xx and xxx, UTC shown as +00:00 where they show it as Z, any other form now refused with IllegalArgumentException.
- TemporalField bug fixed, the builder of a type other than LocalTime, LocalDate, LocalDateTime and OffsetDateTime now takes a DateTimeParser, as its javadoc says, where it threw IllegalArgumentException when created, before one could be given. Building one without a parser throws IllegalStateException.
- TemporalField bug fixed, an OffsetDateTime shown in the JVM's zone is now adjusted in that zone and brought back to its own offset, a day keeping the time shown, where it was adjusted in its own offset, a day across the zone's change moving the hour shown, 31-10 12:00 becoming 01-11 11:00 in New York.
- TemporalField now supports Instant, shown, typed and adjusted in the JVM's zone as an OffsetDateTime is, an offset in the pattern showing the zone's, Components.instantField() added, FilterTableCellRenderer and FilterTableCellEditor now have defaults for Instant.
- TemporalField, an OffsetDateTime or Instant typed in an hour the zone repeats is now the earlier of the two unless the value being edited is in such an hour, its offset then preferred, where the offset of any value being edited was, a January value making the autumn 01:30 typed the second one.
- ColumnConditionPanel now supports Instant.
- TemporalField, the calendar now supports OffsetDateTime and Instant, showing the date and time the field shows, a date and time selected taken as if typed, with an offset in the pattern an OffsetDateTime keeping its own and an Instant getting the zone's, CalendarPanel.supports() now including both, and with it TemporalInput.
### is.codion.framework.domain
- ForeignKey.notEqualTo() and notIn() bug fixed, a foreign key based on more than one column now differs when any of its columns does, where every column had to differ, notIn() of two references selecting those two and none of the others.
- ForeignKey.isNull(), a foreign key based on more than one column is now null when any of its columns is, as Entity has it and as the complement of isNotNull(), where every column had to be null, a reference missing a column being neither null nor not null.
- Column.like(), notLike() and their case-insensitive siblings bug fixed, the pattern now has an escape character, an exclamation mark, the same on every database, !%, !_ and !! being the characters themselves, and a backslash a character like any other, where each database applied its own default, a pattern with a backslash selecting nothing on H2, PostgreSQL, MySQL and MariaDB, and an underscore having no literal form on the others. An exclamation mark followed by anything else now throws IllegalArgumentException.
- ColumnConditions.escape() added, escaping the wildcards and the escape character of a like pattern.
- Column.inIgnoreCase() and notInIgnoreCase() now take values of the type of the column, a Character as well as a String, as equalToIgnoreCase() does, where they took a String only. A column which is neither String nor Character based throws IllegalStateException.
- ColumnConditions.pattern() added, the like pattern for text as typed, % its one wildcard, as the condition models and the search model have it.
- AttributeDefinition bug fixed, an OffsetDateTime is now shown in the zone of the JVM using the definition, a client's for one received from a server, unless its pattern shows an offset, where it was shown in its own offset, a table cell, a copy or an export showing one time and TemporalField another, outside UTC an offset timestamp from PostgreSQL in UTC's wall clock.
- EntityType.instantColumn() and instantProperty() added, along with Attribute.DataType.isInstant(), an Instant column read and written as an OffsetDateTime in UTC by default, a converter of its own, an Instant shown in the zone of the JVM showing it.
- Entity bug fixed, an entity without a primary key now equals another holding an equal array value, compared by its contents where it was by identity, and its hash code now follows a column value set, where the one computed before was kept; equals() and hashCode() no longer build and keep its pseudo key, a copy of every column value.
- Entity.Key bug fixed, an array value is now compared and hashed by its contents, where it was by identity.
- Entity.exists() bug fixed, the default predicate now takes an entity without a primary key, of a type with generated columns, to exist when they all hold a value in their original state, where a new one was taken to exist, its pseudo key of nullable columns being present.
- Entity.Builder bug fixed, an entity without a primary key from a new builder is no longer modified, each value given having been recorded as a change from the null its columns are initialized to, revert() emptying it.
### is.codion.framework.domain.test
- DomainTest bug fixed, an OffsetDateTime now compared with the value selected by its instant, where every offset timestamp column failed on a database keeping the instant alone, PostgreSQL for example, outside UTC, the value selected being in another offset than the one inserted.
- AbstractEntityFactory now creates a value for an Instant attribute.
- DomainTest.test() now fails a timestamp column written with a zone, an OffsetDateTime or an Instant, of a database type without one, and one written without, a LocalDateTime, of a database type with one, the types as the domain generator maps them, on a database with types of both kinds, not Derby, Db2 or SQLite; codion-framework-domain-test now depends on codion-framework-domain-db.
### is.codion.framework.domain.db
- SchemaDomain bug fixed, an Oracle timestamp with local time zone column is now an Instant column, where it was an Object column.
- SchemaDomain, a PostgreSQL timestamptz and a MySQL or MariaDB timestamp column, types keeping the instant alone, are now Instant columns, where they were OffsetDateTime and LocalDateTime columns, a MySQL or MariaDB datetime still a LocalDateTime; MetaDataColumn.ColumnPacker now takes the database product name.
- SchemaDomain.columnTypes() added, the types the columns of a result map to, as the columns of a table do.
### is.codion.framework.json.domain
- EntityObjectMapper.entityObjectMapper() factory method removed.
- ConditionCombinationSerializer bug fixed, custom and all conditions within a combination are now serialized, where they were left out, a combination sent over a JSON connection selecting, updating or deleting by the remaining conditions only.
- EntityObjectMapper.serializeCondition() and deserializeCondition() removed, the serializers and deserializers now writing and reading values via the Jackson contexts instead of the mapper.
- EntityObjectMapper, the domain entities now available to serializers and deserializers as a context attribute, keyed by Entities.class.
- EntityObjectMapper.Builder.configure() added.
- ColumnConditionDeserializer bug fixed, a case-insensitive equal or not equal condition on a Character column, Column.equalToIgnoreCase(Character), is now deserialized, where reading it threw ClassCastException.
### is.codion.framework.json.db
- Select, Update and Count serialization, the conditions now serialized as conditions are, with their entity type, replacing the entity type of the Select, Update and Count.
- DatabaseObjectMapper renamed EntityConnectionSerializers, no longer an ObjectMapper, configure(EntityObjectMapper.Builder) adding its serializers and deserializers to an EntityObjectMapper, replacing databaseObjectMapper() and entityObjectMapper().
### is.codion.framework.model
- ForeignKeyConditionModel bug fixed, a referenced entity updated or deleted elsewhere, or a linked master condition changing, no longer enables a condition the user has disabled, the operands being kept up to date leaving the condition enabled or disabled as it was. A condition whose operator is left without the operand it had is now disabled, whether it auto enables or not, where one not auto enabling became a condition on null.
- ForeignKeyConditionModel bug fixed, a locked condition now keeps its operands when a referenced entity is deleted or a linked master condition changes, where removing them threw IllegalStateException, from the delete of the entity elsewhere or the master condition being set, an updated entity now replaced in a locked condition when its key changed as well.
- EntityConditions.where(), a condition on a time or a date and time displayed in a pattern coarser than its values is now compared as displayed by every operator, as ConditionModel.accepts() compares it, where only equal and not equal were, less than or equal to 10:15 with a pattern to the minute leaving out the values of 10:15:30, in matching 10:15:00 alone. A date and time displayed as a date is now compared as one, and equal to the last minute of the day now selects the values within it, where it selected only that of its first instant.
- EntityConditions.where() and having(), an enabled condition comparing to a missing operand, less than or greater than without one, a between operator without either bound, is now no condition, as it is in ConditionModel.accepts(), left out with Conjunction.AND and leaving no condition with OR, where the query failed with NoSuchElementException, No value present, or IllegalArgumentException.
- EntityConditions.where() bug fixed, every character of a string equal operand but the wildcard is now the character itself, as it is in ConditionModel.accepts(), where an underscore stood for any single character in the query, ABC_01 selecting ABCX01 as well, and a backslash was an escape character on H2, PostgreSQL, MySQL and MariaDB, an operand containing one selecting the values without it.
- EntitySearchModel bug fixed, every character of the search string but the wildcard is now searched for as it is, where an underscore stood for any single character, and a backslash was an escape character on H2, PostgreSQL, MySQL and MariaDB, a search string containing one finding the values without it.
- EntityConditions.where() bug fixed, the in and not in operators of a condition on a Character column are now case-insensitive when the condition is, as its equal operator is and as ConditionModel.accepts() has them, where they were case-sensitive in the query, in a and B selecting those two alone.
- EntityConditions.AdditionalConditions, the additional where and having conditions are now a Condition, where they were a Supplier of one, ConditionValue now a Value<Condition>, null for none. An additional condition is thereby a part of the conditions as those of the condition models are: changed() is notified when a condition not equal to the current one is set, and modified() compares it, without calling a supplier on every condition change. A condition depending on something else is set again when that changes. A condition not based on the entity type of the conditions is refused with IllegalArgumentException when set.
- EntityQueryModel.DataSource added, replacing Function<EntityQueryModel, List<Entity>> as the data source: prepare(Select) is called on the thread refreshing, with the Select the query model built from its conditions, attributes, limit and order, and returns the fetch, performed in the background when refreshing asynchronously, where the function was called on the worker thread with the live query model, reading the conditions and anything else some time after the refresh was asked for. A condition for a single query is added to a copy of the Select. The data source is not asked when a condition is required and none is enabled, as before.
- EntityConditions.modified() bug fixed, it is now relative to the query under way, or to the one whose rows are presented when none is, where it was reset to the conditions as they were when a query returned, a condition changed during a refresh being taken as queried, and setting a condition and refreshing when modified, a condition changed and changed back during a fetch, left the rows of the condition in between presented, unmodified. A failed refresh leaves it relative to the rows presented, and a refresh superseded changes nothing.
- EntityConditions.Modified removed, modified() now returns ObservableState, the query model keeping it, reset() removed.
- EntityConditions bug fixed, the period of an OffsetDateTime operand at the precision of its pattern is now the one it is displayed in, in the JVM's zone, a day being that zone's, 23 or 25 hours on the days of a change, where it was taken in the operand's own offset, a day always 24 hours, a row displayed on the day not found.
- EntityConditions, the period of an Instant operand at the precision of its pattern is now the one it is displayed in, in the JVM's zone, as an OffsetDateTime's is.
### is.codion.framework.db
- EntityConnection.Select.copy() added.
- DefaultSelect.equals() bug fixed, limit and offset now compared using Objects.equals(). 
### is.codion.framework.db.local
- LocalEntityConnection bug fixed, optimistic locking now compares an OffsetDateTime by its instant, where an entity inserted or updated without being selected, holding a value in another offset than the one a database keeping the instant alone returns it in, PostgreSQL in UTC for example, failed its next update as modified.
### is.codion.framework.server
- ConnectionPoolMetricsMXBean.getRequests(), getFailedRequests(), getCreated() and getDestroyed() now return long, as EntityServerMetricsMXBean.getRequestCount() does.
- ConnectionPoolMetricsMXBean.getAverageCheckOutTime() replaced by getCheckOutTime(), the total check-out time in seconds, the exporter configuration and the Grafana dashboard deriving the average from it, where the average covered whatever window the last reader left.
- EntityServerAdmin.resetConnectionPoolStatistics(), collectPoolCheckOutTimes() and collectPoolCheckOutTimes(String, boolean) removed.
### is.codion.framework.servlet
- EntityService bug fixed, a request from an authenticated client refused before its body was read, its session lost for example, now has the rest of its body read before the refusal is sent, where Jetty reset the stream, a client still sending the body over HTTP/2 getting an IOException instead of the refusal.
### is.codion.framework.i18n
- FrameworkMessages.confirmUpdate() now takes the number of records, as confirmDelete() does.
### is.codion.swing.framework.ui
- EntityEditPanel.Confirmer.confirm() now receives the entities to insert, update or delete, EntityEditPanel.confirmInsert(), confirmUpdate() and confirmDelete() and EntityTablePanel.confirmDelete() taking them, and EntityTablePanel.deleteSelected() now deletes the entities confirmed, where it read the selection again after the confirmation.
- EntityTablePanel.Config.confirmUpdate() and updateConfirmer() added, confirming the update editAttribute() performs, off by default, CONFIRM_UPDATE enabling it, and EntityDialogs.EditAttributeDialogBuilder.confirmer() added.
### is.codion.dbms.db2
- Db2Database bug fixed, a LocalDateTime is now set and read as a Timestamp with its fields computed in UTC, which skips no local time, where the driver computed them in the JVM's zone, a value the zone skips in its spring change, 02:30 when clocks go from 02:00 to 03:00, stored and read as 03:30.
- Db2Database, an OffsetDateTime is now kept in a timestamp as its instant in UTC, its fields computed in UTC, and read back in UTC, where writing one was refused, Db2 having no type for an offset.
### is.codion.dbms.derby
- DerbyDatabase bug fixed, a LocalDateTime is now set and read as a Timestamp with its fields computed in UTC, which skips no local time, where Derby computed them in the JVM's zone, a value the zone skips in its spring change, 02:30 when clocks go from 02:00 to 03:00, stored and read as 03:30.
- DerbyDatabase, an OffsetDateTime is now kept in a timestamp as its instant in UTC, its fields computed in UTC, and read back in UTC, where writing one was refused, Derby having no type for an offset.
### is.codion.dbms.mariadb
- MariaDBDatabase bug fixed, the URL now gets a session in UTC, preserveInstants=true&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true, unless its parameters name a zone setting, where with the driver's defaults an OffsetDateTime was sent as the writing JVM's wall clock and read in the reading JVM's zone, hours off across zones and an hour off in the hour a zone repeats. On a server in another zone, a timestamp column read as a LocalDateTime, the type the domain generator maps it to, now reads in UTC's wall clock, values written before shifted by the server's offset, and now() into a column without a zone and the date functions of SQL follow UTC's clock; naming a zone setting, preserveInstants=false for example, keeps the driver's defaults.
### is.codion.dbms.mysql
- MySQLDatabase bug fixed, the URL now gets a session in UTC, connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true, unless its parameters name a zone setting, where with the driver's defaults an OffsetDateTime was sent as the writing JVM's wall clock and read in the reading JVM's zone, hours off across zones and an hour off in the hour a zone repeats. On a server in another zone, a timestamp column read as a LocalDateTime, the type the domain generator maps it to, now reads in UTC's wall clock, values written before shifted by the server's offset, and now() into a column without a zone and the date functions of SQL follow UTC's clock; naming a zone setting, connectionTimeZone=LOCAL for example, keeps the driver's defaults.
### is.codion.dbms.sqlite
- SQLiteDatabase bug fixed, an OffsetDateTime or OffsetTime without an offset, as SQLite's date and time functions write them, current_timestamp and current_time for example, now read as UTC, as those functions mean it, where reading one failed the whole select.
- SQLiteDatabase bug fixed, an OffsetDateTime or OffsetTime is now written in SQLite's own format followed by its offset, none for UTC, as SQLite's functions write it, where the driver stored its ISO text, which leaves out zero seconds and has Z for UTC, values of one offset not ordering as they do, 03:00Z after 03:00:30Z, in an order by or a comparison. Values written before keep their text, read as before.
- SQLiteDatabase bug fixed, an OffsetDateTime is now written in UTC by default, its text comparing and ordering as the instants do, where written in its own offset its text compared as text across offsets, a condition with an operand in another offset not finding the row and an order or range across offsets wrong; its offset is lost, as on PostgreSQL, SQLiteDatabaseFactory.KEEP_OFFSETS added to keep it.
### is.codion.dbms.sqlserver
- SQLServerDatabase bug fixed, a LocalTime is now bound as its text, which the server reads as a time, where the driver sent it as a datetime unless the URL specified sendTimeAsDatetime=false: every condition on a time column failed, the data types time and datetime being incompatible, and a time inserted or updated was stored to the 1/300 of a second of a datetime, 23:59:59.999 as 00:00:00.
### is.codion.tools.monitor.model
- ConnectionPoolMonitor, the rates and the average check-out time are now derived from two consecutive readings, over the monitor's own interval, the minimum and maximum check-out times no longer charted. resetStatistics() now resets the monitor's own counts(), added, leaving the pool's statistics as they are. collectCheckOutTimes() removed, checkOutTimeCollection() renamed checkOutTimeDataset().
- DatabaseMonitor, the query rates are now derived from two consecutive readings, over the monitor's own interval, the other per second, always 0, no longer charted. queriesPerSecondCollection() renamed queriesPerSecondDataset().
- ServerMonitor, the service requests per second are now derived from two consecutive readings, over the monitor's own interval.
- ConnectionPoolMonitor, DatabaseMonitor and ServerMonitor bug fixed, the chart datasets are now updated on the Event Dispatch Thread, the statistics still read on the update thread, where the datasets were updated on the update thread, the charts redrawn off the Event Dispatch Thread. ConnectionPoolMonitor.statisticsUpdated() is now notified on the Event Dispatch Thread.
### is.codion.tools.monitor.ui
- ConnectionPoolMonitorPanel bug fixed, the statistics fields are now updated on the Event Dispatch Thread, where they were set on the monitor's update thread.

## 0.18.96
### is.codion.common.reactive
- ValueCollection.Builder.values() added, replacing ValueList.builder(Collection) and ValueSet.builder(Collection).
### is.codion.common.rmi
- RemoteSession.builder() now parameterless, the connection request now specified via Builder.RequestStep.
- Clients bug fixed, the truststore specified by codion.client.trustStore is now trusted by the client socket factory of a server with ssl enabled, via Clients.sslContext(), replacing resolveTrustStore(), which set it as the javax.net.ssl.trustStore of the JVM, a temporary file for each connection, effective only where nothing in the JVM had used ssl before, every connection then failing, as all could when connecting concurrently. JAVAX_NET_TRUSTSTORE and JAVAX_NET_TRUSTSTORE_PASSWORD removed.
- ServerConfiguration bug fixed, a server with ssl enabled now serves with the keystore specified by javax.net.ssl.keyStore or codion.server.classpathKeyStore, read as it starts, where the default ssl context of the JVM served, which the first ServerConfiguration.Builder created, without a keystore should none have been specified yet, every handshake then failing, and a classpath keystore was set as javax.net.ssl.keyStore, a temporary file, as the first builder was created, one not found ignored, now failing the server start.
### is.codion.common.db
- Database.maximumParameters() is now the maximum number of parameters to use in a statement, not necessarily the number the database accepts.
- Database.maximumCompositeKeys() added, the maximum number of keys of more than one column to use in a statement, a condition on such keys being one branch a key, of which a database may handle far fewer than it does parameters.
- DatabaseFactory.instance(url), no driver accepting the url now names the url and the likely causes, the driver not on the classpath or the url misspelled, where the message was the driver manager's, No suitable driver.
- DatabaseFactory.instance(url), no DatabaseFactory for the driver now names the likely cause, the codion-dbms module of the database not on the classpath or module path.
### is.codion.dbms.db2
- Db2Database bug fixed, maximumParameters() now 4,000, where it reported no maximum, selecting or deleting by 40,000 keys, or selecting rows referencing as many, failing, as did 10,000 keys of two columns, the statement too complex.
- Db2Database, a table not found is now named in the exception, its detail, where the message named no table.
### is.codion.dbms.derby
- DerbyDatabase bug fixed, maximumParameters() now 100, where it reported no maximum, selecting or deleting by 500 keys of two columns, or selecting rows referencing as many, failing, the statement too complex, 20,000 keys of a single column taking over a minute, a fraction of a second when divided between statements of 100.
- DerbyDatabase, a table not found is now named in the exception, its detail, where the message named no table.
### is.codion.dbms.h2
- H2Database bug fixed, maximumParameters() now 100,000, where it reported no maximum, selecting or deleting by more keys, or selecting rows referencing as many, failing.
- H2Database, a table not found is now named in the exception, its detail, or the schema where that is what is missing, where the message named no table.
### is.codion.dbms.hsqldb
- HSQLDatabase bug fixed, maximumParameters() now 1,000, where it reported no maximum, selecting or deleting by 10,000 keys of two columns, or selecting rows referencing as many, failing.
### is.codion.dbms.mariadb
- MariaDBDatabase.maximumParameters() now 2,000, where it reported no maximum, selecting or deleting by 10,000 keys of two columns, or selecting rows referencing as many, taking over half a minute, a fraction of a second when divided between statements of 2,000.
- MariaDBDatabase, a table not found is now named in the exception, its detail, where the message named no table.
### is.codion.dbms.mysql
- MySQLDatabase.maximumParameters() now 2,000, where it reported no maximum, selecting or deleting by 40,000 keys of two columns, or selecting rows referencing as many, taking close to a minute, a second when divided between statements of 2,000.
- MySQLDatabase, a table not found is now named in the exception, its detail, where the message named no table.
### is.codion.dbms.oracle
- OracleDatabase.maximumParameters() now 4,000, where it was 65,535, the number Oracle accepts, a statement of which takes it minutes to parse, selecting or deleting by 20,000 keys, or selecting rows referencing as many, taking seconds, a fraction of a second when divided between statements of 4,000.
- OracleDatabase, a table not found is now named in the exception, its detail, since Oracle 23, which names it, where the message named no table.
### is.codion.dbms.postgresql
- PostgreSQLDatabase, a table not found is now named in the exception, its detail, where the message named no table.
### is.codion.dbms.sqlite
- SQLiteDatabase now turns cache spill off in a rollback journal mode only, PRAGMA cache_spill, a large transaction on a database in WAL mode writing the log as its cache fills, which readers ignore until it commits, rather than held in memory.
- SQLiteDatabase bug fixed, maximumParameters() now 1,000, where it reported no maximum, selecting or deleting by more than 1,000 keys of more than one column, or selecting rows referencing as many, failing, expression tree is too large, a condition on such keys being one branch a key, as did more than 100,000 keys of a single column.
- SQLiteDatabase, a table not found is now named in the exception, its detail, where the message named no table.
### is.codion.dbms.sqlserver
- SQLServerDatabase.maximumCompositeKeys() implemented, 100, selecting or deleting by 40,000 keys of two columns, or selecting rows referencing as many, taking ten seconds as statements of a thousand keys, a fraction of a second as statements of a hundred.
- SQLServerDatabase, a table not found is now named in the exception, its detail, where the message named no table.
### is.codion.swing.common.ui
- LabelBuilder.builder(String) removed.
### is.codion.framework.domain
- DomainModel.add(Domain) and addEntities() bug fixed, an entity or key of a domain added to another is now deserialized by a client of the latter, where it failed with No EntitySerializer found for domain, a select failing and an insert committed and reported as failed, the serializer being registered for the domain of the entities received and looked up by the domain of the entity type. Entities and keys are now deserialized by the definition last defined or received for their type.
- EntitySerializer no longer instantiated, one for each Entities instance, a leftover from the legacy serialization removed in 2023.
- Entities.STRICT_DESERIALIZATION is now read when an unknown attribute is encountered during deserialization, where it was read when an Entities instance was constructed or deserialized.
- AttributeDefinition.Builder.dateTimePattern(String) bug fixed, the pattern is now part of a definition a client receives from a server, where it was left behind, in a transient field, the client presenting and parsing by the default pattern.
- AttributeDefinition.Builder.dateTimePattern(LocaleDateTimePattern) bug fixed, calling it again now replaces the pattern, where it threw, a pattern having already been set.
- ColumnDefinition.Builder.groupBy() and aggregate() bug fixed, false now leaves the other one as it is, where groupBy(false) made the column an aggregate function column and aggregate(false) a group by column, every select of the entity then failing on the group by clause.
- ValueAttributeDefinition.validate() bug fixed, a transient attribute which is not nullable is now required in an entity being inserted, where it was required only in one being updated, the null value allowed on insert being for columns given a value by a generator or the database.
- ValueAttributeDefinition.validate() bug fixed, an entity is now being inserted when it does not exist according to Entity.exists(), as EntityValidator has it, or has no primary key, where an original primary key made it one being updated, whatever the predicate given by EntityDefinition.Builder.exists() said, a column with a default value or a generator then required.
- ValueAttributeDefinition.validate() bug fixed, a null value is no longer an invalid item, whether it is allowed now decided as for any other attribute, where an item based column which is not nullable could not be left to its database default on insert, and one made nullable by EntityValidator.nullable() was still required. The message of InvalidItemException now starts with the caption of the attribute.
- EntityValidator.validated() bug fixed, a foreign key all of whose columns are read-only is no longer validated, as the columns are not.
- AttributeDefinition.Builder.description() and mnemonic() and EntityDefinition.Builder.description() bug fixed, a description or mnemonic given now takes precedence over one available from the entity resource bundle, as a caption does, where the bundle took precedence. Each is now mutually exclusive with its resource in both directions, as a caption is, where description() and mnemonic() could follow descriptionResource() and mnemonicResource(), with no effect.
- AttributeDefinition.comparator() and EntityDefinition.comparator() bug fixed, the default comparator is no longer part of a definition a client receives from a server, where it was once the server had asked the definition for it, the client then collating by the locale of the server.
- DomainModel.validateForeignKeys() bug fixed, a foreign key defined before the entity it references, validation being off, now has the columns it references validated when that entity is added, where they were never validated, the first select failing.
- ForeignKeyDefinition.Builder.include() bug fixed, an attribute the referenced entity does not define is now refused when the entity is added, where the first select failed.
- ColumnDefinition.Builder.selected() now throws an IllegalStateException for false on a primary key column, where it was accepted, every entity selected then being without a key.
- EntityDefinition.Builder.orderBy() now throws an IllegalArgumentException for a column which is not a column of the entity, where it was accepted, the first select ordered by it failing.
- EntityDefinition.Builder.formatter(Attribute) now throws an IllegalArgumentException for an attribute which is not part of the entity, where it was accepted, toString() then throwing.
- DomainType.entityType(String, String) and entityType(String, Class) bug fixed, an entity type already defined with another resource bundle, or without one, is now refused, where the one defined was returned and the bundle given dropped, the captions depending on which was defined first.
- The exceptions thrown for a misdefined attribute, foreign key or entity now name the attribute, foreign key and entity involved, where several named none, and the one for a foreign key referencing an entity not yet defined now says what to do. An item list with duplicates now lists the duplicate values, where it listed the captions of all items.
- AttributeDefinition.Builder bug fixed, a definition built now has a format of its own, where it shared the one of its builder, fractionDigits() and numberGrouping() on a builder used further changing the definition already built, and format() now copies the format given, where the two changed the caller's.
- ForeignKeyDefinition.Builder bug fixed, a definition built no longer shares its read-only columns with its builder.
- ValueAttributeDefinition.Builder.range() bug fixed, integers and BigDecimal are now compared exactly, where every value was compared as a double, a long past 2^53 or a decimal past the precision of a double passing as within the range.
- EntityDefinition.Builder.selectTable() now throws an IllegalArgumentException for an empty name, as table() does.
- Property added, an attribute which is neither a column nor a foreign key, Attribute now permitting Column, ForeignKey and Property, so a column can no longer be defined as a transient, derived or denormalized attribute, nor a foreign key.
- EntityType.attribute() and the typed attribute factories renamed property(), longProperty(), stringProperty() and so on, returning Property.
- Attribute.as(), as(AttributeTemplate) and attribute() removed, Property.as(), as(PropertyTemplate) and property() taking their place.
- Attribute.AttributeDefiner renamed Property.PropertyDefiner, attribute() renamed property(), Column.ColumnDefiner and ForeignKey.ForeignKeyDefiner no longer extending it.
- AttributeTemplate renamed PropertyTemplate.
- DefaultAttribute split into AttributeIdentity, the name, type and entity type shared by the three kinds, and DefaultProperty.
- DefaultEntity, DefaultEntityBuilder and DefaultEntityDefinition, the checks for a column defined as something else removed, a property now told apart by its type.
- TransientAttributeDefinition renamed PropertyDefinition, DerivedAttributeDefinition renamed DerivedPropertyDefinition.
- PropertyDefinition.attribute() and DerivedPropertyDefinition.attribute() now return Property, as ColumnDefinition.attribute() returns Column.
- EntityDefinition.Attributes.derivedFrom() now returns Collection<Property<?>>.
- DefaultDerivedPropertyDefinition.DefaultDenormalizedAttributeDefinitionBuilder renamed DefaultDenormalizedPropertyDefinitionBuilder.
- The exceptions for setting a derived value, and for a derived value with a source not in the entity, now say derived property, where they said derived attribute.
- EntityDefinition.Attributes.derivedFrom() bug fixed, the collection returned can no longer be modified, where it was the definition's own, a caller modifying it changing which properties the definition derives from the attribute.
- EntityDefinition.ForeignKeys.definitions(Column) bug fixed, the collection returned can no longer be modified, where it was the definition's own, a caller modifying it changing which foreign keys the definition has the column belong to.
- Entity bug fixed, NaN and the infinities can now be set on a double attribute, where they threw a NumberFormatException when rounded to its fraction digits, a row holding one loading as it is.
- ValueAttributeDefinition, NaN now fails validation of an attribute with a minimum or a maximum, being within no range, where it passed any range, every comparison with it being false.
- ValueAttributeDefinition.Builder.minimum(), maximum() and range() now refuse NaN, which as a bound refused nothing.
- Entities, a definition which can not be deserialized, a class it references or the class defining a lambda it holds not on the classpath, a client having the domain API only, now fails with an InvalidObjectException naming the entity and the domain, where it failed with the ClassNotFoundException naming the class, or for a lambda on JDK 21, a ClassCastException naming neither.
### is.codion.framework.domain.db
- SchemaDomain bug fixed, a foreign key on a database without schemas or catalogs, SQLite, now references a table in the schema of its own, where it failed with a NullPointerException, the driver reporting neither for the table referenced.
- SchemaDomain, a database without schemas or catalogs, SQLite, now has its domain named after the database file, library for jdbc:sqlite:/data/library.db, where it was named after the placeholder schema, NO_SCHEMA, the generated domain class then NoSchema.
- SchemaDomain, a SQLite text column without a declared length no longer has a maximum length, where it had one of 2,000,000,000, the size the driver reports for a column without a declared one.
- SchemaDomain bug fixed, each database without schemas or catalogs, SQLite, now has its tables in a schema of its own, where all shared a single one, reading one database replacing the tables of another read at the same time.
### is.codion.framework.json.domain
- EntityObjectMapper.Builder added, via builder(), a mapper now configured by its builder only, its configuration fixed once built.
- EntityObjectMapper.includeForeignKeyValues(), includeNullValues(), addSerializer() and addDeserializer() replaced by EntityObjectMapper.Builder.includeForeignKeyValues(), includeNullValues(), serializer() and deserializer().
- EntityObjectMapper.parameter() and returnType() now return the type registered via EntityObjectMapper.Builder.parameter() and returnType(), throwing IllegalStateException in case none is, EntityObjectMapper.JsonType removed.
- EntityObjectMapper.Factory.configure() added, configuring the builder, replacing Factory.entityObjectMapper(), EntityObjectMapper.builder() and entityObjectMapper() now applying the configuration of the Factory supporting the domain, every mapper of the domain then carrying it, Factory.instance() removed.
- EntityObjectMapper.module() removed.
- EntityObjectMapper.Factory renamed Configurer, AbstractFactory AbstractConfigurer, supports() replaced by domainType(), EntityObjectMapper.builder() now parameterless, starting with Builder.EntitiesStep, whose entities() throws IllegalStateException in case more than one Configurer is registered for the domain, where the first one found was used.
### is.codion.framework.json.db
- DatabaseObjectMapper bug fixed, it is now configured as the EntityObjectMapper it is based on, where it had only its serializers and deserializers, a java.time value failing over a JSON connection as a function, procedure or report parameter or return value, or in the values of select(Column, Select), and a decimal read as a Double where no type was declared.
### is.codion.framework.db
- AbstractEntityConnection bug fixed, a transaction found open on a connection just established is now rolled back, a server handing a client connecting again the session it holds for it, along with a transaction left open in it should ending the session have failed, a network failure during a transaction for example, as is one started by a call to startTransaction() failing on its way back, where operations outside a transaction then went uncommitted while reporting success, and each transaction failed, one being open already.
- AbstractEntityConnection bug fixed, close() no longer waits for an underlying connection being established by another thread, an application exiting while its server is unreachable no longer freezing until the attempt to reconnect in progress has timed out, a connection established after the close now being closed in turn.
- AbstractEntityConnection bug fixed, a commitTransaction() failing on a connection no longer valid now leaves the transaction open, as one failing on a valid connection, the rollback which follows discarding the connection, where the commit discarded it, the rollback then throwing IllegalStateException, no transaction being open, replacing the exception of the commit for a caller rolling back in a catch block.
- AbstractEntityConnection bug fixed, close() now closes an underlying connection which has gone bad as well, best effort, as when one is replaced or discarded, where it was left as it was, a client's session on a server staying there until idle for long enough, should it have been the database connection of the session which had gone bad.
- AbstractEntityConnection, entities() on a connection which has been closed without having been established no longer establishes one before throwing.
### is.codion.framework.db.local
- LocalEntityConnection bug fixed, queryTimeout() on a self-managing connection now refuses a negative value before keeping it, where the value was kept, each attempt at re-establishing the underlying connection then failing, leaving a JDBC connection open.
- LocalEntityConnection, optimisticLocking(), iteratorBufferSize(), limitReferenceDepth() and queryTimeout() on a self-managing connection no longer establish an underlying connection in order to set it, nor throw on a closed one, the setting being applied to each connection as it is established, as tracing.
- LocalEntityConnection bug fixed, closing now always rolls back once the underlying connection has been handed out by connection(), work done on it since being unseen, where it rolled back only where the connection itself had been used since its last commit or rollback, Oracle then committing such work on close and Derby refusing to close, the connection left open.
- LocalEntityConnection bug fixed, iterator() failing outside a transaction now rolls back, as the other operations do, where PostgreSQL, the transaction left aborted, failed the next operation performed.
- LocalEntityConnection bug fixed, closing an iterator outside a transaction now commits, once no other iterator is open on the connection and unless selecting for update, where the transaction its select began was left open until the next operation, SQLite keeping other connections from writing meanwhile and PostgreSQL left idle in a transaction.
- LocalEntityConnection bug fixed, the select of optimistic locking and the selects following the updates of updateSelect() and the inserts of insertSelect() now divide their keys between statements, according to Database.maximumParameters(), as select() by keys does, where updating more than 2,098 rows at a time failed on SQL Server, too many parameters.
- LocalEntityConnection bug fixed, select(Column, Select) now uses the timeout of the select, Select.timeout(), as select(Select) does, where it used that of the connection.
- LocalEntityConnection bug fixed, a connection failing to be constructed, Domain.configure(Connection) throwing for one, now closes the JDBC connection it created, where it was left open, one for each attempt of a self-managing connection.
- LocalEntityConnection bug fixed, execute() on a closed connection now throws DatabaseException, as the other operations do, where a function or procedure not using the connection failed with a NullPointerException.
- LocalEntityConnection bug fixed, iteratorBufferSize() now refuses a value less than one, where zero failed the first next() of an iterator with an IndexOutOfBoundsException, one from the configuration now refused by iterator().
- LocalEntityConnection bug fixed, update(Update) and delete(Condition) now roll back on any exception, outside a transaction, as the other operations do, where one not from the database, a converter refusing a value, left SQLite's write lock held, other connections unable to write until the next operation.
- LocalEntityConnection.count() bug fixed, its subquery is no longer ordered, where an entity with an order by clause in its select query failed on SQL Server, which refuses one in a subquery.
- LocalEntityConnection, a failure is now logged once, with the statement which failed, where a select failing within an insert or update, a row locked for one, was logged again with theirs, or with null where there was none yet, a failure before any statement now logged as having no sql statement.
- LocalEntityConnection bug fixed, iterator() with the reference depth limit disabled now fetches foreign keys with a reference depth of zero as well, as select() does, where it left them out.
- LocalEntityConnection, select(Column, Select) now refuses a select for update, distinct values being no rows to lock, where H2, PostgreSQL, Oracle and Derby refused the statement and SQL Server, HSQLDB and SQLite ran it, locking nothing.
- LocalEntityConnection, composite keys are now divided between statements according to Database.maximumCompositeKeys() as well.
- LocalEntityConnection, a foreign key referencing columns which are not unique now fails with an exception naming the foreign key, the referenced entity and the key found twice, where the message was that of a collector, Duplicate key, attempted merging values.
- EntityResultPacker, the internal names of the property definitions it initializes to null now following PropertyDefinition.
- LocalEntityConnection.Builder, no domain found for the domain type now says how to supply or register one, where the message named the ServiceLoader.
### is.codion.framework.db.rmi
- RemoteEntityConnection bug fixed, an operation failing on the connection to the server, a session lost or a server unreachable, now throws a DatabaseException with the RemoteException as its cause, as its iterator does, where an UndeclaredThrowableException without a message was thrown.
- RemoteEntityConnection bug fixed, a connection replacing one which has gone bad no longer ends its session on the server before connecting, the server handing the session back, exempt from its connection limit, where a client on a server not accepting more connections could lose its place to another connecting in between, a transaction left open in the session being rolled back by AbstractEntityConnection.
- RemoteEntityConnection, a result which can not be read, a class it holds not on the client's classpath for example, now fails with the reason in its message, where the message was Remote call failed, the reason only in the cause chain.
### is.codion.framework.db.http
- HttpEntityConnection bug fixed, each request now states whether the connection has a transaction open, in the transactionOpen header, the server refusing a request in a transaction it does not have open and rolling back one the connection knows nothing of.
- HttpEntityConnection, a connection replacing another no longer ends its session on the server before connecting, as RemoteEntityConnection, the server handing the session back and rolling back a transaction left open in it.
### is.codion.framework.servlet
- EntityService bug fixed, a request from a client in a transaction, as stated in the transactionOpen header, is now refused with a DatabaseException in case its session has been lost, to the idle timeout or a restarted server, where a session was created for it and the request run and committed, what came before it having been rolled back, and a transaction open which the client states it does not have is now rolled back, the response to its start having been lost for example, where the client's operations went uncommitted while reporting success. A client not sending the header is served as before.
- EntityService bug fixed, an update of an entity modified elsewhere, its type from a composed domain, now reaches a json client as an EntityModifiedException, where it reached it as an UpdateEntityException, its object mapper looked up by the domain of the entity's type, not the one the client connected with.
- EntityService bug fixed, the keystore specified by codion.server.http.classpathKeyStore is now read from the classpath as the server starts, where it was written to a temporary file and set as codion.server.http.keyStore as the class loaded, before a value set in code could be, accessing the property loading the class, and one not found was reported as the keystore path missing.
### is.codion.framework.model
- EntityEditor.ComponentModels.searchModel() now back to creating the search model via EntitySearchModel.Builder.entityType() instead of foreignKey(), so all attributes are included by default, for the table selector.
- EntityExport.builder() now parameterless, the connection now specified via Builder.ConnectionStep, following the entity type.
### is.codion.framework.server
- EntityServer bug fixed, a database connection not from a connection pool, gone bad during a client's transaction, is no longer replaced until the transaction has ended, the operations following now failing, where each was run and committed on the replacement, the ones before it rolled back.
- EntityServer, whether a transaction is open on a connection is now answered without a database connection, where a pooled one was borrowed and prepared in order to answer, by the request establishing an HTTP connection for example.
- EntityServer bug fixed, a pooled database connection whose transaction can not be rolled back as its client disconnects, the connection gone bad, is now discarded by the pool, where it was returned to it, the next client connecting possibly handed it, failing to connect.
- EntityServer bug fixed, a pooled database connection gone bad, handed out by the pool as a client connects, is now discarded and another tried, once, where the client failed to connect and the connection was left borrowed, never returned to the pool. A database connection not from a pool is likewise closed, should the client fail to connect on it.
- EntityServerConfiguration.builder() now returns Builder.DatabaseStep, the database required up front, Builder.database() removed, where a configuration without one failed to start the server, saying the database must be set before initializing the server name.
### is.codion.swing.framework.ui
- EntityMergePanel.builder() now parameterless, the merge now specified via Builder.MergeStep.
- EntityEditPanel and EntityTablePanel bug fixed, the input fields to select and the attributes to edit are now sorted by caption with Text.collator(), in the locale specified by Text.COLLATOR_LOCALE, where the collator of the default locale was used.
### is.codion.tools.generator.domain
- DomainSource bug fixed, a column or foreign key named type now has its constant prefixed by the name of its entity, PROGRESS_TYPE, where its constant TYPE collided with the entity type's own, the source not compiling.
- DomainSource bug fixed, entities are now ordered by the longest chain of foreign keys from each, by table within the same, so that an entity follows the ones it references, where a larger domain could have an entity added before one it references, the domain failing to load.

## 0.18.95
### is.codion
- Every module's jar now ships R8 rules, META-INF/proguard, keeping the names of the module's classes in an application minified by R8, an Android release for example, whose message bundles, found by the names of their classes, were otherwise missing, one rule per package of the module's own.
### is.codion.common.reactive
- AbstractValueSet and AbstractValueList added, public extension bases holding the set or list themselves, every method final, so a set or list value with operations of its own needs to implement nothing.
### is.codion.common.model
- ProgressWorker bug fixed, a worker for a task implementing a handler interface, every asynchronous refresh among them, no longer fails in an application minified by R8, which renamed Handler.onException(), looked up by name to tell whether the task overrides it, the default now telling the worker itself.
### is.codion.common.db
- AbstractDatabase.configure(Connection) added, run on every connection created, for a database requiring setup per connection, the connection closed when it fails.
- AbstractDatabase.InitScripts added, the init scripts of a database, each run once in its life, moved from the H2 module, for a dialect to provide the record of the scripts run and how a script runs.
- Database.startTransaction(Connection) added, called by a connection before a transaction is started on it and before a write outside of one, doing nothing by default.
### is.codion.swing.common.ui
- ImagePane bug fixed, a pane used as a cell renderer, its parent a CellRendererPane, now decodes image bytes on the calling thread, where it painted no image, the image decoded in the background after the cell was painted.
- ImageView added, a display only component fitting image bytes to its size, for cell renderers and thumbnails, the bytes decoded when painted and scaled smoothly, the scaled images kept by their byte array, held weakly, ImageView.ORIENT added, ImagePane sharing its fit.
- TemporalInput.Builder.focusLostBehaviour() and adjustable() added.
- TextComponentBuilder.moveCaretToStartOnFocusGained() and moveCaretToEndOnFocusGained() replaced by caretPositionOnFocusGained(), which leaves the caret where a mouse press put it, or where it was after a temporary focus loss, selectAllOnFocusGained() taking precedence, and a look and feel no longer selects all on focus gained on its own, as FlatLaf did for formatted text fields.
- TemporalField and the masked text field now move the caret to the start on focus gained, the mask overwriting, so that typing from the start replaces the value, or only the part typed, where FlatLaf selected all, typing over the selection blanking the rest of the mask, and other look and feels left the caret where it was, at the end once a value was set, selectAllOnFocusGained() restoring the selection on a TemporalField.
- MultiInput, opening the members list via the button now focuses the field first, as a combo box's arrow button does, so that closing the list returns the focus to the field, Enter then refreshing a condition for example, where it returned to the component focused when the button was clicked.
### is.codion.dbms.h2
- is.codion.dbms.h2 now ships R8 rules keeping H2 whole in an application minified by R8, H2 writing the class names of its data types into the database file, a database written by one release otherwise unreadable by the next, and finding its driver and file systems by name.
### is.codion.dbms.sqlite
- SQLiteDatabase bug fixed, a UUID now read by parsing the text the driver stores it as, where reading one failed, the driver neither supporting getObject(index, UUID.class) nor, with LEGACY_JDBC, returning a UUID from getObject(index).
- SQLiteDatabase bug fixed, LocalDate, LocalTime and LocalDateTime values now read by parsing the text the driver stores them as, with or without LEGACY_JDBC, where with it reading one failed, the driver's getDate(), getTime() and getTimestamp() parsing its own format only, not the ISO text.
- SQLiteDatabase now writes LocalDate, LocalTime and LocalDateTime values as text in SQLite's own format, as its date and time functions write them, yyyy-MM-dd, HH:mm:ss and yyyy-MM-dd HH:mm:ss, a fraction of a second following without trailing zeros, where it wrote their toString(), seconds left out when zero and a T before the time, so that values written by SQLite's functions, current_timestamp for example, or by a script, compare with them in conditions.
- SQLiteDatabase bug fixed, a delete refused by ON DELETE RESTRICT now recognized as a referential integrity error, a ReferentialIntegrityException, where it went unrecognized, the driver reporting it as raised by a trigger, SQLITE_CONSTRAINT_TRIGGER, a delete refused by NO ACTION being reported as SQLITE_CONSTRAINT_FOREIGNKEY.
- SQLiteDatabaseFactory.SCHEMAS added, the schemas attached to every connection, each a database file of its own beside the main one, fieldbook-sync.db for the schema sync of fieldbook.db, with the main database's journal mode and synchronous setting, so that tables named by schema, sync.row_state for example, work as on a database with schemas.
- SQLiteDatabase now runs the init scripts, Database.INIT_SCRIPTS, of a database in a file, each once in its life, recorded in the main database's codion_init_script, a script and its record in one transaction, SQLite's DDL being transactional, so that a script failing leaves nothing behind, its statements split at the semicolons ending them, SQLiteDatabaseFactory.validateInitScripts() added.
- SQLiteDatabase now begins a transaction taking the write lock at once, BEGIN IMMEDIATE, so that a transaction reading before it writes waits for another writer, within the busy timeout, rather than failing or deadlocking, another writer not finishing in time failing it as ROW_LOCKED.
- SQLiteDatabaseFactory.database(url, schemas, initScripts) added, a database with the given schemas and init scripts rather than those of the configuration, as H2DatabaseFactory.database() has it.
- SQLiteDatabase now keeps a transaction's changes in memory until it commits, PRAGMA cache_spill off on every connection, where a transaction changing more than SQLite's page cache holds, 2 MB by default, wrote the database file to make room, taking its exclusive lock and keeping it until it ended, the readers on other connections waiting that long.
- SQLiteDatabase bug fixed, a database whose files hold nothing, as a first start killed before it committed anything leaves them, now runs its init scripts as a new one, where it was taken for an existing one from before the scripts were recorded, every script recorded as run and none run, the database left without its tables for good.
- SQLiteDatabase bug fixed, an init script holding a statement beginning or ending a transaction, BEGIN, COMMIT, END or ROLLBACK, is now refused before any of it runs, where a COMMIT, as a script written for another database may end with, ended the transaction recording the script, the rest of it running outside one and the start failing, and a ROLLBACK left the script recorded as run with what came before it undone.
- SQLiteDatabase now refuses to attach schemas, SQLiteDatabaseFactory.SCHEMAS, to a main database in WAL mode, creating a connection throwing an IllegalStateException, where a transaction writing several of the files could be committed in some and not in others by a crash, which no test of an application shows.
- SQLiteDatabase now runs the init scripts of a database whose connections enforce foreign keys with the foreign keys not enforced, each script's checked before it is committed, PRAGMA foreign_key_check, a script leaving a row referencing none refused, so that a script can replace a table other tables reference, as SQLite documents a change ALTER TABLE can not make, which was refused, the foreign keys not to be turned off within the script's transaction; a delete in a script no longer cascades.
- SQLiteDatabase now writes a time to the microsecond, what is past it left out, LocalTime, LocalDateTime, OffsetDateTime and OffsetTime values alike, where it wrote every digit a value had, nine from a clock counting nanoseconds, SQLite's columns having no precision, a database with one, a server the database is synced with say, keeping six, the two then differing, a conflict to the sync.
- SQLiteDatabase now registers upper() and lower() as Java has them on every connection, in place of SQLite's own, which change the letters of ASCII alone, a case-insensitive condition, likeIgnoreCase("þing%") for example, then finding Þingvellir, where it found a value only with its letters beyond ASCII in the same case, and makes LIKE case-sensitive, PRAGMA case_sensitive_like, where a case-sensitive condition ignored the case of an ASCII letter, like("h%") finding Heath; neither function nor LIKE then belongs in the database's schema, a connection made past the dialect having SQLite's.
- SQLiteDatabase now refuses a connection with an IllegalStateException saying why, where the driver's classes, by which upper() and lower() are registered, are not accessible to it, the dialect on the module path and the driver on the class path, rather than on the module path as well, where the connection failed with an IllegalAccessError; a connection neither the driver's nor wrapping it is refused likewise, where it was left with SQLite's own functions.
### is.codion.framework.domain
- Column.Generator.preserving() and Column.Generator.Preserving added, a generator inserting a value the entity holds as it is, the given generator making one where it holds none, a row copied from another database keeping its key.
- Column.Generator.columnDefault() added, a generator leaving the column out of the insert so that its default makes the value, a UUID by default random_uuid() for example, a key read back from the generated keys.
- is.codion.framework.domain now ships an R8 rule keeping the names of the classes declaring a static DomainType field in an application minified by R8, where a domain type named for its class by domainType(Class) was otherwise named for the renamed class, a remote connection then finding no such domain.
- Column.Generator.identity() bug fixed, the key now read from the one column a driver returns in the generated keys, whatever its name, SQLite's last_insert_rowid() for example, where it was looked up by the column's name, an insert then failing with no such column, by name still where there are several, PostgreSQL returning every column.
- Column.Generator.uuid() added, a generator making a random UUID before insert, for a database without a function making one, SQLite for example, preserving(uuid()) inserting a value given.
- ColumnDefinition bug fixed, a getter or setter resolved from a database now kept with it, resolved again for another, where a domain used with two databases, a row copied from one to the other say, read and wrote the second with the first's, SQLite's OffsetDateTime for one then failing to read.
### is.codion.framework.db.local
- LocalEntityConnection bug fixed, an insert now asks for the generated columns by name, in the case the database stores an unquoted name in, where it asked for the generated keys as such, Oracle then returning the row's ROWID, Column.Generator.identity() failing there.
- LocalEntityConnection now calls Database.startTransaction() when a transaction is started, and before an insert, update or delete outside of one.
- LocalEntityConnection bug fixed, count() and select(Column, Select) now close their statement before committing, where SQLite, its driver beginning a transaction again at once, kept the read lock of the statement still open, a writer on another connection then waiting for it, failing as busy.
### is.codion.framework.db.http
- JdkHttpTransport now asks for a gzip compressed response, which the EntityService provides when asked, and decompresses it, where java.net.http does neither, a response of entities in JSON a tenth the size.
- is.codion.framework.db.http now ships an R8 rule not warning of java.net.http, absent on Android, where JdkHttpTransport is never loaded, R8 otherwise refusing to build an application using the module.
### is.codion.framework.json.domain
- is.codion.framework.json.domain now ships R8 rules keeping Jackson's TypeReference subclasses, EntityObjectMapper's entity and key list references among them, whose generic signatures R8 would otherwise strip in an application it minifies.
### is.codion.framework.json.db
- is.codion.framework.json.db now ships R8 rules keeping ErrorEnvelope's Jackson creator and accessors, which R8 would otherwise remove in an application it minifies, an error response then unreadable.
### is.codion.framework.model
- EntityEditor.EditorTasks.insert(), an existing active entity is now inserted as a new row whatever its generators, its generated values left out where unmodified so that the generators make them, a value changed, a key typed in for example, inserted as it is.
- EntityComboBoxModel.Builder.EntityTypeStep.foreignKey() bug fixed, the columns the foreign key references now selected along with those it includes, where a referenced column other than the primary key was left out, the entity selected setting the foreign key column to null.
- EntitySearchModel.Builder.EntityTypeStep.foreignKey() added.
- EntityEditor.ComponentModels.searchModel() and ForeignKeyConditionModel, the search and combo box models for a foreign key now built via foreignKey(), selecting the attributes the foreign key includes rather than all.
### is.codion.swing.framework.ui
- EntityEditPanel bug fixed, the focus no longer returns to the Update or Delete button after an update or delete, where clicking it or using its mnemonic left the focus on the now disabled button, out of reach of the keyboard, a push button no longer counted as the last focused component, the initial focus component requested in case the last focused one can no longer receive the focus.
- EntityEditPanel.InputFocus bug fixed, a disabled component no longer receives the focus, where requesting the focus for one, a field disabled while the entity exists for example, by request() or on a validation error or modified warning, left the focus on it, out of reach of the keyboard, the initial focus now falling back to the default component of the focus traversal policy, and the focus after insert to the initial focus, in case the component specified is disabled, where the focus stayed where it was.
- EntityEditPanel, the last focused component is now held weakly, no longer keeping a removed component, or a closed window, from being garbage collected until the focus moves on.
- EditorComponents.persistToggle() added, the attributes which components have a persist toggle, those of a detail editor in its own instance, letting the user choose which values persist after an insert or clear, a pin following the caption of the label, dimmed while off, toggled by clicking it, or by ControlKeys.PERSIST, Alt-P, while the component has the focus, the choices stored with the edit panel preferences, FrameworkIcons.PIN added.
- EditorComponents.PERSIST_TOGGLE added, giving every field a persist toggle, persistToggle().remove() opting one out, the persist toggles now shown and enabled only while the edit panel can insert.
- EditorComponents.PersistToggle added, returned by persistToggle(), its all() giving every field of a single panel a persist toggle.
- EntityEditPanel.setupKeyboardActions() now excludes ControlKeys.PERSIST.

## 0.18.94
### is.codion.common.reactive
- Observable.changed() bug fixed, Change.previous() is now the latest instance notified, where it was the instance last reported, an equal one replacing it since, a refreshed entity for example, ignored.
- Observable.changed() now returns ChangeObserver, its previous() and current() observers notified with the values of each change, for method references taking the value.
- Value.link() bug fixed, a value set again by a listener added before the link, trimmed or reverted for example, is now followed by the other end, which was set to the value replaced, the two out of sync, and Observable.changed() no longer reports a change back to the value replaced, the link and the change observer now reading the value rather than the one notified.
- State.Group bug fixed, an exception as a member is deactivated, from a listener or a locked member, no longer stops the group from deactivating its members, where it did for good, two members then active at once.
- ValueList.Builder and ValueSet.Builder bug fixed, link() no longer throws NullPointerException, and the collection given to value() is now copied, where it became the value, changing with the caller's collection, unvalidated and unnotified.
- State bug fixed, reading its observable on another thread while the state is set, and a when() losing its last listener on another thread while the state notifies, no longer deadlock, the observable now reading without its lock and notifying outside it.
- Value.observable() bug fixed, its changed() now returns the value's change observer, where each call created a new one, subscribed to the value for good, and a listener added through one could not be removed through the value's.
- Observable.changed() bug fixed, the default implementation, a new instance per call, now subscribes to the observable only while it, its previous() or its current() has listeners or consumers, where each instance subscribed for good, accumulating on the observable.
- State.Builder.link() bug fixed, building a state linked to a true one no longer throws NullPointerException.
- State.Builder bug fixed, a second state built by the same builder no longer notifies the observers of the first when set, each state's value now built from the builder's settings by a value builder of its own.
- Value.link() bug fixed, a link refused by a validator now leaves both values as they were, where the linked value had been set and still followed the original, both ends now validated before anything is set or registered.
- ValueCollection.containsOnly() bug fixed, the elements now compared by membership both ways, where the sizes were compared, so that a duplicate in the values given stood in for a missing element, (a, b) containing only (a, a), and a list holding a duplicate did not contain only its own elements.
- ValueSet.sort() bug fixed, a set notifying each time it is set now notifies once, where it notified twice, and a locked set now refuses a sort changing its order, as a locked list does, where it was sorted, the reorder being no change by set equality.
- State.contains() bug fixed, setting the state now asks the set first, so that a change the set refuses, locked or by a validator, is refused by the state as well, where the state changed and the set did not.
- State.Group.fallback() bug fixed, now synchronized with the group's add(), remove() and the deactivation of its members, where it read the members and set the fallback without the group's lock.
- ObservableValueCollection.containsAll(), containsOnly() and containsNone(), ValueCollection.set(), ValueList.valueList() and builder(), and ValueSet.valueSet() and builder() now take Collection<? extends T>, as addAll() and removeAll() do, and State.Builder.when() a Predicate<? super Boolean>, as Observer.Builder.when() does.
- Value, State and Observable.changed(), a listener or consumer setting the value again now supersedes the notification in progress, which ends once the nested one has run, the listeners and consumers after it hearing the new value alone, where they then heard the value it replaced, the last value they heard not the current one, Event and Signal still notifying each occurrence.
- ValueList and ValueSet bug fixed, a when() or changed() losing its last listener on another thread while the collection notifies no longer deadlocks, a listener list no longer guarded by its owner's monitor, which a collection holds while it notifies, update() is now atomic, as add() and remove() are, and reading a collection or a state now takes no lock, never waiting for the listeners of a change being notified on another thread.
- Value.link() bug fixed, values notifying on every set, Notify.SET, linked in a cycle, a diamond for example, no longer overflow the stack when set, a link no longer pushing a value come back round to it, which the far end already holds.
- Observer.when() and Observable.changed() bug fixed, one whose weak listeners and consumers have all been collected now unsubscribes when next notified, where it stayed subscribed for good, nothing pruning its listeners, a notification now pruning dead weak references as an add or a remove does.
- Value.observable(), changed() and locked(), and ValueCollection.value(), now created lazily under a lock no notification holds, where they synchronized on the value, so that a first call on another thread no longer waits for the listeners of a collection's change.
- Parameters widened to wildcard types, collections taking ? extends their elements, where a subtype fits.
- Value.link() bug fixed, a value set again while its own set() is still running, after its notification, an editor value by an edited() consumer or a propagator for example, is now followed by the other end, which kept the value replaced, a component showing what was typed while the editor held the value it came back as.
### is.codion.common.utilities
- PropertyStore.writeToFile() now leaves out the values equal to their defaults, so that a default changed later applies, where every value was written, fixing a default in the file once written.
- PropertyStore.writeToFile() now leaves out the values given as system properties, on the command line for example, unless changed since, writing the values loaded in their place, where a value given once was written to the file, kept from then on.
- PropertyStore.setProperty() bug fixed, a null value now removes the property, where it threw NullPointerException.
- PropertyStore.setProperty() and removeAll() now set and clear the system properties, as PropertyValue does, where a property loaded kept its system property when changed or removed, and one set got none.
- Parameters widened to wildcard types, collections taking ? extends their elements and functions ? super their arguments and ? extends their results, where a subtype or supertype fits.
### is.codion.common.model
- FilterComboBoxModel.Builder.select() renamed selectedItem(), ItemComboBoxModelBuilder.selected(T) renamed selectedValue() and selected(Item) renamed selectedItem().
- ItemComboBoxModelBuilder.selectedItem() now accepts null, for none, where it threw, and selectedValue(null) now selects none, where it threw without a null item, the null item representing none, if any.
- Parameters widened to wildcard types, collections taking ? extends their elements and functions ? super their arguments and ? extends their results, where a subtype or supertype fits.
- FilePreferences.backup() removed, the preferences migrator having been its only caller.
- FilePreferences.flush() and sync() bug fixed, the file lock is now held from the reload to the write, where it was held for the write only, so that of two instances of an application flushing at the same moment one replaced what the other had just saved.
- FilePreferences and JsonPreferences bug fixed, a value is now returned as it was put, one starting with a bracket no longer parsed leniently and returned as the JSON it was taken for, (a, b) coming back as ("a","b"), and an empty object within a JSON value no longer removed when the file is saved, a value now stored nested only when it is JSON as written by JSONObject.toString(), as a string otherwise.
- FilePreferences bug fixed, the file is now written in UTF-8, as it is read, where it was written in the default charset, so that a JVM with another default, -Dfile.encoding=COMPAT on Windows for example, read back characters outside ASCII as others.
- FilePreferences.flush() and sync() bug fixed, a file found corrupt when reloaded no longer replaces what has been read and put with nothing, the next save then writing only the changes made since, the preferences held are now kept and written back, and a corrupt file is now backed up once, where it was backed up again at every flush and left corrupt while there was nothing to save.
- FilePreferences.flush() and sync() bug fixed, an unsaved change re-applied on a file another instance has saved in the meantime is now left out, and logged, where the file uses its name differently, a node where it puts a key or a key where it needs a node, where the key replaced the node and its subtree, the removal of a node removed a key of its name, and the other way round IllegalStateException was thrown, then and at every flush after, the changes following the one that failed lost.
- FilePreferences, the temporary file a save writes is now named after the preferences file, and one left behind by a JVM that ended while saving is removed by the next save, where it was named at random and stayed for good.
- FilePreferences and JsonPreferences bug fixed, a node name may now be of any length, as a key and a value may, where one of more than 80 characters, Preferences.MAX_NAME_LENGTH, was refused with IllegalArgumentException.
### is.codion.common.db
- ErrorType.DEADLOCK added, the transaction chosen as a deadlock's victim, recognized on every database but SQLite, which has none.
- Parameters widened to wildcard types, functions taking ? extends their results, where a subtype fits.
### is.codion.dbms.db2
- Db2Database bug fixed, a deadlock, reason code 2, is now reported as ErrorType.DEADLOCK, where it was ROW_LOCKED.
### is.codion.dbms.derby
- DerbyDatabase bug fixed, a deadlock is now reported as ErrorType.DEADLOCK, where it was ROW_LOCKED.
### is.codion.dbms.h2
- H2Database bug fixed, a table qualified by a schema that doesn't exist is now reported as ErrorType.TABLE_NOT_FOUND, as on PostgreSQL, where it had no error type.
- H2Database bug fixed, an embedded file database is now created without DB_CLOSE_DELAY=-1, which H2 keeps as the database's own setting, so it stayed open once its last connection closed, in every later process too, until shut down; an in-memory one keeps it.
### is.codion.framework.domain
- Parameters widened to wildcard types, collections and maps taking ? extends their elements and keys, and comparators ? super their arguments, where a subtype or supertype fits.
- ReportException, the message constructor parameters now @Nullable, a wrapped exception's message possibly null.
- TransientAttributeDefinition.Builder.modifies() now false by default, a transient value not making the entity modified unless configured to, for one a custom persistence stores by other means, where it did by default, an update of an entity with only transient values modified then throwing.
- OrderBy.Builder.descendingIgnoreCase(Column...) bug fixed, now takes String columns only, as the other three ignoring case, where it took any column, one of another type then ordered as text, 950 before 5000, and all four now refuse a column which is not String based with IllegalArgumentException, one of a deserialized select for example.
- EntityDefinition.Builder.captionResourceKey() and descriptionResourceKey() renamed captionResource() and descriptionResource(), as the attribute builder's.
- FunctionType, ProcedureType, ReportType, Entities.Configurable and the derived and denormalized attribute builder steps now sealed, as DomainType, EntityType, ConditionType and the other builders and steps are.
- EntityDefinition and ColumnDefinition, what a definition a client receives from a server comes without now throws IllegalStateException when asked for, table(), selectTable(), selectQuery(), optimisticLocking() and condition(), and a column's name(), expression(), converter(), generator(), get() and set(), where these returned null, false or an empty Optional, or threw NullPointerException.
- OrderBy.orderByColumns() renamed columns.
- ForeignKey.Reference.foreign() renamed referenced().
- ForeignKeyDefinition.attributes() renamed include().
- EntityValidator.validated() parameter now Attribute instead of AttributeDefinition.
- EntityValidationException.attributes() renamed exceptions().
- AttributeDefinition.format(value) renamed formatted().
- AbstractReport.reportPath now private, reportPath() accessor added.
- NullValueException, redundant value parameter removed.
- DomainType.domainTypeByName() renamed getOrThrow().
- Entity.values(keys) removed.
- AbstractReport.loadAndCacheReport() renamed report().
- EntityDefinition.ForeignKeys.foreignKeyColumn() renamed contains().
- ValueAttributeDefinition.Builder.validator() now takes AttributeValidator<? super T>, defaultValue() DefaultValue<? extends T> and DerivedAttributeDefinition's with() DerivedValue<? extends T>, a validator of a supertype and a supplier of a subtype now accepted, a validator of numbers by an integer column for example.
- Entities.primaryKey() and primaryKeys(), EntityDefinition.primaryKey(), Entity.formatted(), EntityDefinition.Attributes.derivedFrom() and ForeignKeys.definitions(), type parameter removed, each one appearing once and checking nothing, the key values now Object and the attributes and columns wildcards.
- ConditionType bug fixed, toString() now returns the entity type and name, where it was not implemented, so that the message of a condition string not found named the instance by its identity hash.
- Conditions and the validation exceptions, serialVersionUID added to AbstractCondition, AttributeValidationException, EntityValidationException, InvalidItemException and NullValueException.
- DomainModel, the exception messages for a report already defined and a report not found now worded as the ones for procedures and functions.
- DerivedAttributeDefinition.DerivedBuilder.cached() and TransientAttributeDefinition.Builder.modifies() now return the builder type parameter, as the other builder methods do.
- Attribute.attribute(EntityType, String, TypeReference) and Column.column(EntityType, String, TypeReference) removed, used by the framework alone, EntityType.attribute() and column() being the ones to use.
- Entity.Key.optional() and optional(Column), EntityDefinition.primaryKey(value), EntityFormatter.Builder.value(Attribute, Format), EntityValidationException(AttributeValidationException), AttributeDefinition.MNEMONIC_RESOURCE_SUFFIX and DESCRIPTION_RESOURCE_SUFFIX and Report.fullReportPath(String) removed, used by nothing outside their packages.
### is.codion.framework.db
- Parameters widened to wildcard types, collections taking ? extends their elements, where a subtype fits.
### is.codion.framework.model
- AbstractEntityTableModel now logs a warning, once, when a selected entity's primary key is missing, a primary key column not declared nullable holding null, as a view's outer join may leave it, the entity equal to no other and taken for a new one by the editor, the selection cleared as soon as made.
- EntityComboBoxModel.Builder.select() renamed selectedItem().
- Parameters widened to wildcard types, collections taking ? extends their elements and functions ? super their arguments and ? extends their results, where a subtype or supertype fits.
- AbstractEntityEditor bug fixed, a master whose detail editors still hold the previous master's details, during an asynchronous detail load or after one which failed, can no longer be inserted, updated or deleted, where the previous master's details were persisted with it, and modified() no longer counts them, a replace() of the same entity during the load now leaving it to land, where it was dropped, the detail editors holding the previous master's details for good.
- AbstractEntityEditor bug fixed, modified() no longer reads true for a moment when a master with an always present detail is set after defaults() or clear(), what persists with the master now recomputed whenever its own states are, where defaults() and clear() computed it against the previous master.
- AbstractEntityEditor bug fixed, a detail load which fails now clears the detail editors, where they kept showing the previous master's details.
- EditorTasks bug fixed, insert(), update() and delete() now validate the details persisted with the active entity, and check their settings, before notifying the before event, which fired for a persist then refused by a detail.
- EditorTasks bug fixed, the result of an insert, update or delete of the active entity no longer replaces or resets the entity of an editor set to another one since the task was created, nor the details loaded for it, where the editor went back to the persisted entity, or to the defaults after a delete, having notified the other.
- AbstractEntityEditor bug fixed, a foreign key column whose default the database provides, withDefault(), is now left out of the entity by defaults() and clear() where its foreign key gets no value, as other such columns are, where the foreign key was set to null, its columns along with it, so that the insert wrote null over the database default.
- AbstractEntityEditor bug fixed, an edit now notifies every value it changes, transitively, where a value derived from a foreign key of an edited column, one derived from a column of an edited foreign key, and another foreign key sharing a column with an edited one changed unnotified, a component showing them stale.
- EditorValue.edited() bug fixed, it no longer fires for a foreign key value replaced because the referenced entity was updated or deleted elsewhere, nor for EditorEntity.revert(), neither being an edit, as propagators already treated them, where an edited() consumer modified a record nobody had edited, or left a reverted one modified.
- EditorValue.propagate(), a propagator now also applies each time its value changes along with another value edited, as edited() is notified, a propagator on a foreign key column with the foreign key edited for example, where it applied only to its own value being set.
- EditorValue bug fixed, valid() and error() now follow the validation of the entity as a whole, refreshed for every value on each edit, entity set and change of validator, where they were refreshed for the value edited only, stale where a rule spans attributes, created from a validation of the value alone, disagreeing with the entity for an unmodified value of an existing one, and validate() set the valid state but not the error.
- AbstractEntityEditor bug fixed, a validator giving two validation exceptions for one attribute no longer breaks every edit, the first message kept.
- EditorEntity, a delete now notifies changed() with the defaults the editor is reset to, not preceded by changing(), a delete not being cancellable, where it notified replaced() with null, and a detail editor which a load finds empty notifies as one finding a detail does, changed() on a set and replaced() on a replace, where it notified replaced() with null, replaced() now never notified with null.
- DetailEditors bug fixed, a detail editor's validator now tests the link's present predicate on the entity it validates, where it read the detail editor's own present state, so another entity, a table model row for example, went unvalidated while the editor's detail was absent, and was validated while present though absent itself.
- DetailEditors bug fixed, add() now refuses a detail editor which is the master editor itself or one of its master editors, where the registration was accepted, every reset and load of the editors then overflowing the stack.
- EntityEditor.Modified.attributes() no longer includes a transient attribute which does not make the entity modified.
- EditorTasks.insert() bug fixed, a null the active entity holds in a column whose default the database provides, withDefault(), is now left out of the entity inserted, the database filling it in, where a value given and then cleared was inserted as null, one never given getting the default, the insert failing where the column is not nullable.
- EditorValue.set() bug fixed, the first value of one a new entity does not hold, a column whose default the database provides or a foreign key given no value for example, is now a change from null, where the entity took it for its initial value, the value then unmodified, its own original and not reverted, and a propagator giving its target null when the value returned to it.
- EditorValue.populate() added, a State, disabled by default, having the editor hold the value so that it can be edited where the entity comes without it, a column not selected by default for example: a new entity holds it as null, an existing entity set or replaced without it gets it loaded by its primary key, in the background with a UI, the entity's changed() and replaced() then firing once it has arrived, after the call has returned, as with detail editors, and a fresher instance of the same entity, a table refresh, gets it loaded anew, the editor holding the one it had meanwhile.
- AbstractEntityEditor, an entity inserted or updated is now published to PersistenceEvents without the values the editor populates which are not selected by default, so that a large value does not reach the foreign key references to the entity, the editor's own events carrying it as it is.
- EntityApplicationModel and EntityModel store() and restore() bug fixed, an exception thrown by a model, by its table or edit model or by a detail model, an override failing or a preferences key no node can be named by, is now logged and the others still stored or restored, where it ended the walk.
### is.codion.framework.server
- EntityServer now logs a warning when it starts for a domain whose entities can not be serialized, naming the validator, comparator, exists predicate or formatter preventing it, such a domain failing a client which fetches the entities when it connects, as an RMI client does.
### is.codion.framework.servlet
- EntityService.USE_VIRTUAL_THREADS renamed VIRTUAL_THREADS.
### is.codion.swing.common.model
- Parameters widened to wildcard types, collections taking ? extends their elements and functions ? super their arguments and ? extends their results, where a subtype or supertype fits.
### is.codion.swing.common.ui
- FilterTable, FilterList and FilterTree, a selection background of the look and feel too close to the rows around it to stand out, as in many themes once alternate rows are shaded, is now moved toward white or black until it is a minimum distance from them, 0.08 in OKLab, 0.05 for the inactive one, while the selection foreground keeps a contrast of 3:1, a selection background set on the component left as is.
- ImagePane.Builder.orient() and ImagePane.ORIENT added, an image set as bytes displayed turned as its EXIF orientation says, a phone's photo for example, false by default, the bytes left as they are.
- ImagePane now decodes image bytes set on the event dispatch thread in the background, where the component value always sets them, the image null until decoded, the latest bytes winning, ImagePane.ASYNC, async(), decoding(), exception(), Builder.async() and onException() added, ImageValue.set(byte[], Consumer) and set(String, Consumer) added, called with the image once set, bytes failing to decode now clearing the image, where it was left displaying the one before.
- ImagePane.readImage() removed, ImageValue.set(String) reading a file and decoding it in the background, ImageIO for anything else.
- ImagePane bug fixed, ImageValue.set(byte[]) with null or empty bytes now clears an image set directly, where it was left displayed, the bytes being empty already.
- ComboBoxSelectionDialogBuilder.defaultSelection() and ListSelectionDialogBuilder.defaultSelection(T) now accept null, for no default selection, replacing one set before.
- ComboBoxSelectionDialogBuilder.defaultSelection() and ListSelectionDialogBuilder.defaultSelection(T) renamed selectedItem(), ListSelectionDialogBuilder.defaultSelection(Collection) renamed selectedItems(), so null needs no cast.
- Parameters widened to wildcard types, collections taking ? extends their elements and functions ? super their arguments and ? extends their results, where a subtype or supertype fits.
- ProgressWorkerDialogBuilder bug fixed, a progress dialog with an owner, being modal, now stays up for at least HIDE_DELAY once shown, where it was hidden as soon as the task finished, the time it was shown only recorded once it was hidden.
- ProgressWorkerDialogBuilder bug fixed, a progress dialog with an owner, being modal, now blocks input from when its task starts, keys application wide and the mouse within the owner, where the owner took input until the dialog showed, after SHOW_DELAY, a key typed into a form then overwritten by the result of the task.
- ProgressWorkerDialogBuilder.HIDE_DELAY changed to 350.
### is.codion.swing.framework.model
- Parameters widened to wildcard types, collections taking ? extends their elements, where a subtype fits.
### is.codion.swing.framework.ui
- Parameters widened to wildcard types, collections taking ? extends their elements and functions ? super their arguments and ? extends their results, where a subtype or supertype fits.
- PreferencesMigrator removed, preferences stored in the layout used before 0.18.81 are no longer converted when an application starts, what a file still holds in that layout is left in place and no longer read.
- EntityApplicationPanel bug fixed, an exception thrown when the model or the panels store or restore their preferences no longer costs the other its preferences, where nothing at all was stored on exit and the application failed to start.
- EntityTablePanel.preferencesKey() removed, read by nothing since 0.18.81, the preferences of a table panel being stored under the key of its entity panel, EntityPanel.preferencesKey(), so that overriding it had no effect.
- EntityTablePanel bug fixed, the export preferences are now removed when there are none to store, where the ones stored before were left in place, so that a list of export configuration files the user had cleared came back the next time the application was started.
### is.codion.tools.loadtest
- Parameters widened to wildcard types, functions taking ? super their arguments and ? extends their results, where a subtype or supertype fits.
### is.codion.plugin.jasperreports
- Parameters widened to wildcard types, functions taking ? super their arguments and ? extends their results, and maps ? their values, where a subtype or supertype fits.
- JasperReports.fillReport() now copies the parameters given, which the report fills in, where it filled in the map given, which had to be modifiable.
- JRReport now takes Map<String, ?> parameters, where it took Map<String, Object>, its report types declared ReportType<Map<String, ?>, R>, and fill() copies the parameters given, which the report fills in, as JasperReports.fillReport() does.
- JasperReportsDataSource, the onNext constructor parameter now @Nullable, null meaning none, as handled.
### is.codion.plugin.flatlaf.intellij.themes
- FlatLookAndFeelIntelliJThemes, the table selection backgrounds of the Akusan Gray, Atom One Light, Codely Light, Darcula Solid and Github Light themes reverted to the themes' own, FilterTable now keeping a selection distinct.
- FlatLookAndFeelIntelliJThemes, the Obsidian Sunset themes now set their selection foreground, where FlatLaf derived a near black one from their translucent selection background, unreadable on it, and Espresso Light's table and list selection foreground is now its foreground, where pink on light yellow was barely readable.
- JSpecify annotations added.

## 0.18.93
### is.codion.common.reactive
- State.matches(observable, value) renamed is().
- State.matches(observable, predicate) and Observer.Builder.when(predicate), the predicate's parameter now nullable, as in Observer.when(predicate).
- State.Builder.notify() removed, a state now always notifies on change only, its observers, not() and the state combinations notified only of genuine transitions.
- Event split in two, Event now without data, triggered by run() and listened to via Sensor, and Signal added, carrying data, triggered by accept() and observed via Observer, so a consumer can no longer be notified with null by run().
- Sensor and AbstractSensor added, the listener methods moved to Sensor from Observer, which extends it, so a listener can listen to an event, a signal, a value or a state alike.
- Event.observer() replaced by Event.sensor(), Signal.observer() providing the observer of a signal.
- sensor and signal packages added, holding Sensor and Signal.
- Observable and Change moved to the observable package.
- State.isNot(observable, value) added.
### is.codion.common.rmi
- AbstractServer, a connection requested while the server is shutting down is now refused with ConnectionNotAvailableException, where a LoginException was thrown, which the json channel reported as an internal error, logged as an error.
- Server.Locator.Builder.locate() now finds a server without connections available, after those with, its connect() then refusing with ConnectionNotAvailableException, where it was left out, a client finding only such a server told that none was available.
- AbstractServer, a server with authenticators now refuses a connection passing none of them, its client type, the client's own claim, having no authenticator of its own and no shared one to pass, unless exempt via ServerConfiguration.AUTHENTICATOR_EXEMPTIONS, added, where such a connection was authenticated by the database alone.
- AbstractServerAdmin is now abstract, as its name says, its constructor protected as before.
- AbstractServer bug fixed, an auxiliary server, the HTTP one for example, accepted requests before the authenticators were loaded and before the subclass was constructed, the constructor now publishing nothing, AbstractServer.start() added, exporting the server, starting the auxiliary servers, binding the server in the registry and starting the connection maintenance.
- ServerConfiguration.Builder.auxiliaryServerFactory(Collection) renamed auxiliaryServerFactories(), now replacing the factories configured via the property or set before, as authenticatorExemptions() now does, where both added to them.
- ServerConfiguration.Builder.auxiliaryServerFactory(String) and authenticatorExemption(String) added, adding to those configured via the properties or set before, which the plural setters replace.
### is.codion.common.i18n
- Icelandic mnemonic for clear changed to E, no longer clashes with refresh.
### is.codion.common.model
- MultiSelection.Indexes.added() and removed() added, notified with the indexes added to and removed from the selection, whatever changed it, along with indexes().
- FilterModel.Refresher and FilterTreeModel bug fixed, a superseded refresh or load is no longer interrupted, it runs to completion, its result discarded, as an interrupt never stopped a statement, but closed the connection on Oracle and Derby, failing the newer one with it, and an H2 file database for every connection until reopened.
- FilterModel.Refresher now runs one asynchronous fetch at a time, a refresh asked for during one starting when it ends, replacing any already waiting, so a burst of refreshes no longer keeps the connection busy with fetches whose results are discarded, holding up what comes next.
- FilterModel.Items.remove(items) bug fixed, adjacent items are now reported as one deletion, where a list displaying thousands of selected items froze the application measuring all its cells for each.
- FilterComboBoxModel bug fixed, an unsorted model now keeps the order of its items through filtering, an item included again returning to its position, where it was appended, permanently reordering item combo box models and entity combo box models ordered by the query.
- FilterComboBoxModel.items().get() now returns the items in their natural order, the order they were set and added in, as the table and list models do, where it returned the included items, then the excluded ones.
- FilterComboBoxModel.items().remove(Predicate) bug fixed, the predicate no longer receives the null item of a nullable model.
- FilterComboBoxModel bug fixed, the included items of a nullable model are now indexed without the null item, get(int) and indexOf() as size() and get() already were, where get(0) returned null and an indexed loop never reached the last item.
- FilterComboBoxModel.items().contains(null) and items().included().contains(null) now return false for a nullable model, the null item not being among the items, nullable() telling whether null is selectable.
- TableConditions.Builder.exclude() now replaces the conditions excluded before, as builder methods do, where it added to them.
- FilterModel.Items.remove(item), remove(items), replace(item, replacement) and replace(items) now act on every equal occurrence of an item, where they acted on one, remove(item) on the first and remove(items) on the last, so a deleted or updated entity no longer leaves an equal copy behind in a table model; removing by index still removes the one at the index.
- MultiSelection.singleSelection(), switching to single selection now keeps the highest selected index, as single selection does when indexes are selected, notifying changing(), and switching back leaves the selection as is, where both cleared the selection.
- MultiSelection.Items.set(Collection) now accepts null, clearing the selection as set(List) does, which makes a call with a List no longer ambiguous from Kotlin.
- MultiSelection.Items.set(Collection) bug fixed, a locked selection now rejects it and the validators now see its items, as with set(List), which it bypassed.
- ConditionModel.changed(), TableConditions.changed(), SingleSelection.changing(), MultiSelection.changing(), changed() and adjusting(), the same on MultiSelection.IndexStore, and SummaryModel.valuesChanged() now return Sensor, notified without data.
### is.codion.dbms.h2
- H2Database, an embedded database's init scripts now each run once in its life, recorded in CODION.INIT_SCRIPT with a checksum, line endings aside, an existing file database running those listed it has not yet run, in order, where they ran on its creation alone, one without the record, created before, recording every script listed as run the first time, running none, one refusing sa without a password left alone, administered, the database refused where a script has changed since it ran, has run but is no longer listed, or has run while one listed before it has not.
- H2Database bug fixed, an existing database opened through a file system prefix, jdbc:h2:async: or jdbc:h2:retry:nio: for example, or in the user's home, jdbc:h2:~/, is now found, where it was taken for a new one at each start, its init scripts run again unless recorded as run, and DB_CLOSE_DELAY=-1 set on it; name() no longer includes the prefix.
- H2Database, an init script moved, listed by another path with its content unchanged, is no longer refused, its record taking the new path.
- H2Database, an init script's checksum now read as RUNSCRIPT reads the script, H2's FILE_READ finding nothing in a classpath resource on Android.
- H2DatabaseFactory.validateInitScripts() added, refusing a database as opening it would, changing nothing.
### is.codion.framework.domain
- ColumnDefinition bug fixed, a column whose name is quoted, one which isn't in the case the database folds names to for example, is now found by its name in a result set, an identity key or a column of a select query giving its columns, where it wasn't found, failing the insert or the select.
- Condition.and(), or() and combination() now throw IllegalArgumentException for conditions based on different entity types, where the combination took the entity type of the first one.
### is.codion.framework.domain.db
- SchemaDomain, a table or column name not in the case the database folds unquoted names to, one created quoted, is now quoted in SQL via EntityDefinition.Builder.table() and ColumnDefinition.Builder.name(), keeping its case in the entity type and attribute names whatever lowerCaseIdentifiers() says, captions now splitting camel case names into words.
### is.codion.framework.domain.test
- DefaultEntityFactory renamed AbstractEntityFactory, now abstract with a protected constructor, an extension base, EntityFactory.entityFactory(connection) added, providing the default.
### is.codion.framework.db
- EntityConnection.Count.all(), where() and having() now return a Count.Builder, as the Select factories do, Count.builder() removed, a count with both clauses now Count.where(where).having(having).
- EntityConnection.Select.Builder.having() and Count.Builder.having() now throw IllegalArgumentException for a condition based on another entity type than the WHERE condition, where it was accepted.
### is.codion.framework.db.local
- LocalEntityConnection, a failure is now logged by what failed, what the database refuses at DEBUG, a row locked or a timeout at WARN without a stack trace, the rest at ERROR, its values, or a function's or procedure's parameter, only with DEBUG enabled, cut to a limit, where every failure was logged at ERROR with its values, a function's whole parameter included.
### is.codion.framework.db.http
- HttpEntityConnection bug fixed, building a connection with a domain instance now establishes it on the server, validating the user's credentials, where no request was made before the first operation, invalid credentials accepted until then.
- HttpEntityConnection, a timeout now surfaces as a SocketTimeoutException where java.net.http is used as well, rather than its HttpTimeoutException.
### is.codion.framework.json.domain
- EntityObjectMapper bug fixed, a decimal in an entity, a key or a condition is no longer read through a double, losing the digits a double doesn't hold; a floating point number read into no particular type, an Object or a Number, now a BigDecimal, where it was a Double.
### is.codion.framework.servlet
- EntityService bug fixed, a refused login on the serial routes now responds with the AuthenticationException a json client reconstructs, the database's or one with the authenticator's message, where the server's ServerAuthenticationException was serialized, which a client without codion-common-rmi could not read, and one with it threw wrapped in a RuntimeException.
- EntityService bug fixed, a connection refused on the serial routes for another reason, the server not accepting more connections or shutting down, now responds with a DatabaseException with its message, as a json client reconstructs, where the server's ConnectionNotAvailableException or LoginException was serialized.
### is.codion.framework.db.rmi
- RemoteEntityConnection, a refused login now throws AuthenticationException, as the http connections do, the database's or one with the authenticator's message, where a RuntimeException wrapping the server's ServerAuthenticationException was thrown.
- RemoteEntityConnection, a connection refused for another reason, the server not accepting more connections or shutting down, now throws a DatabaseException with its message, as the http connections do, where a RuntimeException wrapping the server's exception was thrown.
### is.codion.framework.server
- EntityServer, a connection failing on an IllegalArgumentException, a domain not hosted for example, or on a DatabaseException with an error type, now throws it, typed, where a LoginException carried its message alone, which the json channel reported as an internal error; a DatabaseException without one, its message the driver's, still a LoginException.
- EntityServer, a domain not hosted no longer names the domains hosted in its message, which may reach a client not yet authenticated, logging them instead.
- The remote iterator timeout property renamed from codion.db.remote.iteratorTimeout to codion.server.connection.iteratorTimeout.
- EntityServer.createRemoteConnection() renamed createConnection(), following AbstractServerEntityConnection.
- EntityServer.createConnection() and the AbstractServerEntityConnection constructor, the socket factory parameters now @Nullable, as documented.
- EntityServer no longer binds itself in the registry when constructed, start() publishes it, startServer() constructing and starting it.
- EntityServerConfiguration.Builder.domainClasses() and connectionPoolUsers() now replace those configured via the property or set before, where they added to them.
- EntityServerConfiguration.Builder.domainClass(), connectionPoolUser() and clientTypeIdleConnectionTimeout() added, adding to those configured via the properties or set before, clientTypeIdleConnectionTimeouts() now replacing them, as the other plural setters do, where it added to them.
### is.codion.framework.model
- AbstractEntityApplicationModel(connection, user, entityModels) added, the application user, the one logged in, which may differ from the connection's user, EntityApplicationModel.user() returning it, where it was the connection's user.
- EntityApplicationModel now AutoCloseable, close() added, closing the model along with its connection, overridden to release what an application model holds.
- AbstractEntityEditor bug fixed, a superseded task is no longer interrupted, see FilterModel.Refresher.
- AbstractEntityEditor bug fixed, a foreign key value replaced because the referenced entity was updated or deleted elsewhere no longer applies its propagators, which overwrote the values derived from it, or entered over them, and left the entity modified.
- AbstractEntityEditor bug fixed, EditorEntity.revert() now restores the original values without applying propagators, where a value defined before the one it is derived from ended up derived anew, the entity still modified, and no longer throws on a modified value which isn't editable.
- AbstractEntityEditor bug fixed, clearing a foreign key whose referenced entity isn't loaded is now an edit, notifying and propagating, where its column was cleared with nothing notified, its states left as they were.
- AbstractEntityEditor bug fixed, EditorValue.set(entity, value) now propagates as set(value) does, only when the value changes and giving an attribute already propagating its derived value, where an unchanged value propagated and an attribute already visited was skipped, the same propagators giving different values in a table cell and in a form.
- AbstractEntityEditor bug fixed, a value derived via EditorValue.propagate() is now applied to a target which isn't editable, where it threw an exception, the source value already set and notified and the remaining targets skipped.
- EditorValue.propagate(attribute, condition, deriver) added, leaving the target as it is when the condition doesn't hold, targets now applied in the order added, adding another propagator for a target replacing it now documented.
- EditorValue.propagate(), a value set back to its original now gives the target its original value back, rather than a derived one, an edit undone, by hand or via revert(), leaving the entity as it was, where it could stay modified.
- AbstractEntityEditor bug fixed, EditorEntity.defaults() now applies the propagators of a persisted value which isn't null, as if it had just been set, where the values derived from it were given their defaults, with no way of deriving them again by selecting the persisted value.
- EntityComboBoxModel bug fixed, a model with a condition now adds only the inserted entities passing it, selected by their primary keys, where every inserted entity was added, until the next refresh.
- EntityComboBoxModel bug fixed, a model with a condition now keeps only the updated entities still passing it, adding those now passing it, selected by their primary keys, the selected one staying until the next refresh, where every updated entity in the model was replaced, whether passing or not.
- EntityConditions.get(Column) now returns ColumnConditionModel, as get(ForeignKey) returns ForeignKeyConditionModel, where it returned ConditionModel.
- AttributeConditionModel.condition() removed, along with the default methods delegating to it, the delegation now an implementation detail.
- EntityConditions.Builder.exclude() now replaces the attributes excluded before, as builder methods do, where it added to them.
- EntityEditor.EditorEntity, its consumers now receive the entity the editor holds after defaults() and clear(), as get() returns it, where they received null, so changed() now reports the actual change, Entity.exists() telling a new entity from an existing one.
- EntityEditor.EditorEntity.changing() now returns Sensor, notified without data, as MultiSelection.changing() is.
- AbstractEntityTableModel, the selection is now cleared when the editor holds an entity which doesn't exist, a new one set included, and a cleared selection resets only an editor holding an existing entity, so defaults() no longer resets the editor twice.
- AbstractEntityEditor bug fixed, an edit made while the values of an entity being set are notified is now ignored, setting an entity never modifying it, where a combo box filtered by an earlier value, clearing a selection left over from the previous entity, modified the entity, the cleared value then saved along with any other edit, a consumer of one value setting another now reacting to edits via EditorValue.edited(), the values now notified in the order of the attributes, where the order followed the attribute hash codes.
- EntityComboBoxModel bug fixed, a model selecting only some attributes, those a foreign key includes for example, now selects the foreign key columns as well, so it can be filtered by any of its foreign keys, where a strict filter excluded every item, and the entity selected selects the one it references in a linked model, EntitySearchModel likewise.
- AbstractEntityEditor bug fixed, EntityEditor.Modified.attributes() now leaves out the columns underlying a foreign key reported as modified, as documented, where they were reported along with it once they had a value of their own, after revert() for example, the modified warnings listing both.
- AbstractEntityEditor bug fixed, EditorEntity.revert() now restores the foreign keys before the other attributes, where a column restored before its foreign key left the foreign key without the entity it references, displayed empty and no longer reported as modified when edited again.
- EntityComboBoxModel and EntitySearchModel bug fixed, the entity selected no longer replaces the one a linked search model holds when it references that one, where an entity whose foreign key wasn't loaded, the foreign key value an editor sets for example, replaced it with one holding only its key, displayed blank.
### is.codion.swing.common.model
- FilterListSelection and FilterTreeSelection bug fixed, a selection mode change now notifies changing() before changing the selection, as the common selection does, where the selection was cleared without it, and keeps what the new mode allows, see MultiSelection.singleSelection().
### is.codion.swing.common.ui
- FilterTable bug fixed, scrolling to the selected rows now follows the rows added to the selection, where any change to it scrolled to the first selected row when none was visible, deselecting a row scrolling to another.
- FilterTable bug fixed, selecting a search result from the search field, or toggling its selection, now focuses its cell, leaving the rest of the selection as it is, where adding a result whose row was already selected selected, or deselected, every row between it and the anchor.
- FilterTree bug fixed, scrolling to the selected nodes now follows the nodes added to the selection, where any change to it scrolled to the first selected node when none was visible, deselecting a node scrolling to another, a node added out of view not scrolled to while another selected one was in view.
- ComponentValueBuilder.when(predicate), the predicate's parameter now nullable, as in Observer.Builder.
- ListSelectionDialogBuilder.dialogSize() renamed size().
- MultiInput bug fixed, the members button tool tip now lists thirty members at most, where hovering over thousands froze the application.
- MultiInput.MultiValueSource added, implemented by the value of a wrapped component able to supply several values at a time, added at once.
- MultiInput bug fixed, the members button tool tip now escapes the members, where one containing < or & was read as HTML, not displayed as it is.
- FilterList bug fixed, scrolling to the selected items now follows the items added to the selection, where any change to it scrolled to the first selected item, extending the selection downwards scrolling back up, deselecting an item scrolling to another.
- FilterList.ScrollTo added along with scrollTo() and Builder.scrollToSelected(), as in FilterTable and FilterTree.
- MultiInput.Builder.format() replaced with formatter().
- MultiInput.Builder.selector() added, Alt-Insert displaying the values supplied in a dialog, the ones selected added at once.
- ListSelectionDialogBuilder.formatter() added.
- FilterList.Builder.formatter() and FilterTree.Builder.formatter() now accept null, for the default.
- TemporalField.Builder.calendarIcon(), TemporalInput.Builder.calendarIcon(), FileInput.Builder.buttonIcon(), FilterTable.Builder.intercellSpacing() and gridColor(), FilterTree.Builder.cellRenderer(), TreeBuilder.cellRenderer(), ColumnConditionPanel.Builder.name() and ButtonBuilder.control() now accept null.
- TextFieldBuilder.actionListener(), TabbedPaneBuilder.tab(title, component) and ComponentDialogBuilder.component() now reject null, as declared, where it was silently accepted.
- TextInput.Builder.buttonIcon() now takes an Icon, as FileInput.Builder.buttonIcon().
- DefaultComboBoxBuilder and DefaultFormBuilder renamed AbstractComboBoxBuilder and AbstractFormBuilder, now abstract extension bases, the defaults package-private, provided by ComboBoxBuilder.builder() and FormBuilder.builder() as before.
- TableConditionPanel.Panels.exclude() now replaces the identifiers excluded before, where it added to them.
- ComponentDialogBuilder.disposeOnEscape() renamed closeOnEscape().
- FilterTableCellRenderer.customizers() now returns an unmodifiable List, in the order the customizers run, where it returned the renderer's own modifiable collection.
- ComponentDialogBuilder.closeObserver() renamed close(), now taking a Sensor.
### is.codion.swing.framework.model
- SwingEntityApplicationModel(connection, user, entityModels) added.
### is.codion.swing.framework.ui
- EntityApplication.model(BiFunction) added, the model factory receiving the application user along with the connection, the user logging in, which differs from the connection's user when the connection function connects as another.
- EntityApplication, the frame title now shows the application model's user, and EntityApplicationPanel saves it as the default username, where the connection's user was shown and saved, a connection function connecting as another user showing and pre-filling that one.
- EntityApplication.clientType(String) added, the client type of the connection it creates, DomainType.name() by default, the application name no longer used as client type.
- EntityApplicationPanel.exit() now closes the application model rather than its connection, once the exit can no longer be cancelled and the preferences have been stored, a failure logged as an error.
- EntitySearchField bug fixed, a search superseded or cancelled is no longer interrupted, see FilterModel.Refresher.
- EntitySearchField, the selector now allows several entities to be selected when the field is wrapped in a MultiInput, those going straight to the entities collected.
- EditorComponents bug fixed, a component tool tip combining a validation message and a description now escapes them, where a line containing < or & was read as HTML, not displayed as it is.
- EntitySearchField bug fixed, Enter now clears the selection once the text displaying it has been deleted all at once, where it did nothing, in a MultiInput adding the entity deleted.
- EntityConditionComponents, the IN combo boxes of foreign keys, items and enums now provide MultiInput.Builder.selector().
- EntityConditionComponents bug fixed, the IN values of a column are now formatted by its definition, where a column based on items displayed its values rather than their captions and a temporal column ignored its date and time pattern.
- EntitySearchField selector ok buttons now active only when a selection is present.
- DefaultEditComponent renamed AbstractEditComponent, now abstract with a protected constructor, EditComponent.editComponent(attribute) added, providing the default, the text field columns configuration key now is.codion.swing.framework.ui.component.AbstractEditComponent.textFieldColumns.
- EntityApplicationPanel, the About panel now shows the version given to EntityApplication.version(), as the frame title does, where it showed the connection's client version, missing when the connection was given or created by a connection function.
- EntityTablePanel.editSelected() renamed editAttribute(), an attribute of the selected entities being edited, as with ControlKeys.EDIT_ATTRIBUTE.
- EntityTablePanel.deleteSelectedWithConfirmation() renamed deleteSelected(), confirming when enabled, as EntityEditPanel.delete() does, the deleteSelected() deleting without confirmation removed, so a call to it now confirms first.
- EntityTablePanel.SelectionMode renamed SelectionView, selection mode meaning single or multiple selection.
- EntityEditPanel.selectInputComponent() renamed selectInputField(), as the control key and the dialog say.
- EntityEditPanel.Config.USE_FOCUS_ACTIVATION renamed FOCUS_ACTIVATION, its key focusActivation, and EntityTablePanel.Config.INCLUDE_SUMMARY renamed INCLUDE_SUMMARIES, its key includeSummaries, following their Config methods.
- EntityPanel.Config.initialEditState() and enabledEditStates() renamed initialEditPanelState() and enabledEditPanelStates(), as editPanelState(), TabbedDetailLayout.Builder.initialDetailState() and enabledDetailStates() renamed initialDetailPanelState() and enabledDetailPanelStates().
- EntityPanel.Config.toolbarControls() renamed toolBarControls(), as includeToolBar() and the like, the keys of TOOLBAR_CONTROLS and CONTROL_TOOLBAR_CONSTRAINTS now toolBarControls and controlToolBarConstraints.
- EntityPanel.Config.disposeEditDialogOnEscape() and DISPOSE_EDIT_DIALOG_ON_ESCAPE renamed closeEditDialogOnEscape() and CLOSE_EDIT_DIALOG_ON_ESCAPE, its key closeEditDialogOnEscape.
- EntityEditPanel.control() now public, as on EntityPanel and EntityTablePanel, and EntityEditPanel.displayException() and EntityTablePanel.displayException() now public, as on EntityPanel.
- EntityTablePanel.initializeSouthPanel() now @Nullable, as documented, null meaning no south panel.
- EntityTablePanel.Config.filters(TableConditionPanel.Factory) added, the factory creating the filter panel, as conditions(TableConditionPanel.Factory) is for the condition panel.
- ReferentialIntegrityErrorHandling.DISPLAY_ERROR and DISPLAY_DEPENDENCIES renamed ERROR and DEPENDENCIES, as on Android.
- EntityApplicationPanel.initialized() now protected, as exiting() is.
- EntityApplicationPanel.exiting() bug fixed, its consumers now receive the panel, where they received null.
- EntityComponents.temporalFieldInput() and textFieldInput() renamed temporalInput() and textInput(), as in Components and EditorComponents.ComponentFactory, and searchFieldInput() renamed searchInput() in both factories, the composite being an EntitySearchInput.
### is.codion.tools.generator.domain
- DomainSource bug fixed, entity type, column and foreign key names are now written as the domain gives them, where they were written in lower case, SchemaDomain.SchemaSettings.lowerCaseIdentifiers(false) having no effect on the source.
- DomainSource, a column or table name which differs from its attribute or entity type name, a quoted one, now written via name() and table(), the constant, interface and DTO component names now splitting camel case names into words, VERBATIM_LOCALITY and verbatimLocality.
### is.codion.tools.loadtest
- LoadTest.shuttingDown() now returns Sensor.
### is.codion.tools.monitor.model
- ConnectionPoolMonitor.statisticsUpdated() now returns Sensor.
### is.codion.plugin.flatlaf.intellij.themes
- FlatLookAndFeelIntelliJThemes, the Material and Gerry themes no longer set Table.cellNoFocusBorder and Table.focusCellHighlightBorder, padding meant for their 32px rows, applied by FlatLaf's importer to 20px ones, which made plain JDK cell renderers twice as tall.

## 0.18.92
### is.codion.swing.common.ui
- LabelBuilder bug fixed, text(Observable) no longer fails with a ClassCastException on an Observable that is not a Value.
- Controls.ControlsKey.defaultLayout() now returns a copy, the key's own default layout no longer changed by changes to the one returned.
- Controls.Layout, the separator filter removed from the flattening of a group without a caption, having never filtered, its separators kept as before.
- Controls.Layout.controls(ControlsKey, Consumer) bug fixed, now configures the controls in place where already in the layout, the consumer given the layout configured so far, where a second copy was added.
- Controls.Layout bug fixed, controls configured via controls(ControlsKey, Consumer) are now left out where the control map has none, as when added by key, where creating the layout threw a NoSuchElementException.
- Controls.Layout.copy() bug fixed, now copies the layout as configured, nested layouts included, where it returned a layout of its defaults alone.
- Controls.Layout.after(ControlKey) and before(ControlKey) added, moving the insertion point controls and separators are added at, at the end by default, the defaults always added at the end.
- LookAndFeelSelectionDialogBuilder.createControl() now returns CommandControl.
- Controls.Layout.remove(ControlKey) added.
### is.codion.common.utilities
- LoggerProxy.getLogLevel() and setLogLevel() renamed to level(), rootLogger() to root(), level(String) now nullable, returning the level set for the logger itself, null where it inherits that of an ancestor, the root logger always having one, NONE returning null.
- LoggerProxy.levels() now ordered from the most to the least verbose, OFF last, the Logback, Log4j and JUL proxies each having had an order of its own.
### is.codion.common.db
- Database.subqueryRequiresAlias() removed, the count query's subquery now aliased on every database.
### is.codion.dbms.h2
- H2DatabaseFactory.create(String, String...) renamed to database(), now callable without init scripts, where create(url) resolved to the inherited instance method DatabaseFactory.create(String).
### is.codion.framework.db.local
- LocalEntityConnection.localEntityConnection(Domain, LocalEntityConnection) replaced with join(Domain).
- LocalEntityConnection bug fixed, the statement values logged with a failed statement are again logged as set in the statement, converted by their columns' converters, for pasting into it, where they were converted backwards, as if read from the database, and logged unconverted.
- LocalEntityConnection.count() bug fixed, its subquery now aliased on every database, without AS, which Oracle rejects, where it failed on MySQL, MariaDB and Derby, which require an alias.
- LocalEntityConnection, the query timeout is now set on a statement only where it reports another, where it was set on every statement, which on H2, holding it per session, runs a command clearing every session's statement cache.
- LocalEntityConnection, closing now rolls back only where work may be uncommitted, the connection having been used since its last commit or rollback, where it rolled back every time, which on H2 clears the session's statement cache.
### is.codion.framework.domain
- Entity bug fixed, a derived value is now null where one of its source values is missing, for example a column not selected, where it was derived as if the missing value were null, and an entity made immutable no longer fails on a provider not expecting a missing value.
- Entity.contains() bug fixed, now answers for a derived attribute whether each of its source attributes is contained, where it answered whether its value had been cached.
- Entity.Builder bug fixed, a derived value of an entity copied via copy().builder() is now derived again from the values as built, where a value cached before survived a change to its sources via clear() or original().
- ColumnDefinition.converter() bug fixed, now returns Converter<T, C>, where its type parameters were reversed.
- ColumnDefinition, an enum column without a converter is now held by the name of its constant, as text, where reading and writing it failed, no driver mapping an enum.
- Entity bug fixed, setting a foreign key to null no longer clears its columns where it references nothing, a composite one with some of its columns null, as a select populating such a row did, the row then modified and an update writing those columns null.
- EntityDefinition.Builder.build() now refuses a column shared by foreign keys, unless read-only in all of them but one at most, two foreign keys setting it overwriting and clearing it for each other.
### is.codion.framework.domain.db
- SchemaDomain bug fixed, a foreign key ending on the same column as another was left out, the second of two foreign keys from one column say; both are now defined, named by the tables they reference where their columns would name them alike.
- SchemaDomain, a column shared by foreign keys is now read-only in all of them but the one with the fewest columns, the first among equals.
### is.codion.framework.model
- EntityMerge added, merging two versions of an entity changed since a common base, attribute by attribute, a side pre-selected where the base tells which version changed the value.
### is.codion.plugin.log4j.proxy
- Log4jProxy.setLogLevel() bug fixed, now sets the level of the given logger, where it set the root logger's level, whichever logger was given.
- Log4jProxy.files() bug fixed, now returns the files of every file appender configured, plain, random access and memory mapped included, where it returned those of the rolling file appenders of the proxy's own logger, usually the root's.
- Log4jProxy.level(String) now returns null for a logger without a level of its own, where it returned the level it inherited.
### is.codion.plugin.jul.proxy
- JulProxy.rootLogger() bug fixed, now returns the name of the root logger, the empty string, where it returned that of the global logger, whose level no other logger inherits.
- JulProxy bug fixed, getLogLevel() and setLogLevel() no longer fail with a NullPointerException on a name without a logger, such as a package name, which the log level panel walks up through, getLogLevel() returning null and setLogLevel() creating the logger, keeping a reference for its level to last.
### is.codion.framework.server
- EntityServerAdmin.logLevel(String) now nullable, as LoggerProxy.level(String) is.
### is.codion.swing.framework.ui
- EntityTablePanel bug fixed, a layout set via Config.POPUP_MENU_LAYOUT or TOOLBAR_LAYOUT is now copied for each panel, where configuring one panel's popup menu or toolbar changed every panel's.
- EntityTablePanel bug fixed, the column controls configured via configurePopupMenu() now hold one column selection and one auto-resize-mode selection, as by default, where they held both column selections.
- EntityTablePanel, of SELECT_COLUMNS and TOGGLE_COLUMN_CONTROLS, and of SELECT_AUTO_RESIZE_MODE and TOGGLE_AUTO_RESIZE_MODE_CONTROLS, only the one of the configured selection mode is now available, the column and copy controls created from their keys' default layouts, COLUMN_CONTROLS' now including TOGGLE_AUTO_RESIZE_MODE_CONTROLS.
- EntityApplicationPanel.ControlKeys, control(ControlKey) and configureMainMenu(Consumer) added, the main menu and its menus laid out by key, as the table panel's popup menu is.
- EntityApplicationPanel, the menu factories, createMainMenuControls() and the like, and the control factories, createExitControl() and the like, removed, replaced by configureMainMenu() and control(ControlKey).
- EntityMergePanel added, displaying an EntityMerge, a row per attribute whose values differ, the value to take chosen with Left and Right or a click.
- EntityEditPanel.onEntityModifiedException() and Config.mergeModified() added, an update failing on the entity being edited, modified by someone else since it was loaded, now offering to merge the two versions in a dialog by default, the merge result put into the editor for the user to update, where the error was displayed.
### is.codion.tools.generator.domain
- DomainSource, the columns a foreign key holds read-only are now written, readOnly(column) in its definition.
### is.codion.tools.swing.mcp
- codion-tools-swing-mcp no longer brings codion-plugin-logback-proxy at runtime, leaving the choice of logging to the application, and SwingMcpBridge no longer logs, a failure reaching standard error as an exception, where Logback's default configuration logged it to standard output, which carries the protocol.

## 0.18.91
### is.codion.common.db
- Database.getter(Class) added, a column of a class without an SQL type of its own, such as UUID, or of a java.sql temporal class, now read via ResultSet.getObject(int) with LEGACY_JDBC, where it failed on Android, whose ResultSet lacks getObject(int, Class).
- Database.releasesSavepoints() added, false for Oracle and SQL Server, which do not release savepoints.
- Database.SELECT_FOR_UPDATE_NOWAIT removed, Database.Lock added, selectForUpdateClause() and selectForUpdateTableHint() take the Lock, NOWAIT chosen per select rather than for every select in the JVM.
### is.codion.common.model
- TreeSelection.set(NodePath) replaced by pending().set(), TreeSelection.Pending added, the pending selection, kept apart from path() and paths(), which take effect right away.
- ProgressWorker, the result's nullness now that of the task, ResultTask, ProgressResultTask, their handlers and the Builder T extends @Nullable Object, get() returning T rather than always nullable, a task able to declare a nullable result.
- ConditionModel.changed() now notified once per change, when a set(), clear() or a value changed on its own has finished, its auto enabling included, and only when the condition differs, where the operands, the operator and enabled each notified, a listener seeing the condition half set.
- ConditionModel.SetCondition methods now return true when only the enabled state changed, as when isNull() enables a condition.
- ConditionModel.SetCondition.isNotNull() bug fixed, the operator now NOT_EQUAL, where NOT_IN excluded any in operands rather than null, and as a filter accepted null.
- ConditionModel.accepts(), empty in operands now mean null, as a null equal operand does and as the query condition did, IN accepting null alone and NOT_IN any value but null, where IN accepted nothing and NOT_IN everything.
### is.codion.dbms.postgresql
- PostgreSQLDatabase binds Types.OTHER values with that type again, a value of a class the driver does not know, such as a PostGIS geometry, failing with Can't infer the SQL type since 0.18.88.
### is.codion.swing.common.ui
- LookAndFeelComboBox bug fixed, now displays non-platform look and feels.
- ControlKey.SEPARATOR added, a separator in a Controls.Layout, replacing null, which Controls.layout() now rejects with a NullPointerException, Layout.control(ControlKey.SEPARATOR) adding a separator.
- ButtonPanelBuilder.separators(Separator) and SEPARATORS added, a separator now a line by default, or space, where it was an empty cell the size of a button, separators keeping their own size and the buttons of nested controls sized like the others, where nested controls set the size of every button, and invisible components skipped.
- ProgressWorkerDialogBuilder, the result's nullness now that of the task, as in ProgressWorker.
- LogViewer bug fixed, message bundle owner corrected.
### is.codion.framework.domain
- ColumnDefinition.type() renamed sqlType().
- FunctionType, DatabaseFunction, ProcedureType, DatabaseProcedure, ReportType and Report, the parameter and function result types now carry their nullness, P and R extends @Nullable Object, DatabaseFunction.execute(), DatabaseProcedure.execute() and Report.fill() taking and returning them as declared rather than always nullable.
### is.codion.framework.db
- EntityConnection.savepoint(), rollback(Savepoint), release(Savepoint), Savepoint and savepoint(EntityConnection, Transactional) added, savepoints in the open transaction, on local, RMI and HTTP connections alike, each ended along with those set after it by a rollback or release, and all of them with the transaction, the same on every database.
- EntityConnection.transaction(), a rollback failing after the transactional threw no longer replaces the exception thrown, which is rethrown with the rollback exception added as suppressed.
- AbstractEntityConnection, a connection which has gone bad is now closed after it has been replaced, without holding the lock, as when closed or discarded, where a function on it reaching for the lock could deadlock with the thread replacing it.
- EntityConnection.BatchInsert, BatchCopy, batchInsert(), batchCopy() and MAXIMUM_BATCH_SIZE removed.
- EntityConnection.Select.Builder.forUpdate() replaced by forUpdate(Lock), Select.forUpdate() returns an Optional Lock, written by name in JSON, the select for update of optimistic locking NOWAIT, as by default before.
- EntityConnection.transaction() and savepoint() with a TransactionalResult, the result's nullness now that of the transactional, non-null for a lambda returning non-null, rather than always nullable, TransactionalResult<T extends @Nullable Object>.
- EntityConnection.execute() and report(), the parameter and result nullness now that of the function, procedure or report type, execute() without a parameter only for one whose parameter type is nullable, @Nullable Void for example.
### is.codion.framework.db.local
- LocalEntityConnection.localEntityConnection(Domain, LocalEntityConnection) added, a connection for another domain joined to the given one, sharing its JDBC connection and transaction.
### is.codion.framework.db.rmi
- RemoteEntityConnection, a connection replacing one which has gone bad, or one discarded, now ends its session on the server before connecting, rather than being handed it back along with any transaction left open in it, and the replaced connection closed afterwards no longer ends the session of its replacement.
### is.codion.framework.db.http
- HttpEntityConnection, a connection replacing one which has gone bad, or one discarded, now ends its session on the server before connecting, rather than being handed it back along with any transaction left open in it, and the replaced connection closed afterwards no longer ends the session of its replacement.
### is.codion.framework.domain
- A required column with a generator now accepts null when its entity is validated for insert, as one with a database default does, where only a generated primary key did, a form failing to insert a row with a generated non-key column.
### is.codion.framework.json.domain
- EntityObjectMapperFactory moved to EntityObjectMapper.Factory, AbstractEntityObjectMapperFactory to EntityObjectMapper.AbstractFactory, compatibleWith() renamed supports().
- EntityObjectMapper.parameter() and returnType() return the JsonType of the non-null value, @NonNull P, for an operation with a nullable parameter or result type.
### is.codion.framework.model
- EntityExport.ExportAttributes replaced by Attributes, each attribute added in the order of the export along with the foreign keys leading to it, any order possible, where the order was kept per foreign key, the attributes of a referenced entity following it, Builder.ExportAttributesStep renamed AttributesStep.
- EntityExport.Attributes.add(String header, Attribute<?>... path) and add(String header, List<Attribute<?>> path) added, a column with the given header, tabs and line breaks in headers now replaced by spaces, as in values.
- EntityExport, a header or value containing a double quote now quoted, its quotes doubled, as in CSV, read as is by Excel.
- EntityPersistence.Factory added, found via ServiceLoader, providing the persistence of entity types in a domain, the default of every editor of those types, those the framework creates itself included, EditorPersistence.set(null) restoring it.
- EntityPersistence.Factory.compatibleWith() renamed supports().
- EntityPersistence.Factory.persistence() now returns the persistence rather than an Optional, Factory.DEFAULT added for the default.
### is.codion.swing.framework.ui
- EntityTablePanel, the export model is now only created when the export is included, the unused columns_default export messages removed, and the Icelandic export help text escaped and corrected.
- EntityTablePanel, the export dialog reworked, the attributes checked in a tree with a search field, the columns listed beside it in the order of the export, moved and removed there, by default the visible table columns, configurations now saved as a list of columns, the nested ones still read.
- EntityTablePanel, the export dialog shows the row counts, the entity in its title and its keyboard shortcuts in its help, offers to open an exported file or its folder, Save now overwrites the selected configuration, enabled while it is modified, Save as added, a modified configuration confirmed before being replaced, a configuration removable from the list, the panes resizable and focused with Alt-1 to Alt-3, and Escape no longer closes the dialog.
- EntityTablePanel, the export dialog expands the attribute tree to show the columns of a selected configuration.
- EntityTablePanel, the export dialog adds a checked attribute after the last column from the same foreign key, otherwise last, no longer after the selected column.
- EntityTablePanel, the export columns listed in a table, each with an editable header, the captions on its path by default, a header set saved with the configuration.
- EntityTablePanel, export dialog open file selection start directory follows selected configuration file, last used directory in case no file is selected.

## 0.18.90
### is.codion.common.reactive
- AbstractValue.shouldNotify() added, called before the listeners are notified, only notified in case it returns true, for a value whose state changes outside set() to validate a change before it is notified.
### is.codion.common.model
- ProgressWorker, the onResult handlers are now called before the onSuccess handlers, a success being reported once the result has been handled, where a success message, such as a dialog, delayed handling the result.
- FilterTreeModel.Builder.leaf(), the leaf function is now called along with the children function when nodes are loaded, off the UI thread when loading asynchronously, its result kept until a refresh reaches the node, instead of each time a view asks whether a node is a leaf, so it may query a database or list a directory.
- FilterTreeModel.Nodes.leaf(), a loaded node is now a leaf when it has no included children, the leaf function only deciding for nodes not yet loaded, where a loaded node it reported as a leaf hid its children in a view, out of step with the visible nodes.
- FilterTreeModel.Nodes.paths() added, the paths of the nodes holding a given item, which may appear in several places.
- TreeSelection added, the selection of a FilterTreeModel, a node hidden below a collapsed ancestor now selected via its item() or items() having its ancestors expanded, where it cleared the selection, or was ignored when added.
- TreeSelection.set(NodePath) added, selecting a node not yet loaded once visible, expanding its ancestors and loading as needed, or the deepest node on its path which exists, a pending selection cancelled by a selection change.
- AbstractFilterTreeModelBuilder.build(Function, NodesListener), the selection factory now given a SelectionContext, providing the visible nodes and the TreeSelection behaviour a toolkit selection forwards to.
- FilterTreeModel.Builder.leaves() added, the leaf function given all the children of a node not yet loaded at once, so it can find the leaves among them with a single query, leaf() now its node by node form, the two the same option.
- MultiSelection.Items, contains() and remove() now cover every selected index holding an equal item, where an item selected at an index after an equal, unselected one went unseen by contains() and was left selected by remove().
- TreeSelection now a MultiSelection of the items rather than the paths, an item appearing in several places selecting one node holding it, path() and paths() added for the paths, FilterTreeModel.Builder.onSelectedItem() and onSelectedItems() now receiving items, onSelectedPath() and onSelectedPaths() added.
- MultiSelection.Items, each item given to set(), add() or restore() now selects an index of its own, the one holding the same instance, otherwise one holding an equal item, an already selected one preferred when setting or adding, where the first equal one was selected, sorting or filtering moving the selection from a later equal item to the first and dropping one of two selected equal items, TreeSelection following the same rule.
- FilterTreeModel.Expansion, a path below a node not yet loaded which the leaves function reports as a leaf is now ignored by expand() and set(), and pruned once a load reports the leaf, where it was kept.
- DefaultFilterTreeModel, a leaf status reported by the leaves function for a node loaded meanwhile is now dropped, where it touched the node, rebuilding its included children unchanged.
- MultiSelection.Items, set() and add() with a few items now take the indexOf() fast path when no selected index holds an equal item, where any selection present caused a full search of the items.
- FilterTreeModel.Builder.comparators() added, the comparator for the children of each parent, given its path, comparator() its form for the same comparator for all, FilterTreeSort.compare() comparing by the comparator of the top level.
- FilterTreeModel.Nodes.add() and replace(), the leaves function is now called off the UI thread when loading asynchronously, the items added being leaves and a replaced node keeping its leaf status until it reports, where it was called on the calling thread, a query on the UI thread for an entity tree.
- FilterTreeModel.Nodes.add(), remove() and replace(), a load in progress at or above the parent, or the node replaced, is now started again, where its result, fetched before the edit, undid it once applied, bringing a removed node back for example.
- FilterTreeModel.Builder.path() added, the path function, the inverse of the children function, an item not in the model, its parent not loaded, now selected via TreeSelection.item() or items() having its ancestors expanded and loaded, where it was ignored.
- FilterModel.Items.filtered() renamed excluded(), FilterModel.FilteredItems renamed ExcludedItems, the counterparts of included() and IncludedItems.
### is.codion.swing.common.ui
- FilterTableHeaderRenderer sort arrows now drawn with antialiasing enabled.
- ProgressWorkerDialogBuilder.onWorking() added, as in ProgressWorker.Builder.
- FilterTree, the cell renderer is now updated before the UI on a look and feel switch, the nodes being measured with the renderer of the previous look and feel, cutting off their text when a custom renderer or the icon renderer was used.
- ToggleControl, performing it now toggles the value, a nullable one in the order false, null, true, where it did nothing, so a toggle control bound to a key, or based on a plain button or menu item, had no effect.
- ButtonBuilder.action() and control(), a ToggleControl given to a toggle button or toggle menu item builder now has its value linked to the button, as by toggle(), where the button toggled itself, out of step with the value.
- ColumnConditionPanel.ControlKeys.CLEAR now CommandControl based.
- AbstractComponentValue, a change made in the component is now validated before it is notified, a rejected change restored once the event making it has completed and its exception rethrown on the EDT, where the component kept the rejected value, out of step with a linked value, the exception escaping the Swing listener, a toggle button left pressed.
- AbstractComponentValue.validateChanges() added, false for components edited as text, which pass through intermediate values.
- FilterTableColumnModel, a locked column model now rejects a change to the visibility of a column with an IllegalArgumentException, as validators do, instead of an IllegalStateException.
- AbstractTextComponentValue, TextInput and FileInput, an edit now notifies the value once, where replacing text, by typing over a selection or setting the value, first notified the intermediate text left by the removal, null, which a linked value rejecting it threw on, the text left empty.
- TextAreaBuilder, the text area now has a document validating each edit before it is applied, as a text field does, where it only had one with a case or a maximum length configured.
- CalendarPanel, TemporalField, TextInput and FilterTable builders, keyStroke() now declares the key stroke nullable, null for no key binding, as already accepted.
- FilterTable, the column move and resize keys are now told apart by the whole key stroke, where unbinding one direction made the other throw a NullPointerException, and directions sharing a key code moved or resized the same way.
- ToggleControl.key(name, keyStroke) now accepts a null key stroke, for no default, as CommandControl.key() does.
- ControlMap.keys() added, the keys of the controls in the map.
- Controls.ControlsKey, a key stroke is now rejected with an IllegalArgumentException, as a default and in a ControlMap, where it was accepted without effect.
- FilterTable.ControlKeys.FOCUS_SEARCH_FIELD, the key name is now focusSearchField, as the constant.
- KeyEvents.Builder.enable(), a key stroke already bound to a different action on a component, under the same condition, is now rejected with an IllegalStateException, the binding to be disabled first, where it was silently replaced, look and feel bindings excepted.
- KeyEvents.Builder.replace() added, enabling the key event in place of any binding of its key stroke on a component, under the same condition.
- TextFieldBuilder and TextAreaBuilder, the key events for deleting a word are now enabled on the component, where each build added them to the builder, a builder built twice binding them twice.
- LogLevelPanel, CTRL-F now replaces the table's search field binding, focusing the filter field, using the menu shortcut key, Command on macOS, instead of Control.
- MenuItemBuilder.accelerator() and ToggleMenuItemBuilder.accelerator() added, the accelerator displayed by the menu item, in place of any of its action.
- FilterTableCellRenderer, the row colors moved to an internal RowColors, for sharing with the list and tree renderers, a selection color set by the look and feel now kept when the look and feel has no default one, where the selected cells were left without a selection color.
- FilterTableCellRenderer, the colors set on a cell are no longer UIResource instances, which the Synth based look and feels, such as Nimbus, replace with the colors of their own style.
- FilterList, the items are now rendered with alternate row coloring, their colors blended with the selection colors as FilterTable rows, unless a cell renderer is specified, FilterList.ALTERNATE_ROW_COLORING, INACTIVE_SELECTION and ROWS_FILL_VIEWPORT added.
- FilterList.Builder.formatter(), background(), foreground(), toolTip(), alternateRowColoring() and rowsFillViewport() added, FilterList.getNextMatch() matching the typed prefix against the formatted items.
- MultiInput, the member list now formats its items via FilterList.Builder.formatter() instead of a cell renderer.
- FilterTree, the tree now paints the background of each row across its width before the look and feel paints the nodes, with alternate row coloring and the item colors blended with the selection colors as FilterTable rows, the selection a full row in look and feels painting it behind the node only, FilterTree.ALTERNATE_ROW_COLORING, INACTIVE_SELECTION and ROWS_FILL_VIEWPORT added.
- FilterTree.Builder.background(), foreground(), toolTip(), alternateRowColoring() and rowsFillViewport() added, the default cell renderer now installed by the tree, the icon renderer folded into it.
- FilterTable.ControlKeys.INCREASE_COLUMN_SIZE and DECREASE_COLUMN_SIZE, FilterTree.ControlKeys.EXPAND and COLLAPSE, the default key strokes are now ALT-RIGHT and ALT-LEFT, where they were CTRL-ADD and CTRL-SUBTRACT, keys of the numeric keypad, which laptops rarely have.
- MultiInput, the members button now fits its count, two digits wide at least and growing beyond, its horizontal margin narrowed and its width following the look and feel, where it showed ... from 10 in FlatLaf and for any count in Metal and Nimbus.
### is.codion.framework.model
- AbstractEntityTableModel, a table model whose items are not provided by its query model now has no query conditions, which had no effect.
- EntityTreeModel added, a FilterTreeModel of entities arranged by foreign keys, self-referencing, master/detail or both, with batched leaf detection, AbstractEntityTreeModel and AbstractEntityTreeModelBuilder the base for toolkit models.
- EntityTableTreeModel added, the included items of an EntityTableModel as a FilterTreeModel, arranged by a self-referencing foreign key, following the items, its selection in sync with the table selection, orphansAsRoots() and parentsFirst() as states, AbstractEntityTableTreeModel and AbstractEntityTableTreeModelBuilder the base for toolkit models.
- EntityTableTreeModel, an entity selected by item in the tree, its parent not loaded, now has its ancestors expanded, as one selected in the table model, the tree model given the paths of the entities, where it was ignored, AbstractEntityTreeModelBuilder.path() added.
- EntityTableTreeModel.unreachable() added, the included items reachable from no root, so not in the tree, the orphans not shown as roots, along with everything below them, and those on, or below, a cycle of parents.
### is.codion.swing.framework.model
- SwingEntityTableModel(EntityType, EntityConnection, Consumer<Config>) added, for configuring the table model without creating an edit model.
- SwingEntityTableModel(Collection, EntityConnection) and SwingEntityTableModel(EntityType, Collection, EntityConnection) replaced by SwingEntityTableModel.of(), for a table model of the given entities, without an item source or query conditions, refreshing it doing nothing.
- SwingEntityTreeModel added, the Swing TreeModel based EntityTreeModel, for a FilterTree.
- SwingEntityTableTreeModel added, the Swing TreeModel based EntityTableTreeModel, for a FilterTree.
### is.codion.swing.framework.ui
- EntityTablePanel, no condition panel is created for a table model without query conditions.
- EntityTablePanel, the export dialog size is now stored with the table panel settings instead of the export preferences, the export model no longer holding it.
- EntityTablePanel, the export controls are now disabled while exporting, where a second click before the progress dialog was shown started a second export, the clipboard now set before the success message is shown, the export model no longer Swing based.
- TabbedDetailLayout and EntitySearchField builders, keyStroke() now declares the key stroke nullable, null for no key binding, as already accepted.
- EntityTablePanel, EntityEditPanel and EntityPanel, every control given a key stroke is now bound, where a key stroke configured for a control without a default one was ignored, the ControlKeys javadoc stating where each is available.
- EntityTablePanel, EntityEditPanel and EntityPanel, two controls available in the same place with the same key stroke are now rejected with an IllegalStateException on initialization, where one silently replaced the other.
- EntityEditPanel, the key events are now bound when the panel is initialized instead of constructed, where a control set in setupControls(), or by an EntityPanel, was not the one bound.
- EntityTablePanel.setupKeyboardActions(), EntityPanel.setupKeyboardActions() and setupNavigation() now private, the key events bound on initialization.
- EntityTablePanel.ControlKeys.COPY_CELL, COPY_COLUMN and FOCUS_SEARCH_FIELD now replace the FilterTable keys of the same name, which have no key stroke in a table panel, COPY_CELL and COPY_COLUMN given the defaults CTRL-ALT-C and CTRL-ALT-SHIFT-C, where the key strokes had to be configured on the table, or kept in step with the panel.
- EntitySearchField, the table selector no longer binds CTRL-F on its table, which binds it already, ENTER in the search field now replaced explicitly by selecting.
- EntityTablePanel, F5 no longer bound to the condition refresh button, a binding which could neither be configured nor removed, preventing F5 from being assigned to a table panel control.
- EntityApplicationPanel.displayKeyboardShortcuts(), the overview now shows the default key strokes of the controls, leaving out those without one, where it listed fixed key strokes, out of step with any configured ones, and a save shortcut which does not exist.
- EntityTablePanel, the popup menu items now display the key strokes the table panel binds their controls to.
- EntitySearchField, the list selector now formats its items via FilterList.Builder.formatter() instead of a cell renderer, typing a prefix now matching the formatted items.

## 0.18.89
### is.codion.common.reactive
- Value.validate() now validates the null value in place of null in case of a non-null value, as set() does, validators of a non-null value linked to another value, such as a component value, previously receiving null.
- Value.link(), a change a listener makes to either value while it is being updated through the link now reaches the other value, which kept the value from before the change.
- Value.link(), a value notifying more than once for a single change, such as a text field replacing its text, is no longer mistaken for a listener changing it, its value no longer pushed back to the other value, where selecting an entity could modify a value the entity adjusts, such as a trimmed string.
### is.codion.common.model
- ProgressWorker, a handler task's onException() is now only wired when overridden, the default no longer rethrowing before any onException handlers added via the builder, which were never called.
- ProgressWorker, a handler throwing an exception no longer prevents the remaining handlers from being called, onWorking(false) included, nor changes the outcome, the first handler exception rethrown once all handlers have been called.
- ProgressWorker.Builder.onInterrupted() and Handler.onInterrupted() removed, never called, a task throwing InterruptedException now cancelled instead of failing.
- ProgressWorker.execute() now throws IllegalStateException when called a second time instead of doing nothing, and get() when called where the dispatch context is bound before the task is done instead of blocking the dispatch thread, possibly deadlocking.
- ProgressWorker, an Error thrown by an onStarted handler now fails the task instead of the task running anyway.
- ProgressWorker, progress reported and chunks published by a cancelled task are now dropped instead of arriving after onDone and onCancelled.
- FilterModel.Items, equal items filtered out are no longer collapsed into one, the others lost when included again, affecting the table and list models.
- FilterModel.Items now keeps the items in the order they were set, added and inserted, items included again by a filter taking their place in it instead of being appended, and the included items returning to it when sorting is no longer enabled instead of staying sorted, get() now returning the items in that order, affecting the table and list models.
- FilterModel.Items.remove(Predicate) now removes all the items fulfilling the predicate, equal ones included, where only one of them was removed.
- FilterTableModel.Builder.filters(Map) replaced by filters(Consumer), for excluding and configuring the column filters instead of replacing them, TableConditionModel.Builder added.
- FilterTableModel.TableColumns.filter() added, providing the filter for a column initialized with its defaults, its type, either String or the column type, validated when the table model is built.
- FilterTableModel.Builder, primitive column types now rejected, such a column getting no default filter and sorted by its string representation.
- ConditionModel.Builder, an enum condition now defaults to the EQUAL, NOT_EQUAL, IN and NOT_IN operators, an enum comparing by declaration order.
- FilterComboBoxModel.Builder.includeNull() renamed nullable(), FilterComboBoxModel.ComboBoxItems.includesNull() renamed nullable().
- FilePreferences and JsonPreferences, putting a value for a key naming a child node now throws IllegalStateException instead of replacing the node and its subtree, get() and remove() now ignoring child nodes, where get() returned the node as JSON and remove() removed it.
- TableConditionModel renamed TableConditions, tableConditionModel() renamed tableConditions().
- FilterTreeModel added, a UI-agnostic tree model with lazy loading, expansion, selection, filtering and sorting, its nodes identified by NodePath.
- MultiSelection.Items.restore() and MultiSelection.IndexStore.restore() added, a model restoring the selection after its items changed no longer notifies changing().
- FilterModel.Items, a mutation is now notified via the included and filtered items when a selection listener throws on the selection change following it, a vetoing editor for example, where the notifications were lost, affecting the table and list models.
- FilterListModel, the list sort now uses SortOrder instead of a private enum duplicating it.
- FilterListSort.order() added, as in FilterTreeSort.
### is.codion.swing.common.model
- SwingFilterTableModel.getColumnName() now returns the column caption, as shown in the table header, instead of the AbstractTableModel default, "A", "B" and so on, SwingEntityTableModel included.
- SwingFilterComboBoxModel.setSelectedItem() now interprets an empty string as null, where Enter in an empty editable combo box selected an empty string, whatever the item type.
- SwingFilterTreeModel and FilterTreeSelection added, a TreeModel and a TreeSelectionModel based on FilterTreeModel.
- FilterListSelection, a model restoring the selection after its items changed no longer notifies changing().
### is.codion.swing.common.ui
- ImagePane, the navigation image is now created when painted and navigable() takes effect immediately, fixing a missing navigation image after the image changed while not navigable, and exceptions when built navigable with an image, or when the pane size or image proportions leave no room for a navigation image.
- ImagePane, a fully visible image now stays centered when the pane is resized, and the zoom area outline is no longer drawn around the whole navigation image when the whole image is visible.
- ImagePane, the navigation image and overlays are now painted when zoomed past 100% with the image out of view.
- ImagePane, the image is now fitted to the pane when first needed rather than when first painted, zoom(), scale() and coordinates() available once an image is set and the pane has a size.
- ImagePane, zoom() listeners are now notified once per zoom level change, including on reset() and when the image changes, zoom() now rejects zero and translates null to 1.0.
- ImagePane, zooming out now divides by the factor zooming in multiplies by, zooming in and back out returning to the same zoom level and position, and zoom increments of 1 or more no longer breaking zooming out, a mouse wheel rotation of zero no longer zooming out.
- ImagePane, the navigation image is now recreated instead of stretched when zoomed past the size it was created at, and can no longer be zoomed larger than the pane.
- ImagePane, the navigation image can no longer be zoomed out below 20 pixels, where it could not be zoomed back in.
- FormBuilder, a component whose baseline changes unpredictably with its size, such as an html label, is now anchored to the top of its row instead of its baseline, where it was neither filled nor kept at its preferred size, a multi-line html label appearing clipped.
- KeyEvents.MENU_SHORTCUT_MASK is now CTRL_DOWN_MASK when headless instead of failing, KeyEvents and thereby the text component builders, FilterTable and CalendarPanel now usable headless.
- FileInput.BuilderFactory.directory() and Components.directoryInput() added, for selecting a directory, along with FileInput.Builder.dialogTitle(), the dialog title now localized by default instead of always "Select file".
- DialogBuilder.title(null) now leaves the title unspecified, for the default title of dialogs having one, such as the selection dialogs, instead of a null title, and a file selection dialog no longer keeps the title of a previous one.
- FileSelectionDialogBuilder.selectFileToSave() now uses the title, which was ignored.
- FileSelectionDialogBuilder.selectFile(), selectDirectory() and selectFileOrDirectory() no longer allow selecting multiple files, only the first one returned, a selected file now also returned when set programmatically.
- FilterTable now selects the cell under the mouse before a popup menu is shown, unless it is already selected, the row when right of the last column, clearing the selection below the last row, the popup menu actions previously applying to the selection as is, which did not necessarily include the row clicked.
- FilterTable, CalendarPanel and the list selection dialog now respond to a double-click with the left mouse button only, a double-click with any button previously triggering the double-click action.
- FilterTableCellRenderer, a selected cell now uses the selection foreground instead of a cell foreground, which could be unreadable on the selection background.
- FilterTableCellRenderer now uses selection colors set on the table instead of the look and feel defaults, FilterTableCellRenderer.INACTIVE_SELECTION added, for the inactive selection colors the look and feel sets while the table is not focused, such as FlatLaf's, false by default.
- FilterTableCellRenderer, the alternate rows and filtered columns are now shaded from the table background, lighter in a dark look and feel instead of darker, and less heavily, the table background now used instead of the look and feel default.
- Colors.shade() added, shading a color towards black, or towards white in case of a dark color.
- FilterTableHeaderRenderer, the focused column indicator now shades a dark header lighter instead of darker.
- BackgroundColorValidationIndicator now colors the component when enabled, instead of clearing its background and indicating nothing until the look and feel changed.
- BackgroundColorValidationIndicator now shades a dark background lighter instead of darker, where an invalid or warned value was barely distinguishable.
- SearchHighlighter now highlights the selected search result with the selected highlight color and the others with the highlight color, the colors previously swapped, the default ones until the look and feel changed, couple of typos fixed.
- FilterTableHeaderRenderer, the sort arrows are now filled with a shade of the header background instead of drawn as a beveled outline, which was partly invisible on a light header.
- TreeBuilder.selectionMode() and doubleClick() added.
- TreeBuilder, the tree now selects the row under the mouse before a popup menu is shown, unless it is already selected, clearing the selection below the last row, the popup menu actions previously applying to the selection as is, which did not necessarily include the row clicked.
- FileInput, browsing now starts in the directory of the current path, if it exists, instead of where a file selection dialog was last used.
- TreeBuilder.ui() added, the UI set before any other setting.
- ButtonBuilder, a button built with an action or control without colors now keeps the look and feel colors, where it took the colors of its parent, and an action color reset to null restores the look and feel color.
- FileSelectionDialogBuilder, the file selection dialog now always offers the accept all filter, as a JFileChooser does, the first filter selected, where a filter replaced it and a dialog without filters could offer none.
- FilterTree added, a JTree based on SwingFilterTreeModel, its expansion following the expansion of the model.
- SplitPaneBuilder.dividerLocation(int) and dividerLocation(double) added, the proportional one set once the split pane has a size.
- SplitPaneBuilder, continuous layout now follows the look and feel unless specified, where it was always disabled, FlatLaf enabling it.
- TextAreaBuilder and TextPaneBuilder, autoscrolling is now left enabled unless specified, where it was always disabled, drag selecting past the edge of a scrolled text area not scrolling it.
- ToolBarBuilder, floatable, rollover and borderPainted now follow the look and feel unless specified, where a toolbar was always floatable, FlatLaf disabling it, and never rollover, Metal and FlatLaf enabling it.
- ProgressBarBuilder, the border is now painted unless specified, as by a JProgressBar, where it never was, look and feels such as Metal then painting no track.
- FilterList.Builder.cellRenderer(), ComboBoxBuilder.renderer() and ItemComboBoxBuilder.renderer() now accept a renderer of a supertype, as JList and JComboBox do, such as a DefaultListCellRenderer.
- SelectionDialogBuilder.renderer() added, for rendering the items of the list and combo box selection dialogs, which only rendered toString().
- ControlBuilder.caption(Observable) added, for a caption that changes, followed by the buttons and menu items based on the control.
- FilterTableHeaderRenderer, the primary sort arrow is now centered vertically, the smaller arrows of a compound sort aligned with its bottom, where all of them sat low.
- ComboBoxBuilder.enterAction(), ItemComboBoxBuilder.enterAction() and ComboBoxBuilder.addEnterAction() added, Enter performing the first enabled action, in the order added, once an open popup is closed and the editor committed, otherwise the look and feel's Enter.
- MultiInput, Enter now adds the value of a wrapped combo box, as it does for other components, before any Enter action added to the combo box later.
- Completion, the editor contents are now selected with the caret at the start once the editor shows a selection made outside of the completion, where clearing a combo box with a null item left the caret after the null item caption, typing then not completing until backspaced.
- DefaultFilterPanelFactory removed, FilterTable using FilterTableConditionPanel::filterTableConditionPanel as the default filter panel factory.
- TableConditionPanel.Panels and ColumnConditionPanel.panels() added, for excluding and configuring the condition panels of a table, the condition models themselves unaffected.
- FilterTable.Builder.filterComponents() replaced by filters(Consumer), the filter panels now created and their configuration validated when the table is built.
- TableConditionPanel.Factory.create() and FilterTableConditionPanel.filterTableConditionPanel(), the onPanelInitialized parameter removed, the table configuring each condition panel as it is created.
- ConditionPanel, the hidden, simple and advanced view states removed, private and never read, only mirroring view().
- DefaultFilterTableCellRenderer, the cached alternate row background removed, unused since the alternate rows are shaded from the table background.
- FileInput.Builder.filePathField() renamed pathField().
- ControlPanelBuilder.ControlsStep removed, ToolBarBuilder and ButtonPanelBuilder now take controls and components in the order added, via action(), control(), controls(), separator() and add(), ToolBarBuilder.glue() added.
- ControlPanelBuilder.button(), toggleButton(), checkBox() and radioButton() renamed buttons(), toggleButtons(), checkBoxes() and radioButtons().
- FilterTable.Builder.filterPanel() renamed filters().
- ColumnConditionPanel.ConditionComponents now supports enums, selected with a combo box, so enum columns get condition and filter panels.
### is.codion.swing.framework.ui
- EntityTablePanel and EntitySearchField, the limit indicator and the search result list now respond to a double-click with the left mouse button only.
- EntityTableCellRenderers, columns with an enabled condition are now shaded as the filtered ones, lighter in a dark look and feel instead of darker.
- EntitySearchField, the background indicating a search is ready now shades a dark background lighter instead of darker.
- EntityTablePanel, Enter in a condition combo box now adds the value of an in operand before refreshing, and reaches the default button with the condition unmodified, as in a condition text field, where it did nothing.
- EntityConditionComponents, condition models other than column and foreign key condition models, such as the table filters, now get the ConditionComponents defaults, where using it for filters failed with a ClassCastException once the filter panel was shown.
- EntityTablePanel.Config, the default condition panel factory is now FilterTableConditionPanel::filterTableConditionPanel, replacing a duplicate of it.
- EntityTablePanel.Config.conditionComponents() and filterComponents() replaced by conditions() and filters(), for excluding and configuring the condition and filter panels, the configuration validated when the panel is instantiated.
- EntityTablePanel, each condition panel is now configured as it is created, instead of through the condition panel factory, where a custom factory could leave panels unconfigured.
- EntityConditionComponents.supports() now adds Entity to the ConditionComponents default instead of duplicating the supported types.
- EntityTablePanel.Config.conditionPanel() renamed conditions().
- EntityConditionComponents, the item and enum based column operand combo boxes now include a null item for clearing the operand, a non-nullable column included.
- EntityTablePanel.condition() renamed conditions().
- EntityTableExportPanel, the attribute tree is now a FilterTree, its configuration kept apart from the tree, showing or hiding the hidden attributes no longer collapsing it.
### is.codion.framework.domain.db
- SchemaDomain.DefaultSchemaSettings now uses Locale.ROOT when lowercasing audit column names.
### is.codion.framework.model
- EntityEditor, setting a value the entity adjusts, such as a trimmed string, is now judged by the value the entity ends up with, where a change went unnoticed, the modified state not updated, and an edit event announced an unadjusted value without anything changing.
- EntityTableModel, derived attributes now have filters again, lost when DerivedAttributeDefinition stopped extending ValueAttributeDefinition.
- AbstractEntityTableModel.filterConditions() removed, the entity filter defaults now provided by the table columns.
- EntityTableModel.Config added, for configuring the condition model and the filters of a table model when instantiated.
- AbstractEntityTableModel, the constructor taking a query model and entityQueryModel() replaced by a constructor taking the filter model builder and a Config, the query model built from the edit model, so an entity type mismatch can no longer occur.
- EntityComboBoxModel.Builder.includeNull() renamed nullable().
- EntityConditionModel renamed EntityConditions, EntityQueryModel.condition() renamed conditions().
### is.codion.swing.framework.model
- SwingEntityTableModel(SwingEntityEditModel, Consumer<Config>) added, SwingEntityTableModel(EntityConditionModel) and SwingEntityTableModel(SwingEntityEditModel, EntityConditionModel) removed, the condition model now configured via the Config.
### is.codion.plugin.flatlaf.intellij.themes
- FlatLookAndFeelIntelliJThemes now includes the Cyan Light, Nord, Solarized Dark, Solarized Light, Spacegray and Autumn Lite themes, which were missing, "Autumn" having been Nature Autumn, Rider Dark no longer included twice and Arc Orange no longer misspelled.
- solarized.SolarizedLight no longer fails to load, the look and feel used in place of the FlatLaf Solarized Light theme.
- material.SolarizedDark and SolarizedLight renamed SolarizedDarkMaterial and SolarizedLightMaterial, autumn.Autumn renamed AutumnLite, conflicting with the other Solarized and Autumn themes.
- rider.RiderMelonDark, RiderMelonDay, RiderMelonLight and RiderMelonNight removed, practically identical to the Rider themes and never included.
### is.codion.tools.generator.domain
- DomainSource, identity primary keys and audit columns occurring in more than one entity are now defined via shared column templates, DomainSource.Builder.auditColumnNames() added.
### is.codion.tools.generator.model
- DomainGeneratorModel now passes the audit column names to DomainSource, for their column templates.
- DomainGeneratorModel and SchemaRow.setSchemaSettings() renamed schemaSettings().
### is.codion.tools.generator.cli
- DomainGeneratorCli, --audit-columns and --hide-audit-columns options added.

## 0.18.88
### is.codion.common.utilities
- Configuration, the default configuration file (~/codion.config) removed, no configuration file loaded unless specified.
- Configuration property codion.configurationFile renamed codion.config.file, codion.configurationFileRequired renamed codion.config.fileRequired.
### is.codion.common.db
- Configuration property codion.db.pool.minimumPoolSize renamed codion.db.pool.minimumSize, codion.db.pool.maximumPoolSize renamed codion.db.pool.maximumSize.
- Configuration property codion.report.cacheReports renamed codion.report.cache.
- Database.setter() defaults now based on typed setters instead of setObject(value, type), whose conversion many drivers do not support for some types, byte[] failing on PostgreSQL and Oracle, Character on SQL Server, MySQL, Derby and Db2, java.time on Db2, and Derby truncating decimals.
- Database.setter() default for Types.OTHER now sets a null value via setObject(index, null) instead of setNull(index, Types.OTHER), which Oracle and Derby do not support.
### is.codion.common.rmi
- Configuration property codion.server.connectionMaintenanceInterval renamed codion.server.connection.maintenanceInterval, codion.server.idleConnectionTimeout renamed codion.server.connection.idleTimeout.
### is.codion.common.model
- FilterTableModel.TableColumns.columnClass() renamed type().
- ConditionModel.valueClass() renamed type().
- ConditionModel.Builder, the operators and the initial operator now validated when built instead of when set, no longer depending on the order they are set in.
- ConditionModel, NOT_BETWEEN and NOT_BETWEEN_EXCLUSIVE now accept null values, as the complements of BETWEEN and BETWEEN_EXCLUSIVE, the way NOT_EQUAL and NOT_IN do.
### is.codion.dbms.db2
- Db2Database reads temporal values via java.sql.Date, Time and Timestamp, drivers before 12 throwing NullPointerException when reading a null value via getObject(index, LocalDate.class).
### is.codion.dbms.derby
- DerbyDatabase reads and writes java.time values via java.sql.Date, Time and Timestamp, Derby not supporting java.time.
### is.codion.dbms.sqlite
- SQLiteDatabase reads OffsetDateTime and OffsetTime values by parsing them, the driver not supporting reading them.
### is.codion.dbms.oracle
- OracleDatabase binds Boolean nulls as Types.BIT, since drivers before 23 do not support Types.BOOLEAN.
### is.codion.swing.common.ui
- FilterTableCellRenderer.columnClass() renamed type().
- TextFieldBuilder, valueClass() renamed type().
- TemporalField, temporalClass() renamed type().
- NumberSpinnerBuilder, numberClass() renamed type().
- NumberField, numberClass() renamed type().
- UnderlineModifiedIndicator.UNDERLINE_STYLE configuration property now keyed on UnderlineModifiedIndicator instead of ComponentBuilder.
- FilterTableCellRenderer.TABLE_CELL_LEFT_PADDING and TABLE_CELL_RIGHT_PADDING renamed CELL_LEFT_PADDING and CELL_RIGHT_PADDING.
- Completion.COMPLETION_MODE renamed MODE.
- ValidationIndicator.INDICATOR_CLASS and ModifiedIndicator.INDICATOR_CLASS renamed IMPLEMENTATION.
### is.codion.swing.framework.ui
- EntityPanel.CONTROL_TOOLBAR_CONSTRAINTS configuration property key now controlToolbarConstraints.
- FrameworkIcons.FRAMEWORK_ICONS renamed IMPLEMENTATION.
- EntityTablePanel no longer offers the query inspector when its queries can not be created, a connection other than a local one without codion.db.url specified.
### is.codion.framework.domain
- ColumnDefinition.Builder.converter() columnClass parameter renamed columnType.
- Attribute.DataType.valueClass() renamed get().
- ColumnDefinition, java.util.Date no longer mapped to Types.DATE, java.sql.Date, Time and Timestamp now read and written as such instead of via the java.time based defaults for their types, a value of a column with a converter now read based on the converter column type instead of the attribute type.
- Packages is.codion.common.db.operation and is.codion.common.db.report moved to is.codion.framework.domain.operation and is.codion.framework.domain.report.
### is.codion.framework.domain.db
- MetaDataColumn.columnClass() and columnName() renamed type() and name().
- SchemaDomain column types, decimal columns BigDecimal instead of Double, floating point columns no longer Integer, whole numbers beyond an Integer Long, multi character CHAR columns String, NCHAR, NVARCHAR, CLOB, NCLOB, TINYINT and binary columns now mapped, time zone, UUID and Oracle binary float columns recognized by type name, SQLite columns based on their declared types.
- SchemaDomain, catalogs used as schemas when a database reports no schemas, MySQL and MariaDB, which previously required the databaseTerm=SCHEMA or useCatalogTerm=Schema driver property.
- SchemaDomain no longer fails with drivers not reporting IS_GENERATEDCOLUMN, added in JDBC 4.1.
### is.codion.framework.db
- EntityQueries.Factory.create() now based on the connection, a local connection providing its own database, instead of a database and entities.
### is.codion.framework.db.local
- Configuration property codion.db.tracing renamed codion.db.tracing.enabled.
### is.codion.framework.model
- EntityConditions removed, EntityConditionModel.Builder.exclude() and condition() added, for excluding and configuring the condition models of columns and foreign keys.
- ColumnConditionModel.Builder.operators() and operator() added.
- ColumnConditionModel.builder() and ForeignKeyConditionModel.builder() removed, the builders now only provided via EntityConditionModel.Builder.condition().
- EntityConditionModel, a NOT_BETWEEN or NOT_BETWEEN_EXCLUSIVE condition missing a bound now the complement of its BETWEEN or BETWEEN_EXCLUSIVE counterpart, as in the filter, the two having been swapped, including or excluding the remaining bound incorrectly.
- EntityConditionModel, NOT_BETWEEN and NOT_BETWEEN_EXCLUSIVE conditions based on nullable columns now include null values, as NOT_EQUAL and NOT_IN do, according to NEGATION_INCLUDES_NULL.
- EntityConditionModel.Builder.negationIncludesNull() replaced with ColumnConditionModel.Builder.negationIncludesNull() and ForeignKeyConditionModel.Builder.negationIncludesNull(), configurable per condition.
### is.codion.framework.servlet
- Configuration property codion.server.http.useVirtualThreads renamed codion.server.http.virtualThreads.
### is.codion.framework.server
- Configuration property codion.server.connectionLimit renamed codion.server.connection.limit, codion.server.clientConnectionTimeout renamed codion.server.connection.clientTimeouts.
- Configuration property codion.server.pooling.poolFactory renamed codion.server.pool.factory, codion.server.connectionPoolUsers renamed codion.server.pool.users.
### is.codion.tools.generator.domain
- DomainSource no longer outputs fractionDigits() when equal to the default.

## 0.18.87
### is.codion.common.db
- DatabaseException.statement() removed, unused.
- Database.limitOffsetClause() ordered parameter added, AbstractDatabase.createLimitOffsetClause() overloaded with a limit to use when only an offset is specified.
- AbstractDatabase.ErrorType added along with errorType(), errorDetail() and message(), errors now recognized by SQL state and SQLTimeoutException by default, the error messages provided by a single resource bundle, exceptions thrown while handling an exception now logged and ignored.
- Database.errorMessage(), isAuthenticationException(), isReferentialIntegrityException(), isUniqueConstraintException() and isTimeoutException() removed, Database.exception() now returns AuthenticationException in case of an authentication error, AbstractDatabase.exception() now final.
- AbstractDatabase.ErrorType.ACCOUNT_LOCKED and PASSWORD_EXPIRED added, reported as authentication errors, with their own messages.
- AbstractDatabase.databaseOrHost() added.
- Database.selectForUpdateTableHint() added, for databases locking rows via a table hint instead of a select for update clause.
- AbstractDatabase.ErrorType.VIEW_HAS_ERRORS removed, Oracle specific.
- Database.Operation moved to is.codion.common.db.exception.Operation, the exception package no longer depending on the database package.
- AbstractDatabase.ErrorType moved to is.codion.common.db.exception.ErrorType, now public.
- DatabaseException.errorType(), detail() and message(Locale) added, along with constructors based on an error type, in UniqueConstraintException, ReferentialIntegrityException, QueryTimeoutException and AuthenticationException as well, the message of an exception based on an error type now put together when read, in the language of the reader, a client no longer presented with error messages in the language of the server, DatabaseException.getMessage() now final.
- Database resource bundle moved and renamed DatabaseException.
- AbstractConnectionPoolWrapper, wrong connection pool credentials now reported as ErrorType.AUTHENTICATION, the message no longer in english only.
- AbstractDatabase.between() added, for picking the detail from an exception message.
### is.codion.common.model
- TableConditionModel.tableConditionModel() factory method parameter no longer a supplier.
- FilterTableModel.Builder.filters() parameter no longer Supplier.
- FilterComboBoxModel.ItemComboBoxModelBuilder.onSelectedItem() added.
- ProgressWorker.Builder.onWorking() and Handler.onWorking() added, called with true before the task starts and with false when it is done.
### is.codion.common.rmi
- ConnectionRequest.Builder.locale() and timeZone() added, for a request built on behalf of a client in another JVM.
- ConnectionRequest.copy() bug fixed, the locale, time zone and framework version now those of the client, no longer captured again from the JVM making the copy, the server, the session monitor displaying the server values for all clients.
- ConnectionNotAvailableException, the message now looked up when read, in the language of the reader, serialVersionUID declared, the one computed for previous versions.
- ServerAuthenticationException(Throwable cause) constructor added, the exception presenting the message of its cause, as read.
### is.codion.framework.domain
- ValueAttributeDefinition.Builder.minimum() and maximum() bug fixed, each one no longer resets the other.
### is.codion.framework.db
- EntityNotFoundException, MultipleEntitiesFoundException and EntityModifiedException now provide their default messages, constructors without a message added, resource bundles moved from framework.db.local and framework.db.http.
- EntityNotFoundException, MultipleEntitiesFoundException and EntityModifiedException, the default message now put together when read, in the language of the reader, serialVersionUID declared, the one computed for previous versions.
- EntityModifiedException constructor with a message parameter removed, the message always based on the entity, its current state and the modified columns.
### is.codion.framework.db.http
- HttpEntityConnection now sends the client locale and time zone.
- JsonHttpEntityConnection now bases database exceptions on the error type sent by the server, error messages now in the language of the client.
### is.codion.framework.json.db
- ErrorEnvelope.errorType() and errorDetail() added, along with the associated constructor parameters.
### is.codion.framework.servlet
- EntityService now uses the locale and time zone sent by the client, instead of those of the server.
- EntityService, the json error envelope now carries the error type and error detail of a database exception.
- EntityService, the json error envelope of a login failure now carries the error type of the database authentication error causing it.
### is.codion.framework.server
- EntityServer, a login failure now carries the database authentication error as its cause, the client presented with the message in its own language.
### is.codion.framework.model
- EntityQueryModel.entityQueryModel() removed, replaced by AbstractEntityTableModel.entityQueryModel(), protected, a query model being created by the table model.
- ForeignKeyConditionModel.models() added, providing the combo box and search models the operand components are based on, one of each per operand, created on first access from the builder recipes, the four Optional based model accessors removed along with the respective builder methods, ForeignKeyConditionModel.builder() now a step builder, with a connection step.
- ForeignKeyConditionModel.Builder.comboBoxModel(), searchModel() and operators() added, the operators no longer inferred from the models supplied, all four available by default, a model supplied for both operands rejected.
- ForeignKeyConditionModel.Models.condition() added, restricting the referenced entities offered by all the operand models.
- EntityConditions.builder(ForeignKey) added, a foreign key condition model builder initialized with the defaults, createEqualSearchModel() and createInSearchModel() removed.
- ForeignKeyFilter now a top-level interface, moved from EntityComboBoxModel, shared with EntitySearchModel, link(EntitySearchModel) added, a search model selection filtering a combo box or search model.
- EntitySearchModel.filter() added, foreign key filters applied when searching, a strict one without keys excluding all without a query, a non-strict one including entities with a null reference, along with Builder.filter(ForeignKey, EntityComboBoxModel) and filter(ForeignKey, EntitySearchModel).
- EntityComboBoxModel.Builder.filter(ForeignKey, EntitySearchModel) added.
- ForeignKeyConditionModel.link() added, linking a condition to a master condition, the referenced entities offered by the models restricted to the ones the master condition refers to, via a foreign key of the referenced entity, the operands no longer referred to dropped, along with Link, controlling the strictness.
- EntityConditionModel.NEGATION_INCLUDES_NULL and Builder.negationIncludesNull() added, default true, the NOT_EQUAL and NOT_IN conditions of nullable columns and foreign keys now including null values, as the filters do.
- EntitySearchModel.Search.strings() replaced with string(), multiple search strings no longer supported.
- AbstractEntityTableModel.EntityFilters now excludes byte array attributes.
- EntitySearchModel.WILDCARD_PREFIX, WILDCARD_POSTFIX, SPACE_AS_WILDCARD and CASE_SENSITIVE configuration values added, providing the default search settings.
### is.codion.dbms.db2
- Db2Database.limitOffsetClause() now based on OFFSET and FETCH NEXT, an offset without a limit no longer invalid.
- Db2Database.sequenceQuery() and autoIncrementQuery() bug fixed, now based on VALUES, SELECT requiring a FROM clause.
- Db2Database now based on AbstractDatabase.ErrorType, updating a referenced key, null value, check constraint, value too large, missing privileges and undefined table errors now recognized, a deadlock or lock timeout now reported as a locked row instead of a query timeout.
- Db2Database.name() bug fixed, url properties no longer included.
- Db2Database, the constraint name now provided as the error detail for foreign key and check constraint violations.
### is.codion.dbms.derby
- DerbyDatabase.autoIncrementQuery() now based on VALUES, no longer returning a row for each row in the table.
- DerbyDatabase.sequenceQuery() implemented.
- DerbyDatabaseFactory.supports() bug fixed, the drivers from version 10.15 and later now recognized.
- DerbyDatabase now based on AbstractDatabase.ErrorType, unique constraint, null value, check constraint, value too large, lock timeout, authentication and table not found errors now recognized.
- DerbyDatabase bug fixed, referential integrity errors now recognized, the error code, being a severity, was compared to the sql state.
- DerbyDatabase no longer shuts down a database on a server when closed.
- DerbyDatabase, the constraint name now provided as the error detail for unique, foreign key and check constraint violations.
### is.codion.dbms.h2
- H2Database.autoIncrementQuery() now throws UnsupportedOperationException, IDENTITY() having been removed in H2 2.0, Generator.identity() being the alternative.
- H2Database bug fixed, a database with a mixed case url now initialized again after having been closed.
- H2Database no longer initializes or shuts down a database on a server, or initializes one in a zip file.
- H2Database init script paths may now contain parent directory references.
- H2Database now based on AbstractDatabase.ErrorType, resource bundle removed, value too large, lock timeout, table not found and missing privileges errors now recognized, the statement removed from messages.
- H2Database bug fixed, check constraint violations now recognized, errorMessage() no longer throws in case of an unexpected exception message, or includes the statement in the column name.
- H2Database, the constraint name now provided as the error detail for foreign key and check constraint violations.
### is.codion.dbms.hsqldb
- HSQLDatabase.selectForUpdateClause() bug fixed, NOWAIT not being supported.
- HSQLDatabase.sequenceQuery() and autoIncrementQuery() bug fixed, now based on CALL.
- HSQLDatabase now based on AbstractDatabase.ErrorType, unique constraint, referential integrity, null value, check constraint, value too large and authentication errors now recognized.
- HSQLDatabase no longer shuts down a database on a server when closed.
- HSQLDatabase, the constraint name now provided as the error detail for unique, foreign key and check constraint violations.
### is.codion.dbms.mariadb
- MariaDBDatabase.limitOffsetClause() bug fixed, an offset without a limit no longer invalid.
- MariaDBDatabase.selectForUpdateClause() now respects Database.SELECT_FOR_UPDATE_NOWAIT.
- MariaDBDatabase.sequenceQuery() implemented.
- MariaDBDatabase now based on AbstractDatabase.ErrorType, null value, check constraint, value too large, missing privileges, lock wait timeout and unknown table errors now recognized, the connection id removed from messages.
- MariaDBDatabase bug fixed, deleting a referenced row now reported as a referential integrity error and an incorrect password as an authentication error.
- MariaDBDatabase, a locked account and an expired password now reported as authentication errors.
- MariaDBDatabase.name() now the host in case the url does not specify a database.
- MariaDBDatabase, the constraint name now provided as the error detail for foreign key and check constraint violations.
### is.codion.dbms.mysql
- MySQLDatabase.limitOffsetClause() bug fixed, an offset without a limit no longer invalid.
- MySQLDatabase.selectForUpdateClause() now respects Database.SELECT_FOR_UPDATE_NOWAIT.
- MySQLDatabase now based on AbstractDatabase.ErrorType, null value, check constraint, value too large, missing privileges, lock not acquired, query timeout and unknown table errors now recognized.
- MySQLDatabase bug fixed, deleting a referenced row now reported as a referential integrity error and an incorrect password as an authentication error.
- MySQLDatabase, a locked account and an expired password now reported as authentication errors.
- MySQLDatabase.name() now the host in case the url does not specify a database.
- MySQLDatabase, the constraint name now provided as the error detail for foreign key and check constraint violations.
### is.codion.dbms.oracle
- OracleDatabase.maximumParameters() now 65.535.
- OracleDatabase now based on AbstractDatabase.ErrorType, resource bundle removed, resource busy (ORA-00054), value too large (ORA-12899, ORA-01438) and query timeout errors now recognized, the documentation link removed from messages.
- OracleDatabase.errorMessage() bug fixed, no longer throws in case of an unexpected exception message.
- OracleDatabase, a locked account (ORA-28000) and an expired password (ORA-28001) now reported as authentication errors.
- OracleDatabase.name() now handles connect descriptors, the server mode, oci and credentials in the url.
- OracleDatabase, a view with errors (ORA-04063) no longer has a specific error message.
- OracleDatabase, the constraint name now provided as the error detail for unique, foreign key and check constraint violations.
### is.codion.dbms.postgresql
- PostgreSQLDatabase now based on AbstractDatabase.ErrorType, resource bundle removed, lock not available, numeric overflow and undefined table errors now recognized.
- PostgreSQLDatabase bug fixed, updating a referenced key no longer reported as a missing parent.
- PostgreSQLDatabase.name() now handles a url without a host, now the host in case the url does not specify a database.
- PostgreSQLDatabase, the constraint name now provided as the error detail for foreign key and check constraint violations.
### is.codion.dbms.sqlite
- SQLiteDatabase.limitOffsetClause() bug fixed, an offset without a limit no longer invalid.
- SQLiteDatabase.selectForUpdateClause() bug fixed, now empty, FOR UPDATE not being supported.
- SQLiteDatabase now based on AbstractDatabase.ErrorType, unique constraint, null value, check constraint, locked database and table not found errors now recognized.
- SQLiteDatabase bug fixed, referential integrity errors now recognized, the driver reporting the primary result code, not the extended one.
- SQLiteDatabase, the constraint name now provided as the error detail for check constraint violations.
### is.codion.dbms.sqlserver
- SQLServerDatabase.maximumParameters() now 2.098, selecting or deleting by more keys no longer failing.
- SQLServerDatabase.limitOffsetClause() bug fixed, a limit without an offset or an order by clause no longer invalid.
- SQLServerDatabase.autoIncrementQuery() now throws UnsupportedOperationException, @@IDENTITY returning the value generated by a trigger, Generator.identity() being the alternative.
- SQLServerDatabase.sequenceQuery() implemented.
- SQLServerDatabase now based on AbstractDatabase.ErrorType, null value, value too large, missing privileges, lock timeout, invalid object and query timeout errors now recognized.
- SQLServerDatabase bug fixed, a check constraint violation no longer reported as a referential integrity error.
- SQLServerDatabase, a disabled or locked out account and an expired password now reported as authentication errors.
- SQLServerDatabase.name() now the database name, if specified in the url, otherwise the instance or the host without port, jTDS urls now handled.
- SQLServerDatabase.selectForUpdateTableHint() implemented, rows now locked when selecting for update, respecting Database.SELECT_FOR_UPDATE_NOWAIT, concurrent updates no longer able to overwrite each other.
- SQLServerDatabase, the constraint name now provided as the error detail for foreign key and check constraint violations.
### is.codion.swing.common.ui
- FormBuilder added, building a form panel, label/input pairs in rows, the label beside its input, over a GridBagLayout, along with DefaultFormBuilder, for extending, and Components.form(), LoginPanel now based on it.
- TemporalInput, TextInput and FileInput now report the baseline of their field, aligning with a label beside them.
- AbstractComponentBuilder.supportsNull() moved to AbstractComponentValueBuilder.
- AbstractComponentBuilder.setName() parameters reordered.
- AbstractComponentBuilder.field(component) renamed input().
- LookAndFeelEnabler.dark() now returns Optional, empty when dark is unspecified.
- ScrollPaneBuilder.followHorizontal() added, the scroll pane following the horizontal scrolling of another.
- FilterTable.Filters, Builder.filters() and FilterTable.FILTERS added, the table displaying its filter panel above or below the table header, in the column header of its enclosing scroll pane.
- MultiInput, the members button now a toggle, the members dialog no longer closed on focus lost, following the field instead and closed when the field is hidden, ALT-UP closing it and ALT-DOWN focusing it when displayed, the wrapped component receiving the focus when the last member is removed.
- MultiInput.Builder.buttonFocusable() added along with BUTTON_FOCUSABLE configuration value, minor refactoring.
- AbstractComponentBuilder.enable(ValidationIndicator) and enable(ModifiedIndicator) moved to AbstractComponentValueBuilder.
- ValidationIndicator.enable() now takes an invalid state instead of a valid one.
- swing-common-ui java.rmi module dependency removed, unused.
- NumberSpinnerBuilder.range() added.
- FrameBuilder.centerFrame() renamed center().
- MultiInput, ALT-UP in the members dialog now moves the focus to the field, leaving the dialog open, for adding further values, ALT-UP in the field closing it.
- MultiInput, the members dialog now grows and shrinks with the members while displayed, within the row limits.
- MultiInput, a value added while the members dialog is displayed is now selected and scrolled to.
### is.codion.swing.framework.model
- SwingEntityConditions removed, the default EntityConditions now serving all toolkits, the combo box vs search field decision moved to EntityConditionComponents.
- SwingEntityTableModel(EntityConditionModel) and SwingEntityTableModel(EntityQueryModel) constructors removed, SwingEntityTableModel(SwingEntityEditModel, EntityQueryModel) now (SwingEntityEditModel, EntityConditionModel).
- SwingEntityComboBoxModel.model(EntityComboBoxModel) added, the Swing coat over a UI-agnostic combo box model.
### is.codion.swing.framework.ui
- EntityConditionComponents, a foreign key operand component is now a combo box when the referenced entity is based on a small dataset, a search field otherwise, based on the models provided by ForeignKeyConditionModel.models().
- EditorComponents.ComponentSettings now shared with the detail EditorComponents instances, the panel configuration reaching the detail editor components.
- EditorComponents.ComponentSettings.textFieldColumns() now applies to search fields, text inputs and temporal inputs as well, masked text fields excluded.
- EditorComponents.ComponentSettings renamed ComponentDefaults, settings() renamed defaults().
- EntityEditPanel.Config.TEXT_FIELD_COLUMNS moved to EditorComponents, Config.textFieldColumns() removed, unused.
- EditorComponents.TEXT_FIELD_COLUMNS and ComponentDefaults.textFieldColumns(), 0 now disables the default columns, the fields sizing to their contents.
- EditorComponents.ComponentFactory.form() added, providing an AttributeFormBuilder, a FormBuilder extension adding the components associated with attributes.
- EntitySearchInput and EntityComboBoxInput now report the baseline of their field, aligning with a label beside them.
### is.codion.plugin.flatlaf
- FlatLafValidationIndicator renamed FlatValidationIndicator.
- FlatValidationIndicator(ObservableState success) constructor added, indicating success via OUTLINE_SUCCESS while the state is enabled, unless the value is invalid or warned.
### is.codion.tools.monitor.ui
- SessionMonitorPanel filter config moved to popup menu.

## 0.18.86
### is.codion.common.reactive
- State.Group.add(Collection) removed.
### is.codion.common.model
- DefaultMultiSelection, item() and items() now notify when the instances the selected indexes refer to are replaced, as a refresh does, index() and indexes() still only when the indexes change. A refresh returning the same rows by equals() with changed contents used to notify nothing, leaving anything derived from the selected item stale.
- DefaultFilterModelItems.replace() now preserves the selection by item, a selected item staying selected as its replacement. A selected item replaced by one the include predicate rejects used to leave the selection pointing at the row after it.
- MultiSelection.IndexStore added, the selected indexes a MultiSelection is a view over, the one part of a selection differing per toolkit, along with MultiSelection.multiSelection(IndexedItems, IndexStore). DefaultMultiSelection is now built on an IndexStore, its index and item facades shared with the Swing selection instead of duplicated there.
- FilterTableModel.Builder, FilterListModel.Builder, FilterComboBoxModel.Builder and ItemComboBoxModelBuilder now self-typed, Builder<R, C, B extends Builder<R, C, B>>, abstract base builders added.
- MultiSelection.IndexStore.size() added, adjusting() renamed grouping().
- MultiSelection.Grouping added along with grouping(), for controlling the selection change grouping.
- MultiSelection.adjusting() added, notified on every change to the selected indexes, grouped or not, where the index and item values notify once a group has ended, for a live status display.
- SingleSelection.empty() replaced with present().
- FilePreferences.flush() now saves the file once instead of once per node, and only when changes have been made, re-applied on top of the file if it has been modified externally, sync() does the same after reloading it once, an external modification used to discard the unsaved changes. removeNode() removed, unused.
- TableSummaryModel.get() now caches the absence of a summary as well, the factory was consulted on every call for a column without one.
- FilterModel.Refresher.exception() added along with a parameterless refresh().
- FilterComboBoxModel.Builder.validator(Predicate) added, applied to the items and the selected item.
- ConditionModel.caption() added.
### is.codion.common.utilities
- Text.comparator() added, comparing strings with the collator, other comparables naturally and the rest by their string representation, the default comparator of FilterComboBoxModel and MultiInput now based on it.
- Nulls.nonNull(Object) removed and rejectNulls(Collection) added.
### is.codion.common.db
- SessionContext.prepare() and release(), parameters reordered.
### is.codion.framework.domain
- Entity.equalValues() renamed valuesEqual().
- AttributeTemplate added.
### is.codion.framework.model
- AbstractEntityTableModel, an unmodified editor now takes the refreshed instance of the selected entity on refresh, an edit in progress is kept. The editor used to show the stale values until the row was reselected.
- EntityComboBoxModel.Builder now self-typed, Builder<B extends Builder<B>>, abstract base builder added.
- EntitySearchModel.Selection.empty() replaced with present().
- ForeignKeyModelLink, a master selection the link has already applied is not applied again, be it on the link being activated anew or on a master refresh notifying with fresher instances of the same rows, a detail condition changed by hand therefore survives navigation and refresh, a changed master selection overrules it.
- ForeignKeyModelLink.foreignKey() added.
- DefaultEntityComboBoxModel now validates entity types of added items.
- ForeignKeyConditionModel, the EQUAL and IN operands no longer bound to the search and combo box models, which are now the models to build and link the condition components on, the operands reconciled on update and delete of the referenced entities, Builder.caption() added, set by EntityConditions.
- DefaultForeignKeyConditionModel, a model with only an IN operand could not be built, the operator being validated against the default operators.
- ForeignKeyConditionModel.inComboBoxModel() added, along with Builder.inComboBoxModel(), the IN operand based on either a search model or a combo box model.
- EntitySearchModel.Selection.entities() and single() removed, the search model holding a single selected entity, Selection.entity() now notifying when the selected instance changes, an updated entity replacing an equal one included.
- DefaultForeignKeyConditionModel, EQUAL is now the default operator, when possible.
- DefaultForeignKeyConditionModel now permits both search and combo box models for both IN and EQUAL operators.
### is.codion.swing.common.model
- DefaultListSelection, item() and items() now notify when the instances the selected indexes refer to are replaced, see DefaultMultiSelection.
- DefaultListSelection is now a DefaultListSelectionModel serving as the MultiSelection.IndexStore of a common DefaultMultiSelection, forwarding to its facades, rather than a copy of it with the store swapped. The JTable and JList keyboard actions moving the lead are enabled only for a DefaultListSelectionModel, hence the extension stays.
- SwingFilterTableModel.Builder, SwingFilterListModel.Builder, SwingFilterComboBoxModel.Builder and SwingItemComboBoxModelBuilder now extend their common counterparts.
- SwingFilterComboBoxModel.booleanItems() removed.
### is.codion.swing.common.ui
- FilterTableColumnModel.ColumnSelection.empty() replaced with present().
- ColumnConditionPanel, the key bindings now apply while a descendant of a condition component has the focus, a field inside a panel.
- FrameBuilder, DialogBuilder.windowFocusListener() and undecorated() added.
- AbstractDialogBuilder.configure() added, applying the dialog options to the builder building the dialog, the exception, calendar, selection, login and progress dialogs now honouring keyEvent(), undecorated() and windowFocusListener().
- AbstractComponentBuilder.field() added, the component receiving the key events and the focus, mouse and key listeners, the composite components returning their field, TemporalInput, TextInput, MultiValueInput, EntityComboBoxInput and EntitySearchInput.
- ListComboBox replaced with MultiValueInput, the wrapped component beside a button opening the collected values in a non-modal dialog, instead of hosting the component as a combo box editor.
- TemporalFieldPanel, TextFieldPanel and FileInputPanel renamed TemporalInput, TextInput and FileInput, Components.temporalFieldPanel(), localTimeFieldPanel(), localDateFieldPanel(), localDateTimeFieldPanel(), textFieldPanel(), pathInputPanel() and byteArrayInputPanel() renamed temporalInput(), localTimeInput(), localDateInput(), localDateTimeInput(), textInput(), filePathInput() and fileByteArrayInput().
- MultiValueInput, setting the value now clears the wrapped component, Enter consumed by the wrapped component no longer adds its value.
- MultiValueInput members button now selected when member dialog is visible.
- TextComponentBuilder.maximumLength(), typing beyond the maximum length is now rejected silently, a longer edit, such as a paste, still throws, now also for character fields.
- NumberField, a BigInteger based field no longer truncates its value to the int range.
- NumberField, a Short, Integer or Long based field now rejects input exceeding the range of its type, instead of overflowing.
- NumberField, a BigDecimal based field no longer drops the minus sign of a negative zero, preventing negative values between -1 and 0 from being typed.
- NumberField, observable() and optional() of a Double based field no longer hold a Long after a leading decimal separator is typed.
- NumberField, a decimal separator typed after a leading minus sign now adds a zero in front of it, as a leading one does, instead of being ignored.
- NumberField, observable() no longer holds fraction digits dropped from the text due to the maximum fraction digits.
- NumberField, trailing decimal zeros and a trailing decimal separator no longer exceed the maximum fraction digits.
- NumberField.set() now replaces the text in a single edit, no longer clearing the field when the value fails validation or notifying a transient null.
- NumberField, a lone minus sign no longer parses as -1, it now holds no value and is rejected when the minimum value is not negative.
- NumberField, a typed hyphen-minus is now converted to the minus sign of the format, negative values could not be typed in locales using another one, such as U+2212.
- NumberField.Builder.maximum() IllegalArgumentException message corrected.
- NumberField.Builder.range() no longer validates the new minimum against the previous maximum, a range could not be replaced with a higher one.
- NumberField, builder validators now validate an edit before it is applied, as in other text fields, instead of throwing after the field already displayed the rejected value.
- NumberField, typing a value outside the range is now rejected silently, a longer edit, such as a paste, or setting a value outside the range throws, a typed value may be between zero and the range, such as 5 on the way to 50, Builder.silentValidation() removed.
- NumberField, a paste exceeding the range of a Short, Integer or Long based field now throws, instead of being ignored.
- NumberField, the range is now compared exactly, instead of by double value, which lost precision for large Long, BigInteger and BigDecimal values.
- NumberField, a value outside the range now results in a message naming the bound exceeded, instead of the whole range, which could include null or the bounds of the number type.
- NumberField, the infinity and NaN symbols are now rejected as unparseable, a BigDecimal based field threw a NumberFormatException and a Double based one accepted them.
- FilterTable.Copy added along with copy().
- FilterTable.ScrollTo added along with scrollTo() and viewport(), scrollToColumn(), scrollToRowColumn(), scrollToSelectedItem() and centerOnScroll() now ScrollTo.column(), ScrollTo.rowColumn(), ScrollTo.selected() and ScrollTo.centerOn(), Builder.scrollToSelectedItem() and Builder.scrollToAddedItem() renamed scrollToSelected() and scrollToAdded().
- MultiValueInput, wrapped component type parameter added.
- MultiValueInput renamed MultiInput, package renamed multi.
- MultiInput now sorts members by default, Builder.comparator() added.
- Utilities.updateComponentTreeForAllWindows() now requests the focus for the new editor of a focused editable combo box, the editor being replaced during the update, leaving the window without a focus owner, TAB included, in case the fallback component of its focus traversal policy is not showing.
- FocusableComboBox now overrides setName() and setEditor() and names the editor component as well, the editor being replaced during a look and feel change, leaving the new one unnamed.
- FlexibleGridLayout.Builder.growRow() and growColumn() added, specifying the rows and columns absorbing the space a container has beyond the preferred one and giving up the space it lacks, the difference was and still is by default divided equally between all rows and columns, which moved the labels of a two column form away from their inputs as the container grew.
- AbstractComponentBuilder.label(Consumer) now configures the label specified so far instead of replacing it with a new one, a call configuring the label of an entity component, the alignment say, discarded the caption it came with, leaving the label empty, label(JLabel) still replaces the label and is replaced in turn.
- LabelBuilder.verticalAlignment() added, a label beside a tall input component, a text area or an image, otherwise floats in the middle of the row it shares with it.
- Layouts.flexibleGridLayout() added, returning builder initialized with the default gaps.
### is.codion.swing.framework.model
- SwingEntityComboBoxModel.Builder now extends EntityComboBoxModel.Builder.
- SwingEntityConditions, a foreign key based on a small dataset now bases its IN operand on a combo box model, as it does the EQUAL operand, instead of a search model, disabled when the referenced entity is not searchable, createInComboBoxModel() added.
- EntityQueryModel.SelectAttributes.include() and exclude() renamed included() and excluded(), overloads of the attribute based included() and excluded().
- SwingEntityConditions now initializes search and combo box models for both IN and EQUAL operators.
### is.codion.swing.framework.ui
- EntityComboBoxPanel and EntitySearchFieldPanel renamed EntityComboBoxInput and EntitySearchInput, EntityComponents.comboBoxPanel(), searchFieldPanel(), temporalFieldPanel(), textFieldPanel() and byteArrayInputPanel() renamed comboBoxInput(), searchFieldInput(), temporalFieldInput(), textFieldInput() and fileByteArrayInput().
- ReferentialIntegrityErrorHandling.REFERENTIAL_INTEGRITY_ERROR_HANDLING renamed HANDLING.
- EntityApplicationPanel, EntityPanel, EntityEditPanel and EntityTablePanel.initialize() now ignore a call made while the initialization is in progress.
- EntityConditionComponents, the foreign key IN operand is now a MultiValueInput wrapping a single selection EntitySearchField, the EQUAL combo box and search field now linked to the operand.
- EntityConditionComponents, a foreign key IN operand based on a combo box model is a MultiValueInput wrapping a combo box.
- EntitySearchField, multi selection removed, multiple entities are collected by wrapping the field in a MultiValueInput, Builder.Factory, MultiSelectionBuilder, SingleSelectionBuilder, Builder.separator(), Builder.singleSelection() and singleSelection() removed, Builder no longer generic, the result selector now always selecting a single entity.
- EntitySearchInput, multi selection removed, Builder.Factory, MultiSelectionBuilder and SingleSelectionBuilder removed, Builder no longer generic, EntityComponents.searchField() and searchFieldInput(), EditorComponents.searchField() and searchFieldInput() and DefaultEditComponent.searchField() now return the builders.
- EntityComboBox now overrides setName() and setEditor() and names the editor component as well, the editor being replaced during a look and feel change, leaving the new one unnamed.
### is.codion.tools.swing.mcp
- SwingMcpServer, focus_state tool added, the focus owner along with, per showing window, the focus owner it remembers and the fallback component of its focus traversal policy.
- SwingMcpBridge now answers initialize and tools/list itself while no application is listening, instead of failing, a client had to connect after an application had started, Tools added, the tool definitions the server and the bridge share.

## 0.18.85
### is.codion.common.reactive
- BaseValue.DefaultLocked now synchronized.
- DefaultStateCombination.StateCombinationConsumer, oldValue assignment now inside synchronized block.
- ValueCollection.value() now notifies when the item it projects moves, instead of on every collection change. Adding to the end of a non-empty list used to notify every observer of value(), the projection being unchanged.
- ValueCollection.sort() now notifies when it changes the item order but leaves the collection equal, which is every sort of a ValueSet, item ordering not factoring into Set equality.
- Observer.when(), the conditional observer now subscribes to the observer it filters only while it has listeners of its own, attaching on the first and detaching on the last, instead of subscribing at creation and never letting go.
- ValueLink, link cycle detection and validator bridging now key on BaseValue rather than AbstractValue, which ValueList and ValueSet do not extend. Linking two collection values used to get neither: a cycle went undetected, and a value the far end rejected was written to the near end before the far end refused it, leaving the pair diverged.
- ValueLink.LinkedValidator now bridges through the public Value.validate() gate for a Value implemented outside the framework, whose validators it can not reach into. Linking one used to skip its validators entirely, so a value it rejected was written to the other end before it refused, leaving the pair diverged. Cycle detection still reaches only as far as the framework's own link bookkeeping, which Value.link() now says.
- ValueLink.LinkedValidator now guards against re-entrancy. Validating walks the connected link graph, and excluding the immediate partner unwinds a chain but not a value linked to two others sharing an origin, where a diamond used to recurse until the stack gave out.
- ValueLink.preventLinkCycle now carries a visited set, so a diamond in the link graph is walked once rather than once per path reaching it.
- ValueSet.set(Set) and ValueList.set(List) now take a snapshot like every other mutation. Value.set(C) is the more specific overload whenever the declared type is passed, so it landed on the raw path instead of ValueCollection.set(Collection): the caller's collection was stored as it stood, leaving the value's contents mutable from the outside and able to change behind its back, with no validation and no notification, and handing observers a snapshot that was not one.
### is.codion.common.utilities
- PropertyStore.enumValue(), the property value is now upper cased under Locale.ROOT before Enum.valueOf(), an enum constant being an identifier rather than something a person reads. A value written in lower case used to fail to parse on a Turkish machine, where i upper cases to İ, taking every enum valued configuration property with it.
- Operator, the description resource key is now derived under Locale.ROOT. IN, NOT_IN, BETWEEN_EXCLUSIVE and NOT_BETWEEN_EXCLUSIVE all contain an I, so on a Turkish machine they looked up a key that does not exist and lost their description.
- Configuration, the classpath prefix comparisons on a configuration file path are now made under Locale.ROOT.
- Text.COLLATOR_LANGUAGE renamed COLLATOR_LOCALE, codion.collator.language renamed codion.collator.locale, and the value is now an IETF BCP 47 language tag parsed with Locale.forLanguageTag() rather than a language handed to the Locale constructor.
- Text.collator() javadoc now says the locale is resolved when the class is loaded, and points at collator(Locale) for a collator in a locale of your choosing.
- Version.versionString() no longer lower cases the version string before looking for the metadata separator.
- PropertyStore.systemProperties(formatter) now public.
### is.codion.common.db
- AbstractDatabase.removeUrlPrefixOptionsAndParameters() now compares under Locale.ROOT. Both sides were lower cased, which looks symmetric but is not, the prefix being a lower case literal already - an upper case url used to stop matching on a Turkish machine, where THIN lower cases to thın, leaving the dbms unrecognised.
- AbstractDatabase, the connection pool is now keyed by a username normalised under Locale.ROOT rather than the default locale.
### is.codion.common.model
- PreferencesPath now identifies the operating system under Locale.ROOT, Windows used to go undetected on a Turkish machine, where Windows lower cases to wındows, landing preferences in the wrong directory.
- PreferencesPath, the preferences directory name is now derived under Locale.ROOT. Not a fix - "Codion" carries no upper case I, so it lower cases the same in every locale - but the idiom, so that a rename can not quietly make it one.
- FilterTableModel.TableColumns.comparator() now collates String columns according to Text.COLLATOR_LOCALE instead of comparing them by code point.
- DefaultConditionModel, the case folding behind accepts() is documented as deliberately locale sensitive.
- FilterModel.Refresher.delay() added along with FilterModel.REFRESH_DELAY, controlling how long an asynchronous refresh waits before it starts, zero by default. A refresh arriving during the wait replaces the one waiting, so a burst results in a single fetch once they stop, instead of one cancelled fetch each.
- FilterModel.Refresher.active() is now active while an asynchronous refresh waits out delay(), not only once it starts fetching.
- DefaultRefresher, a synchronous refresh now supersedes an asynchronous one in flight, cancelling a fetch under way or one waiting out delay(), instead of leaving it to fetch and deliver its result after the synchronous one has.
- FilterTableModel, FilterComboBoxModel and FilterListModel, Builder selection listener methods renamed from onItemSelected() to onSelectedItem(), onIndexSelected() to onSelectedIndex() etc.
### is.codion.common.rmi
- SerializationFilterDryRun, the classpath prefix comparison on the pattern file path is now made under Locale.ROOT.
### is.codion.framework.domain
- DefaultEntitySelectQuery, the guards rejecting a query fragment that repeats its own keyword now compare under Locale.ROOT. HAVING and WITH contain an I, so on a Turkish machine those two guards silently stopped firing and a malformed query was built instead of a clear error - the other four keywords contain none and were unaffected, which is the kind of partial failure that makes this hard to spot.
- AttributeDefinition.GROUPING_SEPARATOR and DECIMAL_SEPARATOR javadoc now says their defaults are resolved when the interface is loaded, so an application setting Locale.setDefault() must do so first.
### is.codion.framework.domain.db
- SchemaDomain now converts database identifiers under Locale.ROOT throughout. On a Turkish machine a table name containing an I came out misspelled in the entity type, views went undetected (VIEW lower cases to vıew) and audit columns went unmatched (INSERT_USER to ınsert_user), leaving them visible and writable in the generated domain.
### is.codion.framework.db.local
- DefaultEntityQueries now formats numbers under Locale.ROOT. The decimal separator was being set on a copy of the format's symbols, DecimalFormat.getDecimalFormatSymbols() returning one, and never applied - so the query string, which exists to be pasted into a database client, rendered a decimal comma on any machine whose locale uses one.
### is.codion.framework.server
- DefaultEntityServerConfiguration, the server name is now built with the database name upper cased under Locale.ROOT. The name is what the server binds under and the client looks up, so a server and client on different locales used to be unable to find each other where the database name contained an i.
- LocalConnectionHandler, the log identifier is now derived under Locale.ROOT.
- LocalConnectionHandler no longer times transactionOpen() and entities(), basically simple accessors.
### is.codion.framework.model
- EntityEditor.DetailEditors.remove() now unlinks the detail editor instead of merely dropping it.
- EntityEditor.EditorValue.persist() is now locked false for the master foreign key of a registered detail editor.
- EntityEditor.DetailEditors.add() now rejects a detail editor already registered with a master editor.
- AbstractEntityEditor.PreventPresentModification now throws IllegalArgumentException rather than IllegalStateException.
- AbstractEntityEditor.DetailForeignKeyValidator now delegates EntityValidator.warning(), which it overrode by omission, dropping a registered detail editor's warnings, and suppresses warnings while the detail is not present.
- AbstractEntityEditor.updateStates() now recomputes warnings after updating present() rather than before, so a detail editor's warnings no longer lag an edit by one.
- AbstractEntityEditor.DefaultEditorValue.propagate() now guards against re-entrancy, a cycle of propagators that never reaches a fixpoint used to recurse until the stack gave out.
- AbstractEntityEditor.Settings, the insert, update, delete and read-only guards now name the entity type they refused, a master's persist running them on every present detail editor too.
### is.codion.dbms.h2
- H2Database, the set of initialised databases is now keyed by a url normalised under Locale.ROOT.
### is.codion.plugin.jasperreports
- FileJRReport, the http prefix comparison on the report path is now made under Locale.ROOT.
### is.codion.swing.common.ui
- DefaultLoginDialogBuilder now identifies the operating system under Locale.ROOT, as PreferencesPath does.
- ImagePane, the http prefix comparison on the image path is now made under Locale.ROOT.
- DefaultFileSelectionDialogBuilder, the file extension comparison is now made under Locale.ROOT.
- ProgressWorkerDialogBuilder, HIDE_DELAY is now measured from when the dialog went up rather than from when it was asked for, so a dialog that appears is held the full delay instead of that less the SHOW_DELAY it spent waiting to appear. A task finishing before it appeared now disposes it right away rather than after the remainder.
- LoginDialogBuilder.validationProgressDelay() added along with VALIDATION_PROGRESS_BAR_DELAY configuration value.
### is.codion.swing.framework.ui
- EntityTableExportModel, the file name suffix comparison is now made under Locale.ROOT.
- EditorInspector, value warning columns added.
### is.codion.tools.monitor
- SessionUserMonitor, the user hash is now derived under Locale.ROOT.
### is.codion.tools.generator
- DomainSource now converts table and column names under Locale.ROOT. Those names become Java identifiers, class names and captions, so on a Turkish machine the generator emitted names containing ı and İ - wrong, and in some positions not valid Java.

## 0.18.84
### is.codion.common.reactive
- ValueCollection.removeAll() wildcard added to mirror addAll().
### is.codion.common.rmi
- ConnectionRequest.clientId() renamed connectionId(), Builder.clientId() accordingly, it identifies the connection, not the client establishing it. ConnectionRequest is now sealed.
- Server.disconnect(), ServerAdmin.disconnect() and AbstractServer.connection() parameters renamed connectionId.
- RemoteClient renamed RemoteSession, Authenticator.login() and logout() parameters renamed accordingly.
- RemoteSession.id() added, returning the id of the connection the session serves.
- ServerAdmin.clients() and AbstractServer.clients() renamed sessions(), AbstractServer.ClientConnection renamed SessionConnection, its client() accessor session().
### is.codion.common.db
- ClientInfo added, identifying the client a connection is being used on behalf of, along with Database.clientInfo(), stamping a connection with it where the database supports it. Implemented for Db2, Oracle and PostgreSQL, a no-op otherwise, the SQL Server driver not supporting it. Enabled with Database.CLIENT_INFO, codion.db.clientInfo, true by default.
- SessionContext added, a ServiceLoader based extension point for applying session state to the connection a client is about to use, and removing it again afterwards, for what Database.clientInfo() can not express - an audit context, a row level security variable. Applied by the server on every connection check out and removed on the way back, in reverse. A failure while applying fails the client's operation, a failure while removing discards the connection. SessionContext.clientType() specifies the client type a context applies to, shared contexts being applied before client type specific ones.
- ClientInfo.application() renamed clientType().
- ConnectionPoolWrapper.evict() added, discarding a connection instead of reusing it, for one the pool can not be trusted to have been left in a usable state, implemented for the Hikari and Tomcat pools. Does nothing by default.
### is.codion.common.model
- DefaultFilterModelItems, the included and filtered notifications of a selection preserving mutation - refresh, filter, sort, add and remove - are now delivered once the selection has been restored, a listener reading the selection while responding to one used to see it momentarily empty. A mutation now notifies once instead of once per internal step, a refresh no longer notifying twice, for the clear and the add.
- JsonPreferences now prunes the json output to get rid of empty nodes.
### is.codion.framework.db
- EntityConnection.clientId() renamed id(), it identifies the connection, not the client using it. Builder.clientId() removed, each connection is now assigned an id of its own when built, two connections built from a single builder no longer end up sharing one server connection.
- EntityConnection.clientType() added, previously protected on AbstractEntityConnection.
### is.codion.framework.db.local
- Domain.configure(Connection) bug fixed, is now called for every connection attached to a LocalEntityConnection, not just the one it was constructed with. A pooled server connection is attached anew on each invocation, so a domain registering a driver specific type used to have that registration only on the first connection, which went straight back to the pool. Implementations must be cheap and idempotent, see the javadoc.
### is.codion.framework.db.local
- DefaultLocalEntityConnection, the prepareStatement and populateForeignKeys method traces now record the exception, a failure in either used to leave no trace of itself. The populateForeignKeys trace entry is also made before the try rather than within it, so a failure to enter is no longer paired with an exit.
### is.codion.framework.db.rmi
- ServerEntityConnection.clientId() renamed id(), clientType() added, mirroring EntityConnection.
### is.codion.framework.servlet
- EntityService, clientId request header renamed connectionId.
### is.codion.framework.server
- The connection a client uses is now stamped with the client's identity, see Database.clientInfo(), so that a shared database user no longer hides which application user is doing the work. Applied when a connection is checked out, the next client to borrow it overwriting the stamp.
- EntityServerAdmin method parameters renamed connectionId.
- EntityServerAdmin.disconnectAllClients() and disconnectTimedOutClients() renamed disconnectAllSessions() and disconnectTimedOutSessions().
### is.codion.swing.common.ui
- ValidIndicator renamed ValidationIndicator and now covers both validation severities, enable() taking a warned state beside the valid one. BackgroundColorValidIndicator renamed BackgroundColorValidationIndicator accordingly, painting a warned value a lighter shade of the invalid one.
- ComponentValueBuilder.warned() added beside valid(), and validIndicator() renamed validationIndicator(). AbstractComponentBuilder.enable() takes the warned state, as do the composite component overrides of it.
### is.codion.plugin.flatlaf
- FlatLafValidIndicator renamed FlatLafValidationIndicator and now sets FlatClientProperties.OUTLINE_WARNING for a warned value, beside the OUTLINE_ERROR it already set for an invalid one.
### is.codion.tools.monitor
- ClientMonitor, ClientInstanceMonitor and ClientUserMonitor renamed SessionMonitor, SessionInstanceMonitor and SessionUserMonitor, along with their panels. ClientMonitor.RemoteClientColumns renamed RemoteSessionColumns, clientInstanceTableModel() renamed sessionTableModel(), ClientInstanceMonitor.client() renamed session(), ClientUserMonitor.clientMonitor() renamed sessionMonitor(), ServerMonitor.clientMonitor() renamed sessionUserMonitor().
### is.codion.framework.domain
- DefaultForeignKeyConditions.valueMap() bug fixed, no longer uses toMap(), due to nulls. Now rejects non-present keys.
- EntityValidator.warning() added, a soft constraint: a value the entity may carry but probably should not, implausible, out of the ordinary, worth a second look. Where validate() rejects, this reports and blocks nothing, insert and update proceed and valid() stays true.
- AbstractValueAttributeDefinitionBuilder no longer sets default numerical minimum and maximum values according to the datatype.
### is.codion.framework.model
- EntityEditor.EditorValue.message() renamed error() and now holds the validation message alone.
- EntityEditor.EditorValue.warned() and warning() added, the soft counterparts to valid() and error(). Refreshed whenever the entity is revalidated, and wholesale rather than per changed attribute, a warning frequently depending on more than the value carrying it.
### is.codion.swing.framework.ui
- EntityTablePanel bug fixed, the status message no longer loses the selected count, "(y selected)", on refresh. It recomputed while responding to an items notification delivered before the selection had been restored.
- EditorComponents now composes the component tooltip from the attribute description and EditorValue.error(), the html included, following the split of EditorValue.message().
- EditorInspector's Message column renamed Error, and EntityEditorInspector's "message" state key likewise, following the same split.
- EntityEditPanel.Config.warningIndicator() added along with WARNING_INDICATOR, specifying whether components indicate the soft validation severity, as validIndicator() does the hard one. On by default.

## 0.18.83
### is.codion
- Methods now return unmodifiable collections, where applicable.
- The codion-framework-db-core and codion-tools-loadtest-core modules renamed codion-framework-db and codion-tools-loadtest, the module names accordingly is.codion.framework.db and is.codion.tools.loadtest.
### is.codion.common.db
- DatabaseFactory.driverCompatible() renamed supports(), driverClassName() removed.
### is.codion.common.model
- JsonPreferencesStore, the file lock was released as soon as it was acquired, the channel being closed on the success path, so the locking was never in effect.
- JsonPreferencesStore.reload() and loadData() no longer throw NoSuchFileException when the file is deleted concurrently, the existence check preceding the read was racy.
- JsonPreferencesStore.delete() no longer deletes the lock file, unlinking it breaks mutual exclusion for anyone holding a lock on it, and now deletes while holding the exclusive lock.
- JsonPreferencesStore now serializes this JVM's own access to the file with a lock of its own, so that the file lock only ever arbitrates between JVMs.
- FilterModel.Items.set() no longer notifies IncludedItems.added(). It replaces the items rather than adding to them, so the new contents are reported by changed() alone.
### is.codion.swing.common.ui
- FilterTable.columnModel() renamed columns().
- FilterTableColumnModel.columns() renamed all(), column(identifier) renamed get(identifier), columnAt(columnIndex) and indexOf(identifier) added, the latter two type safe counterparts to the inherited getColumn(int) and getColumnIndex(Object).
- FilterTableColumnModel.identifier(modelColumnIndex) removed.
- FilterTableColumnModel.ColumnSelection.identifiers() now reports the identifiers of the selected columns once columns have been hidden or moved.
- FilterTableColumn.setFixedWidth() renamed fixedWidth().
- InputPanelBuilder, the label is now specified in one place, whichever of the label() overloads is used.
- InputPanelBuilder no longer makes the panel the target of JLabel.setLabelFor().
- AbstractComponentBuilder.label(JLabel) is no longer final, being the single point the label(String) and label(Consumer) overloads funnel through, so that a builder whose component contains its own label can capture all three.
- FilterTable.Builder.scrollToAddedItem() default changed from false to true. It now applies only to items genuinely added, a refresh no longer scrolling the table back to the top.
- FilterTable.ControlKeys.REQUEST_SEARCH_FIELD_FOCUS and createRequestSearchFieldControl() added.
- FilterTable.ControlKeys.REQUEST_SEARCH_FIELD_FOCUS renamed FOCUS_SEARCH_FIELD.
### is.codion.framework.domain
- ColumnTemplate now applies to a Column, returning a ColumnDefinition.Builder, so a template can define a subquery or primary key column just as well as a regular one.
- Column.as(ColumnTemplate) added, replacing ColumnDefiner.column(ColumnTemplate).
- ColumnTemplate.and() removed, templates now compose by applying the one being extended.
### is.codion.framework.db.core
- AbstractEntityConnection now handles local domain model resolution.
### is.codion.framework.db.http
- HttpEntityConnection.SOCKET_TIMEOUT default changed from 2000 to 0, meaning no timeout, as the RMI transport imposes none either.
- HttpEntityConnection.CONNECT_TIMEOUT default changed from 2000 to 10000.
### is.codion.framework.model
- AbstractEntityTableModel.updated() now private.
### is.codion.swing.framework.ui
- EntityPanel, EntityTablePanel, model validation improved.
- EntityPanel.editModel() and tableModel() removed.
- EntityEditPanel.editModel() renamed model().
- EntityTablePanel.tableModel() renamed model().
- EntityApplicationPanel.applicationModel() renamed model().
- EntityTablePanel.setupKeyboardActions() now enables search field focus requests.
- EntityPanel.setupKeyboardActions() now enables search field focus requests on the editControlPanel only.
- EntityTablePanel.REQUEST_TABLE_FOCUS renamed FOCUS_TABLE.
- EntityPanel.REQUEST_EDIT_PANEL_FOCUS renamed FOCUS_EDIT_PANEL.

## 0.18.82
### is.codion
- Minimum JDK changed from 17 to 21.
### is.codion.common.utilities
- Dispatcher moved from is.codion.common.model.worker, it describes a dispatch context rather than anything model or UI related.
- Dispatcher.userInterfaceThread() renamed bound(), it reports whether a dispatch context is bound to the caller.
### is.codion.common.model
- FilterComboBoxModel.Builder.refresher() removed, unused since the Dispatcher based refresher was introduced.
- FilterListModel.Builder.refresher() removed, the Swing list model no longer overrides the refresher.
- FilterTableModel.Builder.refresher() removed, DefaultRefresher is now the only Refresher implementation, async wherever a Dispatcher is available.
- FilterModel.Items.Builder.RefresherStep removed, Items.builder() now starts with selection(), the refresher is built by the items instance itself.
- FilterModel.Items.Builder.items() and onRefreshException() added, replacing the refresher factory.
- FilterModel.Refresher.Builder.async() removed, use Refresher.async() or the FilterModel.ASYNC configuration value.
### is.codion.swing.common.model
- DefaultSwingFilterTableModel and DefaultSwingFilterListModel, the redundant refresher overrides removed, the common model's Dispatcher based refresher is used directly.
- SwingFilterTableModel.Builder.async() and SwingFilterListModel.Builder.async() removed, use FilterModel.ASYNC or Refresher.async().
- SwingFilterTableModel.Builder.items() parameter wildcard type removed.
- is.codion.swing.common.model.worker package renamed dispatch.
### is.codion.framework.db.core
- AbstractEntityConnectionProvider, the connection validity check is no longer performed while holding the provider lock, since it blocks for the duration of any operation in progress on the connection.
- AbstractEntityConnectionProvider.entities() no longer acquires the provider lock once the connection has been established.
- EntityConnectionProvider.connectionValid() and connected() removed, unused.
- EntityConnectionProvider.VALIDITY_CHECK_INTERVAL added, specifying the minimum time between connection validity checks, 1000 ms by default.
- EntityConnectionProvider.Builder.onClose() removed, unused.
- EntityConnection.builder() and EntityConnection.Builder added, building a self-managing connection based on the configured connection type, the entry point EntityConnectionProvider.builder() has been.
- AbstractEntityConnectionProvider.connection() now returns the same instance for the lifetime of the provider, a facade which validates and re-establishes the underlying connection as needed, so it can be held on to instead of being fetched again for each operation. Note that connection() no longer performs the validity check, the operations do, so it no longer blocks for the duration of an operation in progress.
- EntityConnectionProvider and AbstractEntityConnectionProvider removed, replaced by AbstractEntityConnection, a self-managing EntityConnection which connects on demand, validates before each operation and re-establishes the underlying connection when it has gone bad. Clients now hold an EntityConnection where they held a provider.
- EntityConnection.Builder is now the service, providing the connection type based builder lookup EntityConnectionProvider.Builder used to.
- EntityConnection.CONNECTION_TYPE_LOCAL, CONNECTION_TYPE_REMOTE, CONNECTION_TYPE_HTTP, CLIENT_CONNECTION_TYPE, DESCRIPTION and VALIDITY_CHECK_INTERVAL moved from EntityConnectionProvider. Note that the DESCRIPTION property name changed accordingly, from is.codion.framework.db.EntityConnectionProvider.description to is.codion.framework.db.EntityConnection.description.
- EntityConnection.clientId(), description() and clientVersion() added, the connection's identity as the server sees it.
- AbstractEntityConnection now maintains the transaction state itself, instead of asking the underlying connection, which, once it has gone bad, can no longer answer: a connection with an open transaction is never validated nor replaced, so an operation on one which has gone bad fails loudly instead of continuing on a fresh connection outside the transaction, transactionOpen() no longer costs a round trip, and a failed rollback discards the underlying connection - the disconnect rolls the transaction back - instead of leaving the client stuck on a connection in a transaction it can neither continue nor end.
- AbstractEntityConnection, an underlying connection failing between being established and fetching the entities is now closed instead of being left dangling, on the server until it timed out in case of the remote connections.
- AbstractEntityConnection.close() is now terminal, subsequent operations throw IllegalStateException instead of re-establishing the connection, which the provider used to: it is a connection going bad that is healed, an explicit close is honored. A background task straggling past an application exit now fails loudly instead of silently leaving a fresh connection behind, and holding on to one via try-with-resources means what it says.
- AbstractEntityConnection, the close(EntityConnection) hook is now also called, best effort, when a bad connection is being replaced or discarded, as its javadoc claimed, so transports get to release related resources on every disposal path.
- AbstractEntityConnection.established() added, the underlying connection should one exist, for subclasses needing to configure the current one without establishing a connection to do so.
### is.codion.framework.db.local
- LocalEntityConnection.builder() added, replacing LocalEntityConnectionProvider, which has been removed along with its TRACING configuration value, now on LocalEntityConnection.
- LocalEntityConnection, the optimisticLocking, limitReferenceDepth and iteratorBufferSize settings are now re-applied when a self-managing connection re-establishes the underlying one, as queryTimeout already was.
- LocalEntityConnection, toggling tracing no longer establishes a connection when none exists, the tracer is installed on the next one.
- DefaultLocalEntityConnection no longer creates a UUID when instantiated.
- LocalEntityConnection.setConnection() and getConnection() moved to ConnectionHolder, as attach() and detach(): the server facing side of a local connection, the underlying JDBC connection being attached and detached by its owner, the server's pool handler for example. Implemented by the connections localEntityConnection() returns, reached by casting, like MethodTracer.Traceable. A self-managing connection no longer offers the protocol, a swap used to silently evaporate on the next re-establishment.
### is.codion.framework.db.rmi
- RemoteEntityConnection is now the client side RMI based EntityConnection, with RemoteEntityConnection.builder() replacing RemoteEntityConnectionProvider, which has been removed.
- RemoteEntityConnection now disconnects from the server, best effort, when a bad connection is being replaced or discarded, instead of leaving the session to time out server side.
- RemoteEntityConnection renamed ServerEntityConnection, along with RemoteEntityResultIterator, renamed ServerEntityResultIterator. These are the wire contracts, the connection and iterator running on the server as exported to clients, which is what the Server prefix now indicates. Note that ServerEntityConnection still can not extend EntityConnection, RMI requiring every method on a Remote interface to declare RemoteException, which is also why it can not host the client side builder. REMOTE_CLIENT_DOMAIN_TYPE moved to ServerEntityConnection along with it.
### is.codion.framework.db.http
- HttpEntityConnection.builder() now builds a self-managing connection, replacing HttpEntityConnectionProvider, which has been removed.
### is.codion.framework.server
- AbstractRemoteEntityConnection and DefaultRemoteEntityConnection renamed AbstractServerEntityConnection and DefaultServerEntityConnection, following ServerEntityConnection.
### is.codion.framework.model
- EntityEditor.EditorTasks now resolves its connection on first use instead of when the tasks are created, since they are typically created on the UI thread and performed on a background thread. Selecting a record while a refresh was in progress blocked the UI thread on a connection the tasks often never used.
- EntityEditor.EditorEntity.set() and replace() are now fully synchronous when no detail editors are registered.
- AbstractEntityEditor, the detail editor insert, update and delete tasks no longer resolve the connection when they are built, which happens on the calling thread, typically the UI thread.
- EntityComboBoxModel.Builder.ConnectionProviderStep renamed ConnectionStep, along with the ones on EntitySearchModel.Builder and EntityConditionModel.Builder, these steps accepting a connection since the provider was removed.
### is.codion.framework.domain.test
- DomainTest now closes the connection via the connection provider, closing it directly left the provider handing out a connection it believed to be alive.
- DomainTest now holds an EntityConnection instead of an EntityConnectionProvider.
- DomainTest.test() no longer closes the connection, closing being terminal, so it can be called any number of times per instance. The connection is instead closed after each test method, DomainTest.close() being @AfterEach annotated, and DomainTest is now AutoCloseable, for programmatic use.
### is.codion.swing.framework.model
- SwingEntityComboBoxModel.Builder.ConnectionProviderStep renamed ConnectionStep, following EntityComboBoxModel.
### is.codion.swing.framework.ui
- EntityApplication, the connection is now established in the startup progress worker instead of on the EDT, which connections becoming eagerly established had moved it to, for applications configuring a user or a connection function instead of using the login dialog. User prompts still happen on the EDT, an unreachable database or server is now reported through the startup worker's exception handling instead of freezing the EDT for the duration of the connect timeout.
### is.codion.plugin.flatlaf.themes
- FlatLookAndFeelThemes.get() added.
### is.codion.plugin.flatlaf.intellij.themes
- FlatLookAndFeelIntelliJThemes.get() added.

## 0.18.81
### is.codion.common.rmi
- RemoteClient.connectionRequest() renamed request().
- AbstractServer.ClientConnection.remoteClient() renamed client().
- RemoteClient no longer extends ConnectionRequest.
- RemoteClient fields and parameters renamed client.
- ConnectionRequest.Builder.UserStep and ClientTypeStep added.
- Server.Locator.locateServer() renamed locate().
- Server.Locator.Builder.locate() added, replacing Locator.locate() and Builder.build().
### is.codion.common.model
- ProgressWorker.WorkerTask added.
- JsonPreferences refactored from JsonPreferencesStore.
- ConditionModel.AUTO_ENABLE configuration value added.
- JsonPreferences json.org usage made android compatible.
### is.codion.swing.common.ui
- LookAndFeelEnabler.installed() added, installed look and feels determined once at provider creation.
- DefaultLookAndFeelSelectionDialogBuilder.auxiliaryLookAndFeelsAvailable() bug fixed, now based on LookAndFeelEnabler.installed().
- LookAndFeelEnabler.dark() added, related refactoring.
- InstalledLookAndFeelProvider renamed PlatformLookAndFeels, related renaming.
- LookAndFeelEnabler.uiDefaults() renamed defaults().
### is.codion.framework.domain
- Attribute.DataType.validateType() renamed validate().
- Attribute caption specified via builder now takes precedence over resource bundle caption.
- Entity caption specified via builder now takes precedence over resource bundle caption.
- ForeignKeyDefinition.referenceDepth() now returns OptionalInt.
- EntityFormatter now an interface extending Function<Entity, String>, Builder returns EntityFormatter.
### is.codion.framework.db.core
- EntityConnectionProvider.Builder.domain(Domain) added.
### is.codion.framework.db.local
- DefaultLocalEntityConnection referenceDepth handling improved.
- DefaultLocalEntityConnection.queryReferencedEntities() now propagates foreignKeyReferenceDepths.
### is.codion.framework.json.db
- SelectSerializer bug fixed, -1 is a legal referenceDepth value.
### is.codion.framework.model
- EntityApplicationModel, EntityModel, EntityEditModel and EntityTableModel, store(Preferences) and restore(Preferences) added.
- AbstractEntityTableModel now stores sorting state in preferences.
- Preferences duplicate key warnings added.
- EntityTableModelPreferences.createConditionPreferences() made more resilient.
- EntityTableModelPreferences.restoreSortPreferences() no longer clears if nothing is being restored.
- EntityTableModelPreferences json.org usage made android compatible.
### is.codion.swing.framework.ui
- EntityApplicationPanel, deprecated legacy preferences removed.
- EntityTablePanel, deprecated legacy preferences removed.
- EntityApplication.Builder.preferences() added, related refactoring.
- EntityPanel.preferencesKey() now delegates to model.
- EntityPanel preferences structure updated.
- PreferencesMigrator added.
- Preferences ownership moved to application.
- EntityDependenciesPanel preferences updated.
- EntityApplicationPanel.exit(), error during window disposal no longer prevents further disposals, logged.
### is.codion.tools.swing.mcp
- SwingMcpServer now Swing EDT compliant.
- SwingMcpServer now attaches the narrator window.
### is.codion.tools.swing.robot
- Controller, DefaultAutomation and Narrator now Swing EDT compliant.
- Narrator, window parameter added to factory method.
### is.codion.plugin.flatlaf.themes
- FlatLookAndFeelProvider renamed FlatLookAndFeelThemes.
- FlatLaf themes no longer service based, opt-in via FlatLookAndFeelThemes.add() or addAll().
### is.codion.plugin.flatlaf.intellij.themes
- IntelliJThemeProvider renamed FlatLookAndFeelIntelliJThemes.
- IntelliJ FlatLaf themes no longer service based, opt-in via FlatLookAndFeelIntelliJThemes.add() or addAll().
### is.codion.tools.generator.domain
- Generated entity definition methods are no longer static, so a domain requiring configuration needs no refactoring.
### is.codion.tools.generator.cli
- Domain generator cli utility added.

## 0.18.80
### is.codion.common.reactive
- State.Group.remove(State) added, allowing a state to leave a group; DefaultStateGroup now removes the associated listener so a removed state no longer participates or is retained.
- DefaultStateGroup.disableOthers() now snapshots the member list before traversing it. Deactivating a member notifies its listeners synchronously, one of which may leave the group, a panel made undisplayable doing exactly that, corrupting the traversal.
### is.codion.common.rmi
- ServerConfiguration.builder() no longer takes port parameters, the server and registry ports are now builder methods defaulting to SERVER_PORT and REGISTRY_PORT respectively.
- ServerConfiguration.Builder.build() now rejects a negative server port with a clear message instead of deferring to an obscure RMI error, catching a missing SERVER_PORT configuration early.
- Clients.SERVER_HOSTNAME configuration key renamed from codion.server.hostname to codion.client.hostname, it is a client-side setting and now sits under codion.client.* consistent with codion.client.http.hostname.
- ServerAdmin.getConnectionLimit()/setConnectionLimit() renamed to connectionLimit()/connectionLimit(int), de-beanified to the house name()/name(value) style. AbstractServer follows suit, along with getMaintenanceInterval()/setMaintenanceInterval(); the protected getAdmin()/setAdmin() are left as-is to avoid clashing with the admin(User) authentication method.
- AbstractServer.disconnect() now removes and closes the client connection while holding the connections monitor, a client reconnecting while maintenance disconnects it can no longer be handed a just-closed connection.
- AbstractServer.shutdown() now flips the shuttingDown flag atomically and snapshots the connections under the monitor, and connect() re-checks the flag within the monitor, so a connection created during shutdown can no longer escape the disconnect sweep.
- AbstractServer.startAuxiliaryServers() now shuts down the single-thread executor used to name the starting thread, it previously abandoned one idle thread per auxiliary server.
- SerializationFilterFactory, a blank line in a serialization pattern file no longer joins into an empty pattern element, which ObjectInputFilter rejects, bricking server startup. Lines are now trimmed and blank lines skipped.
- AbstractServer.unexportSilently() now logs an already unexported object at debug rather than error.
- ServerConfiguration.rmi(boolean) added, default true; when false the server does no RMI wiring at all. AbstractServer no longer extends UnicastRemoteObject, it exports itself explicitly and only when RMI is enabled or the admin interface is (adminPort > 0, which the EntityServerMonitor reaches through the registry-bound server). A pure-HTTP server, rmi(false) with no admin, exports nothing, creates no registry and refuses a remote connect() while still serving its auxiliary (HTTP) servers in process, removing the RMI attack surface a HTTP/JSON-only deployment never used. build() now requires a server port only when the server is exported (RMI or admin), not unconditionally.
### is.codion.common.db
- ConnectionPoolWrapper get/set/is accessors (cleanupInterval, idleTimeout, minimumPoolSize, maximumPoolSize, maximumCheckOutTime, collectSnapshotStatistics, collectCheckOutTimes) de-beanified to the house name()/name(value) style, consistent with the interface's own user()/statistics() methods. The JMX metric MXBeans retain bean naming, as required by the JMX attribute contract.
- ReferentialIntegrityException(String, Operation), UniqueConstraintException(String) and QueryTimeoutException(String) added, for a client reconstructing these from a message, having no SQLException to hand.
- ReportType no longer specifies the type of the loaded report object, which was never bound to anything but Object or a wildcard at any use site, being an implementation detail of the Report the type is registered with. It required every domain naming a report to depend on the reporting engine, JasperReports demanding java.desktop of an Android or headless client which need never deserialize a JasperPrint.
### is.codion.common.model
- DefaultFilterModelItems, the selection is now preserved by item across item insertion and removal. IncludedItems.add(int, ..), IncludedItems.remove(int), IncludedItems.remove(int, int) and Items.remove(item/items/predicate) shift the indexes of the items at and after the mutation point, but left the selected indexes untouched, so the selection ended up pointing at the wrong items. Preserving by item is idempotent with respect to a view which shifts the indexes on its own, such as a JTable, so no selection is adjusted twice.
- DefaultMultiSelection, the index(), indexes(), item() and items() facades now notify only when their own value actually changes, honoring the Notify.CHANGED contract and matching DefaultListSelection. Ending an adjustment via adjusting(false) previously notified all four unconditionally, bypassing the no-op guard in applyTarget().
- MultiSelection.adjusting() added, a getter for the existing setter, so code which may run inside a group of its caller's making can save and restore the state rather than terminate the group.
- DefaultFilterModelItems saves and restores the adjusting state around its own grouping, an items mutation performed inside a caller's group no longer ends it early.
- FilterModel.IncludedItems.get() and FilteredItems.get() now return a stable snapshot rather than an unmodifiable live view over the model's backing list. The view reflected an in-place mutation, set() clearing and repopulating the list, and a caller iterating it while another thread refreshed, an Android or web client doing exactly that, raced the mutation. The top-level Items.get() already copied; the two are now consistent. The Swing table reads rows by index, get(int)/size(), so the copy adds nothing to its hot path.
- DefaultFilterComboBoxModel, its own IncludedItems.get() and FilteredItems.get() likewise return a stable snapshot now, and the defensive copies their notifyChanges() published, workarounds for the live view, are removed.
### is.codion.framework.i18n
- FrameworkMessages.save() removed, some minor mnemonic improvements.
### is.codion.framework.domain
- DerivedValue.from() javadoc now states that a derived value provider must be total, every cached derived value being computed when an entity is made immutable, not only the ones a caller reads.
- Domain.report(ReportType) now returns Report<?, P, R> and Domain.reports() a Map<ReportType<?, ?>, Report<?, ?, ?>>, following ReportType.
- Domain.domains() now returns one Domain per DomainType, resolving multiple implementations of one type to the most derived, the unique class every other implementation class is assignable from, a variant extending the base such as one adding engine backed reports. It replaces the previous first-service-loaded-wins, which was classpath-order dependent and forced the two registrations of such a pair off shared classpaths. Identical implementations, a jar present twice, resolve to either instance. Unrelated implementations of one type, or two independent extensions of a common base, are ambiguity the framework can not resolve and throw IllegalStateException naming the type, the candidate classes and the remedy. The result is deterministic regardless of ServiceLoader iteration order.
- DefaultColumnDefinition now caches GetValue and SetParameter instances from Database.getter() and setter().
### is.codion.framework.server
- EntityServerConfiguration.builder() no longer takes port parameters, consistent with ServerConfiguration.builder().
- EntityServerAdmin get/set/is accessors (maintenanceInterval, idleConnectionTimeout, logLevel, traceToFile, tracingEnabled, and the per-pool collect/cleanup/timeout/size methods) de-beanified to the house name()/name(value) style. The underlying LoggerProxy and per-connection tracing methods retain their names.
- AbstractRemoteEntityConnection, a failed remote iterator export no longer strands the open-iterator count, which pinned the pooled connection for the life of the session; the local iterator is closed and the count decremented before the exception propagates.
- AbstractRemoteEntityConnection, the remote iterator's hasNext()/next()/close() now serialize on the connection proxy like every other remote call, no longer allowing two server threads onto the same JDBC connection concurrently.
- EntityServer, connecting with a domain type the server does not host now reports the domain and the hosted domains, instead of surfacing as "LoginException: null".
- EntityServer.disconnectClients() now uses the connections from its own snapshot rather than re-looking each one up through the throwing accessor, which aborted the sweep when a client disconnected concurrently.
- EntityServer, a classpath domain model overriding a service loaded one is now logged.
- AbstractRemoteEntityConnection, a remote iterator's close() now decrements the open iterator count before unexporting the iterator, which throws when it has already been unexported, previously stranding the count.
- AbstractRemoteEntityConnection no longer extends UnicastRemoteObject, it exports each connection explicitly and only when RMI is enabled, so an HTTP-only server, ServerConfiguration.rmi(false), exports no per-connection remote object either, only the in-process reference the HTTP servlet already calls. EntityServer binds into the registry and exports connections only when RMI or the admin interface is enabled.
### is.codion.framework.db.core
- EntityConnection.cacheQueries(boolean) and the cacheQueries() getter replaced with a scoped, AutoCloseable EntityConnection.QueryCache returned by cacheQueries(). The cache can no longer be left enabled, try-with-resources closes it on the exception path, and scopes do not nest, a second cacheQueries() while one is active throws IllegalStateException.
- A cached select result is now an unmodifiable list of immutable entities, so a shared cached instance can no longer be modified by one caller and observed modified by the next. Selects for update continue to bypass the cache and return mutable entities.
### is.codion.framework.db.local
- LocalEntityConnection.TRACES configuration key renamed from codion.db.traces to codion.db.tracing.retained, nested under codion.db.tracing to read as a pair and no longer a one-letter typo away from it.
- DefaultLocalEntityConnection query caching moved behind the scoped QueryCache handle, the cache is cleared and disabled when the handle is closed.
### is.codion.framework.db.rmi
- RemoteEntityConnection.cacheQueries(boolean)/cacheQueries() removed from the wire protocol; query caching is now performed client-side in the connection proxy, so a cache hit no longer costs a network round-trip and serialization.
- RemoteEntityConnectionProvider now reconnects to an unreachable-but-cached server by registry name, letting connect() decide; server discovery filters out servers with no connections available, which hid the very server still holding the client's session (existing sessions being exempt from the connection limit).
- RemoteEntityResultIteratorWrapper now chains the RemoteException as the cause of the DatabaseException it throws, instead of discarding it.
- RemoteEntityConnection client-side query cache now also serves selectSingle(Condition)/selectSingle(Select) and select(Key), sharing cache entries with the equivalent select(), consistent with the local and http tiers where these all route through select(Select).
- DefaultRemoteEntityConnectionProvider.RemoteEntityConnectionHandler.invoke() refactored.
### is.codion.framework.json.domain
- EntityObjectMapper.returnType(FunctionType) added, registering the type a function's return value is serialized as and deserialized from over a json connection. A function called over one requires a registered return type, its FunctionType return type parameter being erased at runtime, and fails with a message naming the function and the registration.
- EntityObjectMapper.ParameterType renamed JsonType, being what returnType() returns as well, and its get() now returns a JavaType rather than a Class. set(TypeReference) previously stored the reference's raw type, so a parameter registered as new TypeReference<List<Dto>>() {} was deserialized as a raw List, leaving the caller holding a List<LinkedHashMap>.
- EntityObjectMapper.returnType(ReportType) added, registering the type a report result is serialized as and deserialized from over a JSON connection, symmetric with returnType(FunctionType) and parameter(ReportType).
- EntityObjectMapperFactory now logs a warning if no factory is registered for a given domain.
### is.codion.framework.json.db
- ErrorEnvelope and ErrorKind added, the wire form of a server side exception on the json error channel. The kind is a closed enum determining the http status, the server log severity and the exception the client reconstructs; nothing on the wire names a class.
- ErrorKind.REPORT added, a report failure crossing the json error channel as its own kind rather than as a generic INTERNAL error, which would replace the message. The plugin strips the message of any engine type before it is thrown, so it is safe to send, and the client reconstructs it as a ReportException, which lives in common-db.
- ErrorEnvelope, its mapper now (de)serializes through the public creator and getters alone, never the private fields, so it no longer fails on the module path where Jackson can not setAccessible() on a field of a package this module does not open to it. The whole error channel would break with an InaccessibleObjectException on the first error otherwise.
### is.codion.framework.db.http
- HTTP query caching moved client-side, a cache hit no longer costs a round-trip. The setQueryCacheEnabled/isQueryCacheEnabled requests are removed.
- HttpEntityConnection message bundle key many_records_found renamed multiple_records_found, matching the LocalEntityConnection sibling and the MultipleEntitiesFoundException it populates. The English message is aligned with it as well.
- A json connection no longer deserializes the error response, which was a readObject() on the most travelled failure path of the tier, one an attacker able to inject a single response could reach. The typed ErrorEnvelope is parsed and the exception reconstructed from its kind. The serial connection, being a java serialization channel by definition, is unchanged.
- Neither a stack trace nor a cause chain crosses the wire in json mode; a server originated exception carries the stack trace of the client throw site. An unmatched server exception carries a generic message and a correlation id identifying the server log entry.
- HttpEntityConnection.close(), startTransaction(), commitTransaction() and rollbackTransaction() no longer deserialize the response, which carries no payload.
- A json connection now sends and receives a function's return value as json, rather than receiving a serialized object.
- A json connection now sends and receives a report's result as json, rather than receiving a serialized object, symmetric with a function. A report filled over one requires a registered return type, EntityObjectMapper.returnType(reportType), resolved before the request, so a report exported to bytes reaches the client base64 encoded in json rather than as a serialized object. With an injected domain a json connection now performs no java deserialization; the entities route, the last replying with a serialized object, is the one a client avoids by injecting its domain.
- A json connection decoding an error envelope no longer throws from the decode. A referential integrity Operation this client does not know, or a modified column naming an attribute absent from its domain, degrade to the generic exception rather than raising a client side exception in place of the server's.
- A json connection reconstructs a report failure as a ReportException, via ErrorKind.REPORT, rather than the generic DatabaseException the unmatched path yielded, so the message a serial client receives now reaches a json client as well.
### is.codion.framework.servlet
- EntityService, the isQueryCacheEnabled and setQueryCacheEnabled routes (serial and json) removed, query caching is a client-side concern.
- EntityService, enabling SECURE no longer leaves a cleartext connector listening on PORT alongside the secure one, which served the whole api, basic authentication credentials included, in the clear. The javalin ssl plugin adds an insecure connector by default; it is now disabled.
- EntityService, a malformed clientId or Authorization header now returns 401, as a missing one already did, rather than 500. The status of an error response is now that of its ErrorKind, categorizing by whose fault the request was, and its severity decides the log level. An optimistic locking conflict is a 409 logged at DEBUG, an unmatched exception a 500 logged at ERROR.
- EntityService responds to an error on a json route with an ErrorEnvelope rather than a serialized exception, and on a serial route with a serialized exception, as before. The message of an unmatched exception is replaced with a generic one, only its correlation id crossing the wire.
- EntityService, the close and transaction routes are served by a single handler in both modes, they carry no payload in either direction. The entities route remains the one route replying with a serialized object in json mode, which a client avoids by injecting its domain.
- EntityService.information() no longer reports the insecure port when only the secure port is listening.
- EntityService.remoteHost() javadoc now documents that X-Forwarded-For is a client controlled header, honored for display and logging only, never for authorization.
- EntityService.SECURE_PORT javadoc corrected, it described the insecure port.
- EntityService, the json function route responds with application/json rather than an octet stream, writing the return value as the registered return type.
- EntityService responds to a report on a json route with the report result as json, resolving its registered return type before filling, rather than a serialized object. The report route joins the function route in carrying no serialized object in json mode, leaving the entities route the only one that does.
- EntityService now classifies a ReportException as ErrorKind.REPORT rather than INTERNAL, passing its message through verbatim, the plugin having already stripped any engine type from it. A report failure over a json route now carries the same message it carries over a serial one, rather than a generic internal-error message.
### is.codion.framework.model
- EntitySearchModel.Selection.single() added, an ObservableState indicating whether exactly one entity is selected.
- AbstractEntityApplicationModel, the custom-Preferences constructor javadoc now notes that startup preferences (frame size, look and feel, default username) are read from the default root before the model exists.
- EntityConditionModel.Modified no longer throws when snapshotting the condition state, which it does on every condition change event. An enabled condition with a missing operand (reachable with autoEnable off) is reported as modified rather than throwing out of the listener chain; the query time evaluation remains the failure.
- EntityConditionModel, an equality search on a LocalTime column at the last second/minute/hour of the day no longer builds an interval wrapping around midnight, which matched nothing; plain equality is used instead.
- EntityConditionModel.get(ForeignKey) now reports a condition model that is not a ForeignKeyConditionModel rather than throwing ClassCastException.
- AbstractEntityTableModel.onInsert() no longer clears the selection, which defaulted the editor via the selection sync, overriding the UI's clear-after-insert configuration. The selection is now preserved by the items model, and since the selection no longer notifies when it has not changed, the editor is left holding the inserted entity.
- AbstractEntityTableModel, the edit/query model entity type mismatch message now names the edit model's entity type rather than its Entities instance, and updated(ForeignKey, Map) now documents that the rows are neither re-sorted nor re-filtered.
- EntitySearchModel, an update is now reconciled into the selection with a single set(), a remove followed by an add left the selection transiently missing the updated entities, which cascaded through the condition operands bound to it.
- EntitySearchModel, the search string is now trimmed before spaces are replaced with wildcards, the trim previously had no effect with spaceAsWildcard enabled.
- EntityQueryModel and EntitySearchModel, exception message typos corrected.
- AbstractEntityEditor, the column combo box models no longer register strong listeners on the static PersistenceEvents registry, which pinned each one for the lifetime of the application, refreshing from the database on every persist event. Weak listeners are used, held by the ComboBoxModels instance, matching the editor's own foreign key listeners.
- EntityEditor.EditorValue.propagate(Attribute, Function), the propagators are no longer applied to an unchanged value, two attributes propagating to each other, or an attribute propagating to itself, previously recursed until StackOverflowError.
- EntityEditor.EditorValue.set(Entity, Object) now applies the propagated attributes' own propagators, consistent with set(Object); an attribute is propagated to once, so a cycle terminates.
- AbstractEntityEditor, a foreign key value is now replaced in place when the referenced entity is updated or deleted elsewhere. It was cleared and set, which wrote a null through the notification graph, and threw IllegalStateException when the foreign key was not editable.
- EditorLink.Builder.build() no longer claims the detail editor's present() predicate, DetailEditors.add(EditorLink) does. A link which was built but never added left the predicate permanently locked.
- EntityEditor.Modified.attributes() javadoc now states that only attributes with an associated EditorValue are reported, and that the set may be empty while the modified state is true.
- ForeignKeyModelLink.Builder.build() now returns the ForeignKeyModelLink rather than the plain ModelLink it wraps, the sealed type was previously unobtainable and EntityModel.DetailModels.get() reported every link as a ModelLink.
- EntityModel.DetailModels.add(ModelLink) now validates the foreign key of a ForeignKeyModelLink, which build() unwrapping had rendered unreachable; a foreign key not based on the detail entity type or not referencing the master entity type is rejected on add() rather than at first selection. The uniqueness requirement remains on the implicit add(EntityModel) path, where it belongs, a detail model referencing its master via multiple foreign keys being exactly what add(EntityModel, ForeignKey) is for.
- ModelLink.Builder.build() no longer configures the linked model, DetailModels.add(ModelLink) does. A link which was built but never added left conditionRequired() set and the foreign key condition persisted.
- ForeignKeyModelLink, setConditionOnInsert now searches by all inserted entities of the referenced type rather than the first one.
- EntityExport.Builder.export() now throws IllegalStateException when no attributes are included, rather than silently producing no output.
- EntityExport no longer re-selects a referenced entity the exported entity already carries, an export of entities loaded with the default reference depth no longer issues a select per distinct foreign key value. The referenced entity is used only if it contains every attribute the export requires.
- EntityExport.ExportAttributes.Builder.order(List), attributes left out of the order are now sorted by caption, as they are without an order, rather than falling back to definition order.
- EntityExport.ExportAttributes.Builder.include(Collection) now copies the given collection, which was previously validated at include() and read at build().
- EntityExport, an EntityNotFoundException thrown for a missing referenced entity now chains the original as its cause.
- AbstractEntityTableModel.onSelectionChanged() javadoc now states that the editor keeps its entity across a refresh, the selection notifying only when it actually changes and a refreshed row being the same row. A refresh must not clobber an edit in progress; optimistic locking catches a write based on a stale instance.
### is.codion.plugin.jasperreports
- JRReportType and DefaultJRReportType removed along with JasperReports.reportType(String), a report type names a report and says nothing of the engine backing it; ReportType.reportType(String) serves. A domain API naming a report no longer depends on this plugin, and the serialization whitelist no longer opens is.codion.plugin.jasperreports.* for the report type travelling to the server.
- AbstractJRReport.fill() and JasperReports.fillReport() now throw ReportException as documented. JasperFillManager throws JRRuntimeException for an incompatible parameter value, previously passed through unwrapped, and a client would have to carry the engine to deserialize the failure of a report it need never have heard of.
- FileJRReport.load() no longer wraps its own ReportException in another one, burying the message a getCause() deep, as ClassPathJRReport.load() already avoided.
- JRReport is now generic in the type it produces when filled, JRExport added along with JasperReports.export(JRReport, JRExport) and JasperReports.export(JasperPrint, JRExport). A report registered with an export fills to whatever the export produces, PDF for example, the export running where the report is filled, on the server for a remote connection, so only the exported document crosses the wire and no reporting engine is required of the client. JRExport provides PRINT, PDF and XML, any other JasperReports exporter being a lambda. PDF requires the net.sf.jasperreports:jasperreports-pdf artifact, which is not a dependency of this plugin and which nothing requires, so it is neither resolved on the module path nor included in a jlink image unless named via --add-modules.
- AbstractJRReport.fill(), JasperReports.fillReport() and an export now drop the engine exception behind a failure, keeping its message and stack trace but not the exception itself as the cause. The exception a report failure throws now crosses to the client carrying no JasperReports type, which the client would otherwise need on its classpath to deserialize the failure of a report it need never have heard of. The server logs the exception in full before rethrowing.
- JRExport.SERIALIZED and JasperReports.loadPrint(byte[]) added, the export serializing the filled report to bytes and loadPrint reconstructing the JasperPrint from them. A client with the reporting engine, one displaying reports with a JRViewer, keeps a JasperPrint report over a connection which can not transfer one, a JSON connection for one, filling it to bytes and reconstructing it. loadPrint keeps the cause of a failure, unlike the fill and export paths, reconstructing the report being the client's last step, its failure crossing no wire.
- JasperReports, the dropped cause's message is now folded into the ReportException message, the outer exception often naming only the operation and the cause naming what went wrong. Combined with ErrorKind.REPORT, a report failure over a json connection now carries a message as informative as the one a serial connection carries.
- ExportingJRReport.toString() now includes export type.
### is.codion.swing.common.model
- DefaultSwingFilterComboBoxModel.getElementAt() now reads by index rather than copying the whole included list per element, which a full-model scan such as key-selection type-ahead made quadratic once the combo box items began returning a snapshot.
### is.codion.swing.common.ui
- ToggleMenuItemBuilder.PERSIST_MENU configuration key no longer contains a duplicated class name segment.
- Completion.COMPLETION_MODE configuration key suffix shortened from completionMode to mode, no longer restating the class name.
- ModifiedIndicator.INDICATOR_CLASS and ValidIndicator.INDICATOR_CLASS configuration key suffixes changed from indicatorClass to implementation, no longer restating the class name.
- ColumnConditionPanel.Builder.name() added, naming each input component by its role, operator/equal/lower/upper/in/enabled suffixed onto the given base name, typically the column identifier. A tool driving the UI, such as the Swing MCP server, now identifies the focused condition field and its column via Component.getName(), the way it already does an attribute's edit field. FilterTable and EntityTablePanel name their condition panels by the column identifier.
### is.codion.swing.framework.ui
- ReferentialIntegrityErrorHandling.REFERENTIAL_INTEGRITY_ERROR_HANDLING configuration key suffix shortened to handling, no longer restating the full class name.
- FrameworkIcons.FRAMEWORK_ICONS configuration key suffix changed from frameworkIconsName to implementation, no longer restating the full class name.
- EntityTablePanel, a summary-visible state of true on a panel that ends up without a summary panel no longer throws during initialize() and permanently bricks the panel; it is silently downgraded before the availability validator is armed.
- EntityTablePanel.deleteSelected() progress dialog is no longer titled "!deleting!"; it now uses the correct edit-panel message bundle and logs the exception, unified with the DeleteCommand control path.
- EntityTablePanel.Config.INCLUDE_FILTERS javadoc corrected to state the actual default of false.
- EntityTablePanel.Config copy constructor no longer drops the editable-attributes validator and no longer shares the FilterTable.Builder with the original, closing a post-build mutation gap.
- EntityTablePanel, various javadoc corrections (editAttributeSelection/SelectionMode, TOGGLE_SUMMARIES, EXPORT, RefreshButtonVisible, auto-resize-mode selection) and internal deduplication of the constructors and export()/exportPanel().
- EntityTablePanel.ControlKeys.COPY_CELL and COPY_COLUMN no longer declare default keystrokes they never bound; the keystrokes are owned by the underlying FilterTable.ControlKeys, now noted in their javadoc, matching the keystroke-less COPY_ROWS sibling.
- EntityEditPanel no longer leaks its active-panel state into a static group forever; membership now tracks displayability via addNotify()/removeNotify(), so discarded dialog edit panels are cleaned up and focus switching no longer walks dead states.
- EntityEditPanel.Config.excludeFromSelection() now validates that the attributes belong to the underlying entity, as its javadoc has always advertised, instead of silently ignoring foreign attributes.
- EntityEditPanel, the CLEAR control now routes exceptions to onException() like its insert/update/delete siblings, and configureControls() now rejects calls made after the panel is initialized.
- EntityEditPanel.refresh()/update() javadocs now document the synchronous IllegalStateException thrown for a non-existing/unmodified active entity.
- EditorComponents, the EditorComponent.set(JComponent) and set(ComponentValue) guards now also reject a pending component builder, closing a one-component-per-attribute invariant bypass.
- EntityPanel, the edit-window close handler no longer yanks a just-embedded edit panel to HIDDEN; it now carries the same embed-transition guard as the detail-window sibling.
- EntityPanel.editPanelState() now validates against the enabled edit states and rejects state changes on a panel without an edit panel, instead of silently desyncing or throwing an obscure NPE. defaultPanel() now honors a pre-initialize editPanelState() set rather than the configuration constant.
- EntityPanel, EDIT_PANEL_CONSTRAINTS javadoc value type corrected to String, the editPanelConstraints field typo fixed, and the enabledEditStates() IllegalArgumentException message corrected to describe the actual rule.
- TabbedDetailLayout, the enabledDetailStates() IllegalArgumentException message corrected, and the divider resize now clamps to the minimum divider location for left/right symmetry.
- WindowDetailLayout, navigation into a windowed detail now actually shows the window; WindowDetailController implements display()/activate() instead of relying on empty interface defaults. A detail window is no longer created just to hide it, and the RejectEmbedded message names the correct class.
- EntitySearchField edit control is now enabled only when a single entity is selected, no longer editing an arbitrary entity and silently collapsing a multi-selection.
- EntitySearchField, a superseded search worker's onDone() no longer clears the state of a newer worker; the cleanup is now identity-guarded.
- EntitySearchField, a builder-supplied separator containing regex metacharacters now splits correctly; the separator is quoted before use as a split pattern.
- EntitySearchField.Builder.singleSelection() no longer clobbers an explicitly configured selectionToolTip; the tooltip default is resolved at build time. Duplicate selector-table key binding and a dead result-limit-message line removed.
- EntityApplicationPanel.ApplicationLayout.display() is now abstract and the interface is no longer @FunctionalInterface; a lambda layout can no longer silently inherit a no-op display() that drops keyboard navigation and display().request().
- EntityApplication, the login validator no longer leaks a connected provider when a connectionProvider(Function) is configured; the validator now validates through that function, and the reuse branch precedes the function branch.
- EntityApplicationPanel, handleUnsavedModifications() no longer throws IllegalStateException mid-exit when a modified panel has no edit panel; the edit-panel access is now guarded.
- EntityApplicationPanel, a maximized frame no longer stores the screen size as its restore size, so un-maximizing after a restart no longer leaves the window full-screen.
- EntityApplicationPanel, open non-cached auxiliary panels now have their preferences stored during store() rather than only on window-close, which runs after the final preferences flush at exit.
- EntityApplicationPanel.DefaultApplicationPanelFactory now looks up the panel constructor by the declared model class rather than the runtime model class, so a model factory returning a subclass no longer fails with NoSuchMethodException.
- EntityApplicationPanel, the SQL trace viewer consumer now appends to its own viewer rather than the field, and exit()'s JVM-wide window disposal is now documented.
- ApplicationPreferences, corrupt on-disk preferences (e.g. a malformed frame size) no longer crash application startup; parsing failures are logged and defaults used, matching EntityTablePanelPreferences.
- EntityTableExport, the all-rows export now snapshots the table items before draining them on the background thread, instead of iterating a live view that a concurrent refresh or persist event could mutate mid-export.
- EntityTableExport, dropping a dragged node onto its own position no longer throws IndexOutOfBoundsException; the insert index is recomputed after the moved nodes are removed.
- EntityTableExport, moving is now gated on a shared parent rather than a shared tree depth, so a mixed-parent selection can no longer corrupt the tree or throw during a keyboard/drag move.
- EntityTableExport, toggling show-hidden off no longer silently drops included hidden attributes from the export; included nodes are preserved across the filter.
- EntityTableExport, the all-rows/selected-rows radio group now falls back to all-rows when the table selection is cleared, instead of leaving neither selected.
- EntityTableExport, ConfigurationFile.filename() no longer garbles or throws on a configuration file not ending in .json, and the export/configuration save dialogs append the .tsv/.json extension when the user typed none.
- EntityTableExport, a failed (not only cancelled) file export now removes the truncated output file, and the configuration-file list renderer reuses a single panel rather than allocating one per cell paint.
- EntityDialogs, the add-entity dialog now clears the editor to defaults before the dialog is built rather than in its shown-callback, so a modified-warning veto simply prevents the dialog opening instead of throwing an uncaught CancelException over a visible dialog, matching the edit-entity sibling.
- EntityTablePanel.containsConditionPanel() added; the selection dialog now uses it instead of probing condition() via try/catch IllegalStateException.
- EntityComponents.toggleButton() now rejects nullable attributes with the same guard as checkBox(), a two-state toggle can not represent a three-state attribute.
- EntityComponents, the "no dateTimePattern defined" exception now names the offending attribute.
- EntityComboBox.addFocusListener() javadoc now documents that the editor-component routing is based on editability at call time.
- EditAttributePanel no longer arms its updating state before creating the update task, which validates each entity in full, where the panel's ok control validates the edited attribute alone. An entity invalid on some other attribute passed the panel's gate and threw from the task, leaving the modal dialog with both controls disabled, and the application frozen. The result handler now closes the dialog even when an after-update consumer throws.
- SelectQueryInspector now renders EntityQueryModel.select(), rather than a select rebuilt from the model's parts. It passed the default attributes to Select.Builder.include(), a replacing setter, which the following include() call then discarded, so a query model with default attributes was rendered as a select of every column.
- EntityTablePanel no longer binds the INSPECT_QUERY control when no EntityQueries.Factory is available, which is the case on a remote client, the factory being provided by the db-local module. It previously threw IllegalStateException on each press.
- EntityViewer fetches the entity to view on a worker rather than the event dispatch thread. A foreign key referencing a deleted row now renders as such rather than throwing out of the tree expansion listener.
- KeyboardShortcutsPanel now documents the entity viewer, CTRL-ALT-V, which is enabled by default.
- EntitySearchFieldPanel now propagates its name to the inner search field, which is what receives focus, so a tool driving the UI identifies it as it does a plain search field, matching EntityComboBoxPanel and the other composite fields.
- EntityConditionInspector added, a UiInspector projecting the ConditionModel behind a focused condition field for the model_state MCP tool, its attribute, whether it is a query condition or a client-side filter, its operator, operands and enabled state. EntityTableModelInspector defers to it when focus is in a condition field, reporting the table rows and selection elsewhere.
### is.codion.tools.generator.model
- Generator model, configuration keys moved from codion.domain.generator.* to codion.tools.generator.*, no longer squatting in the core domain namespace.
### is.codion.tools.generator.ui
- Generator UI, configuration keys moved from codion.domain.generator.* to codion.tools.generator.*, no longer squatting in the core domain namespace.
### is.codion.tools.monitor.model
- EntityServerMonitor.SERVER_MONITOR_UPDATE_RATE configuration key moved from codion.server.monitor.updateRate to codion.tools.monitor.updateRate.
### is.codion.tools.swing.mcp
- SwingMcpServer.HTTP_PORT configuration key moved from codion.swing.mcp.http.port to codion.tools.mcp.port.

## 0.18.79
### is.codion.common.reactive
- Value.link(), a chain of value links no longer falsely reports a cyclical link; genuine transitive cycles are still detected.
- Value.link(Observable) now rejects a duplicate link instead of silently leaking an unremovable feeder, consistent with link(Value).
- Value.set() now rejects a locked change before running validators, so validator side effects no longer execute for a refused mutation.
- Value, State and ValueLink javadocs corrected to state the actual contract, listener management is thread-safe while mutation and notification are single-thread by design.
- Change.hashCode() now uses deep hashing, consistent with its deepEquals based equals, so array-valued changes that are equal also hash equally.
- javadocs updated, some minor api improvements.
### is.codion.common.utilities
- javadocs updated, some minor api improvements.
### is.codion.common.db
- javadocs updated, some minor improvements.
- AbstractConnectionPoolWrapper, the redundant wrapper-level checkout validation and the codion.db.pool.validateConnectionsOnCheckout property removed; both pool implementations validate natively.
- DefaultConnectionPoolCounter, snapshot statistics now return copies of the pool states instead of aliasing the live ring buffer mutated by the collector thread.
- DefaultConnectionPoolCounter.statistics(0) no longer includes the pre-allocated empty ring states.
- DefaultConnectionPoolCounter, the check-out time average division is now guarded inside the lock, no longer racing a concurrent clear.
- DefaultConnectionPoolCounter.resetStatistics() now also resets the per-second request window.
### is.codion.common.model
- javadocs updated, some minor improvements.
- DefaultFilterModelItems.replace(), now fires a delete event when a replaced item moves from included to filtered.
- DefaultFilterModelItems, item listener insert/remove/sort ranges corrected to be inclusive.
- DefaultRefresher, a synchronous refresh no longer clobbers an in-flight asynchronous refresh worker.
- DefaultRefresher, exceptions from result consumers now propagate on the synchronous path instead of being reported as refresh failures.
- DefaultFilterComboBoxModel.replace(Map), now updates the selected item when it is among those replaced.
- DefaultFilterComboBoxModel.set(), now clears the selection when filterSelected is enabled and the selected item is excluded.
- DefaultFilterComboBoxModel.set(), now rejects null items, null being the reserved null item sentinel.
- DefaultFilterComboBoxModel, ItemComboBoxModel.selected() no longer rejects the null item.
- DefaultFilterComboBoxModel.add(), an item no longer ends up in both the included and filtered partitions.
- DefaultFilterComboBoxModel, the selection is now cleared when the selected item is the last one removed.
- DefaultFilterComboBoxModel.Builder.includeNull(false) now clears any previously set null item.
- DefaultFilterComboBoxModel, item change events no longer publish a live view of the underlying items.
- DefaultFilterComboBoxModel.selector() now searches all items, not just the included ones.
- FilterComboBoxModel.ItemFinder.value() return value is now @Nullable, item values may legitimately be null.
### is.codion.common.rmi
- javadocs updated, some minor improvements.
### is.codion.framework.domain
- javadocs updated, some improvements and fixes.
- ImmutableEntity now precomputes cached derived values during construction, keeping shared immutable instances genuinely read only and thread safe.
- ImmutableEntity and EmptyEntity no longer re-serialize the payload already written by the DefaultEntity layer, halving the serialized size of foreign key reference graphs.
- ImmutableEntity now deduplicates referenced entities by source instance identity, fixing unbounded recursion on cyclic unsaved graphs and the collapse of distinct instances sharing a key.
- Entity.equalValues() no longer changes its answer for a derived attribute depending on whether it has been read.
- DefaultEntity, changing or removing a foreign key reference column now invalidates the cached referenced key even when the foreign key entity value is not loaded.
- DefaultEntity.remove() now clears the derived, toString and foreign key key caches, consistent with set().
- SingleColumnKey and a single-column CompositeColumnKey now produce equal hash codes, honouring the equals/hashCode contract across the two implementations.
- SingleColumnKey.hashCode is now recomputed on deserialization rather than read from the stream.
- Condition combinations consisting solely of empty conditions now stringify to an empty string instead of an invalid "()".
- Case-insensitive String conditions now apply UPPER() to the order operators (<, <=, >, >=) as well, not just equality.
- Chunked IN clauses now join with uppercase AND/OR keywords.
### is.codion.framework.domain.db
- javadocs updated.
### is.codion.framework.db.core
- javadocs updated, some improvements and fixes.
- EntityConnection.Select.timeout() now returns OptionalInt, an absent timeout falls back to the connection query timeout, so entity selects now honor queryTimeout and codion.db.queryTimeout.
### is.codion.framework.db.local
- javadocs updated, some improvements and fixes.
- DefaultLocalEntityConnection.insertSelect()/updateSelect(), all loaded lazy columns are now re-selected, not just the first one per entity.
- DefaultLocalEntityConnection.execute(FunctionType) now commits on success and rolls back on failure, consistent with execute(ProcedureType) and report(); an operation abandoning a transaction is rolled back and reported.
- DefaultLocalEntityConnection.select(Collection) and dependencies() now chunk by the maximum parameter count, consistent with delete(Collection).
- DefaultLocalEntityConnection.delete(Collection) now deduplicates keys, duplicates no longer trigger a spurious DeleteEntityException.
- DefaultLocalEntityConnection.iterator(), foreign key population now runs under the connection monitor.
- DefaultLocalEntityConnection.connection() now reads the connection under the connection monitor.
- Entity result iterators now map SQLExceptions through the database dialect.
- Case-insensitive order by clauses now retain their direction and null ordering, no longer silently dropping DESC and NULLS.
- Update.all() now produces valid SQL, no longer appending a dangling WHERE clause.
- The select column order is now stable across JVM runs.
### is.codion.framework.db.rmi
### is.codion.framework.db.http
- javadocs updated, some improvements and fixes.
### is.codion.framework.json.domain
### is.codion.framework.server
- javadocs updated, some improvements and fixes.
### is.codion.framework.model
- AbstractEntityEditor.execute() and supersede() protected again.
- DefaultEntityModel, DefaultEntityEditModel and DefaultEntityApplicationModel renamed AbstractEntityModel, AbstractEntityEditModel and AbstractEntityApplicationModel, now abstract, consistent with the other Abstract* extension bases.
- EntityComboBoxModel.Builder now yields independent models on repeated build() calls, no longer sharing query state.
- EntityComboBoxModel.ForeignKeyFilter.link(), pre-set filter keys are no longer wiped when linking a master that has not been refreshed.
- EntityComboBoxModel.Builder.attributes() now defensively copies the given collection.
- javadocs updated, some improvements and fixes.
### is.codion.framework.model.test
- javadocs updated.
### is.codion.framework.server
- EntityServer, jmx runtime metrics added along with prometheus and grafana config examples.
- Pooled remote iterators no longer stream on a connection returned to the pool; the underlying connection is now pinned to the client until the iterator is closed or times out.
- LocalConnectionHandler.invoke() now throws IllegalStateException for calls received after the connection has been closed, instead of executing against a discarded connection.
- LocalConnectionHandler.methodTraces() now synchronizes consistently with the other tracer accessors, no longer synchronizing on the swappable tracer field.
- DefaultRemoteEntityResultIterator.lastAccessTime is now volatile, safely published to the connection maintenance thread.
### is.codion.swing.common.model
- DefaultListSelection.items().remove(), removing an item not in the selection is now a no-op instead of throwing.
- DefaultListSelection, setLeadSelectionIndex() now fires the changing() event, extending selection change coverage to shift based extension.
- DefaultListSelection, structural re-indexing no longer fires the changing() event.
- DefaultListSelection, the adjusting protocol is now reentrant, no longer breaking a caller's grouping.
- DefaultListSelection, selection facades now notify only when their value actually changes.
- DefaultListSelection.items().set(Collection), now enforces locking and validators, consistent with the set(List) overload.
- DefaultSwingFilterComboBoxModel, a selection change now fires a (-1, -1) list data event instead of invalidating the whole list.
- DefaultSwingFilterComboBoxModel, the redundant refresher override removed, the common model's Dispatcher based refresher is used directly.
### is.codion.swing.common.ui
- javadocs updated, some improvements and fixes.
### is.codion.swing.framework.model
- javadocs updated, some improvements and fixes.
### is.codion.swing.framework.ui
- javadocs updated, some improvements and fixes.
### is.codion.plugin.hikari.pool
- HikariConnectionPoolWrapper.close() now marks the pool closed and stops the statistics collector even if shutdown() is interrupted.
### is.codion.plugin.tomcat.pool
- TomcatConnectionPoolFactory, the idle timeout now maps to minEvictableIdleTimeMillis (idle eviction) instead of suspectTimeout (a connection leak warning threshold).

## 0.18.78
### is.codion.common.reactive
- AbstractValueCollection.SingleValue synchronization corrected.
### is.codion.common.db
- Database.getter() and setter() added.
### is.codion.common.model
- ConditionModel bug fixed, case-insensitive NOT_EQUAL now filters correctly.
- ProgressWorker migrated from swing-common-model, no longer based on SwingWorker.
- ProgressWorker.Builder.maximum() removed, the progress scale is specified by the task and read by the progress dialog.
- Dispatcher added, resolves the platform UI thread for ProgressWorker, located via ServiceLoader.
- DefaultRefresher now provides async refresh via ProgressWorker, gated by Dispatcher, async by default respecting FilterModel.ASYNC.
- FilterModel.AbstractRefresher removed, DefaultRefresher is now the single Refresher implementation.
- FilterModel.Refresher.builder() added, replacing the FilterModel.refresher() factory method.
- ProgressWorker.isCancelled() and isDone() renamed cancelled() and done().
### is.codion.swing.common.model
- ProgressWorker, redundant call to super.publish() removed.
- SwingDispatcher added, a Dispatcher running tasks on the Event Dispatch Thread.
- AbstractRefreshWorker removed, folded into common-model DefaultRefresher.
### is.codion.swing.common.ui
- AbstractComponentBuilder.setName() added, overridable for composite components.
- UiInspector added, describes UI state for tooling, located via ServiceLoader.
### is.codion.framework.db.http
- HttpEntityConnectionProvider now uses a locally registered domain when available.
### is.codion.framework.domain
- Column.GetValue and SetParameter moved to common.db as GetValue and SetValue.
- ColumnDefinition.LEGACY_JDBC moved to Database.
- MultiValueCondition, upper(val) now uppercase.
### is.codion.framework.json.domain
- EntityDeserializer now respects Entities.STRICT_DESERIALIZATION.
### is.codion.framework.servlet
- EntityService.SERIALIZATION config param typo fixed.
### is.codion.framework.model
- AbstractEntityEditor, foreign key based detail editor no longer validates non-present detail entities.
- AttributeOperands added, AbstractEntityTableModel.EntityFilters now initialize boolean conditions correctly.
- AbstractEntityTableModel now handles syncing the editor.
- AbstractEntityTableModel.orderBy() now private and implemented.
- EntityEditModel and EntityTableModel type parameters reduced.
- AbstractEntityEditor.createMessage(), html tag fixed.
- AbstractEntityEditor now executes editor tasks asynchronously via ProgressWorker, gated by Dispatcher.
### is.codion.framework.model.test
- Platform agnostic unit tests improved.
### is.codion.swing.framework.model
- SwingEntityTableModel, editor sync via table model events removed.
- SwingEntityEditor.execute() override removed, editor task execution folded into AbstractEntityEditor.
### is.codion.swing.framework.ui
- EntityEditorInspector added, a UiInspector exposing the edit model state.
- EntityTableModelInspector added, a UiInspector exposing the table model row count and selection.
### is.codion.tools.swing.robot
- Controller.key() and type() now return an Interaction, the keystroke verified via the KeyboardFocusManager.
- Controller.Transport added, EDT dispatches keystrokes deterministically on the event dispatch thread.
### is.codion.tools.swing.mcp
- model_state tool added, exposes the edit model state behind the focused component.
- Key and type tools now return the Interaction verdict.
- interactions tool added, runs a batch of key events in one call, stopping at the first miss.
- interactions tool 'wait' step added, pauses between steps to let asynchronous application work settle.

## 0.18.77
### is.codion.common.reactive
- ObservableState.observer() override removed.
- State.matches(observable, predicate) added.
### is.codion.common.model
- FilterModel.Items.sort() added.
- DefaultMultiSelection and DefaultSingleSelection added along with MultiSelection.IndexedItems added.
- FilterComboBoxModel and FilterListModel migrated from swing-common-model.
- FilterTableModel and friends migrated from swing-common-model.
- FilterComboBoxModel.getSelectedItem() renamed selectedItem().
- FilterModel.refresher() added.
### is.codion.swing.common.model
- SwingTableModel, SwingComboBoxModel and SwingListModel renamed SwingFilterTableModel, SwingFilterComboBoxModel and SwingFilterListModel.
- SwingFilterComboBoxModel.ItemComboBoxModelBuilder renamed SwingItemComboBoxModelBuilder.
### is.codion.framework.domain
- Entity.isNull() and Entity.Key.isNull() replaced with present().
### is.codion.framework.db.http
- HttpEntityConnection and HttpEntityConnectionProvider.Builder.domain(Domain) added.
- HttpEntityConnection falls back to HttpURLConnection when java.http isn't available.
### is.codion.framework.model
- EntityEditor.EditorValue.editable() added.
- EntityComboBoxModel migrated from swing-framework-model.
- EntityEditor.ComboBoxModels added, related refactoring.
- ForeignKeyConditionModel.Builder.operator() added.
- ForeignKeyConditionModel, all operand model accessors now Optional based.
- ForeignKeyConditionModel default operator now inferred from the available operands; EQUAL given a combo box model, otherwise IN when an IN search model is available.
- EntityEditor.create() added.
- EntityEditor.ComponentModels.comboBoxModel() now uses foreignKey().
- AbstractEntityEditor, column combo box refresh moved from SwingEntityEditModel, improved.
### is.codion.swing.framework.model
- SwingForeignKeyConditionModel removed.
### is.codion.swing.framework.ui
- EditorComponents.CreateComponents renamed ComponentFactory.

## 0.18.76
### is.codion.swing.common.model
- AbstractRefreshWorker no longer processes results if the task is no longer current.
### is.codion.swing.common.ui
- FilterTableCellRenderer.Customizer.enabled() default implementation added, FunctionalInterface annotation added.
- FilterTable, default preferred column width now set according to header value, with the default column width as minimum.
- FilterTable.Builder.fitColumnHeaders() added.
### is.codion.framework.domain
- AbstractValueAttributeDefinition bug fixed, now sets false as the default value for non-nullable boolean attributes, when no default value is specified.
- Attribute.Type renamed DataType.
- AttributeDefinition.DEFAULT_FRACTION_DIGITS removed.
- EntityDefinition.Builder.AttributeStep added.
### is.codion.framework.model
- AbstractEntityEditor bug fixed, clear now sets null for all attributes, modified now works as expected.
- AbstractEntityEditor.DefaultEditorTasks.SetEntity and ReplaceEntity refactored, no longer try to load details for a non-existing master.
- AbstractEntityEditor no longer sets default values when instantiated.
- EditorLink.Builder.clearEmpty() added.
- DefaultEntityModel bug fixed, table selection change listener no longer relies on activeEntities().
- AbstractEntityEditor bug fixed, detail editor/detail model race condition eliminated, set(), replace(), defaults() and clear() synchronous again.
- EntityEditor.EditorTasks.set() and replace() removed.
- EditorLink.DetailEntity.detail() renamed get() for consistency.
- AbstractEntityEditor.async() and ASYNC configuration value added, moved from SwingEntityEditor.
- ModelLink.Builder.ModelStep added for consistency, related refactoring.
- EditorLink.Builder R type parameter removed.
### is.codion.swing.framework.ui
- EditorInspector now displays value and original value for attributes.
- EntityEditPanel, input component selection now uses actual component label text instead of attribute caption, if available.
- EditorInspector now displays the default value for attributes.
- EditorInspector now displays foreign key reference columns.
- EntityEditPanel, requesting modified attribute focus improved for detail editors.
- EntityPanel.Config.focusCycleRoot() added along with FOCUS_CYCLE_ROOT configuration value.
- EntityApplicationPanel.LEGACY_PREFERENCES now false by default.

## 0.18.75
### is.codion.common.reactive
- AbstractValueCollection.AbstractValueCollectionBuilder, nullValue constructor parameter added.
- DefaultValueSet and DefaultValueList now use emptySet() and emptyList() as null values.
### is.codion.swing.common.model
- ProgressWorker.Handler.onException() bug fixed, default implementation now rethrows instead of swallowing.
### is.codion.swing.common.ui
- ListComboBox refactored and simplified.
- TemporalFieldPanel.supports() removed.
- CalendarPanel.supportedTypes() replaced with supports(class).
- ColumnConditionPanel.ConditionComponents.supportsType() renamed supports().
- TemporalField.Builder.incrementDecrementEnabled() renamed adjustable(), ADJUSTABLE configuration value added.
- ListComboBox bug fixed, value order now consistent.
- InputPanelBuilder.label(text) added.
- InputPanelBuilder.label(text) removed, replaced with ComponentBuilder.label(text).
### is.codion.framework.domain
- Entity.primaryKeyMap() removed.
### is.codion.framework.model
- EntityEditor.tasks().refresh() now throws if the entity does not exist.
- EntityEditor.PersistTask renamed EditorTask, RefreshTask removed.
- DefaultEntityEditor, refresh task now loads details as well.
- DefaultEntityEditor.DefaultModified bug fixed, modified state no longer active when master entity does not exist.
- EntityEditor.EditorValues.clear() and defaults() moved to EditorEntity.
- DefaultEntityEditor.DefaultEditorEntity bug fixed, now uses clear() when populating empty detail editors, to bypass persistent values.
- DefaultEntityEditor now abstract, renamed AbstractEntityEditor, constructor protected.
- AbstractEntityEditor bug fixed, RefreshEditor task now uses the connection from EditorTasks.
- AbstractEntityEditor, entity().set() and entity().replace() now EditorTask based.
- AbstractEntityEditor.execute(EditorTask) added.
- EditorValues.revert() moved to EditorEntity.
- EntityEditor.exists(), modified(), present(), primaryKeyPresent() and valid() moved to EditorEntity.
- EntityEditor.EditorEntity.set() and replace() no longer accept null, defaults must be set explicitly.
### is.codion.swing.framework.model
- SwingEntityEditor.async() added along with ASYNC configuration property, SwingEntityEditorTest added.
### is.codion.swing.framework.ui
- EntityEditPanel.RefreshCommand added.
- EntityPanel.ControlKeys.REFRESH control now refreshes the active entity if table is not available.
- SwingEntityEditor overrides execute(EditorTask) using ProgressWorker.

## 0.18.74
### is.codion.common.utilities
- ProxyBuilder default method handling added.
### is.codion.common.db
- Database.USER_PROPERTY and PASSWORD_PROPERTY renamed USER and PASSWORD.
### is.codion.common.model
- SummaryModel.SummaryValues.Factory.createSummaryValues() renamed create().
### is.codion.common.reactive
- State.Builder.group() now supports multiple groups.
### is.codion.common.rmi
- AuxiliaryServerFactory.createServer() renamed create().
- SerializationFilterFactory.createObjectInputFilter() renamed create().
- ServerConfiguration.auxiliaryServerFactory() renamed auxiliaryServerFactories().
### is.codion.common.utilities
- PropertyStore.PropertyFormatter.formatValue() renamed format().
### is.codion.swing.common.ui
- MenuItemBuilder, unused type parameter removed.
- Control.copy() return type fixed.
- ListComboBox bug fixed, linked value now treated as original value, no longer modified during instantiation.
- DefaultTabbedPaneBuilder.PreparedTabbedPane.fireStateChange() bug fixed, now performs index check before preparing component.
### is.codion.framework.domain
- DefaultEntity bug fixed, modified() no longer excludes non-insertable columns.
- DefaultEntity bug fixed, now uses deepEquals() consistently.
### is.codion.framework.db.core
- EntityConnection, Supplier based convenience overloads added.
### is.codion.framework.db.http
- EntityService header parameter domainTypeName renamed domainType.
### is.codion.framework.model
- EntityQueryModel.referenceDepth() configuration added.
- DefaultEntityEditor.setDetail() and replaceDetail() refactored.
- EntityEditor.DetailEditors.remove() added.
- EntitySearchModel.Builder.searchColumns() overloaded with varargs parameter.
- EntitySearchModel.Builder.searchColumns() renamed search(columns).
- EntitySearchModel.Search.result() renamed perform().
- EntityPersistence.replaceable() removed, unused.
- DefaultEntityEditor, minor refactoring.
- DefaultSwingForeignKeyConditionModel, default operator now EQUAL if an equal operand combo box is available.
### is.codion.swing.framework.ui
- EditorComponents.entries() and editorComponent() bug fixed, now exclude entries without a component.
- EditorComponents.detail() added, removal implemented.
- EntityEditPanel.InsertCommand.Builder.clear() and requestFocus() added.
- EntityEditPanel.UpdateCommand.Builder.requestFocus() added.
- EntityEditPanel, parentheses no longer added to detail editor caption.
- EntityTablePanel.Config.includeQueryInspector() renamed includeInspector().
- EntityEditPanel.DeleteCommand.Builder.requestFocus() added.
### is.codion.tools.loadtest.model
- DefaultLoadTestModel, total run count series removed from charts.
### is.codion.tools.loadtest.ui
- LoadTestPanel, application created column added, scenario overview chart panel no longer tabbed.
### is.codion.tools.monitor.model
- ServerMonitor bug fixed, missing domain column added to operation and report tables.

## 0.18.73
### is.codion
- FunctionalInterface annotation added where applicable.
### is.codion.common.model
- DefaultFilterModelItems.replace() now triggers change events for filtered and included items.
- FilterModelItems.Builder.listener() now supports multiple listeners.
### is.codion.dbms.h2
- H2Database.createDatabase() renamed create().
### is.codion.swing.common.model
- DelayedAction factory method parameters reordered.
### is.codion.swing.common.ui
- Dialogs.displayException() removed.
- LayoutPanelBuilder added.
- ToggleButtonBuilder.builder() component type parameter removed.
- FilterTableCellRenderer.Customizer.customize() row parameter added.
- FilterTable.Builder.rowHeightFromFontSize() and rowHeightFontPadding() added along with ROW_HEIGHT_FROM_FONT_SIZE and ROW_HEIGHT_FONT_PADDING configuration values.
- LoginPanel, login task now ResultTaskHandler based.
### is.codion.framework.domain
- AttributeDefinition.USE_LEXICAL_STRING_COMPARATOR renamed LEXICAL_STRING_COMPARATOR.
- Entity.Builder.original() added, javadocs improved.
### is.codion.framework.model
- PersistTask.Task removed.
- EntityModel.detailModels() renamed detail().
- EntityApplicationModel.entityModels() renamed models().
- DefaultEntityEditor persist tasks refactored.
- DefaultEntityEditor bug fixed, now updates states when instantiated.
- EntityEditor detail editor handling added.
- PersistenceEvents.persisted() added.
- ModelLink and ForeignKeyModelLink sealed.
- ForeignKeyModelLink.Builder.ModelStep and ForeignKeyStep added.
- EntityModel.link() removed.
- EditorLink added.
- EntityEditor.RefreshTask added, PersistTasks renamed EditorTasks, EditorTasks.refresh() added.
- EntityTableExportModel, minor refactoring.
- DefaultEntityEditor.DefaultEditorTasks.delete(Collection) bug fixed, now copies entities before reverting.
### is.codion.swing.framework.model
- SwingEntityTableModel.refresh(), minor refactoring.
- SwingEntityTableModel bug fixed, now uses replace() when updating the editor entity on table edit.
### is.codion.swing.framework.ui
- EditorComponents no longer an interface.
- EntityApplication no longer an interface.
- EditorComponents bug fixed, factory method now public.
- EntityEditPanel.PersistCommands added.
- EntityEditPanel.Config.USE_SAVE_CAPTION removed.
- EntitySearchField, search task now ResultTaskHandler based.
- EntityPanel.detailPanels() renamed detail().
- EntityApplicationPanel.entityPanels() renamed panels().
- EditorComponents, detail editor component handling added.
- EditorInspector added, incorporates InsertUpdateQueryInspector.

## 0.18.72
### is.codion.common.reactive
- Value.changed() moved to Observable.
### is.codion.common.rmi
- AbstractServer.addAuthenticator() no longer public, ServerConfiguration.Builder.authenticator() added.
- ServerConfiguration.SYSTEM_PROPERTIES configuration value added.
### is.codion.swing.common.model
- ProgressWorker now supports multiple handlers.
- ProgressWorker.TaskHandler and related classes added.
- FilterTableModel.Editor renamed RowEditor.
- ProgressWorker.Handler.onSuccess() added, replaces onResult() when no results are involved.
- ProgressWorker bug fixed, now propagates exceptions thrown from an onStarted handler, instead of hanging.
### is.codion.swing.common.ui
- FilterTableSearchModel.Results.CurrentResult added.
- DefaultFilterTableSearchModel.DefaultResults.current() now nullable.
- Utilities.printFocusOwner() bug fixed, no longer assumes focus owner is a JComponent.
- TabbedPaneBuilder.prepareComponent() added.
- DefaultFilterTableSearchModel bug fixed, predicate now notifies when SET.
- FilterTable, search field keyboard actions improved.
- InputDialogBuilder.close(Predicate) added, replacing overloaded show() method.
- DefaultFilterTableCellEditor.DefaultFactory, lambdas replaced with inner classes.
- FilterTable now highlights all search results, not just current.
- FilterTable now indicates current search result column.
- LoginDialogBuilder.INPUT_FIELD_COLUMNS configuration value added.
- LoginDialogBuilder.resizable() added along with RESIZABLE configuration value.
- LoginPanel now supports resizing.
### is.codion.framework.model
- EntityEditModel.Settings moved to EntityEditor, related refactoring.
- AbstractEntityTableModel.deleteSelected() removed, related refactoring.
- EntityEditor.publishPersistenceEvents() moved to Settings, minor cleanup.
- EntityTableModel.refreshTask() removed.
- EntityTableModel, EntityModel.editor() added.
- EntityEditor.EditorValue.Propagator removed. 
### is.codion.swing.framework.ui
- TabbedDetailLayout.TabbedDetailController.selectParentTabs() bug fixed, now uses the correct indexOfComponent() instead of indexOfTabComponent().
- TabbedApplicationLayout and TabbedDetailLayout now initialize panels using prepareComponent(), panels now contain focusable components when shown.
- EntityPanel no longer triggers display request when activated.
- EditAttributeDialogBuilder.editComponent() renamed component().
- TabbedDetailLayout bug fixed, tab change listener reintroduced for detail model activation.

## 0.18.71
### is.codion.common.reactive
- State.Group.fallback() added, related refactoring.
### is.codion.common.utilities
- User is now sealed.
### is.codion.common.rmi
- RemoteClient now sealed.
### is.codion.swing.common.model
- FilterComboBoxModel.createSelector() renamed selector().
### is.codion.swing.common.ui
- FilterTable.Builder.visibleRows() added.
- TextComponentBuilder.onTextChanged() replaced with documentListener().
- DefaultFilterTableCellEditor.StopEditingOnEnter bug fixed, now checks if key event has already been consumed.
### is.codion.framework.model
- EntityEditor.nullable(attribute) removed.
- DefaultEntityEditor bug fixed, internal mutable entity instance no longer propagated to state predicates and validators, state management refactored.
- ComponentModels.searchModel(), EntityEditor parameter replaced with EntityConnection.
- EntityEditor.tasks(), EntityConnection parameter added.
- EntityEditor.PersistTask now with result type, related refactoring.
- EntityEditor.EditorValue.modified() now active when entity does not exist.
- EntityEditor.EditorEntity.replace() now accepts null, for replacing with defaults.
- DefaultEntityEditor bug fixed, warned about unsaved changes when deleting a modified entity.
- EntityEditModel.PersistTasks removed, EntityEditor, task builders removed, related refactoring.
- EntityEditor.PersistEvents.BeforePersist and AfterPersist added.
- DefaultEntityExport.IndexedOrder bug fixed, comparator no longer violates its general contract.
- DefaultEntityEditor.DefaultEditorEntity.replace() no longer triggers a changed event.
- DefaultEntityEditor.DefaultEditorEntity.refresh() now uses replace().
- EntityEditor.EditorEntity.replaced() observer added.
- EntityEditor.EditorValues added.
- EntityEditor type parameters removed.
### is.codion.swing.framework.model
- EntityComboBoxModel.Builder.EntityTypeStep.foreignKey() added, configures attributes and null inclusion.
- SwingComponentModels.comboBox(), EntityEditor parameter replaced with EntityConnection.
- EntityComboBoxModel.createSelector() renamed selector().
- SwingEntityTableModel.onTableModelEvent() now short-circuits and only sets the editor entity if it differs from the current one.
### is.codion.swing.framework.ui
- EditAttributePanel, EditAttributeDialogBuilder now use SwingEntityEditor instead of SwingEntityEditModel.
- EntityComboBox.selector() added, selector field builders moved to Selector.
- EntityApplication.user() overloaded with a Function<User, Supplier<User>> parameter, receives the default user.
- DefaultEditorComponents.DefaultEditorComponent component no longer Value based.

## 0.18.70
### is.codion.common.reactive
- Value.Builder.changeConsumer() and weakChangeConsumer() wildcard removed from type parameter, was unusable.
### is.codion.swing.common.ui
- DefaultFilterTableCellEditor.DefaultCellEditable now prevents editing from starting on key event if modifiers are enabled.
- TransferFocusOnEnter, modifier added for JTable.
### is.codion.framework.domain
- EntityDefinition.ForeignKeys.nullable() added.
- ValidationException now checked.
- ValidationException split into AttributeValidationException and EntityValidationException.
- NullValueException and InvalidItemException added.
### is.codion.framework.db.core
- EntityConnection.transaction() now supports nested transactions, with the outermost call controlling the transaction boundary.
### is.codion.framework.model
- EntityEditor.Modified.predicate() replaced with ObservableState based additional().
- DefaultEntityEditModel, no longer clears generated key columns on insert, minor refactoring.
- EntityEditModel.EditPersistence added, EntityPersistence.replaceable() added.
- EntityEditor.ComponentModels.configure() removed.
- EntityEditor.ComponentModels.createSearchModel() editor parameter replaced with connection provider.
- EntityEditor.ComponentModels now with default implementation.
- DefaultEntityEditor.componentModels() added.
- EntityEditor.Modified.additional() now ValueSet based.
- DefaultEntityEditModel.DefaultPersistTasks now handles verifying persistence action is allowed.
- PersistTask moved from EntityEditModel to EntityEditor, EntityEditor now handles creating async persist tasks.
- EntityPersistence moved from EntityEditModel to EntityEditor.
- EntityModel, R type parameter for EntityEditor added.
- AbstractEntityModel no longer abstract, renamed DefaultEntityModel.
### is.codion.swing.framework.model
- SwingEntityEditor.SwingComponentModels.createComboBoxModel() editor parameter replaced with connection provider.
- SwingEntityEditor.SwingComponentModels now with default implementations.
### is.codion.swing.framework.ui
- EntityComponents, minor refactoring.
- EntityEditorPanel.createEnumComboBox() no longer uses validator for nullability check.
- EntityPanel now sets focus cycle root in constructor instead of when initialized.
- EntityEditorPanel refactored into EditorComponents and EditorComponents.ComponentFactory, related refactoring.
- EntityComponents.create() added, related refactoring.
- EntityEditPanel no longer implements EntityComponents.
- DefaultEditorComponents.DefaultEditorComponent.set() bug fixed, disables more carefully in case of derived attributes, previously interfered with initial action based text field enabled state.
- EntityEditPanel now returns the focus to the last focused component after update, not last focused input component.
- EntityEditPanel.focused() added.
- EntityTablePanel requestTableFocusControl no longer enabled when table is focused.
- EntityPanel requestEditPanelFocusControl no longer enabled when edit panel is focused.
- TabbedDetailLayout.TabbedDetailController.display() bug fixed, now selects parent panel tabs instead of requesting display, which expanded collapsed parent panels.
- EntityEditPanel.InputFocus.AfterUpdate removed, requestFocus() calls replaced with requestFocusInWindow(), toFront() used.
- EntityPanel now triggers display request when activated.
- EditorComponents.editorComponents() factory method added.

## 0.18.69
### is.codion.common.utilities
- PropertyStore, command line properties now take precedence over configuration file.
### is.codion.swing.common.ui
- Windows.resizeToFitScreen() bug fixed, now uses getMaximumWindowBounds().
- FilterTable.Builder.headerless() added.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.insertSelect() exception behaviour now consistent with updateSelect(), fails if selected row count differs from number inserted entities.
### is.codion.framework.model
- EntityEditor.EditorEntity added, handling the access to the underlying entity.
- EntityEditModel.EditEvents moved to PersistenceEvents, related renaming.
- EntityEditModel.afterInsertUpdateOrDelete() renamed persisted().
- EntityEditModel.PERSISTENCE_EVENTS renamed PUBLISH_PERSISTENCE_EVENTS, Settings.persistenceEvents() renamed publishPersistenceEvents().
- EntitySearchModel.PERSISTENCE_EVENTS renamed PERSISTENCE_AWARE, Builder.persistenceEvents() renamed persistenceAware().
- PersistenceEvents.events() renamed persistenceEvents() for static import.
- DefaultEntityEditModel.DefaultSettings minor refactoring.
- EntityEditModel.applyEdit() entities Collection parameter replaced with a single entity.
- DefaultEntityEditor now uses Objects.deepEquals() when notifying.
- EntityEditModel.applyEdit() replaced with the more focused EntityEditor.EditorValue.propagate() and Propagator.
- DefaultEntityConditionModel now validates attributes when retrieving condition models.
- DefaultEntityEditModel.insert(), update() and delete() overloaded with a single Entity instance parameter, used when persisting the active entity.
- DefaultEntityEditor bug fixed, no longer populates lazy loaded values with defaults.
- EntityPersistence refactored from DefaultEntityEditModel.
- DefaultEntityEditModel persistence listeners moved to DefaultEntityEditor, inserted(), udpated() and deleted() removed.
- DefaultEntityEditModel, notify before and after persist methods removed.
- EntityEditModel.PersistEvents and PersistTasks added.
- EntityEditModel.persistence() removed, protected DefaultEntityEditModel.persistence() added instead.
### is.codion.swing.framework.model
- EntityComboBoxModel.PERSISTENCE_EVENTS renamed PERSISTENCE_AWARE, Builder.persistenceEvents() renamed persistenceAware().
### is.codion.swing.framework.ui
- EntityEditorPanel.Config added, handles validIndicator, modifiedIndicator, modifiedWarning and defaultTextFieldColumns.
- EntityEditorPanel.Config.transferFocusOnEnter() added along with Config.TRANSFER_FOCUS_ON_ENTER.
- EntityEditorPanel.InputFocus moved to EntityEditPanel.
- EntityEditorPanel.Config.modifiedWarning() moved to EntityEditPanel.Config.
- EntityEditPanel.Config.editPanel() removed, unused.
- EntityEditorPanel.Config.defaultTextFieldColumns() renamed textFieldColumns().
- DefaultEditComponent.DEFAULT_TEXT_FIELD_COLUMNS renamed TEXT_FIELD_COLUMNS.
- EntityTablePanel.Config.closeAddDialog(), includeSearchField() and includeStatusPanel() added.
### is.codion.tools.generator.domain
- DomainSource bug fixed, did not set hidden() for columns.

## 0.18.68
### is.codion.common.reactive
- AbstractValueCollection, minor synchronization code cleanup.
### is.codion.common.db
- ReportType, ProcedureType and FunctionType type parameters now consistent, P for parameter, and result type last.
### is.codion.swing.common.ui
- DefaultFilterTableCellEditor bug fixed, stop editing on enter now works correctly for spinners.
- DefaultOkCancelDialogBuilder refactored.
- ActionDialogBuilder, OkCancelDialogBuilder, initial component step added.
### is.codion.framework.domain
- AttributeDefinition.ValueSupplier renamed DefaultValue.
- AbstractValueAttributeDefinition.RangeValidator and MaximumLengthValidator bug fixed, now throw IllegalArgumentException.
- AbstractValueAttributeDefinition.validate() now prepends caption to error message.
### is.codion.framework.model
- EntityEditModel.EditorValue.attribute() added.
- EntityEditor.EditorModels added, related refactoring.
- EntityEditor.SearchModels added.
- EntityEditor.replace() added, DefaultEntityEditor.setOrDefaults() now private.
- EntityEditModel.EntityEditor moved up to package level, EntityEditModel.EditorValue moved to EntityEditor.
- EntityEditor.primaryKeyNull() replaced with primaryKeyPresent().
- EntityEditor.EditorModels renamed ComponentModels.
### is.codion.framework.json.domain
- EntityObjectMapper.parameter(ReportType) bug fixed, type parameter order corrected.
### is.codion.swing.framework.model
- SwingEntityEditModel.createComboBoxModel() memory leak bug fixed, refresh listener now only handles managed column combo box models, related refactoring.
- SwingEntityEditor added along with SwingEditorModels.
- SwingEntityEditor.ComboBoxModels added.
- SwingEntityEditor.SwingComponentModels and ComboBoxModels interfaces removed, some refactoring.
- SwingComponentModels.createComboBoxModel() enum handling moved to EntityEditorPanel.createEnumComboBox().
- SwingEntityEditor.ComboBoxModels.column() and foreignKey() added, refreshColumnComboBoxModels() removed.
### is.codion.swing.framework.ui
- EntitySearchFieldPanel.Builder return types fixed.
- EntityEditComponentPanel.EditorComponent.set(ComponentValueBuilder) added, setComponentBuilder() removed.
- EntityEditComponentPanel.DefaultEditorComponent refactored.
- EntityEditComponentPanel renamed EntityEditorPanel.
- EntityEditPanel, modified warning moved to EntityEditorPanel.
- EntityEditPanel.clearAndRequestFocus() moved to EntityEditorPanel.
- EditAttributePanel.updateStates() bug fixed, now catches ValidationException as well as IllegalArgumentException.
- EntityEditorPanel.editor() added.
- EntityApplicationPanel.handleUnsavedModifications() bug fixed, now activates the full panel hierarchy.
- EntityApplicationPanel.CALL_SYSTEM_EXIT renamed SYSTEM_EXIT.
- EntityApplicationPanel.viewDependencyTree() removed.
- EntityApplicationPanel.viewApplicationTree() removed.
- EntityPanel.Display and Activation replace activate() and activated().
- EntityApplicationPanel.handleUnsavedModifications() no longer now activates the full panel hierarchy, now handled by EntityPanel.display().
### is.codion.tools.jul.classpath
- Automatic directory creation implemented in ClasspathConfiguration.
### is.codion.tools.swing.robot
- Narrator window handling improved.
### is.codion.tools.swing.mcp
- SwingMcpPlugin.Builder added, related refactoring.
- SwingMcpPlugin merged with SwingMcpServer, unused io.modelcontextprotocol.sdk:mcp dependency replaced with jackson-databind.

## 0.18.67
### is.codion.common.reactive
- Observer.Builder added along with AbstractObserver.AbstractBuilder, related refactoring.
- Observer.observer() added, Observable, default Observer method implementations moved to Observer, related refactoring.
- AbstractObserver, BaseValue and DefaultObservableState, internal Lock objects removed, methods synchronized instead.
### is.codion.common.db
- Database.close() and AbstractDatabase.closeDatabase() added, for closing embedded databases.
### is.codion.common.model
- UserPreferences.set() renamed put().
- UserPreferences.flush() no longer flushes file based preferences.
- UserPreferences.file() moved to FilePreferences.filePreferences().
- FilePreferences now caches preferences using a Path instead of filename.
- JsonPreferencesStore bug fixed, no longer removes lock files on save, problematic on Windows.
- FilePreferences.PRETTY_PRINT configuration value added, default false.
### is.codion.common.rmi
- ServerAdmin.lastMaintenance() added.
### is.codion.swing.common.ui
- ComponentValueBuilder.validIndicator(ValidIndicatorFactory) renamed validIndicatorFactory().
- SearchHighlighter.scrollToPosition() now ignores BadLocationException, contents may be changing, best effort scrolling.
- ValidIndicatorFactory removed, ValidIndicator added.
- ComponentValueBuilder.validIndicatorFactory() renamed validIndicator(), validIndicator(ObservableState) and validIndicator(Predicate) renamed valid().
- ModifiedIndicatorFactory renamed ModifiedIndicator.
- ComponentValueBuilder.modifiedIndicator(ObservableState) renamed modified().
- LogViewer, clear control moved to popup menu, minor refactoring.
- AbstractComponentBuilder.enableTransferFocusOnEnter(), enableValidIndicator() and enableModifiedIndicator() renamed enable.
### is.codion.plugin.flatlaf
- is.codion.plugin.flatlaf module now exports indicator package, so FlatLafValidIndicatorFactory can be instantiated directly.
### is.codion.framework.domain
- DefaultEntity.valueEqual() now uses deepEquals().
### is.codion.framework.db.core
- DeleteEntityException, EntityModifiedException, MultipleEntitiesFoundException, EntityNotFoundException and UpdateEntityException moved from common.db module, EntityModifiedException improved. 
### is.codion.framework.db.local
- EntityResultPacker no longer initializes non-selected columns with null values, Entity.contains() now returns false for non-loaded lazy columns.
- DefaultLocalEntityConnection.insertSelect() and updateSelect(), all returned entities now include any lazy loaded columns encountered in any of the entities being inserted or updated.
- DefaultLocalEntityConnection optimistic locking, lazy loaded value handling improved.
### is.codion.framework.model
- EntityEditModel.EditEvents.Inserted, Updated and Deleted added, entity type validated.
- EntityEditModel.refresh() moved to EntityEditor.
### is.codion.swing.framework.ui
- EntitySearchField bug fixed, now uses MessageFormat.format() when formatting result limit message.
- EntityPopupMenu removed, EntityViewer added.
- EntityEditPanel.ControlKeys.DISPLAY_ENTITY_VIEWER and DISPLAY_QUERY_INSPECTOR renamed VIEW_ENTITY and INSPECT_QUERY.
- EntityTablePanel.ControlKeys.DISPLAY_ENTITY_VIEWER, DISPLAY_QUERY_INSPECTOR and DISPLAY_POPUP_MENU renamed VIEW_ENTITY, INSPECT_QUERY and POPUP_MENU.
- EntityPanel, EntityTablePanel.writeLegacyPreferences() and applyLegacyPreferences() removed.
- EntityTablePanelPreferences, condition preferences only include values that differ from defaults.
### is.codion.framework.server
- LocalConnectionHandler.logEntry(), null message eliminated.
### is.codion.tools.generator.domain
- DomainSource now interleaves entity interfaces and implementation methods in combined domain source files.
### is.codion.tools.monitor.model
- ClientUserMonitor monitors the connection maintenance task timestamp and whether the task is delayed.
### is.codion.tools.monitor.ui
- ClientUserMonitorPanel displays the connection maintenance timestamp and indicates whether the task is delayed.
- ClientInstanceMonitorPanel.FilenameSupplier no longer includes file extension in suggested file name.
### is.codion.tools.swing.robot
- Controller, now stops automation if JVM windows lose focus.
- DefaultAutomation, now logs FocusLostException instead of rethrowing, which could otherwise cancel application exiting.
### is.codion.tools.swing.mcp
- SwingMcpPlugin now handles FocusLostException from controller, related refactoring.
- SwingMcpBridge added, replacing python bridge.

## 0.18.66
### is.codion.common.reactive
- DefaultValueCollection.sort() bug fixed, now correctly synchronized.
- DefaultValue.lock moved to DefaultValueCollection.
- AbstractValue.AbstractBuilder refactored from DefaultValue.DefaultBuilder.
- DefaultValueCollection now extends AbstractValue instead of DefaultValue, DefaultValue now final.
- DefaultValueCollection, DefaultObservableValueCollection and DefaultBuilder now abstract, renamed AbstractValueCollection, AbstractObservableValueCollection and AbstractValueCollectionBuilder respectively.
- BaseValue extracted from AbstractValue, AbstractValueCollection extends it, now properly synchronized.
- BaseValue.observer(), observable(), changed() and locked() now synchronizes on internal lock.
### is.codion.common.model
- JsonPreferencesStore bug fixed, lock file now cleanup up on save.
- JsonPreferencesStore, now calls channel.force(true) before atomic move, preventing null-byte corruption in VirtualBox/Windows environments.
### is.codion.swing.common.ui
- FilterTable.Builder.paintRemainingRows() and FilterTable.PAINT_REMAINING_ROWS renamed rowsFillViewport() and ROWS_FILL_VIEWPORT.
- FilterTable.Builder.hiddenColumns() renamed hideColumns().
- DefaultTextFieldBuilder no longer sets maximum length for character based fields.
- ParsingDocumentFilter.SilentValidator and CharacterDocument added, Character text field length validation now silent.
- CalendarPanel bug fixed, time fields no longer included for LocalDate.
### is.codion.framework.domain
- AbstractValueAttributeDefinitionBuilder no longer sets maximum length for character attributes.
### is.codion.framework.db.core
- EntityConnectionProvider.CLIENT_DOMAIN_TYPE removed.
- EntityConnectionProvider.connectionType() removed.
- EntityConnectionProvider.Builder.connectionType() replaced by supports(connectionType).
- EntityConnectionProvider.clientType() no longer returns Optional.
### is.codion.framework.model
- EntityApplicationModel.version() removed.
- DefaultEntityApplicationModel, Preferences constructor parameter added.
- EntityApplicationModel.legacyPreferences() removed.
### is.codion.swing.framework.ui
- EntityTablePanelPreferences bug fixed, column width preferences got lost for panels that were never initialized, now sets the column width as well as preferred width when applying preferences.
- EntityTablePanelPreferences, auto-resize-mode preference added.
- EntityTablePanelPreferences bug fixed, filter settings used instead of condition settings.
- EntityTablePanelPreferences simplified, internal java representation classes removed, json used directly instead, tests improved.
- EntityPanel now throws exception if it's added as its own detail panel.
- EntityApplicationPanel, preferences now stored in a single json node, related refactoring.
- EntityApplicationPanel.applyPreferences() and storePreferences() now public.
- EntityApplication.DomainStep added.
- DefaultEntityApplication preferences handling improved.
- EntityTablePanelPreferences, filter preferences added.
- EntityApplicationPanel, EntityPanel, EntityEditPanel, EntityTablePanel, applyPreferences() and storePreferences() renamed restore() and store(), preferences re-added as parameter, setPreferences() removed.
- EntityApplicationPanel, preferences handling cleanup up.

## 0.18.65
### is.codion.common.model
- JsonPreferencesStore no longer writes empty preferences files, and deletes empty ones.
### is.codion.swing.common.model
- FilterTableModel.Builder, selection listener methods added.
- FilterComboBoxModel.Builder.onSelection() renamed onItemSelected().
- FilterListModel.Builder, selection listener methods added.
### is.codion.swing.common.ui
- DefaultFilterTableHeaderRenderer bug fixed, tooltip from previous column persisted, now cleared.
- FilterTable.Builder.fillsViewportHeight() added along with FILLS_VIEWPORT_HEIGHT configuration parameter, true by default, clicking an empty table now focuses it.
- ValidationDocumentFilter removed, CaseDocumentFilter and SizedDocument no longer public, related refactoring.
- Utilities.printFocusOwner() formatter parameter added.
- FilterTable.Builder.stopEditOnFocusLost() added along with STOP_EDIT_ON_FOCUS_LOST configuration value, default true.
- FilterTableCellEditor.Builder.stopCellEditing() added.
- CalendarPanel, not including time no longer disables the time element of the component dateTime value, only excludes the input fields.
- DefaultComboBoxSelectionDialogBuilder bug fixed, now uses singular selection dialog title.
- CalendarPanel.Builder.includeTimeZone() added.
- DefaultFrameBuilder bug fixed, now always makes sure the frame fits the screen.
- DefaultComponentDialogBuilder, DefaultListSelectionDialogBuilder and DefaultComboBoxSelectionDialogBuilder bug fixed, now always make sure the dialog fits the screen.
- DefaultFilterTableCellRenderer bug fixed, no longer sets tooltips for null column values.
- TextComponents.preferredTextFieldHeight() removed.
### is.codion.plugin.flatlaf
- UIScaler bug fixed, now supports the codion intellij themes.
### is.codion.plugin.flatlaf.themes
- Module is.codion.plugin.flatlaf.lookandfeels renamed is.codion.plugin.flatlaf.themes.
### is.codion.framework.i18n
- FrameworkMessages.EDIT_VALUE renamed EDIT_ATTRIBUTE for consistency.
### is.codion.framework.domain
- ValidationException now handles multiple invalid attributes, subclasses removed, related refactoring.
- ValidationException.invalidAttributes() renamed invalid().
### is.codion.swing.framework.model
- EntityComboBoxModel.Builder.onSelection() renamed onItemSelected().
### is.codion.swing.framework.ui
- EntityApplicationPanel.exiting() and initialized() observer types improved.
- EntityEditComponentPanel.InputFocus.Initial.get() added, falls back to the default focus traversal component, making most usages of Initial.set() redundant.
- EntityPanel.EntityPanelFocusTraversal policy added, to prevent JTabbedPane from messing with the focus when navigating using the keyboard.
- EntityApplicationPanel.LEGACY_PREFERENCES now false by default and deprecated for removal.
- EntityEditPanel.Config.confirmInsert(), confirmUpdate() and confirmDelete() added along with CONFIRM_INSERT, CONFIRM_UPDATE and CONFIRM_DELETE configuration properties, related refactoring.
- EntityTablePanel.Config.confirmDelete() added along with CONFIRM_DELETE configuration property.
- EntityTablePanel.onValidationException() removed, unused, onException() only called on delete.
- EntityEditPanel now focuses the first invalid attribute field on validation exception.
- EntityTablePanel, mnemonics removed from EDIT and ADD toolbar controls, accessible via shortcut keys.

## 0.18.64
### is.codion.common.reactive
- DefaultObserver now abstract, renamed AbstractObserver.
- Conditional bug fixed, now works with arrays using deepEquals().
- Observable.is() bug fixed, now works with arrays using deepEquals().
- DefaultValueChange.equals() bug fixed, now works with arrays using deepEquals().
- Value.map() renamed update().
### is.codion.common.utilities
- Exceptions.runtime() without unwrap added.
### is.codion.swing.common.ui
- CheckBoxValue removed, related refactoring.
- DefaultToggleButtonBuilder, AbstractToggleMenuItemBuilder bug fixed, ObservableStateLink added, now sets initial value.
- Control.enabled() now returns Optional, AbstractControl, unnecessary enabledObserver no longer created, unnecessary overload of getValue() removed.
- AbstractDialogBuilder bug fixed, now handles null frame icon.
- FilterTableCellEditor.Builder.resizeRow() added for overriding the default table setting.
- AbstractComponentBuilder.enableModifiedIndicator() added.
- DefaultFilterTableCellRenderer no longer sets JComboBox.isTableCellEditor, not required due to Enter key handling, value changes now visible when using arrow keys.
- DefaultValidIndicatorFactory renamed BackgroundColorValidIndicatorFactory, related refactoring.
- ModifiedIndicatorFactory now service based, SwapColorsModifiedIndicatorFactory added, related refactoring.
- FilterTableCellEditor.Builder.configure() added, for configuring custom components, related refactoring.
- DefaultFilterTableCellEditor bug fixed, now consumes the Enter key event after stopping editing.
- FilterTableCellEditor.CLICK_COUNT_TO_START configuration value added.
- FilterTableCellEditor.Builder.shouldSelectCell() added, default consistent with DefaultCellEditor.
- DefaultFilterTableCellEditor.componentValue() now synchronizes on the inputComponent.
- FilterTableCellEditor.Factory.create() return type now FilterTableCellEditor.
- FilterTableHeaderRenderer.Factory.create() FilterTableColumn parameter replaced with column identifier.
- FilterTableCellEditor.Factory.create() table parameter added, related refactoring.
- NumberField now handles BigInteger, Components.bigIntegerField() added.
- FilterTableCellEditor.factory() added along with DefaultFilterTableCellEditor.DefaultFactory, FilterTable now provides default editors for a bunch of column types.
### is.codion.framework.domain
- Attribute.Type.isBigInteger(), EntityType.bigIntegerAttribute() and bigIntegerColumn() added.
### is.codion.framework.db
- EntityConnection.queryCache() renamed cacheQueries().
### is.codion.framework.db.local
- DefaultLocalEntityConnection, DefaultLocalEntityConnectionProvider, minor logging improvements.
### is.codion.framework.model
- AbstractEntityEditModel, DefaultEntitySearchModel, minor logging improvements.
### is.codion.swing.framework.model
- DefaultEntityComboBoxModel, minor logging improvements.
### is.codion.swing.framework.ui
- EntityTableExportModel.all() added, EntityTableExportPanel all/selected radio button setup improved.
- EntityApplicationPanel, EntityPanel, EntityEditPanel, EntityTablePanel initialization logging added.
- EntityComponents.bigIntegerField() and EntityEditComponentPanel.createBigIntegerField() added.
### is.codion.plugin.flatlaf
- is.codion.plugin.flatlaf module now service only, look and feels moved to a new is.codion.plugin.flatlaf.lookandfeels module.
### is.codion.plugin.flatlaf.intellij.themes
- Solid Cherry, Hard Hacker, Dark Ubuntu, Autumn, Iceberg, Copilot and Pink As Heck IntelliJ themes added.

## 0.18.63
## is.codion
- Service configuration error handling bug fixed, ServiceConfigurationError does not always have a cause.
### is.codion.common.reactive
- AbstractValue.setAndNotify() bug fixed, change event no longer triggered when nullValue set.
- Value.locked() added.
- Value.changed() added, along with Value.Change.
- Conditional no longer implements Consumer.
- Value.Change renamed ValueChange and moved up to package level, factory method added.
- DefaultValueChange moved up to package level, implements equals() and hashCode().
- DefaultValue.DefaultBuilder listener management improved, conditional listeners included.
### is.codion.common.utilities
- Exceptions.runtime() resulting RuntimeException now uses the stacktrace from the cause.
### is.codion.common.model
- DefaultConditionModel, caseSensitive now included in locked state.
### is.codion.swing.common.model
- DefaultListSelection.DefaultItems.getValue() bug fixed, now excludes invalid indexes.
### is.codion.swing.common.ui
- AbstractComponentBuilder.popupControls() bug fixed, on longer creates submenu for Controls without a caption.
- FilterTable.Builder.columnToolTips() added.
- FilterTable.Builder.filterComponents() identifier parameter added.
- ColumnConditionPanel.ConditionComponents method now have default implementations.
- DefaultFilterTableCellEditor.DefaultCellEditable, edit no longer started if modifier buttons are present.
- SVGIcon added, replaces Ikonli dependency, icon handling simplified.
- FilterTable.createCopyColumn() renamed createCopyColumnControl().
- AbstractComponentValueBuilder.createComponentValue() renamed createValue().
- ComponentValueBuilder, a few missing listener and consumer methods added.
- AbstractComponentValueBuilder, listener management now consistent with DefaultValue.DefaultBuilder.
- FilterTable.FilterTableHeader removed, now uses default JTableHeader toolTip functionality, COLUMN_TOOL_TIPS configuration value added.
- FilterTable.Builder.paintRemainingRows() added along with PAINT_REMAINING_ROWS configuration value.
- SVGIcon.size() added.
- DefaultIcons, logo special handling removed, refactoring.
- SVGIcon now concrete class, extends ImageIcon.
- Logos removed.
- AbstractDialogBuilder icon now defaults to JFrame owner icon.
- Icons renamed SVGIcons.
- FlexibleGridLayout bug fixed, now behaves the same as GridLayout when distributing extra space.
- TreeBuilder added.
- FilterList.Builder.dropMode() and dragEnabled() added
- FilterTable.Builder.dropMode() added.
- FilterTable.PAINT_REMAINING_ROWS now false by default.
### is.codion.framework.model
- AttributeConditionModel and ColumnConditionModel added.
- DefaultEntityConditionModel, temporal equal precision adjustment now half-open interval based.
### is.codion.swing.framework.ui
- EntityConditionComponents.createEqualForeignKeyField(), combo box model only populated if it hasn't been already.
- EntityConditionComponents, attribute constructor parameter removed.
- EntityTablePanel.Config.conditionComponents() attribute parameter removed.
- EntityTablePanel.Config.filterComponents() added.
- EntityTablePanel bug fixed, ControlKeys.COPY_CONTROLS did not contain COPY_COLUMN.
- EntityTablePanel, export control moved out of popup copy submenu, icon added.
- FrameworkMessages.copyTableWithHeader() removed, moved to EntityTablePanel i18n messages.
- EntityApplicationPanel, modified warning improved, message now includes modified attributes, panel activated and modified input field focused.
- EntityEditPanel, modified warning improved, message now includes modified attributes, modified input field focused.
- EntityEditComponentPanel.setComponentBuilder() now protected and final, providing an entry point for custom component integration.
- FrameworksIcons.FRAMEWORKS_ICON_CLASSNAME renamed FRAMEWORK_ICONS.
- FrameworkIcons.color() removed.
- EntityTableExportModel.populate() bug fixed, now handles missing attributes.
- EntityTableExportModel.ExportTreeModel.showHidden() added, related refactoring.
- ExportTreeModel refactored from EntityTableExportModel and renamed EntityTableExportTreeModel.
- EntityTableExportTreeModel, showHidden no longer resets tree model.
- EntityTableExportTreeModel.hideExcluded() and showExcluded() added, related refactoring.
- EntityTableExportPanel, attributes can now be reordered using drag'n drop.

## 0.18.62
### is.codion.common.reactive
- ValueList.sort() moved up to ValueCollection.
- State.contains(), resulting state now serves as GC anchor for the link.
- Conditional.OnCondition removed, related refactoring.
- Conditional.accept() renamed consume().
- DefaultObserver moved to observer package, public with protected notifyListeners().
- Observer.when() now returns a new conditional Observer.
- Value.Builder.when() and State.Builder.when() added.
- State.Builder.group() added.
- Observer.when() default implementations removed.
- AbstractValue, ValueObserver added, no longer depends on Event.
- DefaultObservableState, StateObserver added, no longer depends on Event.
### is.codion.common.utilities
- Exceptions added, with runtime wrapping and unwrapping.
### is.codion.swing.common.ui
- AbstractComponentBuilder.label(Consumer) now builds and sets label right away.
- DefaultInputPanelBuilder now uses the label from AbstractComponentBuilder if specified.
- ColumnConditionPanel.createComponents() bug fixed, locked state validation was disabled a bit too late.
- FilterTableCellRenderer.Configurer renamed Customizer.
- ExceptionDialogBuilder, RuntimeException no longer a wrapping exception by default.
- FilterTable.copyToClipboard() bug fixed, only included selected columns, even when column selection was not enabled.
- FilterTable.copySelectedCell(), copySelectedColumn() and copyToClipboard() renamed copyCell(), copyColumn() and copyRows().
- ImagePane, a few potential divide by zero errors prevented.
- ImagePane.Builder.nullable() added, default true.
- ImagePane.Builder.navigationCorner() added along with NavigationCorner enum and NAVIGATION_CORNER configuration value.
- ExceptionDialogBuilder unwrapping functionality removed.
### is.codion.framework.domain
- AttributeValidator added along with ValueAttributeDefinition.Builder.validator().
- EntitySerializer bug fixed, key deserialization now fails if attribute is not found.
- EntitySerializer bug fixed, composite key deserialization now fails if attribute is not found.
- DefaultEntityDefinition now throws exception in case a derived attribute cycle is detected.
### is.codion.framework.db.local
- SelectQueries.defaultAttributesCache removed, redundant, now uses EntityDefinition.Attributes.selected().
- LocalEntityConnection.limitForeignKeyReferenceDepth() renamed limitReferenceDepth(), related renaming.
- LocalEntityConnection.LIMIT_FOREIGN_KEY_REFERENCE_DEPTH renamed to LIMIT_REFERENCE_DEPTH.
- BufferedEntityResultIterator added, populates foreign keys in batches when iterating.
- DefaultLocalEntityConnection.iterator() now uses buffered iterator when select includes foreign keys.
- LocalEntityConnection.iteratorBufferSize() added along with ITERATOR_BUFFER_SIZE configuration value.
### is.codion.framework.model
- DefaultEntityExport.addToRow() bug fixed, did not include empty values for null foreign keys.
- EntityExport.Settings replaced with ExportAttributes, related refactoring.
- EntityExport.Builder steps reordered.
- DefaultEntityExport now restricts selected attributes to those included in the export, caching improved, related refactoring.
- EntityExport, entities provided by iterator used directly, Builder.EntitiesStep.keys() added, entities queried.
- DefaultEntityExport now automatically selects source values for derived attributes.
### is.codion.swing.framework.model
- EntityTableExportModel refactored.
- EntityComboBoxModel.find(key) removed, select(key) validates type.
- EntityTableExportModel bug fixed, foreign key node not changed when included.
### is.codion.swing.framework.ui
- EntitySearchField bug fixed, search can no longer be triggered while search is ongoing.
- EntitySearchField, ESC key now cancels current search and all typed keys are consumed while search is ongoing.

## 0.18.61
### is.codion.common.reactive
- State.contains(ValueSet, value) added.
- Observer.when() added along with Conditional and OnCondition.
- State.present() refactored.
- ValueList.sort() added.
### is.codion.common.model
- FilterModel.FilteredItems now extends Observable.
- TableConditionModel.optional() removed.
- FilterModel.Builder.included() renamed include(), IncludedPredicate renamed IncludePredicate.
### is.codion.swing.common.model
- DefaultFilterComboBoxModel bug fixed, selection event now triggered when the selected item gets replaced during refresh.
### is.codion.swing.common.ui
- FilterComponentFactory renamed FilterComponents, now a singleton.
- ColumnConditionPanel.ComponentFactory renamed ConditionComponents.
- FilterTable.Builder.cellRendererFactory(), headerRendererFactory(), cellEditorFactory() and summaryValuesFactory() renamed cellRenderers(), headerRenderers(), cellEditors() and summaryValues().
- FilterTable.Builder.filterPanelFactory() renamed filterPanel().
- ComponentValueBuilder.validIndicatorFactory() and modifiedIndicatorFactory() renamed validIndicator() and modifiedIndicator().
- DefaultProgressWorkerDialogBuilder, minor refactoring.
- FilterTableHeaderRenderer.FOCUSED_COLUMN_INDICATOR now false by default.
- DefaultFileSelectionDialogBuilder.selectFileToSave() bug fixed, file extension now handled correctly in case file exists.
- DefaultFileSelectionDialogBuilder, english file_exists i18n value too long for dialog title, shortened. 
### is.codion.framework.domain
- ColumnConditionFactory and ForeignKeyConditionFactory renamed ColumnConditions and ForeignKeyConditions.
- DerivedValue.get() renamed from().
### is.codion.framework.model
- EntityQueryModel.SelectAttributes.included() and excluded() added.
- EntityTableModel.queryModel() renamed query().
- EntityTableConditionModel now extends TableConditionModel.
- EntityQueryModel, additional conditions moved to EntityTableConditionModel.
- EntityQueryModel.conditionChanged() moved to EntityTableConditionModel.modified().
- EntityTableConditionModel.AdditionalConditions added along with additional().
- EntityTableConditionModel.conjunction() added, where() and having() conjunction parameters removed.
- EntityTableConditionModel.Builder added, factory methods removed.
- EntityTableConditionModel renamed EntityConditionModel.
- EntityConditionModel.Builder.conditionModelFactory() renamed conditions().
- EntityConditionModelFactory renamed EntityConditions.
- EntityConditions.conditionModel() renamed condition().
- EntityConditionModel bug fixed, get(Column<T> column) reintroduced, required for type inference.
- EntityEditModel.EditorValue.original() added.
- EntityExportModel refactored from EntityTableExportModel, related refactoring.
- EntityExportModel.EntityNode.sort() added.
- EntityExportModel.ForeignKeyNode.isCyclicalStub() renamed expandable().
- EntityExportModel.Exporter added, DefaultEntityExportModel, minor refactoring.
- EntityExportModel refactored into EntityExport and EntityExport.Settings.
- EntityExport.Settings.Attributes added.
- DefaultEntityExport.addToHeader() bug fixed, now uses correct entity definition when looking up the caption, DefaultEntityExportTest added.
- DefaultEntityExport logger added, record not found exception handling improved.
### is.codion.swing.framework.model
- SwingEntityConditionModelFactory renamed SwingEntityConditions.
### is.codion.swing.framework.ui
- EntityTablePanel bug fixed, status message now updated correctly when all items are filtered.
- EntityTablePanel limit status message improved.
- EditComponentFactory renamed EditComponent, related renaming.
- EntityTableCellRendererFactory renamed EntityTableCellRenderers.
- EntityTablePanel.Config.conditionPanelFactory() renamed conditionPanel().
- EntityEditPanel.InsertCommand, UpdateCommand and DeleteCommand.Builder.execute() added.
- EntityTableExportModel bug fixed, now reloads configuration when files are saved or refreshed.
- EntityTableExportPanel bug fixed, unselected foreign key attributes with selected children can now be moved.
- EntityTableExportPanel, intermittent index out of bounds during multiple item move bug fixed, indexes now sorted, order not guaranteed by getSelectionPaths().
- EntityTableExportModel foreign key nodes now indicate the number of selected child attributes.
- EntityTableExportModel.sortAttributes() ClassCastException bug fixed.

## 0.18.60
### is.codion.common.reactive
- ObservableValueCollection.containsOnly() and containsNone() added.
### is.codion.swing.common.model
- NullableToggleButtonModel.next() renamed toggle().
- NullableToggleButtonModel now extends ToggleButtonModel.
- FilterComboBoxModel.Builder.select() added.
- NullableToggleButtonModel moved to NullableCheckBox and renamed NullableCheckBoxModel, no longer public.
### is.codion.swing.common.ui
- ListBuilder moved to FilterList.Builder, FilterList.builder() added, related refactoring.
- Components.list() removed.
- FilterTable.Builder.cellRenderer() now consumer based, with columnClass parameter.
- FilterTableCellRenderer.UISettings column identifier type parameter added.
- FilterTableCellRenderer.UISettings.background() filterEnabled parameter removed, identifier and tableModel added.
- DefaultFilterTableCellRenderer typo fixed.
- FilterTableCellRenderer.SET_BORDER configuration value added.
- FilterTable.selectSearchResult() cell focus simplified.
- NullableCheckBox bug fixed, now works as cell editor, simplified.
- DefaultFileSelectionDialogBuilder now adds selected file extension to filename, related refactoring.
- Utilities.expandAll() and collapseAll() removed.
- Utilities.parentOfType(), parentWindow(), parentFrame(), parentDialog() and disposeParentWindow() removed.
- Ancestor added.
- Utilities.systemLookAndFeelClassName() moved to LookAndFeelEnabler, systemOrCrossPlatformLookAndFeelEnabled() removed.
- FilterTableCellRenderer.Builder.toolTipData() replaced with toolTip() function.
- FilterTableCellRenderer.Configurer added along with Builder.configurer(), simplified and refactored.
- FilterTableCellRenderer.Factory.create() table model parameter replaced with table.
- FilterTableHeaderRenderer.Factory.create() table model parameter replaced with table.
- ComponentBuilder.popupControls(BiConsumer<C, ControlsBuilder>) added, popupMenuControl() and popupMenuControls() renamed popupControl() and popupControls().
- DefaultCommandControl, minor refactoring.
### is.codion.framework.domain
- EntityType.define() and AttributeDefiner.define() renamed as().
- DerivedAttributeDefinition.sources() renamed attributes().
- DerivedValue.get(), SourceValues parameter renamed values.
### is.codion.framework.db.local
- DefaultEntityQueries.update() bug fixed, buggy modified check removed, caller is responsible for providing a modified entity.
- EntityResultPacker, minor refactoring, transient attributes are never derived.
### is.codion.framework.model
- EntityEditModel.EntityEditor.Modified.attributes() added.
### is.codion.swing.framework.model
- EntityComboBox.Builder.select() added.
- EntityComboBoxModel.Builder.filter() added.
### is.codion.swing.framework.ui
- EntityTableExportModel bug fixed, incorrect i18n keys fixed.
- EntityTableCellRenderer renamed EntityTableCellRendererFactory.
- EntityTablePanel.Configuration.cellRenderer() now consumer based.
- EntityTableExportPanel, attribute ordering implemented.
- EntityTableExportModel, attribute ordering included in json.
- EntityTableCellRendererFactory.create() now final, protected Swing specific create() added.
- EntityTableExportPanel bug fixed, attribute ordering now works correctly.
- EntityTableExportPanel, configuration file management implemented.
- EntityTableExportPanel, dialog size added to user preferences.
- EntityEditComponentPanel, components for derived attributes now disabled by default.
- EntityTableExportPanel bug fixed, save now possible with no configuration file selected as well as saving preferences.
- EntityTableExportModel no longer saves the current export configuration to preferences.
- EntityTableExportPanel now collapses unselected nodes when applying configuration.
- EntityTableExportPanel, only selected nodes can be moved, ALT-space toggles one level of foreign key items.
- EntityTableExportPanel UI reorganized, help button added, related refactoring.
- EntityTableExportModel, entity type added to json, validated on open file, related refactoring.
- EntityTableExportPanel, clear control added to configuration file combo box popup menu.
- EntityTablePanel, export panel now initialized lazily.
- EntityExportPanel refactored, no longer modal, model now handles all preferences.
- EntityTableExportModel, record not found exception handling improved.
- EntityTableExportPanel bug fixed, now expands tree on initialization, help improved.

## 0.18.59
### is.codion.common.model
- DefaultFilterModelItems.replace() bug fixed, now uses ItemsListener.inserted() and updated() instead of changed().
### is.codion.common.utilities
- TypeReference moved from domain module.
- ProxyBuilder.of() overloaded with TypeReference.
### is.codion.common.rmi
- SerializationFilterDryRun no longer includes primitives in output.
- SerializationFilterDryRun now appends exclude all to output.
### is.codion.common.model
- FilterModel.Refresher.exception() observer removed, related refactoring.
### is.codion.swing.common.model
- DelayedAction.Performer now ActionListener instead of Action.
- AbstractRefreshWorker onRefreshException handler parameter added.
- FilterTableModel.editor() added.
- DefaultFilterListModel.ListModelAdapter.updated() bug fixed, missing fireIntervalAdded() added.
### is.codion.swing.common.ui
- LookAndFeelSelectionDialogBuilder.allowInstalled() added along with ALLOW_INSTALLED configuration property.
- ImagePanel can now have multiple overlays.
- FilterTable.copySelectedColumn() added along with ControlKeys.COPY_COLUMN.
- FilterTableCellRenderer.Builder.focusedCellIndicator() added.
- FilterTableHeaderRenderer added, now indicates the focused column with a darkened header, FOCUSED_COLUMN_INDICATOR configuration property added.
- FilterTable.Builder.headerRendererFactory() added.
- DefaultFilterTableColumnModel.DefaultColumnSelection now updates lead and anchor indexes when adjusting.
- ImagePanel renamed ImagePane.
- ImagePane public api improved.
- Utilities.link() removed.
- DefaultFilterTableHeaderRenderer bug fixed, focused column indicator now shown while selection is adjusting.
- ImagePane bug fixed, ByteArrayComponentValue.optional() now returns an empty Optional when the byte array is empty.
- TextFieldPanel.maximumLength can now be 0, for consistency.
### is.codion.framework.domain
- DerivedValueStep.value() renamed DerivedWithStep.with().
- DenormalizedAttributeStep.attribute() renamed DenormalizedUsingStep.using().
- DomainModel.add(EntityDefinition) bug fixed, no longer validates entity domain, prevented selective composition, docs updated.
- DomainModel composition improved, Entities.Configurable.add(entities, entityTypes) added, dependencies now automatically included.
- ValueAttributeDefinition, formatting related things moved back to AttributeDefinition.
- AttributeDefinition.nullable() moved to ValueAttributeDefinition and ForeignKeyDefinition.
- AttributeDefinition.defaultValue() moved to ValueAttributeDefinition.
- ForeignKeyDefinition.nullable() removed, EntityValidator.nullable() handles it.
- DefaultEntityDefinition refactored, builders no longer required internally.
- Column.Converter.fromColumnValue() and toColumnValue() renamed fromColumn() and toColumn().
### is.codion.framework.model
- EntityTableModel.EntityTableEditor added along with AbstractEntityTableModel.AbstractAbstractEntityTableEditor.
- AbstractEntityTableModel.replaceEntities() removed, now relies on FilterModel.Items.replace() instead.
- EntityTableModel.refreshTask() added along with RefreshTask, for async refreshing of entities.
- AbstractEntityTableModel.refresh(keys) implementation removed.
### is.codion.swing.framework.model
- SwingEntityTableModel.SwingEntityTableEditor added.
- SwingEntityTableModel, table editing now FilterTableModel.Editor based.
- SwingEntityTableModel.refresh(keys) added, runs async on EDT.
### is.codion.swing.framework.ui
- EntityTablePanel.Config.columns() added.
- EntityPopupMenu, string values now surrounded by quotes, for spotting leading and trailing spaces. Clipboard action now includes full values.
- EntityTablePanel.ControlKeys.COPY_COLUMN added.
- EntityTablePanel bug fixed, filter and condition panels now scrolled correctly when initially shown.
- EntityPanel, now includes an empty border by default, with a top inset, Config.border().
- EntityPanel.mainPanel() renamed initializeMainPanel(), now throws exception if called more than once,  createMainComponent() renamed initializeMainComponent.
- EntityPanel.mainPanel() reintroduced.
- EntityComponents bug fixed, no longer assumes all attributes are ValueAttributeDefinition based.
- EntityPanel.mainPanel() and initializeMainPanel() combined in defaultPanel().
### is.codion.tools.monitor.ui
- ServerMonitorPanel memory usage display improved, server reachability status shown.
- ClientMonitorPanel bug fixed, filter panel now scrolled correctly when initially shown.

## 0.18.58
### is.codion.common.reactive
- is.codion.common.core renamed is.codion.common.reactive.
- AbstractValue now relies on Objects.deepEquals(), now handles arrays correctly.
### is.codion.common.utilities
- is.codion.common.utilities split from is.codion.common.core.
- is.codion.plugin.jul.proxy, is.codion.plugin.log4j.proxy, is.codion.plugin.logback.proxy META-INF service definition filename fixed.
- LoggerProxy.getLogLevel() and setLogLevel() overloaded with logger name.
- LoggerProxy.loggers() added.
- LoggerProxy.NULL_PROXY renamed NONE, related refactoring.
- LoggerProxy.rootLogger() added, getLogLevel() and setLogLevel() removed.
### is.codion.tools.jul.classpath
- ClasspathConfiguration split from is.codion.plugin.jul.proxy module.
### is.codion.tools.swing.robot
- is.codion.tools.swing.robot migrated from is.codion.plugin.swing.robot.
### is.codion.tools.swing.mcp
- is.codion.tools.swing.mcp migrated from is.codion.plugin.swing.mcp.
### is.codion.swing.common.model
- FilterTableModel.Builder.refresh() added.
### is.codion.swing.common.ui
- ImagePanel migrated from is.codion.plugin.imagepanel module, which has been removed.
- ImagePanel overlay painter now receives the panel instead of just the graphics context.
- ImagePanel no longer opaque by default.
- FilterTableCellRenderer.Builder.component() added.
- ImagePanel refactored, ComponentValue now byte array based.
- ComponentBuilder.ancestorListener() added.
- ComponentBuilder.hierarchyListener() added.
- ImagePanel.resetView() renamed reset().
- LogLevelPanel added.
- ImagePanel.autoResize() added.
- LogLevelPanel refactored to be able to use any provided LoggerProxy instance.
- LogLevelPanel, filter field added, minor refactoring.
- ImagePanel bug fixed, overlay now receives the Graphics2D context along with the ImagePanel.
### is.codion.framework.domain
- ValueAttributeDefinition added, related refactoring.
### is.codion.framework.db.core
- EntityConnection.Select.Builder.include() and exclude() added, related refactoring.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.insertSelect() and updateSelect() now always include all inserted or updated attributes in the returned entities, lazy loaded as well.
### is.codion.framework.json.db
- SelectSerializer and UpdateDeserializer improved.
### is.codion.framework.json.domain
- ColumnConditionDeserializer and EntityDeserializer improved.
### is.codion.framework.model
- EntityQueryModel.SelectAttributes.included() and excluded() renamed include() and exclude(), defaults() added.
### is.codion.framework.server
- is.codion.framework.server module now requires is.codion.tools.jul.classpath.
- is.codion.framework.server module transitive requires for is.codion.framework.db.rmi removed.
- EntityServerAdmin, detailed logging configuration methods added.
### is.codion.swing.framework.ui
- EntityApplicationPanel, advanced logging configuration added.
### is.codion.tools.monitor.ui
- ServerMonitorPanel now provides detailed server logging configuration via LogLevelPanel.

## 0.18.57
### is.codion.common.core
- Serializer.deserialize() overloaded with InputStream.
### is.codion.common.db
- Procedure and Function argument renamed parameter.
### is.codion.common.rmi
- SerializationFilter.readFileWhitelistItems() bug fixed, now respects list item order.
- SerializationFilter.fromPatterns() and fromFile() now appends exclude all if missing.
- ServerAdmin.serializationFilterPatterns() added. SerializationFilterFactory refactored.
- SerializationFilterDryRun refactored, now writes output on jvm shutdown.
- SerializationFilterDryRun periodic flushing implemented.
### is.codion.swing.common.model
- DelayedAction added.
### is.codion.swing.common.ui
- FrameBuilder.iconImage() and iconImages() added.
- FrameBuilder.componentListener() added.
- DefaultProgressWorkerDialogBuilder now uses DelayedAction.
### is.codion.framework.domain
- DomainType.entityType() overloaded with Class<?> as resource base class.
### is.codion.framework.json.domain
- EntityObjectMapper, methods for registering procedure and function argument and return types added, for serialization.
- EntityObjectMapper, method for registering report parameter type added, for serialization.
- EntityObjectMapper now only registers parameter types for procedures, functions and reports.
### is.codion.framework.db.core
- EntityConnection.report() reportParameters renamed parameter.
### is.codion.framework.servlet
- EntityService.FunctionHandler and ProcedureHandler.json() added.
- EntityService.deserialize() removed, Serializer.deserialize() used instead.
- EntityService.JSON (default true) and SERIALIZATION (default false) configuration properties added, other properties renamed.
- EntityService.ReportHandler.json() added.
- EntityService.deserialize() reintroduced, proper location for security note.
- EntityService, json function, procedure and report handlers now return java serialized results.
### is.codion.framework.db.http
- JsonHttpEntityConnection, JSON based function and procedure execution added.
- HttpEntityConnection.JSON default back to being true.
### is.codion.swing.framework.ui
- EntityTablePanel now uses DelayedAction when displaying the refresh progress bar.
- EntitySearchField now uses DelayedAction when displaying the search progress bar, PROGRESS_BAR now default search indicator.
### is.codion.plugin.jul.proxy
- ClasspathConfiguration added.
### is.codion.tools.monitor.ui
- ServerMonitorPanel, serialization filter pattern view added.
### is.codion.tools.generator.model
- DomainGeneratorModel.COMBINED_SOURCE_DIRECTORY default now empty.

## 0.18.56
### is.codion.common.core
- TaskScheduler.Builder.name() added, documentation section added.
- LocaleDateTimePattern.TIME_PATTERN, DATE_PATTERN and DATE_TIME_PATTERN added.
- AbstractValue.notifyListeners() renamed notifyObserver().
### is.codion.common.db
- DefaultDatabaseConnection bug fixed, rollbackTransaction() and commitTransaction() no longer set the flag if exceptions occur.
- DatabaseConnection removed, related refactoring.
### is.codion.common.server
- ServerConfiguration.objectInputFilterFactoryRequired() added along with OBJECT_INPUT_FILTER_FACTORY_REQUIRED configuration value, default true.
- AbstractServer now throws exception on startup if a required object input filter factory is missing.
### is.codion.swing.common.model
- ProgressWorker refactored, onStarted listener now guaranteed to run.
- JsonPreferencesStore bug fixed, proper atomic move implemented for windows.
### is.codion.swing.common.ui
- FilterTable bug fixed, now sets initial filter view after columns have been initialized, for the horizontalAlignment.
- FilterTableCellEditor.Builder.clickCountToStart() added.
- DefaultFilterTableCellEditor bug fixed, JCheckBox based editor did not paint selection background, added some DefaultTableCellEditor behaviour.
- DefaultFilterTableCellEditor, stop edit action listeners added.
- Cursors removed.
- DefaultFilterTableCellRenderer now provides default formatters for the most common temporal types.
### is.codion.framework.domain
- EntityType bug fixed, define(List) parameter type changed to List<? extends AttributeDefinition.Builder<?, ?>>.
- AttributeDefinition.TIME_FORMAT, DATE_FORMAT and DATE_TIME_FORMAT removed.
- ColumnTemplate improved, no longer extends Function, input type same as output type, add() method added for chaining.
### is.codion.framework.db.local
- DefaultLocalEntityConnectionProvider.description() no longer automatically converts database name to upper case.
- BasicFormatterImpl moved from ui and renamed QueryFormatter.
- DefaultEntityQueries now returns formatted queries.
- LocalEntityConnection.database() added.
### is.codion.framework.db.rmi
- Test coverage improved.
### is.codion.framework.db.http
- AbstractHttpEntityConnection bug fixed, now uses a single threaded executor.
- AbstractHttpEntityConnection no longer uses a threaded executor, runs everything synchronously. Synchronization now surrounds exception handling, DefaultHttpEntityConnection and JsonHttpEntityConnection refactored accordingly. Test coverage improved.
- AbstractHttpEntityConnection no longer logs InterruptedException, which happens when queries are cancelled.
- HttpEntityConnection.Builder.clientVersion() added.
### is.codion.framework.server
- EntityService bug fixed, class cast exception on deserialize fixed.
- LocalConnectionHandler.lastAccessTime now volatile.
- LocalConnectionHandler now uses TaskScheduler instead of executor.
### is.codion.framework.lambda
- LambdaEntityHandler bug fixed, UPDATE added to operations without return value.
- Lambda module removed, worked fine for read operations, but didn't really make sense with writing and transactions.
### is.codion.swing.framework.ui
- EditAttributePanel bug fixed, update no longer enabled if no entity is modified.
- EntityTablePanel.Config.surrendersFocusOnKeystroke() added.
- EntityTablePanel.ControlKeys.EDIT_SELECTED_ATTRIBUTE renamed EDIT_ATTRIBUTE.
- EntityApplication.connectionInfoUpperCase() added along with CONNECTION_INFO_UPPER_CASE configuration value added.
- EntityEditPanel, EntityTablePanel, dependency view handling unified and moved to EntityDependenciesPanel, now ProgressWorker based.
- EntityTablePanel no longer sets the wait cursor while refreshing, sometimes persisted on table header after refresh.
### is.codion.tools.generator.domain
- DomainSource bug fixed, domain test imports fixed for api/impl.
- DomainSource newline usage now consistent.
### is.codion.tools.generator.panel
- DomainGeneratorPanel, source directory selection now starts in working dir.
### is.codion.tools.loadtest.core
- LoadTest.pauseOnException() added.
- Scenario.Builder.pause(Predicate) added along with Scenario.pause(Exception).
- LoadTest.Scenario moved up to package level, Builder.PerformerStep added.
- LoadTest, major refactoring.
### is.codion.tools.loadtest.model
- LoadTestModel, some renaming.
- DefaultLoadTest bug fixed, exception column now with correct type.
### is.codion.tools.loadtest.ui
- LoadTestPanel, check box for pause on exception added.
- LoadTestPanel UI overhaul, exception view improved.
- LoadTestPanel UI overhaul continued, scenario configuration panel improved.
### is.codion.framework.servlet
- EntityService handles clientVersion header parameter.
### is.codion.tools.monitor.ui
- ClientInstanceMonitorPanel, log tree removed.

## 0.18.55
### is.codion.common.core
- User.MAXIMUM_USERNAME_LENGTH and MAXIMUM_PASSWORD_LENGTH configuration values added.
- DefaultUser, serialization simplified, minor refactoring.
### is.codion.common.model
- UserPreferences.PREFERENCES_LOCATION configuration value added, for overriding the default preferences file location.
### is.codion.common.rmi
- SerializationFilterFactory, configuration properties added for JEP 290s maxBytes, maxArray, maxDepth and maxRefs parameters, values automatically prepended to filter config.
- SerializationFilterFactory.SERIALIZATION_FILTER_MAX_REFS default increased to 1.000.000.
- ServerConfiguration.AUXILIARY_SERVER_FACTORY_CLASS_NAMES and OBJECT_INPUT_FILTER_FACTORY_CLASS_NAME renamed AUXILIARY_SERVER_FACTORIES and OBJECT_INPUT_FILTER_FACTORY, related renaming.
### is.codion.swing.common.model
- NullableToggleButtonModel, iteration order changed to false -> null -> true.
### is.codion.swing.common.ui
- NullableCheckBox, null icon improved, now uses a dash instead of square.
- DefaultFilterTableCellRenderer bug fixed, no longer sets the foreground of boolean renderer, messed up null icon rendering for some look and feels.
- NumberField.Builder and TemporalField.Builder.maximumLength() now throw UnsupportedOperationException.
- FilterTable.Builder.cellEditable() added.
- FilterTableCellRenderer.Builder.renderer(TableCellRenderer) added, for the ability to wrap standard cell renderers.
- DefaultFilterTableCellRenderer refactored and simplified.
- DefaultFilterTableCellRenderer.updateUI() bug fixed, now updates the wrapped renderer UI as well.
- DefaultProgressWorkerDialogBuilder refactored to simplify dialog closing, ProgressWorker onDone() is guaranteed to be called.
- ProgressWorkerDialogBuilder.delay() added along with configuration properties.
- ProgressWorkerDialogBuilder, show and hide delay defaults reduced to 350ms and 800ms.
- FilterComponentFactory, now follows the default FilterTableCellRenderer horizontal alignment.
### is.codion.plugin.swing.robot
- Narrator, frame now sticks to application window, i18n added.
### is.codion.framework.domain
- Entity now sealed.
- EntityDefinition.placeholder(caption) factory method added, for empty placeholder entities.
- Entities.Configurable added along with entities() factory method. DefaultEntities now package private and Entities sealed.
- EntitySelectQuery.Builder.with() and withRecursive() added for CTEs.
- EntityDefinition.placeholder() renamed entity().
- EntitySelectQuery CTE builder fluency improved.
- DefaultEntityDefinition, AbstractAttributionDefinition, comparator now initialized lazily, instead of relying on default values, which could be initialized in a different locale.
### is.codion.framework.domain.db
- SchemaDomain.SchemaSettings.viewPrefix() added.
- SchemaDomain bug fixed, no longer mess up view identifiers, tests improved.
- SchemaDomain now appends 'View' to domain interface names representing views.
### is.codion.framework.db
- EntityConnectionProvider.DESCRIPTION configuration property added, for overriding the default description.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.insert() refactored, now caches information on generated columns.
### is.codion.framework.model
- AbstractEntityEditModel log and error messages fixed.
### is.codion.framework.server
- EntityServerConfiguration.DOMAIN_CLASS_NAMES renamed DOMAIN_CLASSES, related renaming.
- EntityServerConfiguration.CONNECTION_POOL_FACTORY_CLASS renamed CONNECTION_POOL_FACTORY, related renaming.
### is.codion.swing.framework.ui
- KeyboardShortcutsPanel, copy expanded changed to table export, related changes.
- EntityEditComponentPanel.EditorComponent.set(ComponentValue) added, automatically links it to the underlying editor value.
- EntityTablePanel bug fixed, now disables editing for cells based on entities that are neither searchable nor based on small datasets, since a search field can not be automatically instantiated.
- EntityDialogs.DefaultEditAttributeDialogBuilder refactored, EditAttributePanel added, now handles async properly, validation improved.
- EditAttributePanel now sets the validation message as component tooltip.
- InsertUpdateQueryInspector now returns '<unmodified>' instead of a malformed query when the entity is not modified.
### is.codion.tools.generator.domain
- DomainSource now writes a domain unit test.
- DomainSource now excludes and logs attributes based on columns with names which are invalid java identifiers.
### is.codion.tools.generator.model
- DomainGeneratorModel.DOMAIN_PACKAGE now with default 'none' instead of 'no.package' since package is a reserved word.
### is.codion.tools.generator.panel
- DomainGeneratorModel, DomainGeneratorPanel, now support separate source paths for api/impl and combined.
- DomainGeneratorModel, DomainGeneratorPanel, view prefix handling added.
- DomainGeneratorModel, DomainGeneratorPanel, domain unit test handling added.
### is.codion.tools.monitor.ui
- ClientMonitorPanel, created time column format added.

## 0.18.54
### is.codion.common.db
- ConnectionPoolStatistics cleanup and refactoring.
### is.codion.swing.common.ui
- FrameBuilder.alwaysOnTop() and focusableWindowState() added.
### is.codion.framework.domain
- EntityDefinition.Builder.descriptionResource() added.
- AttributeDefinition.Builder.descriptionResource() added.
- DefaultEntityBuilder bug fixed, now initializes primary key column values to null for entities with non-generated primary keys, since the default Entity.exists() predicate relies on the original primary key being null.
- KeyGenerator moved from entity-level to column-level, moved to Column and renamed Generator, related refactoring.
### is.codion.framework.domain.db
- SchemaDomain.SchemaSettings.lowerCaseIdentifiers() added.
### is.codion.plugin.swing.robot
- Controller refactored from SwingMcpServer.
- Narrator and Runner added.
- Narrator.narrator() factory method added.
### is.codion.plugin.swing.mcp
- Repeat and description parameters added to keystroke tool.
- SwingMcpServer now includes narrator.
### is.codion.tools.generator.domain
- DomainSource bug fixed, api package corrected.
- DomainSource, now writes i18n properties files.
- DomainSource.Builder added.
- DomainSource.writeApiImpl() and writeCombined() overwrite parameter added.
- DomainSource, minor improvements, comments and constants.
- DomainSource, further refactoring and improvements, javapoet api usage replacing StringBuilder.
### is.codion.tools.generator.model
- DomainGeneratorModel, now includes lowerCaseIdentifiers setting.
### is.codion.tools.generator.panel
- DomainGeneratorPanel, i18n now configurable.
- DomainGeneratorPanel.USER configuration property added, for skipping the login dialog.
- DomainGeneratorPanel now confirms before overwriting.
- DomainGeneratorPanel.SchemaSettingsPanel, lowerCaseIdentifiers check box added.
- DomainGeneratorPanel, i18n property preview added.

## 0.18.53
### is.codion.common.db
- ResultIterator removed.
### is.codion.common.rmi
- ServerAdmin.serverStatistics() renamed statistics().
### is.codion.common.model
- FilterModel.excluded() renamed filtered().
### is.codion.swing.common.ui
- ComponentBuilder.font(UnaryOperator<Font>) added, which derives the font from the default component font.
- KeyEvents.MENU_SHORTCUT_MASK added (Toolkit.getMenuShortcutKeyMaskEx()), replaces CTRL_DOWN_MASK throughout.
### is.codion.framework.domain
- DefaultEntityValidator removed, validation moved to AbstractAttributeDefinition, EntityValidator now with default method implementations.
- Attribute.Type.isNumerical() renamed to isNumeric().
- DefaultColumnDefinition, Column.SetParameter instances now shared.
- EntityValidator.nullable() redundant type parameter removed.
- DenormalizedAttributeDefinition removed, DerivedAttributeBuilder.DenormalizedBuilder added.
- EntityValidator.validate(entity, attribute) redundant type parameter removed.
- AttributeDefinition.validate() overloaded with nullable parameter.
- EntityValidator bug fixed, now calls AttributeDefinition.validate(entity, nullable), so that the result from a potentially overridden nullable() is used.
### is.codion.framework.db
- DefaultSelect bug fixed, having clause not included in hashCode().
- Select.having() added, related refactoring.
- EntityConnection.iterator() added.
- EntityResultIterator now extends Iterable.
- EntityQueries.instance() renamed factory().
### is.codion.framework.db.local
- LocalEntityConnection.iterator() removed.
### is.codion.framework.db.rmi
- DefaultRemoteEntityConnectionProvider now handles iterator() with RemoteEntityResultIteratorWrapper.
### is.codion.framework.model
- EntityEditModel.EditorValue.validate() added.
- DefaultEntityEditor now updates all attribute valid states when validator is set.
### is.codion.framework.server
- DefaultRemoteEntityConnection, EntityConnection.iterator() implemented with timeouts.
### is.codion.swing.framework.ui
- EntityTableExportPanel refactored, lots of stuff moved to EntityTableExport, which is now called EntityTableExportModel.
- EntityEditPanel.Config.validIndicator() and modifiedIndicator() added.

## 0.18.52
### is.codion.common.core
- LocaleDateTimePattern.createFormatter() renamed formatter().
### is.codion.swing.common.ui
- Windows.sizeWithinScreenBounds() renamed resizeToFitScreen(), now uses the window graphicsConfiguration instead of the default one.
- ProgressWorkerDialogBuilder.onResult(message), title parameter added.
### is.codion.framework.domain
- ColumnCondition.wildcard() added.
### is.codion.framework.json.domain
- ColumnConditionSerializer and ColumnConditionDeserializer bug fixed, now handle wildcard conditions.
### is.codion.framework.db.http
- HttpEntityConnection.JSON configuration value (codion.client.http.json) no longer defaults to true.
### is.codion.framework.lambda
- LambdaEntityHandler bug fixed, PROCEDURE, DELETE_BY_KEY and SET_QUERY_CACHE_ENABLED added to operations without return value.
### is.codion.framework.model
- AbstractEntityEditModel.configureSearchModel() renamed configure().
### is.codion.swing.framework.model
- SwingEntityEditModel.configureComboBoxModel() renamed configure().
### is.codion.swing.framework.ui
- EntityTablePanel, EntityDialogs, minor i18n message improvements.
- EntityTableExportPanel split from EntityTableExport, related refactoring and minor improvements.
- EntityTableExportPanel configuration now included in user preferences.
- EntityTableExportPanel, export to file added.
- EntityTableExportPanel, alt-click toggles attribute inclusion, help text added, minor improvements.
- EntityTableExportPanel, success messages added, minor fixes.
- EntityTableExportPanel now supports cyclical foreign keys.
- EntityTableExportPanel now automatically expands to show selected attributes when initialized.
- EntityTableExport now cleans up the file if export is cancelled.
- EntityTableExportPanel, added save and open configuration.
- EntityTablePanel.ColumnSelection, AutoResizeModeSelection and EditAttributeSelection enums combined into SelectionMode.
- EntityTablePanel.Config.includeExport() added along with INCLUDE_EXPORT configuration property, default false.
- EntityTablePanel, copy expanded rebranded as export.
- EntityTableExportPanel now uses export instead of copy.
- EntityTablePanel bug fixed, includeExport not set in Config copy constructor, tests fixed.

## 0.18.51
### is.codion.swing.common.ui
- FilterTable.Builder.hiddenColumns() added.
- ProgressDialog.northPanel(), westPanel() and eastPanel() renamed northComponent(), westComponent() and eastComponent(), now take JComponent instead of JPanel.
- DefaultFilterTableCellEditor bug fixed, now sets the border from the renderer, like DefaultCellEditor, checkboxes no longer jump around.
- FilterTableCellRenderer.ColorProvider renamed CellColor, color() renamed get().
### is.codion.framework.domain
- DerivedAttributeDefinition.Builder.SourceAttributesStep added.
- Condition.toString(entityDefinition) renamed string() in order to not be confused with toString().
- ForeignKeyDefinition.Builder.attributes() renamed include().
- EntityDefinition.Attributes.updatable() removed.
### is.codion.framework.domain.db
- SchemaDomain.SchemaSettings.viewSuffix(), auditColumnNames() and hideAuditColumns() added.
### is.codion.framework.model
- EntityEditModel.createInsert(), createUpdate() and createDelete() renamed insertTask(), updateTask() and deleteTask().
- EntityEditModel.Settings added.
### is.codion.swing.framework.ui
- EntitySearchFieldPanel.Builder.preferredSearchFieldWidth() added.
- EntityPanel.createMainComponent() bug fixed, mainPanel() got called twice if a detail panel was present, messing up the controls panel, now supplier based.
- EntityTablePanelPreferences bug fixed, now logs json parsing errors instead of crashing.
- EntityApplicationPanel.handleUnsavedModifications() bug fixed, no longer exits on ESC in warning dialog.
- EntityTablePanel.Config.editableAttributes() added.
### is.codion.plugin.swing.mcp
- SwingMcpServer keyboard input simplified.
### is.codion.tools.generator.domain
- DomainSource refactored and improved concerning read-only entities and columns, tests improved.
### is.codion.tools.generator.model
- DomainGeneratorModel.DOMAIN_PACKAGE now with default 'no.package' instead of empty string.
- DomainGeneratorModel.PopulateTask added.
- DomainGeneratorModel now saves schema settings in user preferences.
- DomainGeneratorModel.PopulateTask bug fixed, did not update table model to reflect changes.
### is.codion.tools.generator.ui
- DomainGeneratorPanel now asks for confirmation before saving files.
- DomainGeneratorPanel, dto entities now configurable.
- DomainGeneratorPanel now provides schema settings configuration.

## 0.18.50
### is.codion.common.core
- ValueCollection.optional() now returns an empty Optional if the collection is empty.
- State.present(value) added.
- State.present() parameter now Observable.
### is.codion.common.model
- DefaultConditionModel.DefaultSetCondition.equals() and hashCode() now throw UnsupportedOperationException, in case equalTo() is confused with equals().
- DefaultConditionModel bug fixed, adding wildards no longer breaks case-insensitivity.
- DefaultConditionModel bug fixed, in now works when case-insensitive.
- DefaultConditionModel bug fixed, now adjusts Temporal precision to match the dateTimePattern.
### is.codion.swing.common.model
- DefaultListSelection.SelectedIndexes and DefaultItems.optional() now return an empty Optional in case of empty selection.
- DefaultListSelection.SelectedIndex no longer non-null, returns null instead of -1 in case of empty selection.
### is.codion.swing.common.ui
- ControlIcon.controlIcon(icon) factory method added, when all you have is a single icon.
- ListBoxBuilder.string() renamed formatter().
- FilterTableColumnModel.ColumnSelection added.
- FilterTable.copyToClipboard() now only includes selected columns if column selection is enabled.
- FilterTable, copyCell control now only enabled when a lead selection is present.
### is.codion.framework.domain
- ColumnDefinition.Builder.hasDatabaseDefault() renamed withDefault().
- Column.ColumnDefiner.column(Function<Column, ColumnDefinition.Builder) added, for shared column definition policies.
- Column.ColumnDefiner.auditColumn() and booleanColumn() removed.
- Column.ColumnTemplate moved up to package level.
- AttributeDefinition.Builder.captionResourceKey() and mnemonicResourceKey() renamed to captionResource() and mnemonicResource().
- AttributeDefinition.Builder.captionResource() and mnemonicResource() overloaded to use a specified resource bundle instead of the entity bundle.
- Column.ColumnDefiner.column() parameter changed from Function to ColumnTemplate.
### is.codion.framework.db
- EntityConnectionProvider.description() now returns Optional.
### is.codion.framework.model
- DefaultEntityTableConditionModel bug fixed, now handles column and dateTimeFormat precision mismatch, by using ranges when precision is lacking.
### is.codion.swing.framework.ui
- EntitySearchField bug fixed, now clears selection when an empty field loses focus, only if the selection isn't empty, selection uses Notify.SET, did not play well with ConditionModel.autoEnable.
- EntityPanel.Builder.icon() now ControlIcon based.
- EntityComboBoxPanel.Builder.comboBoxPreferredWidth() renamed preferredComboBoxWidth().

## 0.18.49
### is.codion.common.core
- AbstractValue bug fixed, get() now guaranteed to return a non-null value if a nullValue is specified, as promised by javadoc.
- Observable.isEqualTo() and isNotEqualTo() renamed is() and isNot(), to not be confused with equals().
### is.codion.common.model
- FilterModel, count() renamed to size().
### is.codion.swing.common.model
- FilterComboBoxModel.Builder.onSelection() added.
- FilterComboBoxModel.Builder.refresh() added, related refactoring.
### is.codion.swing.common.ui
- NumberDocument.NumberRangeValidator bug fixed, values now included correctly in error message.
- NumberField.valueRange(), minimumValue() and maximumValue() removed, accessible via builder, builder validation improved, related refactoring.
- NumberField, setters removed, only used in tests, accessible via builder.
- NumberField.Builder.valueRange(), minimumValue() and maximumValue() renamed range(), minimum() and maximum().
- NumberField.Builder.groupingUsed() renamed grouping().
- Remaining usages of SwingConstants.LEFT and RIGHT replaced with LEADING and TRAILING.
- LabelBuilder.HORIZONTAL_ALIGNMENT removed.
- NumberDocument, value included in range validation exception message.
- NumberDocument, translate single minus sign to -1, in order to prevent minus sign input when negative numbers are not valid.
- ColumnConditionPanel, now displays the selected operator in a tooltip when changed via the keyboard, if the view is SIMPLE and the operator combo box hidden.
- FilterTable.Export moved to FilterTableModel, related refactoring.
- NumberField.Builder.maximumFractionDigits() renamed fractionDigits().
- FilterTableCellRenderer.UISettings.filteredBackground() removed.
- LookAndFeelEnabler.uiDefaults() added.
- ConditionPanel.focusGained() event now with JComponent parameter.
### is.codion.framework.domain
- KeyGenerator.Identity removed.
- AttributeDefinition.Builder.valueRange(), minimumValue() and maximumValue() renamed range(), minimum() and maximum().
- AttributeDefinition.maximumFractionDigits() and decimalRoundingMode() renamed to fractionDigits() and roundingMode().
- AttributeDefinition.Builder.numberFormatGrouping() renamed numberGrouping().
- AttributeDefinition.Builder.localeDateTimePattern() renamed dateTimePattern().
### is.codion.framework.model
- EntityEditModel.EditEvent removed.
### is.codion.swing.framework.model
- DefaultEntityCombBoxModel refactored.
- EntityComboBoxModel.Builder.onSelection() added.
- EntityComboBoxModel.Builder.refresh() added.
### is.codion.swing.framework.ui
- EntityTablePanel, minor refactoring to get rid of table builders after initialization.
### is.codion.plugin.flatlaf.intellij
- Catppuccin themes added.
- VSCode themes added.
- Halcyon theme added.

## 0.18.48
### is.codion.swing.common.model
- FilterTableModel.TableColumns, ColumnValues.string(row, identifier) renamed format().
- FilterTableModel.TableColumns, ColumnValues.format(row, identifier) renamed formatted().
### is.codion.swing.common.ui
- FilterTable.ScrollToSelected bug fixed, no longer jumps to start of selection when a row is deselected.
- NullableCheckBoxBuilder split from CheckBoxBuilder, related refactoring.
- ControlKey.controlClass() removed, unused.
- FilterTableCellRenderer.Builder.string() renamed formatter().
### is.codion.framework.domain
- ConditionString.toString() renamed get().
- AttributeDefinition.string(value) renamed format().
- Entity.string(attribute) renamed format.
- StringFactory renamed EntityFormatter.
- EntityDefinition.Builder.stringFactory() renamed formatter().
- Entity.format(attribute) renamed formatted.
### is.codion.framework.db.core
- EntityConnectionProvider.Builder, domainType.name() now used as clientType if none is specified.
### is.codion.swing.framework.model
- SwingEntityTableModel.EntityTableColumns, improved error message when no attributes are visible.
### is.codion.swing.framework.ui
- EntityApplicationPanelBuilder, domainType.name() now used as application name by default.
- EntityApplicationPanelBuilder.applicationVersion() renamed version().
- EntitySearchField.Builder and EntitySearchFieldPanel.Builder.selectorFactory() renamed selector().
- EntityApplicationPanel.Builder renamed EntityApplication and moved up to package level.
- EntityApplication, builder methods renamed, removing redundant prefixes, related refactoring.
- EntityApplicationPanel.initialize() now returns the panel, consistent with other panels.
- EntitySearchField.Builder.stringFactory() renamed formatter.

## 0.18.47
### is.codion.common.core
- ProxyBuilder no longer an interface.
- TaskScheduler no longer an interface.
- MessageBundle no longer an interface.
- PropertyStore no longer an interface.
- LocaleDateTimePattern no longer an interface.
### is.codion.common.model
- FilterModel.Builder.visiblePredicate() renamed visible().
- FilterModel.visible() and filtered() renamed included() and excluded(), related renaming.
- FilterModel.AbstractRefresher.supplier() renamed items().
- FilterModel.Builder.include() renamed included(), related renaming.
### is.codion.swing.common.model
- ProgressWorker, internal interfaces sealed.
### is.codion.swing.common.ui
- FilterTable.Builder.rowSelection() and columnSelection() added.
- ControlBuilder.icon() parameter now nullable.
- FilterTable.DefaultBuilder refactored, nulls used instead of defaults.
- AbstractComponentBuilder, AbstractButtonBuilder and AbstractTextComponentBuilder refactored, nulls used instead of defaults.
- Layout specific panel builders added.
- DefaultInputDialogBuilder.show(Predicate) bug fixed, no longer closes dialog on ok, regardless of the close predicate.
### is.codion.framework.domain
- DerivedAttribute removed, DerivedValue added instead, related renaming.
- ForeignKeyCondition removed, Factory moved up to package level as ForeignKeyConditionFactory.
- ColumnCondition.Factory moved up to package level as ColumnConditionFactory.
- ConditionProvider renamed ConditionString.
- Interfaces sealed where applicable, related refactoring.
### is.codion.framework.db.local
- MethodTracer.NO_OP_TRACE added, exit() no longer returns null.
### is.codion.framework.server
- EntityServer.setTraceToFile() and isTraceToFile() added along with associated methods in EntityServerAdmin.
### is.codion.framework.model
- EntityEditModel.InsertTask, UpdateTask and DeleteTask merged into EditTask.
### is.codion.swing.framework.ui
- EntityApplicationPanel.TRACING renamed SQL_TRACING.
- EntityEditComponentPanel.EditorComponent.replace() added.
### is.codion.tools.monitor.ui
- ClientUserMonitorPanel, trace to file checkbox added.
### is.codion.tools.loadtest.ui
- LoadTestPanel, user can now be removed, minor ui improvements.

## 0.18.46
### is.codion.common.db
- AbstractConnectionPoolWrapper now logs check out times in microseconds.
### is.codion.swing.common.model
- FilterTableModel.TableColumns.caption() added.
- FilterTableModel.TableColumns.description() added.
- FilterTableModel.Builder.supplier() renamed items().
- FilterModel.Builder.SelectionBuilder and SortBuilder renamed SelectionStep and SortStep.
### is.codion.swing.common.ui
- FilterTable now automatically creates columns, Builder.columns() now allows column builder configuration.
- FilterTableColumn can no longer be instantiated outside FilterTable, Builder.build() removed, related refactoring.
- CalendarPanel bug fixed, clicking day filler labels now sets the year as well as the month.
- Icons.icons() size parameter added, Icons.SIZE removed.
- ControlIcon added along with ControlBuilder.icon(ControlIcon).
- FrameworkIcons now ControlIcon based.
- ComponentValue type parameters reordered.
- ComponentValueBuilder type parameters reordered.
- ListBuilder.Items and SelectedItems.nullable() added.
- CalendarPanel refactored to reduce number of mouse listeners.
- LogViewer added, extracted from ClientInstanceMonitorPanel.
### is.codion.framework.domain
- Entities.primaryKeys() overloaded with Collection.
### is.codion.framework.db.core
- EntityConnectionTracer added.
### is.codion.framework.db.local
- LocalEntityConnectionProvider.tracing() and traces() added, related refactoring.
- LocalEntityConnectionProvider now implements EntityConnectionTracer.
### is.codion.framework.model
- AbstractEntityEditModel.afterInsertUpdateOrDelete() now includes the entities involved, related refactoring.
- EntityEditModel.events() now takes entityType parameter, related refactoring.
### is.codion.swing.framework.ui
- EntityTableColumns removed.
- FrameworkIcons.SIZE added.
- EditComponentFactory type parameters reordered.
- EntityTablePanel.userPreferencesKey() renamed preferencesKey(), EntityPanel.preferencesKey() added.
- EntityEditPanel.writePreference() and applyPreferences() added along with preferencesKey().
- EntityApplicationPanel, log menu now contains controls for tracing, in case of a EntityConnectionTracer enabled connection provider.
- EntityApplicationPanel, Keyboard shortcuts menu caption now Shortcuts.
### is.codion.framework.server
- LocalConnectionHandler.TRACER logger added, handling client method traces.
### is.codion.tools.loadtest.core
- DefaultLoadTest.user() now nullable, defaultUncaughtExceptionHandler set.
### is.codion.tools.loadtest.ui
- LoadTestPanel, multiple user handling improved.
### is.codion.tools.monitor.model
- ClientUserMonitor bug fixed, user history now correctly counts multiple user connections.

## 0.18.45
### is.codion.common.core
- Text.DEFAULT_COLLATOR_LANGUAGE renamed COLLATOR_LANGUAGE.
### is.codion.common.db
- Database.DATABASE_INIT_SCRIPTS renamed INIT_SCRIPTS.
- Database.DATABASE_URL renamed URL.
- ConnectionPoolWrapper, configuration values renamed, DEFAULT prefix removed.
### is.codion.swing.common.ui
- FilterTableColumn.setFixedWidth() added.
- FilterTableColumn.Builder.ModelIndexBuilder renamed ModelIndexStep.
- TabbedPaneBuilder refactored, methods overloaded with Supplier.
- DefaultIcons is now scaling aware.
- Icons.ICON_SIZE and ICON_COLOR renamed SIZE and COLOR.
- Scaler.scale() added.
- FontSizeScaler now uses Scaler.scale().
- Icons.size() and color() added, SIZE and COLOR property values no longer used for dynamic update.
- FontImageIcon.Builder refactored.
- Scaler.RATIO renamed SCALING.
- ScalingSelectionDialogBuilder.createControl() removed, related refactoring.
- FileInputPanel, button caption not used if icon is specified, layout fix.
### is.codion.framework.domain
- ColumnDefinition.get(ResultSet) overloaded without index, fetches value by column name.
- KeyGenerator.returnGeneratedKeys() renamed generatedKeys().
- ForeignKeyDefinition.DEFAULT_FOREIGN_KEY_REFERENCE_DEPTH removed, FOREIGN_KEY_REFERENCE_DEPTH renamed REFERENCE_DEPTH.
### is.codion.framework.db
- DefaultLocalEntityConnection, selecting single values of entities with custom query columns now supported.
- EntityResultPacker now fetches values by column name when the entity query has custom columns, query column order no longer has to match the attribute definition order.
- EntityConnection.Select.queryTimeout() renamed timeout().
- LocalEntityConnection.defaultQueryTimeout() renamed queryTimeout(), QUERY_TIMEOUT_SECONDS renamed QUERY_TIMEOUT.
### is.codion.framework.model
- AbstractEntityEditModel.DefaultUpdateEntities bug fixed, did not respect editor.modified() when updating.
### is.codion.swing.framework.ui
- EntityPanel.USE_KEYBOARD_NAVIGATION renamed KEYBOARD_NAVIGATION, Config.useKeyboardNavigation renamed keyboardNavigation.
- DefaultFrameworkIcons bug fixed, logo color now updated along with other icons, related refactoring.
- FrameworkIcons.logo(size) removed.
- DefaultFrameworkIcons no longer contains a standard sized LOGO, unused.
- FrameworkIcons.refreshRequired() removed.
### is.codion.tools.generator.model
- DomainGeneratorModel.DEFAULT_DOMAIN_PACKAGE and DEFAULT_SOURCE_DIRECTORY renamed DOMAIN_PACKAGE and SOURCE_DIRECTORY.

## 0.18.44
### is.codion.common.core
- State.Combination.add() and remove() removed.
- DefaultStateCombination refactored, no longer locks on read.
### is.codion.common.model
- FilterModel.Items.remove(Predicate) added.
### is.codion.swing.common.ui
- AbstractControlPanelBuilder bug fixed, button builders no longer shared, stack overflow during value linking, same button linked to multiple values.
- ComponentBuilder.visible() and focusable() overloaded with ObservableState.
- AbstractComponentBuilder.configureComponent(), set label for component moved to top, so it's available during component configuration.
- BorderLayoutPanelBuilder.add() added.
- CalendarPanel now displays the last days of previous month and first days of next month.
- ComponentBuilder.label() overloaded with Consumer<LabelBuilder> parameter.
- ComponentBuilder now extends Supplier.
- PanelBuilder and BorderLayoutPanelBuilder now accept Supplier when adding components.
- ComponentDialogBuilder.component() overloaded with Supplier.
- ScrollPaneBuilder.view() overloaded with Supplier.
- CalendarPanel week number labels now styled like day filler labels, as in, disabled.
- ActionDialogBuilder.component() overloaded with Supplier.
- SplitPaneBuilder, component methods overloaded with Supplier.
- DefaultBorderLayoutPanelBuilder.add() bug fixed, BorderLayout.CENTER was missing.
- DefaultBorderLayoutPanelBuilder and DefaultPanelBuilder refactored.
- ComponentValueBuilder split from ComponentBuilder, for components that don't have an associated value, such as panels.
- InputPanelLayout and InputPanelBorderLayoutBuilder added.
- LabelBuilder.builder() overloaded with text parameter.
- BorderLayoutPanelBuilder methods renamed, Component suffix removed.
- Control.Builder now extends Supplier, builder parameters replaced.
- Control.Builder renamed ControlBuilder.
- Control.ControlBuilder and co. moved up to package level.
### is.codion.framework.model
- EntityApplicationModel.refresh() removed.
### is.codion.swing.framework.ui
- EntityEditComponentPanel.createLabel() removed, label(attribute) added, setComponentBuilder() now initializes a default label.
- EntityEditComponentPanel.InputPanelBuilder added.
- EntityEditComponentPanel.createLabel() added for read-only value linking.
- EntityEditComponentPanel.InputPanelBuilder.label() and component() overloaded with Supplier parameter.
- EntityEditComponentPanel.InputPanelBuilder now extends ComponentBuilder.
- EntityEditComponentPanel.InputPanelBuilder.label() overloads with constraints removed.
- EntityEditComponentPanel.InputPanelBuilder moved to package is.codion.swing.common.ui.component.panel.
- EntityEditComponentPanel.label(attribute) removed.
- EntityEditComponentPanel.EditComponent added, components can no longer be replaced once set.
- EntityEditComponentPanel.EditComponent no longer extends Value.
- EntityEditComponentPanel.EditComponent renamed EditorComponent.

## 0.18.43
### is.codion.common.core
- Values renamed ValueCollection.
- TaskScheduler.Builder.IntervalStep added.
- State no longer extends Value, State.is(), toggle() and value() added, ObservableState no longer extends Observable.
- package is.codion.common.observable renamed observer.
- Item.value() renamed back to get(), getOrThrow() added.
- DefaultMethodTrace bug fixed, missing newline.
### is.codion.common.model
- FilterModel.RefreshStrategy removed, no longer necessary after recent refresh related selection improvements.
### is.codion.swing.common.model
- NullableToggleButtonModel.ToggleState removed, get() and set() added, related refactoring.
- FilterListModel.Builder.ItemsStep.items() parameterless overload added.
- DefaultListSelection.SelectedIndexes no longer clears the selection when set, preventing an empty selection event.
- DefaultFilterModelItems.clearAndAdd() no longer triggers an empty selection event if selection before and after overlaps.
### is.codion.swing.common.ui
- FilterTableCellEditor.Builder added, cellEditable now configurable.
- CalendarPanel.Builder.includeWeekNumbers added along with WEEK_NUMBERS configuration value.
- NumberField, minimum and maximum values now Value based.
- NumberDocument.getNumber(), setNumber() and getFormat() renamed get(), set() and format() respectively.
- MenuBuilder.ControlsStep added, simplified, now only Controls based.
- ControlPanelBuilder.ControlsStep added, related refactoring.
- MenuBuilder.menuItemBuilder() and toggleMenuItemBuilder() renamed controlMenuItem() and toggleControlMenuItem(), now take Function instead of builder, actionMenuItem() added.
- ToggleButtonBuilder, ToggleMenuItemBuilder.toggleControl() renamed toggle().
- ColumnConditionPanel bug fixed, changes to wildcards in the model now reflected in the popup menu.
- ListSelectionDialogBuilder.SelectionStep added.
- ToggleButtonBuilder, ToggleMenuItemBuilder and subclasses refactored and simplified.
### is.codion.framework.domain
- EntityDefinition.Attributes.getOrThrow(attributeName) added.
### is.codion.framework.model
- DefaultEntityEditor.DefaultEditorValue no longer nullable in case of non-null boolean attributes.
### is.codion.framework.db
- EntityConnection.Update.set() value parameter now @Nullable.
### is.codion.swing.framework.ui
- EditComponentFactory.component(), value parameter removed.
- EntityDialogs.EntitySelectionDialogBuilder.SelectionStep added.
- EntityDialogs.EntitySelectionDialogBuilder now throws CancelException when selection is cancelled.
### is.codion.framework.server
- LocalConnectionHandler, now uses a single final entityConnection field, related refactoring.

## 0.18.42
### is.codion.common.model
- UserPreferences.file() and delete() no longer accept empty string for filename.
### is.codion.swing.common.model
- JSpecify annotations added.
- NullableToggleButtonModel, constructor now private, factory methods added.
### is.codion.swing.common.ui
- FilterTable.Builder.columnReorderingAllowed() renamed columnReordering().
- FilterTable.Builder.columnResizingAllowed() renamed columnResizing().
- FilterTable.COLUMN_RESIZING configuration value added.
- FilterTable.Builder.cellSelectionEnabled() renamed cellSelection().
- JSpecify annotations added.
- TemporalFieldPanel.getTemporal() and setTemporal() renamed get() and set().
- FrameBuilder, now handles multiple listeners.
- NullableCheckBox, constructor protected, factory methods added.
### is.codion.framework.domain
- DefaultEntity.validateTypes() performance bug fixed, unnecessary HashMap lookup removed, renamed validate().
- DefaultKey.setSerializer() and serializerForDomain() moved to EntitySerializer. 
- SingleColumnKey added, DefaultKey renamed CompositeColumnKey.
- Entity.Builder.key() removed, Entities.key() added.
- Entities.builder() renamed entity().
### is.codion.framework.db.local
- EntityResultPacker, minor optimization to eliminate HashMap resizing.
### is.codion.swing.framework.model
- JSpecify annotations added.
### is.codion.swing.framework.ui
- EntityTablePanelPreferences bug fixed, no longer applies empty preferences.
- EntityApplicationPanel.Builder.frameSupplier() renamed frame().
- JSpecify annotations added.

## 0.18.41
### is.codion
- Builder step suffix now Step instead of Builder.
- Publish config moved from bom build files to root build, revapi plugin removed for now.
### is.codion.common.core
- PropertyStore now accepts null default values.
- DefaultMethodTrace.appendTo(), minor optimization.
### is.codion.common.model
- FilePreferencesFactory removed, UserPreferences.file() added.
- UserPreferences.flush() now flushes all file based preferences as well.
- UserPreferences.delete() added, unit tests now cleanup preferences files.
### is.codion.common.rmi
- Authenticator.type() renamed clientType().
### is.codion.swing.common.model
- NullableToggleButtonModel.toggleState() renamed state().
- ProgressWorker now throws exception in case the task is not of the correct type.
### is.codion.swing.common.ui
- FilterTableCellRenderer.Builder.ColumnClassBuilder added.
- FilterTable.Builder.rowHeight(), rowMargin(), intercellSpacing(), gridColor(), showGrid(), showHorizontalLines(), showVerticalLines() and dragEnabled() added.
- ConditionPanel.focusGainedObserver() renamed focusGained().
- Utilities.propertyObserver() renamed observer().
### is.codion.framework.db.local
- MethodLogger renamed MethodTracer, logger package renamed tracer.
- DefaultLocalEntityConnection.NoOpTracer added, tracer no longer nullable.
### is.codion.framework.server
- LocalConnectionHandler.logExit(), now checks if trace is enabled before calling trace.appendTo().
### is.codion.swing.framework.model
- EntityApplicationModel.USER configuration value added.
- EntityApplicationModel.USERNAME_PREFIX configuration value removed, not really used anymore.
- EntityApplicationModel.preferences and PREFERENCES_KEY configuration value added, file based preferences now application model based.
### is.codion.swing.framework.ui
- EntityApplicationPanel.USER_PREFERENCES_ENABLED renamed USER_PREFERENCES.
- EntityApplicationPanel.preferences removed, USER_PREFERENCES and RESTORE_DEFAULT_PREFERENCES moved to EntityApplicationModel.
- EntityTablePanelPreferences.fromLegacyPreferences() bug fixed, now uses empty json objects.
- EntityTablePanelPreferences.LEGACY_PREFERENCES_ENABLED removed.
- EntityApplicationPanel.WRITE_LEGACY_PREFERENCES renamed LEGACY_PREFERENCES.
- EntityTablePanelPreferences, CONDITIONS_KEY and COLUMNS_KEY only used in legacy preferences, related refactoring.
- EntityApplicationPanel.applyPreferences(Preferences) added.
- EntityApplicationPanel.Builder.setUncaughtExceptionHandler(), includeMainMenu() and displayStartupDialog() renamed uncaughtExceptionHandler(), mainMenu() and startupDialog().
- DefaultEntityApplicationPanelBuilder minor refactoring.
- DefaultEntityApplicationPanelBuilder.applicationName now has a default value.
- EntityApplicationPanel, EntityPanel, EntityTablePanel, savePreferences() renamed writePreferences().
### is.codion.tools.loadtest.core
- LoadTest.Builder.CreateApplicationStep and CloseApplicationStep.
### is.codion.tools.loadtest.model
- QueryLoadTestModel removed.

## 0.18.40
### is.codion
- Builder step class names now consistently end with Builder, with one exception.
### is.codion.common.core
- Unit tests improved.
- DefaultValue no longer exposes Lock interface to subclasses.
- DefaultEvent.observer field now volatile.
- MethodLogger.noOpLogger() added.
- MethodLogger.Entry moved to package level as MethodTrace.
- MethodLogger moved to framework.db.local.logger package, now internal only.
- TaskScheduler.Builder.TaskStep added.
- State, overloaded builder() method removed.
- ProxyBuilder.builder() renamed of().
- DefaultProxyBuilder now thread-safe and reusable.
### is.codion.common.db
- Unit tests improved.
- DatabaseConnection.getMethodLogger() now returns MethodLogger.noOpLogger() in case of no logger.
- DatabaseConnection no longer uses MethodLogger.
### is.codion.common.model
- Unit tests improved.
- FilePreferencesFactory added.
- UserPreferences moved to preferences package.
- SimpleFilePreferences renamed to FilePreferences.
- FilePreferencesFactory and JsonPreferencesStore refactored.
- FilterModel.Builder.RefresherStage added.
- ConditionModel.Builder.ValueClassBuilder added.
### is.codion.common.rmi
- Unit tests improved.
- ClientLog moved to framework.server module.
### is.codion.framework.domain
- Unit tests improved.
### is.codion.framework.db.core
- Unit tests improved.
- EntityConnection.Count.Builder.WhereStage added.
### is.codion.framework.db.http
- HttpEntityConnection.DISCONNECT_ON_CLOSE configuration value added.
### is.codion.framework.db.local
- Unit tests improved.
- LocalEntityConnection.methodLogger() removed, MethodLogger no longer public api.
- MethodLogger.noOpLogger() removed.
### is.codion.framework.model
- Unit tests improved.
- EntitySearchModel.Builder.EntityTypeBuilder and ConnectionProviderBuilder added.
### is.codion.framework.server
- ClientLog removed, was just a wrapper for method traces.
- EntityServerConfiguration.clientLogging() renamed methodTracing(), related renaming.
### is.codion.swing.common.model
- Unit tests improved.
- ProgressWorker.BuilderFactory added, replacing overloaded ProgressWorker.builder() methods.
- FilterTableModel.Builder.Columns added, replacing the columns parameter in FilterTableModel.builder().
- FilterTableModel.RowEditor renamed Editor.
- FilterComboBoxModel.Builder.ItemsBuilder added, replacing overloaded builder() methods.
- FilterListModel.Builder.ItemsBuilder added, replacing overloaded builder() methods.
### is.codion.swing.common.ui
- Unit tests improved.
- HintTextField.hintForegroundColor() bug fixed, returns null if either foreground or background is unspecified.
- AbstractControl bug fixed, default enabledObservable now an ObservableState instance instead of State.
- Utilities.enableActions() and enableComponents() renamed enabled().
- Utilities.linkBoundedRangeModels() renamed link().
- Windows.FrameBuilder.onBuild() added.
- Sizes, set prefix removed from methods.
- Windows.FrameBuilder moved to frame package, Frames added.
- Windows.setSizeWithinScreenBounds() renamed sizeWithinScreenBounds().
- Windows moved to window package.
- Sizes moved to component package.
- Colors moved to color package.
- Cursors moved to cursor package.
- FileTransferHandler moved to transfer package.
- UiManagerDefaults renamed UIManagerDefaults.
- FontSize added. DefaultLookAndFeelEnabler now handles updating the font size when enabling.
- FontSize.updateFontSize() bug fixed, Element Of character got lost and Font instances did not get resized, now uses deriveFont() for FontUIResource instead of instantiation.
- TextFieldBuilder.SELECT_ALL_ON_FOCUS_GAINED configuration value added.
- DefaultIcons now reacts to changes in Icons.ICON_SIZE, replacing each icon with a resized instance.
- FrameBuilder.component() added.
- ComponentDialogBuilder.component() added.
- Dialogs.componentDialog() renamed dialog().
- ActionDialogBuilder.component() added.
- Dialogs, Dialog suffix removed from method names.
- SelectionDialogBuilderFactory added.
- Windows.resizeWindow() renamed resize().
- FontSize replaced with Scaler, default implementation font size based while the FlatLaf one is based on the flatlaf.uiScale property.
- FilterTable.Builder.Columns added, replacing the columns parameter in FilterTable.builder().
- FilterTable.Builder.Model added, replacing the tableModel parameter in FilterTable.builder().
- FileSelectionDialogBuilder.fileFilter() renamed filter().
- ProgressWorkerDialogBuilder.BuilderFactory added, replacing overloaded methods in Dialogs.
- InputDialogBuilder.ComponentStep added, replacing overloaded methods in Dialogs.
- AbstractComponentBuilder, Value constructor parameter removed.
- KeyEvents, overloaded builder() methods removed.
- FontImageIcon.Builder.IkonBuilder added.
- TextFieldBuilder.ValueClassBuilder added.
- TemporalField.Builder.TemporalClassBuilder added.
- TemporalFieldPanel.Builder.TemporalClassBuilder added.
- NumberField.Builder.NumberClassBuilder added.
- ButtonBuilder, overloaded builder() methods removed.
- ButtonPanelBuilder, overloaded builder() methods removed.
- MenuBuilder, overloaded builder() methods removed.
- MenuItemBuilder, overloaded builder() methods removed.
- ToolBarBuilder, overloaded builder() methods removed.
- LabelBuilder, overloaded builder() methods removed.
- BorderLayoutPanelBuilder, overloaded builder() methods removed.
- PanelBuilder, overloaded builder() methods removed.
- ProgressBarBuilder, overloaded builder() methods removed.
- ScrollPaneBuilder, overloaded builder() methods removed.
- ColumnConditionPanel.Builder.ModelBuilder.added.
- DefaultMenuBuilder refactoring bug fixed, captions were missing.
- NumberSpinnerBuilder.NumberClassBuilder added.
- SpinnerBuilder.model() added.
- SearchHighlighter.Builder.component() added.
- FilterTableColumn.Builder.IdentifierBuilder and ModelIndexBuilder added.
- DefaultFilterListModel.DefaultItemsBuilder.items() refactoring bug fixed, now allows null.
- ListBuilder.ModelBuilder added.
- SliderBuilder.ModelBuilder added.
- ComboBoxBuilder.ModelBuilder added.
- ItemComboBoxBuilder.BuilderFactory added.
- Components.temporalField() parameter removed.
- ListBoxBuilder.ItemValueBuilder and LinkedValueBuilder added.
### is.codion.swing.framework.model
- EntityComboBoxModel.Builder.EntityTypeBuilder and ConnectionProviderBuilder added.
### is.codion.swing.framework.ui
- ApplicationPreferences.fromString() bug fixed, FRAME_MAXIMIZED_KEY now used.
- EntityComboBoxPanel.Builder.EditPanel added, replacing the editPanel parameter in EntityComboBoxPanel.builder().
- EntitySearchFieldPanel.Builder.EditPanel added, replacing the editPanel parameter in EntitySearchFieldPanel.builder().
- EntityComboBox.Builder.ModelBuilder added.
- EntitySearchField.Builder.ModelBuilder added.
- EntitySearchFieldPanel.Builder.ModelBuilder added.
- EntityComboBoxPanel.Builder.ModelBuilder added.
- TabbedDetailLayout.Builder.PanelBuilder.added.
- WindowDetailLayout.Builder.PanelBuilder.added.
- EntityPanel.Builder.EntityTypeBuilder and PanelBuilder added.
### is.codion.framework.lambda
- LambdaEntityHandler refactored.

## 0.18.39
### is.codion.common.core
- DefaultPropertyStore, synchronization added.
- Configuration, error handling and javadocs improved.
- ValueLink.updatingLinked and updatingOriginal now volatile, javadocs improved.
- DefaultMessageBundle now provides a fallback resource indicating a missing key instead of throwing exception.
- Configuration, security validation added for paths.
### is.codion.common.db
- AbstractConnectionPoolWrapper.closeStatisticsCollection() added.
- SLF4J dependency added, DefaultDatabaseConnection logging improved.
- ConnectionPoolWrapper.DEFAULT_CHECK_OUT_TIMEOUT added.
- ConnectionPoolWrapper.VALIDATE_CONNECTIONS_ON_CHECKOUT added.
### is.codion.common.model
- DefaultFilterModelItems.filterIncremental() added.
### is.codion.common.i18n
- Messages, mnemonic bounds checking added.
- Messages, icelandic Clear mnemonic fixed.
### is.codion.common.rmi
- SerializationFilter, minor refactoring.
- ConnectionRequest.id() and type() renamed back to clientId() and clientType().
### is.codion.dbms.h2
- H2Database, security validation for the H2 database script injection.
### is.codion.swing.common.ui
- KeyEvents.keyStroke() overloaded with String parameter.
### is.codion.plugin.swing.mcp
- is.codion.plugin.swing.mcp module added.
- SwingMcpServer, unnecessary title bar click removed, refactoring.
- SwingMcpServer.takeApplicationScreenshot() reimplemented, bypassing the robot, window no longer has to be in front.
- SwingMcpServer, window listing tool added and window screenshot functionality improved, refactoring.
- SwingMcpPlugin.startMcpServer() removed, mcpServer() returning State added.
- SwingMcpPlugin, major overhaul, refactoring, cleanup and bugfixes.
### is.codion.swing.common.model
- FilterTableModel.Builder.filterModelFactory() renamed filters().
- ProgressWorker.Builder.maximumProgress() renamed maximum, related renaming.
- FilterTableModel.Builder.asyncRefresh() renamed async(), related renaming.
### is.codion.swing.common.ui
- FilterTable.Builder.sortingEnabled() renamed sortable().
### is.codion.framework.domain
- ColumnDefinition.columnHasDefaultValue() renamed hasDatabaseDefault().
- DerivedAttributeDefinition.sourceAttributes() renamed sources().
- EntityDefinition.selectTableName() renamed selectTable().
- EntityDefinition.tableName() renamed table().
- ColumnDefinition.primaryKeyIndex() renamed keyIndex().
- ColumnDefinition.Builder.columnClass() renamed converter().
- DerivedAttributeDefinition.valueProvider() renamed provider().
### is.codion.framework.db.core
- EntityConnectionProvider.Builder.domainType() renamed domain().
- EntityConnection.setQueryCacheEnabled() and isQueryCacheEnabled() renamed queryCache().
- EntityConnection.MAXIMUM_BATCH_SIZE added.
### is.codion.framework.db.local
- LocalEntityConnection, getter/setter combos renamed for consistency.
- DefaultLocalEntityConnection, resource handling improved.
### is.codion.framework.model
- EntityQueryModel bug fixed, did support including non-selected columns.
- EntityTableModel.orderQueryBySortOrder() renamed orderQuery().
- AbstractEntityTableModel.orderByFromSortModel() renamed orderBy().
- EntitySearchModel.handleEditEvents() renamed editEvents().
- EntityEditModel.postEditEvents() renamed editEvents(), editEvents() renamed events().
### is.codion.swing.framework.model
- EntityComboBoxModel.handleEditEvents() renamed editEvents().
### is.codion.swing.framework.ui
- EntityApplicationPanel.Builder.domainType() renamed domain().
- EntityApplicationPanel.exitObserver() renamed exiting().
### is.codion.framework.bom
- BOM module added.
### is.codion.common.bom
- Common BOM module added.
### is.codion.framework.lambda
- Add codion-framework-lambda module for serverless deployment
- LambdaEntityHandler, removed env variables, now configured with EntityServer system properties.

## 0.18.38
### is.codion
- module-version added to module-info.class files.
### is.codion.common.core
- Value.Notify.WHEN_CHANGED and WHEN_SET renamed CHANGED and SET respectively.
- MethodLogger.Entry.getChildren() renamed children(), enterMessage() renamed message(), ArgumentToString renamed ArgumentFormatter.
- PropertyValue.propertyName() renamed name().
- Item.itemI18n() renamed i18n().
- Text.parseCommaSeparatedText() renamed parseCSV().
### is.codion.common.db
- Database.URL_SCOPED_INSTANCE configuration value added.
- ConnectionPoolStatistics.averageGetTime(), minimumCheckOutTime() and maximumCheckOutTime() renamed averageTime(), minimumTime() and maximumTime() respectively.
- ConnectionPoolWrapper.getIdleConnectionTimeout() and setIdleConnectionTimeout() renamed getIdleTimeout() and setIdleTimeout().
- Database.maximumNumberOfParameters() renamed maximumParameters().
### is.codion.common.model
- UserPreferences, UserPreference suffix removed from method names.
- ConditionModel.equalWildcards() renamed equalWithWildcards().
- SummaryModel.Summary.summary() renamed get().
### is.codion.common.rmi
- ServerInformation, server prefix removed from methods.
- AuxiliaryServer.startServer() and stopServer() renamed start() and stop().
- ConnectionRequest, client prefix renamed from methods.
- Authenticator.clientType() renamed type().
### is.codion.swing.common.model
- FilterComboBoxModel.createSelectorValue() renamed createSelector().
### is.codion.swing.common.ui
- FilterTable.ScrollToSelected bug fixed, rowVisible() now based on viewport.getViewRect().
- FlexibleGridLayout re-implemented.
- FlexibleGridLayout edge case for zero rows/columns bug fixed, test added.
### is.codion.framework.domain
- fetchDepth renamed referenceDepth.
- ForeignKeyDefinition.Builder.referenceDepth() added, ForeignKeyDefiner.foreignKey(referenceDepth) removed.
- TransientAttribute.modifiesEntity() and Builder.modifiesEntity() renamed modifies().
- SelectQuery renamed EntitySelectQuery.
### is.codion.framework.db.local
- SelectQueriesTest improved.
### is.codion.framework.model
- EntitySearchModel.singleSelection() removed.
### is.codion.swing.framework.ui
- EntityApplicationPanel, support table now known as lookup table.
- NullableCheckBox, FlatLaf hack removed.
- QueryInspector added, available with Ctrl-Alt-Q in EntityTablePanel, when using a local connection.
- EntityTableExport added.
- EntityEditPanel, query inspector available with Ctrl-Alt-Q, when using a local connection, QueryInspector split into SelectQueryInspector and InsertUpdateQueryInspector.
- SelectQueryInspector.BasicFormatterImpl bug fixed, now handles single quoted values.
- SelectQueryInspector.BasicFormatterImpl now inserts line breaks in insert column and value lists.
- EntityEditPanel, EntityTablePanel.updateUI() now includes queryInspector.
- EntityApplicationPanel, log file/dir controls now with icons.
- EntitySearchField.singleSelection() added.
### is.codion.swing.framework.ui.test
- is.codion.swing.framework.ui.test module removed

## 0.18.34
### is.codion.common.core
- DefaultValue.DefaultBuilder now adds listeners in the order they were added to the builder.
- Version.parse() input validation improved.
- Value.map() parameter now UnaryOperator instead of Function.
### is.codion.common.model
- FilterModel.VisibleItems and FilteredItems.get() annotated as NonNull.
- FilterModel.Sorter renamed Sort, sorter() renamed sort().
- FilterModel renamed FilterListModel and moved to list package.
- FilterListModel renamed back to FilterModel and moved to filter package.
- FilterListModel.Items.Builder added along with ItemsListener.
- DefaultFilterListItems added, extracted from DefaultFilterTableItems, related refactoring.
- FilterModel.Sort now extends Comparator, comparator() removed.
- FilterModel.AbstractRefresher no longer refreshes if no supplier is available.
- FilterModel.AbstractRefresher, async constructor parameter added.
### is.codion.common.rmi
- ServerAdmin, removed a few public accessors for values included in ServerStatistics, related cleanup.
### is.codion.framework.domain
- Column.Getter and Setter renamed GetValue and SetParameter respectively.
- Entity.put() renamed set().
- DerivedAttributeDefinition.Builder.ProviderStage added, related refactoring.
### is.codion.framework.domain.test
- DefaultEntityFactory.value() now handles UUIDs.
### is.codion.framework.model
- EntityQueryModel.conditions() renamed condition().
- EntityEditModel.EntityEditor.isNull(attribute) replaced with EditorValue.present().
- DefaultForeignKeyModelLink bug fixed, clearing the condition did not change it if the entities involved had been deleted, problem masked by referential integrity.
### is.codion.swing.common.model
- FilterTableModel.TableSelection moved to list package and renamed FilterListSelection, related refactoring.
- FilterTableSort.sorted() moved to FilterListModel.Sort.
- DefaultFilterTableItems.DefaultVisibleItems no longer adds a table model listener, changes to visible items notified explicitly.
- FilterListModel and FilterListSort added.
- FilterComboBoxModel.Builder.asyncRefresh() added.
- FilterListModel, FilterTableModel.Builder.visible() added.
- ProgressWorker.Task and ProgressTask added, related changes.
- ProgressWorker refactored.
- ProgressWorker.ProgressTask and ResultProgressTask.maximumProgress() added.
### is.codion.swing.common.ui
- LookAndFeelSelectionDialogBuilder.createControl() overloaded without parameter.
- BackgroundColorValidIndicator bug fixed, did not refresh state when colors changed during updateUI().
- LookAndFeelSelectionDialogBuilder.INCLUDE_PLATFORM_LOOK_AND_FEELS moved to LookAndFeelComboBox.
- LookAndFeelComboBox.Builder added.
- TextPaneBuilder added.
- FilterTable.ScrollToAdded.scrollToAddedRow() no longer calls moveLeadSelectionIndex(), caused a selection event.
- Control.Builder.name() renamed caption().
- Utilities.linkToEnabledState() renamed enableActions() and enableComponents().
- ValidIndicatorFactory.instance() now returns Optional.
- AbstractComponentBuilder no longer throws exception if the specified ValidIndicatorFactory is not found.
- ValidIndicatorFactory.instance() overloaded with factoryClassName parameter.
- DefaultFileSelectionDialogBuilder.selectFileToSave() and selectFilesOrDirectories() bug fixed, incorrect class used for synchronization.
- SelectionDialogBuilder split into ListSelectionDialogBuilder and ComboBoxSelectionDialogBuilder.
- Dialogs.selectionDialog() renamed listSelectionDialog() and comboBoxSelectionDialog() added.
- ListSelectionDialogBuilder.SingleSelector and MultiSelector removed.
- Dialogs.singleSelector() and multiSelector() removed.
- TextFieldBuilder.selector() removed.
- DefaultButtonPanelBuilder.enableTransferFocusOnEnter() implemented.
- ControlPanelBuilder, Builder suffix removed from a few methods.
- DefaultButtonPanelBuilder.enableTransferFocusOnEnter() bug fixed, was restricted to JButton.
- ButtonPanelBuilder.fixedButtonSize() and buttonGroup() added.
- SelectionDialogBuilder.defaultSelection() moved to sub-interfaces.
- ProgressDialogBuilder.onPublish() added.
- DefaultComboBoxSelectionDialogBuilder bug fixed, did not validate default selection item.
- TemporalFieldPanel and TextFieldPanel, minor button related improvements.
- FilterList added, ListBuilder now FilterList based.
- ListSelectionDialogBuilder.comparator() added.
- Dialogs.inputDialog() overloaded with ComponentBuilder.
- FilterList now scrolls to the selected item.
- FilterTableColumn.Builder.fixedWidth() added.
- FilterTable.doubleClick() renamed doubleClicked().
- FilterTable.Builder.doubleClickAction() renamed doubleClick().
- LookAndFeelComboBox.Builder.onSelection() added.
- LookAndFeelPanel no longer prints to err when encountering an IllegalAccessException while loading defaults, LookAndFeel not exported from module.
- LookAndFeelEnabler.platform() is now installed(), PlatformLookAndFeelEnabler renamed InstalledLookAndFeelEnabler, related refactoring.
### is.codion.swing.framework.ui
- EntityApplicationPanel.Builder.applicationModelFactory() and applicationPanelFactory() renamed applicationModel() and applicationPanel().
- EntityApplicationPanel.createLogControls() now protected final.
- EntityTablePanel.conditions() renamed condition().
- EntityPanel.createEditControlPanel() no longer adds an empty border.
- EntityApplicationPanel no longer abstract.
- EntityEditPanel constructors now protected.
- EntityEditPanel.insertCommandBuilder(), updateCommandBuilder() and deleteCommandBuilder() renamed insertCommand(), updateCommand() and deleteCommand().
- EntityComponentFactory.componentValue() renamed component().
### is.codion.plugin.flatlaf.intellij
- IntelliJThemeProvider, disable FlatLaf logging due to FlatLaf #990.
- material.Dracula theme renamed DraculaMaterial, conflicted with the other Dracula theme.

## 0.18.33
### is.codion.swing.common.ui
- Icons.icon() renamed get().
- ActionDialogBuilder.onShown() now supports multiple consumers.
- ComponentDialogBuilder.onShown(), onOpened() and onClosed() now support multiple consumers.
### is.codion.framework.db.core
- JSpecify annotations added.
### is.codion.framework.db.local
- JSpecify annotations added.
### is.codion.framework.model
- AbstractEntityEditModel.configureSearchModel() added, for separating the configuration of a search model for use in the edit model from search model creation.
- EntityEditModel.apply() added.
- EntityEditModel.apply() renamed applyEdit().
### is.codion.swing.framework.model
- DefaultEntityComboBoxModel.DefaultForeignKeyFilter.link() bug fixed, combo box model used its own selection instead of the one from the filter model when initializing the link
- SwingEntityEditModel.configureComboBoxModel() added, for separating the configuration of a combo box model for use in the edit model from combo box model creation.
- SwingEntityTableModel.setValueAt() now uses EntityEditModel.apply().
- EntityComboBoxModel.Filter.builder() removed.
### is.codion.swing.framework.ui
- EntityEditPanel, exception handling and logging now consistent for insert, update and delete.
- EditComponentFactory.caption() AttributeDefinition parameter added.
- DefaultEditAttributeDialogBuilder now displays no caption if EditComponentFactory.caption() returns nothing.
- EntityDialogs.EditAttributeDialogBuilder.applier() removed, EntityEditModel.apply() used instead.
- EntityTablePanel, edit panel dialog location no longer follows mouse when displayed on double click.
- EntityDialogs.addEntityDialog() and editEntityDialog() editPanel parameter no longer Supplier.
- EntityDialogs.AddEntityDialogBuilder and EditEntityDialogBuilder.onShown() added.
- EntityEditPanel, insert, update and delete commands refactored.
- EntityPanel.requestInitialFocus() now uses requestFocusInWindow() instead of requestFocus(), otherwise focus can escape the application when toggling the edit panel state.
- EntityEditComponentPanel.Defaults removed.

## 0.18.32
### is.codion.common.model
- UserPreferences.getUserPreference(key, defaultValue) now requires a non-null default value, can no longer return null.
- MultiSelection.Indexes and Items override get() annotated with @NonNull.
- DefaultConditionModel.isEqualWildcard() bug fixed, bypassed the automic wildcards.
### is.codion.swing.common.ui
- FilterTable bug fixed, doubleClickAction no longer triggered if disabled.
- ComponentBuilder.toolTipText(Observable<String>) added for a dynamic tool tip.
- ComponentBuilder.validIndicator() added along with ValidIndicatorFactory.
- ComponentBuilder.modifiedIndicator() added along with ModifiedIndicatorFactory.
- DefaultInputDialogBuilder.show(closeDialog) bug fixed, now uses onOk() instead of okAction(), which bypassed the valid state.
- ComponentBuilder.validIndicator(validator) argument now Predicate instead of Consumer.
- DefaultFilterTableColumnModel.hideColumn() bug fixed, event triggered too early.
- Icons.ICON_COLOR and iconColor() removed, enableIconColorConsumer() and disableIconColorConsumer() removed.
- Utilities.propertyChangeEvent() renamed propertyObserver().
- SearchHighlighter.updateHighlights() bug fixed, now only tries to update highlight if a matching position is found, failed on look and feel change with text selected.
- SearchHighlighter, search no longer case-sensitive by default.
- TransferFocusOnEnter now an enum.
- ComponentBuilder.transferFocusOnEnter(TransferFocusOnEnter) added, related refactoring.
### is.codion.framework.domain
- ValidationException now extends IllegalArgumentException.
- EntityType.resourceBundleName() now returns Optional.
- AttributeDefinition.minimumValue() and maximumValue() now return Optional.
- AttributeDefinition.format(), dateTimePattern() and dateTimeFormatter() now return Optional.
- AttributeDefinition.description() now returns Optional.
- Entity.isNotNull() removed.
- Entity.Key.isNotNull() removed.
- EntityDefinition.entity() factory methods no longer accept null for values and originalValues, empty maps expected instead.
- JSpecify annotations added.
### is.codion.framework.model
- AbstractEntityEditModel.refresh() bug fixed, now handles the case when a primary key attribute has been modified.
- AbstractEntityTableModel.refresh(keys) bug fixed, now includes the same attributes as the query model, when selecting.
- EntityEditModel.EntityEditor.EditorValue.message() added.
- EntityQueryModel.SelectAttributes added, returned by attributes().
- EntityQueryModel.createSelect() added, DefaultEntityQueryModel refactored.
- EntityQueryModel.query() renamed dataSource().
- EntityQueryModel no longer implements Supplier, get() renamed query().
- EntityQueryModel.createSelect() renamed select().
- EntityEditModel.EntityEditor.isNotNull() removed.
### is.codion.swing.framework.ui
- EntityDialogs.selectionDialog() parameter now EntityTablePanel.
- EntitySelectionDialogBuilder.dialogSize() and configureTablePanel() removed, includeSearchButton() added.
- EntityDialogs.EditAttributeDialogBuilder.defaultValue() and applier() added.
- EntityPanel.Builder no longer implements equals() and hashCode() based on entityType, restricts entity panel caching to a single panel per entity type.
- EntityEditComponentPanel, toolTip validation message split from ComponentValidator.
- EntitySearchField.Builder.selectionToolTip() added, enabled by default for multi-selection instances.
- EntityTablePanel bug fixed, both constructors now call initializeConditionsAndFilters().
- EntityTablePanel.updateUI() bug fixed, now includes editPanel.
- EntityTablePanel, redundant disabling of filters on column hidden removed, handled by FilterTable.
- EntityTablePanel.Config.QUERY_HIDDEN_COLUMNS replaced with EXCLUDE_HIDDEN_COLUMNS, EntityTablePanel.queryHiddenColumns() removed.
- EntitySearchField, special handling for transferring focus on enter removed.
- EntityDialogs.selectionDialog() bug fixed, now initializes the EntityTablePanel.
### is.codion.framework.servlet
- EntityService.USE_VIRTUAL_THREADS configuration value added.
- EntityService now configures handlers before starting.

## 0.18.31
### is.codion
- Build with JDK21, target 17.
- Javadoc, replace multiline @code sections with @snippet.
### is.codion.common.model
- FilterModel.Items.replace() overloaded with a Map parameter.
- FilterModel.VisibleItems.set() no longer sorts.
### is.codion.swing.common.model
- DefaultFilterComboBoxModel.replace() bug fixed, added the replacement item even if it did not contain the item being replaced, did not replace the selected item.
- DefaultFilterTableItems.replace() improved a bit, DefaultFilteredItems.items now a LinkedHashSet.
- DefaultFilterTableItems.DefaultVisibleItems.set() now sorts.
- FilterModel.FilteredItems no longer extends Observable.
- DefaultFilterTableItems.merge() refactored.
- DefaultFilterTableItems.remove() refactored.
- FilterTableModel.RowEditor.set(), rowIndex parameter added.
### is.codion.framework.domain
- Entity.Builder.originalPrimaryKey() added.
- AttributeDefinition.trim() added along with TRIM_STRINGS configuration value.
### is.codion.framework.model
- AbstractEntityEditModel now handles edit events, EntityEditModel.add(), remove() and replace() removed, AbstractEntityEditModel.replaceForeignKey() removed, inserted(), updated() and deleted() added.
- EntityTableModel.handleEditEvents() removed.
- EntitySearchModel.Builder.handleEditEvents() added.
- EntityTableModel.editModel() inferred return type removed.
- AbstractEntityTableModel.replaceEntitiesByKey() refactored and renamed.
- EntityEditEvents removed, EntityEditModel.EditEvents added along with editEvents().
- EntitySearchModel.Builder.condition()  now accepts a null argument.
- DefaultEntitySearchModel, improved exception message when refreshing in case the condition supplier returns null or a condition for the incorrect type.
### is.codion.swing.common.ui
- DefaultFilterTableColumnModel, validation for unique model indexes and identifiers added.
- FilterTableColumn.setModelIndex() now throws UnsupportedOperationException.
- MOUSE_WHEEL_SCROLLING configuration property added to ComboBoxBuilder, SpinnerBuilder and SliderBuilder.
### is.codion.swing.framework.model
- EntityComboBoxModel.Builder.condition() now accepts a null argument.
- DefaultEntityComboBoxModel, improved exception message when refreshing in case the condition supplier returns null or a condition for the incorrect type.
### is.codion.plugin.flatlaf.intellij.themes
- HighContrast theme now based on the on from IntelliJ, as in FlatLaf.

## 0.18.30
### is.codion.common.model
- FilterModel.SortModel added along with sort().
- FilterModel.VisibleItems.sort() renamed sortItems().
- FilterModel.SortModel renamed Sorter.
- FilterModel.VisibleItems.sortItems() renamed back to sort().
- DefaultConditionModel bug fixed, now disables on clear, instead of relying on auto-enable, which fails for non-nullable conditions, since the equal operand doesn't become null when cleared.
### is.codion.swing.common.model
- FilterTableModel.ColumnValues.get() and selected() now returns List instead of Collection.
- FilterTableSortModel renamed FilterTableSorter.
- LookAndFeelComboBox, major memory usage reduction, now only holds on the required defaults.
### is.codion.swing.common.ui
- CompletionDocument bug fixed, prevented combo boxes from selecting a null value, if the model did not contain null.
- ComboBoxMouseWheelListener bug fixed, now selects first item instead of second on down scroll with null selected, if the model did not contain null.
- CompletionDocument.remove() bug fixed, did not handle empty combo box.
### is.codion.framework.model
- EntityTableModel.orderQueryBySortOrder() added.
- AbstractEntityTableModel.orderByFromSortModel() added.
- EntityEditModel.EntityEditor.ValueEditor renamed EditorValue.
- DefaultEntityApplicationModel, entityModels now initialized via constructor parameter, related refactoring.
- EntityQueryModel.LIMIT configuration value added.
### is.codion.swing.framework.model
- SwingEntityModel.Builder removed.
### is.codion.swing.framework.ui
- EntityTablePanel.orderQueryBySortOrder() moved to model.
- EntityPanel.Builder, major simplification and related refactoring.
- EntityApplicationPanel.createEntityPanels() and createSupportEntityPanelBuilders() removed, constructor parameters added.

## 0.18.29
### is.codion.common.model
- ConditionModel.wildcard() moved to Operands, Operands.equalWildcards() added.
### is.codion.swing.common.ui
- FilterTable.ScrollToAdded bug fixed, now stops scrolling after the first row.
- FilterTable.Builder.surrendersFocusOnKeystroke() added.
- DefaultFilterTableCellEditor now sets JComboBox.isTableCellEditor client property for combo boxes.
- FilterTable bug fixed, updateUI() now updates cell editor UIs.
- FilterTable.ControlKeys.TOGGLE_NEXT_SORT_ORDER, TOGGLE_PREVIOUS_SORT_ORDER, TOGGLE_NEXT_SORT_ORDER_ADD and TOGGLE_PREVIOUS_SORT_ORDER_ADD added, replacing TOGGLE_SORT_ORDER and TOGGLE_SORT_ORDER_ADD.
- ColumnConditionPanel bug fixed, incorrect operator caption for NOT_BETWEEN and NOT_BETWEEN_EXCLUSIVE.
- DefaultListBoxBuilder bug fixed, did not populate combo box model with initial values.
- Controls.empty(), notEmpty() and get(index) removed, related refactoring.
- Controls.Builder no longer adds empty Controls instances, skips leading and trailing separators, related refactoring.
- FilterTable.Builder.startEditing(keyStroke) added.
- DefaultFilterTableCellEditor now configures JCheckBox background and text field horizontal alignment according to the table cell renderer.
### is.codion.framework.domain
- DualValueColumnCondition now throws exception if a bound value is null.
- SingleValueColumnCondition now throws exception if a required bound value is null.
- DualValueColumnCondition bug fixed, incorrect operators used for NOT_BETWEEN and NOT_BETWEEN_EXCLUSIVE.
### is.codion.framework.domain.db
- MetaDataSchema now supports databases without schemas, as in, SQLite.
### is.codion.framework.db
- EntityConnectionProvider.connection() inferred return type removed.
- AbstractEntityConnectionProvider.validateConnection() replaced with validConnection(), connection() no longer final.
### is.codion.framework.db.local
- LocalEntityConnectionProvider now overrides connection() with LocalEntityConnection return type.
### is.codion.framework.model
- DefaultEntityTableConditionModel bug fixed, inCondition() and notInCondition() now return isNull() and isNotNull() respectively when no operands are specified.
- DefaultEntityTableConditionModel now returns an appropriate greaterThan or lessThan condition when either the lower or upper bound is missing for between conditions.
### is.codion.swing.framework.model
- SwingEntityTableModel.isCellEditable() now final, protected editable() added.
### is.codion.swing.framework.ui
- EntitySearchField bug fixed, did not initialize correctly when instantiated with a search model with non-empty selection.
- EntityTablePanel.ControlKeys.DECREMENT_SELECTION and INCREMENT_SELECTION keys changed from ALT-SHIFT to CTRL-SHIFT.
- EntityApplicationPanel.Builder.LoginProvider removed, loginProvider() replaced with userSupplier().
- EntityApplicationPanel.Builder.ConnectionProviderFactory removed, Builder.connectionProvider() added, related refactoring.
- EntityApplicationPanel.Builder.defaultLoginUser(), automaticLoginUser() and userSupplier() renamed defaultUser(), user() and user() respectively.
- EntityApplicationPanel.Builder.loginRequired() removed.
- EntityApplicationPanel.Builder.connectionProvider(EntityConnectionProvider) and user(User) added, connectionProvider(EntityConnectionProvider.Builder) replaced with connectionProvider(Function<User, EntityConnectionProvider>).
- EntityPanelBuilder.createPanel() bug fixed, no longer validates model types when constructor parameter type is the base model class.
- DefaultEditComponentFactory bug fixed, text input panel not initialized with the current value.
- DefaultEditComponentFactory.MAXIMUM_TEXT_FIELD_LENGTH replaced with DEFAULT_TEXT_FIELD_COLUMNS, back to text input panels for all strings, with the number of columns depending on the value and maximum length.
### is.codion.tools.generator.model
- DomainGeneratorModel now supports databases without schemas and users, as in, SQLite.
### is.codion.tools.generator.ui
- DomainGeneratorPanel.USER_REQUIRED configuration property added.

## 0.18.28
### is.codion.common.model
- FilterModel.VisibleItems.added() added.
- FilterModel.Items.replace() added.
### is.codion.swing.common.model
- DefaultFilterTableItems.DefaultVisibleItems now always sorts when items are added, even when added at a specific index.
- FilterTableModel.RowEditor added.
### is.codion.swing.common.ui
- FilterTable.scrollToAddedItem() added.
- FilterTable.scrollToCoordinate() renamed scrollToRowColumn().
### is.codion.framework.domain
- ColumnDefinition.lazy() and selectable() replaced with selected().
- MultiValueColumnCondition bug fixed, now rejects empty values for IN and NOT_IN.
- Entity.Key.get() renamed value().
- Entity.clearPrimaryKey() moved to Builder.
- Entities.keyBuilder() moved to Entity.Builder.key().
### is.codion.framework.model
- EntityModel.DetailModels.get() now returns a Map, related refactoring.
- Remove type inference return values, convenient but unsafe.
- ModelLink, model type parameters added, removed from static builder factory methods.
- EntityEditModel.Insert, Update and Delete renamed InsertEntities, UpdateEntities and DeleteEntities.
- EntityEditModel.afterUpdate() map keys are now an immutable copy of the entity before update, instead of only the original primary key.
- EntityTableModel.OnInsert.ADD_TOP and ADD_TOP_SORTED replaced with PREPEND and ADD_BOTTOM and ADD_BOTTOM_SORTED with APPEND.
- EntityEditModel.beforeUpdate() observer data now a Collection instead of a Map.
### is.codion.swing.framework.ui
- Remove type inference return values, convenient but unsafe.
- EntityPanelBuilder.createPanel(), createEditPanel() and createTablePanel() error message on incorrect model type improved.
- EntitySearchField.Builder.selectorFactory() function input now EntitySearchField instead of EntitySearchModel.
- EntitySearchField.DefaultListSelector now uses the search field stringFactory.
- EntitySearchField.Selector.select(), dialogOwner parameter removed, search field used.

## 0.18.27
### is.codion.common.core
- Value.set() and map() return value removed.
- AbstractValue now only compares the values when set if the notification policy requires it.
- Configuration property value methods now statically imported.
### is.codion.common.db
- Database.subqueryRequiresAlias() removed, related refactoring.
- Database.subqueryRequiresAlias() reintroduced.
### is.codion.common.model
- DefaultConditionModel.DefaultSetCondition refactored.
- MultiSelection.Indexes now extends Value.
- MultiSelection.Items now extends Value.
- SingleSelection.Item replaced with Value.
- ConditionModel.Builder.operands() added, InitialOperands removed.
- MultiSelection.Indexes.set(Collection) removed.
### is.codion.common.rmi
- SerializationWhitelist renamed SerializationFilter, whitelist implementation removed, now based on the built in pattern based filter.
- SerializationFilterFactory, configuration properties renamed, some cleanup, docs improved.
### is.codion.swing.common.ui
- ColumnConditionPanel.ComponentFactory, component() methods replaced with equal(), upper(), lower() and in().
- LookAndFeelEnabler.enableLookAndFeel() now fallbacks to the defaultLookAndFeel, if the user preference one is not available.
- DialogBuilder.onBuild() added.
- CalendarPanel.doubleClicked() added.
- DefaultCalendarDialogBuilder now accepts the selected date when the day selection panel is double clicked.
- FilterTable.Export.replaceNewline(String) added, defaults to a single space, DefaultExport now automatically trims strings.
- FilterTable.Builder.cellSelectionEnabled().
- FilterTable, column moving, resizing and sorting now based on lead selection index instead of selected column.
### is.codion.framework.db.rmi
- LocalConnectionHandler, method logging improved, fetch/return connection no longer logged during an open transaction.
- LocalConnectionHandler, local connection creation logged.
### is.codion.framework.domain
- Entity.entityType() renamed type().
- EntityDefinition.entityType() renamed type().
- Entity.Key.entityType() renamed type().
- Column.Setter added.
- Column.Fetcher renamed Getter for consistency.
- DefaultColumnDefinitionBuilder bug fixed, columnClass() did not replace the default setter.
### is.codion.framework.model
- DefaultForeignKeyConditionModel now links search models to their respective operands.
- ForeignKeyDetailModelLink, configuration methods renamed along with associated properties.
- DefaultEntityModel, type parameters now refer to EntityModel and EntityEditModel instead of DefaultEntityModel and AbstractEntityEditModel.
- DefaultEntityModel now abstract, renamed AbstractEntityModel.
- DetailModelLink and ForeignKeyDetailModelLink now Builder based, implementations package private and final.
- DetailModelLink and ForeignKeyDetailModelLink renamed ModelLink and ForeignKeyModelLink.
- EntityModel.DetailModels.linked() renamed active().
- EntityModel.DetailModels.link() replaced with active().
- ModelLink, type parameters removed.
- EntityModel, M type parameter removed.
- EntityModel.link() added, now throws exception in case multiple fitting foreign keys are found.
- EntityModel.DetailModels.contains(EntityType) and contains(Class) removed.
- AbstractEntityModel bug fixed, now initializes a detail model link if active when added.
- AbstractEntityModel now calls onSelection() for all detail model links, not just active ones.
- DefaultModelLink.onSelection() does nothing unless link is active.
- EntityEditModel.value() removed.
- EntityEditModel.PERSIST_FOREIGN_KEYS moved to EntityEditor, some docs fixes and minor cleanup.
- ForeignKeyModelLink.Builder now extends ModelLink.Builder.
- EntityModel, M type parameter reintroduced.
### is.codion.swing.framework.model
- DefaultSwingForeignKeyConditionModel now links search and combo box models to their respective operands.
### is.codion.swing.framework.ui
- EntityConditionComponentFactory no longer links foreign key components to operands.
- DefaultEntityApplicationPanelBuilder now adds the framework version to system properties along with the application version.
- EntityPanel.DetailPanels.linked() renamed active().
### is.codion.tools.monitor.ui
- Demo server monitor split into separate demo-server-monitor module.
### is.codion.tools.generator.ui
- Demo domain generator split into separate demo-domain-generator module.

## 0.18.26
### is.codion.common.model
- TableConditionModel.ConditionModelFactory removed, related refactoring.
- ConditionModel.SetCondition added along with set().
### is.codion.swing.common.model
- FilterComboBoxModel.Builder.filterSelected() added, now final, ComboBoxSelection removed.
### is.codion.swing.common.ui
- ColumnConditionPanel.ControlKeys.CLEAR added.
- ComponentBuilder.TRANSFER_FOCUS_ON_ENTER removed.
- DefaultControlsBuilder.separatorAt() bug fixed, appended instead of inserting at index.
- DefaultControlsBuilder, now prevents multiple consecutive separators from being added via actions().
- DefaultFilterTableSearchModel optimized, searchResults no longer ValueList based.
- DefaultFilterTableSearchModel now clears the search text when columns are modified, which also clears the result.
### is.codion.framework.server
- Demo server split into separate demo-server module.
### is.codion.framework.model
- DefaultEntityQueryModel.conditionChanged() bug fixed, no longer active when limit, orderBy or attributes have changed.
- EntityQueryModel.resetConditionChanged() removed.
- EntitySearchModel.Builder.condition() added.
- ForeignKeyConditionModel.equalSearchModel() and inSearchModel() moved to ForeignKeyOperands.
- EntityConditionModel.attribute() replaced with column() and foreignKey().
- ForeignKeyConditionModel now an interface.
- EntityConditionModel renamed EntityTableConditionModel.
- AttributeConditionModelFactory renamed EntityConditionModelFactory.
- ForeignKeyConditionModel.ForeignKeyOperands removed.
- EntityConditionModelFactory.conditionModel(ForeignKey) now returns ForeignKeyConditionModel.
- EntitySearchModel.Builder.columns() renamed searchColumns().
- EntityTableConditionModel no longer extends TableConditionModel.
- EntityTableConditionModel.setEqualOperand() and setInOperands() removed.
- DefaultEntityQueryModel bug fixed, refactored in order to prevent ConcurrentModificationException, no longer List based.
### is.codion.swing.framework.model
- SwingForeignKeyConditionModel.equalComboBoxModel() and inSearchModel() moved to SwingForeignKeyOperands.
### is.codion.swing.framework.ui
- EntityTablePanel.SHOW_REFRESH_PROGRESS_BAR renamed REFRESH_PROGRESS_BAR, now true by default.
- EntitySearchField bug fixed, no longer updates the background color when disabled.
- EntitySearchField.searchOnFocusLost now final, searchOnFocusLost() removed.
- EntityEditComponentPanel.InputFocus.transferOnEnter() removed.
- SwingEntityTableModel.EntityColumnFilterFactory bug fixed, did not include foreign key filters.
- SwingForeignKeyConditionModel now an interface, extends ForeignKeyConditionModel.
- SwingAttributeConditionModelFactory renamed SwingEntityConditionModelFactory.
- SwingForeignKeyConditionModel.SwingForeignKeyOperands removed.
- EntitySearchField.selectionToolTip() now performs some basic html escaping.
- EntitySearchField bug fixed, no longer selects all and moves the cursor when returning from the selection dialog.
- EntityEditComponentPanel.InputFocus.transferOnEnter() reintroduced.
- DefaultEditComponentFactory, EntitySearchField no longer performs search on focus lost.
- EntitySearchField.Builder, method return type fixed.
- EntityComponents.textField() bug fixed, did not set the format and tooltip text for numerical and temporal fields.
- EntityEditComponentPanel.InputFocus.AfterInsert bug fixed, component supplier initialized incorrectly, always returned null.

## 0.18.25
### is.codion.common.db
- ConnectionFactory.createConnection() and ConnectionProvider.connection() overload without User parameter added.
### is.codion.common.model
- FilterModel.Refresher.success() and failure() renamed result() and exception() respectively, related renaming.
- FilterModel.Items no longer extends Observable.
- FilterModel.Items.add() and remove() now void.
- ConditionModel.Builder.operands() added along with InitialOperands.
### is.codion.framework.domain
- DefaultEntityValidator.valid() now final.
- AttributeDefinition.Builder.mnemonicResourceKey() added.
- ForeignKeyDefiner.softForeignKey() replaced with ForeignKeyDefinition.Builder.soft().
- EntityDefinition.cacheToString() added, redundant comment cleanup.
- Entity.Key.entityDefinition() renamed definition().
- Entity.Key.primaryKey() renamed primary().
- ObservableValues.empty() renamed isEmpty(), notEmpty() removed.
- Observable.isNotNull() removed.
### is.codion.framework.model
- EntitySearchModel.Builder.attributes() added.
- EntitySearchModel.Builder.orderBy() added.
- EntitySearchModel.entityType() replaced with entityDefinition().
- EntitySearchModel.stringFunction() now final and no longer Value based.
- EntitySearchModel.stringFunction() renamed stringFactory().
- EntitySearchModel.separator() now final and no longer Value based.
- EntitySearchModel.description() removed.
- EntitySearchModel.reset(), searchStringModified(), stringFactory() and separator() removed.
- EntitySearchModel.Selection.string() and strings() added.
- EntitySearchModel.Selection.string() and strings() now sorted.
- EntitySearchModel.Search added, related refactoring and renaming.
- EntitySearchModel.Search.text() replaced with strings(), Builder.separator() and stringFactory() removed.
- AttributeConditionModelFactory bug fixed, now initializes the equal operand of non-null boolean condition models.
### is.codion.swing.common.model
- FilterComboBoxModel.ItemComboBoxModelBuilder.selected() added.
### is.codion.swing.common.ui
- FilterTableCellRenderer.UISettings.selectionForeground() added.
- DefaultFilterTableCellRenderer uses UISettings.selectionForeground().
- LookAndFeelEnabler.platform() added.
- PlatformLookAndFeelProvider added, related refactoring.
- LookAndFeelSelectionDialogBuilder.includePlatformLookAndFeels() added along with INCLUDE_PLATFORM_LOOK_AND_FEELS, for excluding platform look and feels from the selection if auxiliary ones are available.
- Components.textField() no longer forwards call to NumberField in case of numerical values.
- ColumnConditionPanel.FieldFactory.createLowerField() and createUpperField() now with default implementations.
- TransferFocusOnEnter.forwardAction() and backwardAction() removed, transfer focus actions now singletons.
- ColumnConditionPanel.FieldFactory refactored and renamed ComponentFactory, related renaming and refactoring.
- ConditionPanel.condition() renamed model(), related renaming.
### is.codion.swing.framework.model
- EntityComboBoxModel.entityType() replaced with entityDefinition().
### is.codion.swing.framework.ui
- EntityComponents.textField() now forwards call to NumberField in case of numerical attributes.
- EntityComponents.textField() now creates an non-focusable, read only text field for item based attributes.
- EntitySearchField.selectorFactory now final, selectorFactory() removed.
- EntitySearchField.searchIndicator now final, searchIndicator() removed.
- EntityComponents.supports() removed, unused.
- EntitySearchField now displays the selected entities in a multiline tooltip instead of the model description.
- EntitySearchField refactored.
- EntitySearchField.Build.separator() and stringFactory() added, related refactoring.
- EntitySearchField.Builder.selectAllOnFocusGained() removed, related refactoring.
- EntitySearchField, EntitySearchFieldPanel.MultiSelectionBuilder and SingleSelectionBuilder added along with Factory, related refactoring.
- EntityComponentFactory renamed EditComponentFactory.
- EntityComponents.MAXIMUM_TEXT_FIELD_LENGTH configuration value added.
- EntitySearchField.Builder.editable() added.
- EntityComponents.MAXIMUM_TEXT_FIELD_LENGTH moved to DefaultEditComponentFactory.
- EntityTablePanel.orderByFromSortModel() empty order by clause bug fixed, now excludes non-column based attributes correctly.
### is.codion.tools.generator.ui
- DomainGeneratorPanel bug fixed, did not display exceptions happening during async table model refresh.

## 0.18.24
### is.codion.common.core
- DefaultObserver bug fixed, did not work correctly when a consumer implemented both Runnable and Consumer, such as Event, then it was notified only as Runnable.
### is.codion.swing.common.model
- ItemComboBoxModel.builder() moved to FilterComboBoxModel.
- ItemComboBoxModel removed, methods moved to FilterComboBoxModel.
- DefaultItemComboBoxModelBuilder null handling now nullItem() based.
### is.codion.swing.common.ui
- LookAndFeelPanel.initializeLookAndFeelDefaults() error message improved.
- ExceptionDialogBuilder.WRAPPER_EXCEPTIONS, RuntimeException re-added, but unwrapping now unwraps according to the exact class, not isAssignableFrom, RemoteException removed.
- LookAndFeelProviders added, ServiceLoader based, related refactoring.
- LookAndFeelProvider.CROSS_PLATFORM and SYSTEM configuration values removed.
- LookAndFeelComboBox now populates the first item with the system or cross platform look and feels, depending on LookAndFeelComboBox.DEFAULT_LOOK_AND_FEEL.
- LookAndFeelProvider renamed LookAndFeelEnabler, LookAndFeelProviders renamed LookAndFeelProvider, related refactoring.
- LookAndFeelEnabler.enableLookAndFeel() added, related refactoring.
### is.codion.swing.framework.ui 
- DefaultEntityApplicationPanelBuilder no longer validates that the look and feel exists on the classpath, should not prevent application start.
- EntityApplicationPanel.Builder.defaultLookAndFeelClassName() and lookAndFeelClassName() renamed defaultLookAndFeel() and lookAndFeel() respectively, overloaded with Class parameter. 
### is.codion.plugin.flatlaf.intellij.themes
- Added a bunch of IntelliJ theme based look and feels along with all of those available in com.formdev.flatlaf-intellij-themes.
- IntelliJThemes now implements LookAndFeelProviders.
- Module is.codion.plugin.intellij.themes renamed is.codion.plugin.flatlaf.intellij.themes.
- is.codion.plugin.flatlaf.intellij.themes.material.ArcDark renamed ArcDarkMaterial, was being used instead of non-material ArcDark.
### is.codion.plugin.flatlaf
- FlatLookAndFeelProviders in module is.codion.plugin.flatlaf added.

## 0.18.23
### is.codion.common
- JSpecify annotations applied to common modules.
## is.codion.common.core
- ValueObserver.getOrThrow() added.
- ValueObserver merged with Observable, related refactoring and renaming.
- Mutable removed.
- is.codion.common.observer package renamed observable.
- Value no longer extends Consumer.
- Observable.getOrThrow() happy path optimized.
- DefaultObserver refactored, improved and optimized.
- Value.nullable() renamed isNullable(), Value.value() factory method renamed nullable(), Value.nonNull() factory method added.
- Values.builder() removed.
## is.codion.common.db
- Database.connectionProvider() no longer accepts null.
- ResultPacker.pack() no longer skips null instances returned from get(), caller must handle any null values encountered.
### is.codion.common.model
- ConditionModel.dateTimePattern() now returns Optional.
- ConditionModel.wildcard() now back to being Value based instead of Mutable.
- TableConditionModel.persist() added, for excluding conditions when clearing the model.
- MultiItemSelection.Index added.
- FilterModel.Refresher.observable() renamed active().
- ConditionModel.Operands.lowerBound() and upperBound() shortened to lower() and upper().
- FilterModel.refresh() and related methods moved to Items, related refactoring.
- TableSummaryModel.summaryModel() renamed get().
- FilterModel.Items.addItem(), addItems(), removeItem() and removeItems() renamed add() and remove().
- FilterMode.VisibleItems.itemAt() renamed get(), addItemAt() and addItemsAt() renamed add(), setItemAt() renamed set(), removeItemAt() and removeItemsAt() renamed remove().
- SingleItemSelection and MultiItemSelection renamed SingleSelection and MultiSelection.
- FilterModel.VisibleItems.comparator() added.
### is.codion.common.rmi
- ServerConfiguration.serverName() now throws exception if the server name supplier returns null or an empty string.
- Server.serverLoad() removed, related refactoring.
- ServerConfiguration.Builder.rmiClientSocketFactory() and rmiServerSocketFactory() removed.
- ServerConfiguration.builderFromSystemProperties() bug fixed, failed if no AUXILIARY_SERVER_FACTORY_CLASS_NAMES were specified.
### is.codion.dbms.h2
- H2DatabaseFactory.runScript() static methods replaced with ScriptRunner.
### is.codion.swing.common.model
- FilterComboBoxModel.ComboBoxSelection.value() and nullSelected() removed.
- DefaultFilterTableSelection bug fixed, back to inheriting from DefaultListSelectionModel since some JTable keyboard actions rely on it.
- DefaultFilterComboBoxModel.DefaultComboBoxItems.removeItem() now sets the selection to null if the selected item is removed, addItems() and removeItems() implemented.
- DefaultFilterComboBoxModel events fixed, related refactoring.
- DefaultFilterTableModel synchronized.
- DefaultFilterComboBoxModel synchronized.
- FilterTableSortModel.sortingEnabled() replaced with locked().
- FilterTableSortModel.Sort added along with sort(), replacing setSortOrder() and addSortOrder().
- FilterTableSortModel.ColumnSort added along with columnSort(), replacing columnSortOrder(identifier) and columnSortOrder().
- FilterTableSortModel.locked() moved to Sort.
- FilterTableModel.FilterTableItems added, refreshStrategy() moved.
- DefaultFilterTableItems refactored from DefaultFilterTableModel.
- FilterTableModel.Columns renamed TableColumns.
- FilterTableSortModel.Sort and sort() renamed Order and order() respectively.
- FilterTableSortModel.columnSort() renamed columns(), sorted() added.
- FilterTableModel.sorter() renamed sort().
- FilterTableSortModel.ascending() and descending() added.
- FilterTableModel.ColumnValues added along with values(), getStringAt(), values() and selectedValues() moved to ColumnValues as string(), get() and selected() respectively.
- DefaultFilterTableItems.add(item) and add(items) now sort the visible items after adding.
### is.codion.swing.common.ui
- TableConditionPanel bug fixed, clear control did not use TableConditionModel.clear().
- SearchHighlighter refactored.
- TemporalField.setTemporal(), getTemporal() and temporalValue() renamed set(), get() and observable() respectively.
- NumberField.number() replaced with set(), get() and observable(), optional() added.
- ProgressWorker.Builder.onCancelled() handler now gets called in case the background task throws CancelException.
- DefaultProgressWorkerDialogBuilder, CancelException handling removed, some refactoring.
- FilterTable bug fixed, sorting actions no longer enabled for columns with sorting locked in the sort model.
- ComboBoxMouseWheelListener and SpinnerMouseWheelListener bug fixed, no longer enabled when component is disabled.
- CalendarPanel.Builder.enabled() added.
- FilterTableSearchModel.Results added along with results(), related refactoring and renaming.
- FilterTable.DefaultBuilder now validates column model indexes.
- CalendarPanel.CalendarDate and CalendarDateTime added along with date() and dateTime(), related refactoring.
- FilterTable.searchModel() and summaryModel() renamed search() and summaries() respectively.
- ExceptionDialogBuilder.WRAPPER_EXCEPTIONS no longer contains RuntimeException, now that we've stopped using checked exceptions.
- LookAndFeelComboBox bug fixed, now handles the case when the current look and feel is not available in the combo box model.
### is.codion.framework.domain
- EntityDefinition.description() now returns Optional.
- DefaultEntityDefinition, source attributes validated for denormalized attributes.
- DenormalizedValueProvider now validates the denormalized attribute in case the source is a foreign key.
- Entity.groupByValue() can now handle null values.
- AbstractCondition now throws exception if the number of condition columns does not match the number of values.
- Condition.custom() moved to ConditionType.get().
- ConditionType.get() overloaded with a single column and value and no columns.
### is.codion.framework.db.core
- EntityConnectionProvider.clientType() and clientVersion() now return Optional.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.createValueString() bug fixed, no longer crashes when the number of condition columns does not match the number of values.
### is.codion.framework.model
- DefaultForeignKeyDetailModelLink now uses TableConditionModel.persist() to exclude the associated foreign key condition from being cleared.
- EntityEditModel.EditableEntity and EditableValue renamed EntityEditor and ValueEditor respectively.
- EntityEditModel.validate() methods moved to EntityEditor.
- AbstractEntityEditModel.DefaultEntityEditor moved up to package level.
- EntityEditModel.EntityEditor.refresh() moved to EntityEditModel along with entityConnectionProvider.
- EntityEditModel.entity() renamed editor().
- EntityEditModel.EntityEditor.Modified now only active when the entity exists, consistent with ValueEditor.modified(), EntityEditor.edited() removed.
- EntityModel.DetailModels added, related refactoring and renaming.
- EntityApplicationModel.EntityModels added, related renaming.
- EntityEditModel.createForeignKeySearchModel() and foreignKeySearchModel() renamed createSearchModel() and searchModel() respectively.
### is.codion.swing.framework.model
- SwingEntityEditModel.createForeignKeyComboBoxModel() and foreignKeyComboBoxModelModel() renamed createComboBoxModel() and comboBoxModel() respectively.
### is.codion.swing.framework.ui
- TabbedApplicationLayout.applicationPanel() removed.
- EntityApplicationPanel.displayEntityPanelFrame() and displayEntityPanelDialog() now initialize the focus by activating the panel when opened.
- EntityPanel.activateEvent() renamed activated().
- EntityApplicationPanel.initializedEvent() renamed initialized().
- EntityApplicationPanel.requestInitialFocus() added, called by DefaultEntityApplicationBuilder on application start.
- EntityApplicationPanel.extit(), unsaved modification handling improved, related refactoring.
- EntityPanel.activated() replaced with requestDisplay() and displayRequested(), ApplicationLayout.activate() and DetailController.activate() renamed display().
- EntityPanel.DetailPanels added, related refactoring.
- EntityPanel.builder(SwingEntityModel) removed
- EntityApplicationPanel.displayEntityPanel() renamed displayEntityPanelWindow().
- EntityPanel.Display added.
- EntityPanel.activate() bug fixed, requests display first, to ensure correct initial focus.
- EntityPanel.Display change reverted, activate() and activated() reintroduced, needs polishing.
- EntityComponents.foreignKeyComboBox(), foreignKeyComboBoxPanel(), foreignKeySearchField(), foreignKeySearchFieldPanel(), foreignKeyTextField() and foreignKeyLabel() renamed comboBox(), comboBoxPanel(), searchField(), searchFieldPanel(), textField() and entityLabel() respectively.
- EntityEditComponentPanel.createForeignKeyComboBox(), createForeignKeyComboBoxPanel(), createForeignKeySearchField(), createForeignKeySearchFieldPanel(), createForeignKeyTextField() and createForeignKeyLabel() renamed createComboBox(), createComboBoxPanel(), createSearchField(), createSearchFieldPanel(), createTextField() and createEntityLabel() respectively.
- EntityComponents.component() now returns a entity text field for foreign keys.
- EntityComponents.entityLabel(), EntityEditComponentPanel.createEntityLabel() removed.
- EntityComponents.list() removed.
- EntityEditComponentPanel.InputFocus added, related refactoring.
- EntityEditComponentPanel.selectInputComponent() moved to EntityEditPanel, selectableComponents() replaced with EntityEditPanel.Config.excludeFromSelection().
- DefaultEntityApplicationPanelBuilder now validates that the look and feel exists on the classpath.

## 0.18.22
### is.codion.common.core
- PropertyStore.systemProperties() now uses a DefaultSystemPropertyFormatter, which formats class and module paths as one item per line.
### is.codion.common.rmi
- ConnectionRequest.clientTypeId() renamed clientType().
### is.codion.common.model
- MultiItemSelection.Indexes.moveDown() and moveUp() renamed increment() and decrement() respectively.
- MultiItemSelection.singleSelectionMode() renamed singleSelection().
### is.codion.swing.common.ui
- Completion.NORMALIZE configuration value added.
- Completion.COMBO_BOX_COMPLETION_MODE renamed COMPLETION_MODE.
- ComboBoxBuilder.normalize() added.
- ItemComboBoxBuilder.normalize() added.
- Completion, CompletionDocument refactored to support accented character input in Linux.
- ComboBoxBuilder and ItemComboBoxBuilder.normalize() parameter now boolean.
- Completion.Builder added, Normalize removed, related refactoring.
- ComponentBuilder.name() added.
- TableConditionPanel.get() and get(identifier) renamed panels() and panel() respectively.
- FilterTable.createSingleSelectionModeControl() renamed createSingleSelectionControl().
- TextComponentBuilder.initialCaretPosition() renamed caretPosition(), InitialCaretPosition renamed CaretPosition.
- LookAndFeelProvider.lookAndFeel() no longer throws Exception.
### is.codion.framework.domain
- DerivedAttribute.SourceValues.optional() default implementation removed.
- DefaultEntity.DefaultSourceValues implements optional(), no longer throws exception in case the attribute is not a source attribute.
### is.codion.swing.framework.ui
- EntityEditComponentPanel, create component methods now assign a name to the component, using attribute.toString().
- EntityTablePanel.ControlKeys.MOVE_SELECTION_DOWN and MOVE_SELECTION_UP renamed INCREMENT_SELECTION and DECREMENT_SELECTION respectively, related renaming.
- EntityTablePanel.ControlKeys.SELECTION_MODE renamed SINGLE_SELECTION, Config.includeSelectionModeControl() renamed includeSingleSelectionControl().
- EntityTablePanel.Config.POPUP_MENU_LAYOUT and TOOLBAR_LAYOUT configuration values added.
- EntityApplicationPanel, button for displaying system properties added to about panel, DISPLAY_SYSTEM_PROPERTIES configuration value added.

## 0.18.21
### is.codion.common.db
- DatabaseException now extends RuntimeException, no longer checked.
- ReportException now extends RuntimeException, no longer checked.
### is.codion.swing.common.ui
- ExceptionDialogBuilder.unwrap() added.
### is.codion.framework.domain
- AuditColumn removed, unused.
- AbstractAttributeDefinition, Item based attributes now use a custom comparator, sorting by caption.
- AttributeDefinition.definitionComparator() removed.
- Entity.groupKeysByType() moved to Entity.Key and renamed groupByType().
- Entity.Key.copyBuilder() renamed copy().
- Entity.Copy.immutable() removed.
- ValidationException now extends RuntimeException, no longer checked.
### is.codion.framework.db
- EntityConnection.transaction() now catches Throwable.
- EntityConnection.Transactional and TransactionalResult.execute() now throw Exception.
### is.codion.swing.framework.ui
- EntityTableCellRenderer, Item based cells now use the default horizontal alignment instead of the one based on the the item value type.
- DefaultEntityApplicationPanelBuilder bug fixed, exception handling during application start improved.
### is.codion.plugin.imagepanel
- NavigableImagePanel.isWithinImage() bug fixed, now returns false if image is null.

## 0.18.20
### is.codion.common.model
- FilterModel.VisibleItems.comparator() removed.
### is.codion.framework.domain
- DefaultAttribute.DefaultType.validateType() bug fixed, error message now contains the attribute.
- DefaultEntityDefinition, improved error message on duplicate attribute names.
### is.codion.swing.common.model
- DefaultFilterComboBoxModel.DefaultComparator bug fixed, did not use collator to sort strings.
- FilterComboBoxModel.NullItem removed.
- FilterComboBoxModel.Builder added, related refactoring.
- FilterComboBoxModel.ComboBoxSelection.translator() removed, Builder.translator() added.
- ItemComboBoxModel.SelectedItemTranslator refactored.
### is.codion.swing.common.ui
- FilterTableSortModel.sortingChanged() renamed observer, now propagates the sorting state instead of a column identifier.
- FilterTableSortModel.sortOrder() replaced with columnSortOrder(), sortPriority() removed, ColumnSortOrder.priority() added.
- FilterTableSortModel.sorted() removed.
- FilterTableSortModel.setSortingEnabled() and isSortingEnabled() replaced with State based sortingEnabled().
- FilterTableSortModel, refactoring mistake fixed, sortOrder() no longer returns Optional.
- FilterTableSortModel moved back to swing.common.model.
### is.codion.swing.framework.model
- EntityComboBoxModel.Filter and ForeignKeyFilter added.
- DefaultEntityComboBoxModel bug fixed, now uses the comparator from the entity it is based on.
- EntityComboBoxModel.ForeignKeyFilter.set() overloaded for a single Key.
- EntityComboBoxModel.Builder.comparator() added.
- DefaultEntityComboBoxModel.SelectedItemTranslator removed.
- EntityComboBoxModel.ForeignKeyFilter.get() added.
### is.codion.swing.framework.ui
- EntityApplicationPanel now disposes all windows on exit.
- EntityTablePanel, row limit configuration field now selects all on focus gained.
- EntityTablePanel, row limit configuration now accessible by double clicking the status panel.
### is.codion.tools.generator.domain
- DomainSource refactored.
- DomainSource can now generate DTOs.

## 0.18.19
### is.codion.common.model
- ConditionModel.WILDCARD default now PREFIX_AND_POSTFIX.
- FilterModel.Refresher.supplier() removed.
### is.codion.swing.common.model
- DefaultFilterComboBoxModel.DefaultComboBoxItems.visiblePredicate bug fixed, now Notify.WHEN_SET.
- DefaultFilterTableModel.VisiblePredicate.predicate bug fixed, now Notify.WHEN_SET.
- ItemComboBoxModel no longer extends DefaultFilterComboBoxModel, now a factory class.
- ItemComboBoxModel.Builder along with builder() added, replacing factory methods.
- FilterComboBoxModel.ComboBoxSelection.validPredicate() removed.
- FilterComboBoxModel.ComboBoxItems.validator() removed.
### is.codion.swing.common.ui
- DefaultFilterTableCellRenderer.DefaultBuilder bug fixed, useBooleanRenderer now initialized before settings, in order for a correct horizontal alignment for boolean columns.
- FilterTableCellRenderer.Factory.create() T type parameter removed.
- FilterTableColumnModel.identifiers() added.
- DefaultFilterTableCellRenderer bug fixed, cell specific background color now included in alternate row coloring, some refactoring and renaming.
### is.codion.framework.db
- DefaultLocalEntityConnection.delete() bug fixed, database exception now with the correct Operation.
### is.codion.swing.framework.model
- EntityComboBoxModel, foreign key filtering and linking improved.
- EntityComboBoxModel.foreignKeyVisiblePredicate() renamed foreignKeyFilterPredicate().
- EntityComboBoxModel.ForeignKeyFilters added, related refactoring.
- EntityComboBoxModel now an interface.
- EntityComboBoxModel.ForeignKeyFilters renamed ForeignKeyFilter.
- EntityComboBoxModel.ForeignKeyComboBoxModelFactory and ForeignKeyComboBoxModelLinker removed, ForeignKeyFilter.link() added.
- EntityComboBoxModel.Builder added, related refactoring.
- EntityComboBoxModel.ForeignKeyFilter.builder() added.
- EntityComboBoxModel.ForeignKeyFilter.builder() now sets includeNull() to true if the foreign key is nullable.
- EntityComboBoxModel.foreignKeyFilter() renamed filter().
### is.codion.swing.framework.ui
- EntityTablePanel.Config.cellRenderer() and cellEditor() added.
- EntityComboBox.model() added for consistency.
- EntityComboBox.createForeignKeyFilterControl() removed.
- EntityTablePanel, no longer removes tooltips from south toolbar buttons, seem to only block mouse cursor in MetalLookAndFeel.
- EntityTableCellRenderer bug fixed, create(Attribute, SwingEntityTableModel) never got called.
- EntityTable.Config.cellEditorFactory() and cellRendererFactory() added.
- EntityTableCellRenderer.Factory.create() T type parameter removed.
- EntityDependenciesPanel.displayDependenciesDialog() removed, EntityTablePanel and EntityEditPanel refactored accordingly.
- EntityTablePanel no longer applies preferences when constructed, applyPreferences() now public.
- EntityPanel.applyPreferences() now public.
- EntityApplicationPanel now handles applying preferences for its entity panels.
- EntityTablePanel now remembers and reuses the dependencies dialog size.
- EntityTablePanel now remembers and reapplies column user preferences for dependency panels, related refactoring.
- EntityApplicationPanel, cached entity panels displayed via displayEntityPanel() now remember their size next time they are opened.
- EntityPanelBuilder bug fixed, no longer overrides the panel condition and filter view, unless explicitly set in the builder.
- EntityApplicationPanel.USE_CLIENT_PREFERENCES renamed USER_PREFERENCES_ENABLED and RESTORE_DEFAULT_PREFERENCES added.
- EntityApplicationPanel.CALL_SYSTEM_EXIT added.
- EntityComboBox.foreignKeyComboBox() and ForeignKeyComboBoxFactory removed.

## 0.18.18
### is.codion.common.db
- DatabaseFactory.createDatabase() renamed create().
- DatabaseConnection.rollbackTransaction() and commitTransaction() no longer ignore exceptions, now throw SQLException.
### is.codion.common.model
- ColumnConditions renamed TableConditionModel.
- TableConditionModel.ColumnConditionFactory renamed ConditionModelFactory.
### is.codion.swing.common.ui
- FilterColumnConditionPanel.Builder.operatorCaptions() added.
- ColumnConditionPanel.identifier() removed along with type parameter.
- FilterColumnConditionPanel column identifier type parameter removed, related refactoring.
- FilterTableCellEditorFactory.tableCellEditor() renamed create() for consistency.
- FilterTableCellRendererFactory.tableCellRenderer() renamed create() for consistency.
- ColumnConditionsPanel.selectableConditionPanels() back to returning Collection instead of Map.
- ColumnConditionPanels.conditionPanels(), selectableConditionPanels() and selectConditionPanel() renamed panels(), selectablePanels() and selectPanel() respectively.
- FilterTable.filterPanel() renamed filters().
- FilterTableCellRendererFactory moved to FilterTableCellRenderer and renamed Factory.
- FilterTableCellEditorFactory moved to FilterTableCellEditor and renamed Factory.
- ColumnConditionPanels.selectablePanels() and selectPanel() renamed selectable() and select() respectively.
- FilterTable.Builder.conditionState() renamed filterState().
- DefaultToolBarBuilder bug fixed, now cleans up separators like DefaultMenuBuilder, related refactoring.
- ColumnConditionPanel.caption() removed, related refactoring.
- ColumnConditionsPanel captions function added as constructor parameter.
- ColumnConditionPanel renamed ConditionPanel.
- ColumnConditionsPanel.panels() and panel() renamed get().
- ColumnConditionsPanel renamed TableConditionPanel.
- ConditionPanel.ConditionState renamed ConditionView.
- FilterColumnConditionPanel.Fields added.
- FilterTableColumnModel.Visible and Hidden added, related refactoring.
- FilterTableColumnModel.containsColumn() and resetColumns() renamed contains() and reset() respectively.
- FilterColumnConditionPanel bug fixed, did not link all components to locked state.
- TableConditionPanel bug fixed, incorrect baseBundleName in MessageBundle.
- FilterColumnConditionPanel renamed ColumnConditionPanel.
- ConditionPanel.conditionView() and TableConditionPanel.conditionView() renamed view().
- FilterTableCellRenderer.CellColors replaced with ColorProvider, Builder.foreground() and background() added, related refactoring.
- FilterTableCellRenderer.Builder, column identifier type parameter removed.
- FilterTableCellRenderer.Factory.create() parameter now column identifier instead of column.
- FilterTableCellRenderer.Builder, column value type parameter added.
- FilterTableCellEditor.Factory.create() parameter now column identifier instead of column.
- FilterTableCellRenderer.UISettings added, DefaultFilterTableCellRenderer refactored.
- FilterTable.Builder.cellEditor() and cellRenderer() added, related refactoring.
- FilterTableCellRenderer.Color.Provider.color() column parameter added.
- FilterTableCellRenderer.Builder row and column identifier type parameters added.
- FilterTable.Builder.cellEditor() and cellRenderer() now long Supplier based.
- FilterTableCellRenderer, renaming and refactoring.
- FilterTableCellRenderer.ColorProvider.color() row and column index parameters replaced with row item and column identifier.
- FilterTableCellRenderer column type parameter added, related refactoring.
### is.codion.framework.domain
- Entity.copy(), copyBuilder() and deepCopy() moved to Entity.Copy, renamed mutable(), builder() and deep() respectively, immutable() added.
- ImmutableEntity bug fixed, StackOverflowError when creating an immutable entity with cyclical foreign key dependencies, some refactoring.
- Entity.Copy.deep() removed.
- EntityDefinition.backgroundColorProvider() and foregroundColorProvider() removed.
- EntityDefinition.conditionProvider() renamed condition().
### is.codion.framework.db
- EntityConnection.rollbackTransaction() and commitTransaction() no longer ignore exceptions, now throw DatabaseException.
- EntityConnection.transaction() added along with Transactional and TransactionalResult.
- EntityConnection.Transactional and TransactionalResult.execute() now throw Exception instead of DatabaseException.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.valueMissingOrModified() bug fixed, could not discern a missing value from a null original value, since the incorrent entity was being used when checking, test case improved.
### is.codion.framework.model
- EntityConditions.AdditionalCondition moved to EntityQueryModel, additionalWhere() and additionalHaving() renamed where() and having() respectively.
- EntityConditions renamed EntityConditionModel.
- EntityColumnConditionFactory renamed AttributeConditionModelFactory.
- EntityTableModel.backgroundColor() and foregroundColor() removed.
### is.codion.swing.framework.model
- SwingEntityColumnConditionFactory renamed SwingAttributeConditionModelFactory
### is.codion.swing.framework.ui
- EntityApplicationPanel.Builder.ConnectionProviderFactory.createConnectionProvider() renamed create().
- EntityTablePanel.conditionPanel() renamed conditions().
- EntityTablePanel.Config.includeFilterPanel(), includeConditionPanel() and includeSummaryPanel() renamed includeFilters(), includeConditions() and includeSummary() respectively.
- EntityDependenciesPanel, dependencies dialog no longer modal.
- EntityTablePanel.Config.conditionState() and filterState() added.
- EntityDialogs.EntitySelectionDialogBuilder.configureTablePanel() added.
- EntityTableCellRendererBuilder removed.
- EntityTablePanel.Config.configureTable() renamed table().
- EntityTableCellRendererFactory replaced with EntityTableCellRenderer.
- EntityTable.Config.configureTable() renamed table().
- EntityTableCellRenderer.EntityColorProvider and Factory added.

## 0.18.17
### is.codion.common.core
- Value.Builder.initialValue() renamed value.
### is.codion.common.model
- Unused slf4j dependency removed.
- ConditionModel.identifier() removed, related refactoring.
- ConditionModel.AutomaticWildcard renamed Wildcard.
- ConditionModel.wildcard() now Mutable instead of Value.
### is.codion.swing.common.model
- DefaultFilterTableModel, null item rejection improved.
- DefaultFilterTableSelection, null item rejection improved.
- FilterTableModel.conditions() renamed filters().
- TableConditionModel.conditions() renamed get().
- TableConditionModel renamed TableConditions.
- ConditionModelFactory renamed ColumnConditionFactory.
- ColumnConditionFactory.createColumnCondition() renamed create().
- TableConditions renamed ColumnConditions.
### is.codion.swing.common.ui
- AbstractComponentBuilder.setInitialValue() removed, no longer necessary now that the component value is always created, which is now used to set the initial value.
- SpinnerNumberValue now non-null and validates the value according to the model minimum and maximum, if specified.
- FilterTableCellRenderer.backgroundColor() tableModel parameter replaced with conditionModel
- DefaultFilterTableCellRenderer condition model cache removed.
- ComponentBuilder.initialValue() renamed value().
- AbstractComponentBuilder bug fixed, now only sets the componentOrientation if one has been specified, since it can affect the horizontalAlignment of components.
- AbstractSpinnerBuilder hack added to preserve the horizontal editor alignment through UI changes.
- FileInputPanel.ByteArrayInputPanelValue.setComponentValue() no longer throws UnsupportedOperationException.
- FileInputPanel improved, related refactoring.
- FilterTableCellRenderer.Builder.condition() renamed filter().
- TableConditionPanel.conditionModel() renamed conditions().
- FilterTable.Builder.resizeRowToFitEditor() added along with RESIZE_ROW_TO_FIT_EDITOR configuration value.
- FilterColumnConditionPanel.FieldFactory, type parameter added to create methods.
- NumberField.getNumber(), setNumber() and value() replaced with Mutable number().
### is.codion.framework.model
- DefaultEntityConditionModel, no longer wraps a single condition in a condition combination.
- EntityConditionModel.AdditionalCondition added, related refactoring.
- EntityTableConditions renamed EntityConditions.
### is.codion.swing.framework.ui
- EntityTableCellEditorFactory.editModel() added.
- EntityTableCellRenderer removed.
- EntityTableCellEditorFactory.builder() now final, tableCellRenderer() no longer final.
- EntityTableCellRendererBuilder, query condition model cache removed.
- EntityEditComponentPanel.requestComponentFocus() now uses requestFocusInWindow() instead of requestFocus().

## 0.18.16
### is.codion.common.core
- AbstractValue.link/unlink(ValueObserver) bug fixed, did not support multiple links.
### is.codion.common.model
- SingleSelectionModel and SelectionModel renamed SingleSelection and Selection respectively.
- FilterModel.clear() moved to Items.
- FilterModel.Refresher.refresh() removed, refresh() now protected in AbstractRefresher.
- ColumnSummaryModel renamed SummaryModel.
- SingleSelection and Selection renamed SingleItemSelection and MultiItemSelection respectively.
- FilterModel.Items.Visible and Filtered moved to FilterModel and renamed VisibleItems and FilteredItems respectively.
- common.model.loadtest and randomizer packages moved to codion-loadtest-core module.
- Item no longer extends Comparable.
### is.codion.swing.common.model
- FilterComboBoxModel.includeNull() and nullItem() moved to NullItem.
- FilterComboBoxModel.replace() moved to FilterComboBoxModelItems.
- FilterComboBoxModel.validator() moved to FilterComboBoxModelItems.
- FilterComboBoxModel.cleared() moved to FilterComboBoxModelItems.
- FilterComboBoxModel.selectedItemTranslator() moved to FilterComboBoxSelectionModel and renamed translator().
- FilterComboBoxModel.FilterComboBoxModelItems renamed FilterComboBoxItems.
- FilterComboBoxModel.validSelectionPredicate() moved to FilterComboBoxSelectionModel and renamed validPredicate().
- FilterComboBoxModel.filterSelectedItem() moved to FilterComboBoxSelectionModel and renamed filterSelected().
- FilterTableSelectionModel moved to FilterTableModel and renamed TableSelection.
- FilterComboBoxModel.FilterComboBoxSelectionModel renamed ComboBoxSelection.
- FilterComboBoxModel.FilterComboBoxItems renamed ComboBoxItems.
- DefaultFilterComboBoxModel.Selected bug fixed, selection empty state now set before fireContentsChanged() is called.
### is.codion.swing.common.ui
- FilterTableSearchModel.searchPredicate() renamed predicate().
- FileInputPanel.Builder now Path based.
- FileInputPanel.BuilderFactory added, now Path or byte[] based.
- DefaultFilterTableCellEditor.isCellEditable() now returns true for events other than double click, in order to respect the default cell editor table action.
- AbstractSpinnerBuilder, editable spinner now overridden in order for the editor to receive the focus when used as a cell editor.
### is.codion.framework.model
- EntityComboBoxModel.linkForeignKeyFilterComboBoxModel() and linkForeignKeyConditionComboBoxModel() replaced with foreignKeyComboBoxModelLinker() returning a ForeignKeyComboBoxModelLinker.
- EntityTableModel.rowCount() removed.
- EntityEditModel.EditableEntity.changed() renamed valueChanged().
### is.codion.swing.framework.model
- SwingEntityTableModel bug fixed, constructor used refresh, which could be async, instead of adding items directly to the model.
### is.codion.swing.framework.ui
- EntityComponentFactory.caption() added, related refactoring.
- EntityComponentFactory, Attribute type parameter removed, DefaultEntityComponentFactory refactored accordingly.
- EntityComponents now supports byte[].

## 0.18.15
### is.codion.common.core
- StateObserver.isNull(), isNotNull() and nullable() now have default implementations.
### is.codion.common.model
- FilterModel.Items.visiblePredicate() moved to Items.Visible and renamed predicate().
- FilterModel, methods for adding and removing items now return true if the items are/were visible.
- FilterModel, addSorted() methods removed.
- FilterModel, index based add and remove methods moved to Items.Visible.
- FilterModel.comparator() and sort() moved to Items.Visible.
- FilterModel.Refresher.items() renamed supplier().
- FilterModel.refreshThen() and Refresher.refreshThen() renamed refresh().
- FilterModel.addItem(), addItems(), removeItem() and removeItems() moved to FilterModel.Items.
### is.codion.swing.common.ui
- FilterTableCellRenderer now caches the filter condition models to reduce memory churn during repaint.
### is.codion.framework.model
- ForeignKeyDetailModelLink, configuration values renamed for clarity, a couple more added along with tests.
- EntityEditModel.EditableEntity and EditableValue added, related refactoring.
- AbstractEntityEditModel.validate(Entity) now final.
- AbstractEntityEditModel bug fixed, inserting, updating and deleting modified entities no longer trigger modification warnings.
- EntityEditModel.EditableEntity.clear() overridden, now clears all values from the entity as opposed to setting defaults.
- EntityComboBoxModel.createForeignKeyFilterComboBoxModel() and createForeignKeyConditionComboBoxModel() replaced with foreignKeyComboBoxModel() returning a ForeignKeyComboBoxModelFactory.
### is.codion.swing.framework.ui
- EntityPanel.Config.description now initialized with entity description.
- EntityTableCellRenderer now caches the query condition models to reduce memory churn during repaint.
- EntityComboBox.createForeignKeyFilterComboBox() replaced with foreignKeyComboBox() returning a ForeignKeyComboBoxFactory.
### is.codion.tools.generator.domain
- DomainSource.apiSearchString() bug fixed, space added after interface name, since table names can have common prefixes.

## 0.18.14
### is.codion.common.core
- PropertyStore, property access now based on predicates instead of key prefixes.
- ValueObserver and ValueSupplier no longer extend Supplier.
- EventObserver renamed Observer and moved to observable package.
- observable package renamed observer.
- DefaultObserver.removeWeakListener() and removeWeakConsumer() bug fixed, could possibly return true even if the listener was not removed, due to a null weak reference being removed.
- AbstractItem collator now ThreadLocal based.
- Mutable split from Observable.
- MethodLogger.Entry.hasChildEntries() removed.
- Item no longer Serializable, only the implementations.
- Mutable.clear() added.
### is.codion.common.model
- FilterModel.items() now Observable based, related refactoring.
- FilterModel.Items added, related refactoring.
- FilterModel.containsItem(), visible() and filtered() moved to Items, containsItem() renamed contains().
- FilterModel.filterItems() moved to Items, renamed filter().
- FilterModel.Refresher.success() now includes the refresh result.
- FilterModel.includeCondition() renamed visiblePredicate().
- TableSelectionModel moved to FilterModel and split into SingleSelectionModel and SelectionModel.
- SingleSelectionModel.selectionNotEmpty() removed.
- FilterModel.Items.VisibleItems and FilteredItems added, Items.visible(), filtered(), indexOf() and itemAt() moved.
- FilterModel.visiblePredicate() moved to Items.
- FilterModel.VisibleItems and FilteredItems.size() added.
- FilterModel.SelectionModel.isSelected() removed, SelectedItems and SelectedIndexes.contains() added.
- FilterModel.SingleSelectionModel and SelectionModel moved to common.model.selection package.
- FilterModel.selectionModel() renamed selection().
- SelectionModel, most methods renamed.
- SelectionModel.clear() moved to SingleSelectionModel.
- FilterModel.sortItems() renamed sort().
- FilterModel.Items.count() added, Items.Visible and Filtered.size() renamed count().
- TableConditionModel and ColumnConditionModel moved to condition package.
- TableSummaryModel and ColumnSummaryModel moved to package summary.
- TableConditionModel.conditionModel() renamed condition().
- ColumnConditionModel.columnClass() renamed valueClass().
- ColumnConditionModel renamed ConditionModel.
- TableConditionModel and ConditionModel.conditionChanged() renamed changed().
- TableConditionModel.conditions() and enabled(identifier) removed, condition() renamed get(), optional() added.
### is.codion.swing.common.model
- DefaultFilterComboBoxModel refactored.
- FilterTableModel.dataChanged() removed.
- FilterTableModel, a few methods moved to FilterModel.
- FilterTableModel.indexOf() and itemAt() moved to FilterModel.Items.
- FilterTableModel, methods for adding and removing items moved to FilterModel.
- DefaultFilterComboBoxModel.Selected bug fixed, refactoring mistake.
- FilterModel.Items.VisibleItems and FilteredItems renamed Visible and Filtered respectively.
- FilterTableModel.filterModel() renamed conditionModel().
- FilterTableModel.conditionModel() renamed conditions().
### is.codion.swing.common.ui
- FilterTable, now propagates the associated MouseEvent as the source of the ActionEvent when doubleClickAction is performed.
- MenuBuilder no longer extends MenuItemBuilder.
- ComponentDialogBuilder.closeEvent() renamed closeObserver().
- ColumnConditionPanel.focusGainedEvent() renamed focusGainedObserver().
- DefaultMenuBuilder bug fixed, now trims and prevents multiple separators.
- Control.commandControl(), actionControl() and toggleControl() renamed command(), action() and toggle() respectively.
- FilterTable.filterPanel() renamed conditionPanel().
- ColumnConditionPanel.conditionModel() renamed condition().
### is.codion.framework.model
- EntityEditModel.valueEdited() renamed edited().
- EntityEditModel.entity() now Mutable based.
- EntityTableConditionModel.enabled() now StateObserver based.
- EntityQueryModel split from EntityTableModel.
- AbstractEntityEditModel.DefaultUpdate.UpdateResult.handle() bug fixed, no longer triggers EntityEditPanel.beforeEntity().
- EntityTableConditionModel renamed EntityConditionModel.
- EntityConditionModelFactory renamed EntityColumnConditionModelFactory.
- EntityQueryModel.query() added for overriding the default query mechanism.
- EntityTableModel.selectionChanged() removed.
- EntitySearchModel.Selection added.
- AbstractEntityTableModel.find() bug fixed, now searches through all items, not just visible.
- AbstractEntityTableModel.indexOf() now loop based.
- EntityTableModel.find() and indexOf() removed.
- AbstractEntityTableModel.tableModel() renamed filterModel().
- EntityEditEvents.addListener() methods replaced with observer() methods.
- EntityConditionModel.attributeCondition() renamed attribute() added.
- EntityQueryModel.conditionModel() renamed conditions().
- EntityColumnConditionModelFactory renamed back to EntityConditionModelFactory.
### is.codion.swing.framework.model
- EntityComboBoxModel.setForeignKeyFilterKeys() renamed filterByForeignKey(), getForeignKeyFilterKeys() renamed foreignKeyFilterKeys().
- AbstractEntityTableModel extracted from SwingEntityTableModel.
- SwingEntityTableModel.tableModel() factory method replaced with constructor overloads, related refactoring.
- SwingEntityConditionModelFactory renamed SwingEntityColumnConditionModelFactory.
- SwingEntityColumnConditionModelFactory renamed back to SwingEntityConditionModelFactory
### is.codion.swing.framework.ui
- EntityTablePanel bug fixed, Config.SHOW_REFRESH_PROGRESS_BAR now used for default config value.
- EntityDialogs bug fixed, now respects the location if specified.
- EntityTablePanel, edit panel dialog location now follows mouse when displayed on double click.
- EntityApplicationPanel.exitEvent() renamed exitObserver().
- EntityDependenciesPanel no longer public, needs a better api.
### is.codion.framework.domain
- DefaultKey.isNull(column) now throws exception in case the column is not part of the key.
### is.codion.framework.server
- AbstractRemoteEntityConnection.closedEvent() renamed closedObserver().
### is.codion.tools.monitor.model
- ConnectionPoolMonitor.statisticsEvent() renamed statisticsObserver().
- ConnectionPoolMonitor.statisticsObserver() renamed statisticsUpdated().
### is.codion.tools.loadtest.ui
- ItemRandomizerPanel.selectedItems() now Observable based.

## 0.18.13
### is.codion
- Event suffix removed from methods returning EventObserver, related renaming.
### is.codion.common.core
- Observable added.
- Item.get() renamed value(), no longer extends Supplier.
- Observable no longer extends Supplier.
### is.codion.common.rmi
- DefaultRemoteClient.withDatabaseUser() bug fixed, did not copy client host and creationTime. 
### is.codion.swing.common.model
- TableSelectionModel, selectedIndex, selectedIndexes, selectedItem and selectedItems now Observable based.
- TableSelectionModel.SelectedIndexes added.
- TableSelectionModel.SelectedItems added.
- TableSelectionModel.moveSelectionDown() and moveSelectionUp() moved to SelectedIndexes and renamed moveDown() and moveUp() respectively.
- NullableToggleButtonModel.toggleState() now Observable based.
- TableSelectionModel.SelectedIndexes.set(Collection<Integer>) added.
- TableSelectionModel.SelectedItems.set(Collection<R>) added.
### is.codion.swing.common.model
- FilterComboBoxModel.selectionChanged() removed, Observable based selectedItem() added.
### is.codion.swing.common.ui
- ComponentBuilder memory leaks prevented by replacing lambdas and anonymous inner classes with static classes.
- NullableCheckBox.getNullableModel() renamed model(), getState() removed.
### is.codion.framework.domain
- Domain.configureConnection() and configureDatabase() renamed configure().
### is.codion.framework.model
- EntityEditModel.valueEvent(attribute) removed.
- EntityEditModel.put(), get(), remove() and optional() removed.
- EntityEditModel.insertUpdateOrDelete() renamed afterInsertUpdateOrDelete().
### is.codion.swing.framework.model
- SwingEntityEditModel.createComboBoxModel(), nullItem caption now static.
### is.codion.swing.framework.ui
- EntityPanel.Config.entityPanel(), EntityTablePanel.Config.entityTablePanel() type parameter added.
### is.codion.tools.loadtest.ui
- ItemRandomizerPanel refactored.

## 0.18.12
### is.codion.swing.common.ui
- AbstractComponentBuilder bug fixed, now sets the initial component value only if an initialValue has been set, otherwise model based components (List, ComboBox etc.) clear the initial model state.
- ComponentBuilder.clear() removed, AbstractComponentBuilder now always creates the associated ComponentValue, related refactoring.
- AbstractComponentBuilder now adds the associated ComponentValue as a client property on the resulting component.
- FilterTableCellRenderer.Settings.selectionBackgroundColor() and backgroundShaded() bug fixed alternate row coloring now correct.
- FilterTableCellRenderer.Settings.alternateRowColor() renamed alternateRow(), now static.
### is.codion.swing.framework.ui
- EntityPanel.createControlPanel() toggle button type now the default BUTTON.
- EntityPanel, overridable controlComponent() replaced with Config.controlComponent().
- EntityPanel, overridable editBasePanel() replaced with Config.editBasePanel().
- EntityTableCellRendererBuilder.EntitySettings.backgroundColorShaded() bug fixed, alternate row coloring now correct.

## 0.18.11
### is.codion.common.model
- ColumnConditionModel, bound value getters and setters removed.
- ColumnConditionModel.operand() added.
- DefaultColumnConditionModel refactored.
- ColumnConditionModel.Operand renamed Operands.
### is.codion.framework.domain.db
- Column.AuditColumnDefiner added, related refactoring.
### is.codion.swing.common.model
- DefaultFilterComboBoxModel.filterSelectedItem() now false by default, less confusing.
- FilterComboBoxModel.ItemFinder.findItem() now returns Optional.
### is.codion.swing.common.ui
- CalendarPanel.Builder.locale() added.
- CalendarPanel now takes the first day of week according to locale into account.
- CalendarPanel now uses labels instead of buttons to represent days.
- CalendarPanel, ALT modifier removed from day/week keyboard shortcut.
- CalendarPanel bug fixed, day and month labels used default locale instead of the selected one.
- CalendarPanel.Builder.firstDayOfWeek() added, related refactoring.
- DefaultProgressBarBuilder bug fixed, no longer uses a null model for indeterminate progress bars, Look & Feels may require it.
- FilterTableCellRenderer.Settings.backgroundColor() bug fixed, no longer returns alternate row color when alternate row coloring is disabled.
- FilterTableCellRenderer bug fixed, now respects Table.alternateRowColor if set, even if alternate row coloring is disabled.
### is.codion.framework.model
- EntityTableConditionModel.setEqualConditionValue() and setInConditionValues() renamed setEqualOperand() and setInOperands() respectively.
### is.codion.swing.framework.ui
- EntityTablePanel.TablePanel.createColumnSummaryPanels() bug fixed, no longer assumes FilterTableCellRenderer when determining the horizontal alignment.
- EntityTablePanel.setConditionStateHidden(), focus flicker when hiding focused condition/filter panel fixed.

## 0.18.10
### is.codion.common.core
- DatabaseException.statement() and sqlState() now return Optional.
### is.codion.common.model
- TableSelectionModel.selectedItems() and selectedIndexes() added for consistency.
### is.codion.swing.common.ui
- FilterTable.filterPanel() now returns TableConditionPanel.
- FilterTable.Builder.filterPanelFactory added.
- FilterColumnConditionPanel.Builder added, now configures the horizontal alignment of components according to the associated table column.
- InputDialog.show() with closeDialog Predicate parameter added.
- CalendarPanel bug fixed, no more focus flicker when day panel is reset when navigating between months by week, focus now follows day when toggled.
- SelectionDialogBuilder.dialogSize() added.
### is.codion.framework.domain.db
- Module is.codion.framework.domain.db split from is.codion.tools.generator.domain.
- DatabaseDomain renamed SchemaDomain.
- SchemaDomain.SchemaSettings added, audit column names can now be specified.
- SchemaDomain.SchemaSettings.primaryKeyColumnSuffix() added for improved foreign key names.
### is.codion.framework.server
- LocalConnectionHandler now logs exceptions occurring when returning connection to pool.
### is.codion.tools.generator.domain
- DomainSource, domain implementation now in base source package with the API in a separate api package.
### is.codion.tools.generator.model
- DomainGeneratorModel no longer keeps a live Connection instance, now creates short lived connections on demand, related refactoring.
### is.codion.swing.framework.ui
- EntityDialogs.DefaultEditAttributeDialogBuilder, bug fixed, retrying a failed update now working again.
- EntityDialogs.EditAttributeDialogBuilder.Updater removed.
- EntityDialogs.SelectionDialogBuilder.preferredSize() replaced with dialogSize().
- EntityDialogs.SelectionDialogBuilder renamed EntitySelectionDialogBuilder, implementation refactored, now uses Dialogs.actionDialog().
### is.codion.swing.framework.ui.test
- EntityEditPanelTestUnit, createEditPanel() removed, edit panel initializer function parameter added.
- EntityApplicationPanelTestUnit now initializes all entity panels.
- EntityApplicationPanelTestUnit, domainType constructor parameter added, related refactoring.

## 0.18.9
### is.codion
- columnIdentifier renamed identifier where applicable.
### is.codion.common.core
- Memory utility class removed.
- Separators utility class removed.
- State.Builder now extends Value.Builder.
### is.codion.common.rmi
- ServerConfiguration.Builder.connectionMaintenanceIntervalMs() renamed to connectionMaintenanceInterval().
- ServerAdmin, ServerStatistics.allocatedMemory() renamed totalMemory().
- RemoteClient.Builder added, replacing static factory methods.
### is.codion.swing.common.model
- DefaultFilterTableSelectionModel, inheritance replaced with composition.
### is.codion.swing.common.ui
- MemoryUsageField removed.
- TableConditionPanel.Factory.create(), onPanelInitialized parameter added.
- FilterTableConditionPanel.initializedEvent() removed, onPanelInitialized parameter added to factory method.
- TemporalField, TemporalFieldPanel, dateTimePattern parameter moved from factory method to builder, related refactoring.
### is.codion.swing.framework.model
- SwingEntityTableModel, bug fixed, three methods that should have been final are now final.
- SwingEntityTableModel, color cache now static.
### is.codion.swing.framework.ui
- EntityEditComponentPanel.component() now protected, attributes() and component(attribute) removed, unused.
- EntityEditComponentPanel.initialFocusComponent(), initialFocusAttribute(), afterInsertFocusComponent(), afterInsertFocusAttribute() and selectableComponents() now protected.
- EntityEditPanel.control() and controls() now protected.

## 0.18.8
### is.codion.common.core
- Value.BuilderFactory added, nullable() and nonNull() methods replaced with builder() returning a BuilderFactory.
- AbstractValue.get() now implemented and final, protected getValue() added, clearValue() removed.
- ValueObserver.isNullable() renamed back to nullable(), no factory method conflict any more.
- Text.WILDCARD_CHARACTER removed, wildcards no longer configurable.
- Value.value() factory method overloaded with initialValue.
- PropertyStore.propertyStore() and writeToFile() parameters changed from File to Path.
### is.codion.common.rmi
- ServerConfiguration.connectionLimit() added.
### is.codion.swing.common.ui
- FilterColumnConditionPanel, minor focus related refactoring.
- TextComponents.selectAllOnFocusGained() and selectNoneOnFocusGained() removed.
### is.codion.framework.server
- EntityServerConfiguration.connectionLimit() moved up to ServerConfiguration.
- EntityServerConfiguration.LOG removed, related refactoring.
### is.codion.swing.framework.model
- SwingForeignKeyConditionModel bug fixed, IN operator only selected by default if entity is searchable.
### is.codion.swing.framework.ui
- EntityTablePanel, EDIT control used as double click action if available.
- TabbedDetailLayout bug fixed, detail panel no longer loses focus when embedded, focus flicker reduced by clearing the focus.
- EntityDialogs.DefaultEditEntityDialogBuilder bug fixed, now reverts any edits on cancel.
### is.codion.plugin.jasperreports
- Dependencies fixed, org.apache.xmlgraphics no longer excluded, automatic module info added.

## 0.18.7
### is.codion.common.core
- DatabaseConnection.getConnection() now throws IllegalStateException if the connection has been closed, valid() added.
- State.Builder.validator() type parameter widened, now consistent with Value.addValidator().
### is.codion.common.model
- ColumnConditionModel.Builder.operator() added for specifying the default condition operator.
### is.codion.swing.common.ui
- SearchHighlighter.Builder added, scrollYRatio and scrollXRatio added.
- TextComponentBuilder.initialCaretPosition() added along with InitialCaretPosition enum.
- TextComponentBuilder.caretUpdatePolicy() added.
- SearchHighlighter now updates its color scheme dynamically when the look and feel is changed.
### is.codion.framework.domain
- DomainModel.add(EntityDefinition.Builder... builders) removed.
- DomainModel, DefaultEntities.setStrictForeignKeys() renamed validateForeignKeys().
- AttributeDefinition.prepareValue() removed, functionality moved to DefaultEntity, decimal fraction digits coming from database no longer modified.
- AbstractAttributeDefinitionBuilder.attribute no longer protected, public accessor available.
- DerivedAttributeDefinition caching can now be disabled, cached() added, default true, cached values can be removed via remove() and are included when entities are serialized.
- AttributeDefinition.denormalized() removed, no longer used.
- KeyGenerator.Identity added.
- DefaultColumnDefinition.BigDecimalFetcher now strips trailing zeros from values coming from the database.
### is.codion.framework.model
- ForeignKeyConditionModel now defaults to Operator.IN when available.
- DefaultForeignKeyDetailModelLink.setForeignKeyCondition() now always uses Operator.IN.
- EntityTableModel.getRowCount() renamed rowCount().
### is.codion.swing.framework.ui
- EntityTablePanel, bug fixed, three methods that should have been final are now final.
- SwingForeignKeyConditionModel now defaults to Operator.IN when available.
### is.codion.tools.generator.domain
- DomainSource no longer adds KeyGenerator.identity() import unless it is actually used.
### is.codion.plugin.jasperreports
- JasperReports automatic module names updated, hopefully the ones they end up using.

## 0.18.6
### is.codion
- Dependency cleanup using dependency-analysis-gradle-plugin.
- BuildReportsPlugin replaced with io.github.f-cramer.jasperreports.
### is.codion.common.core
- ProxyBuilder.DefaultHandler.invoke() bug fixed, now unwraps the InvocationTargetException and rethrows the target exception.
- ValueLink, automatically reverting a value change on exception functionality removed, far from bulletproof especially when dealing with component values.
### is.codion.swing.common.ui
- FilterTable.createAutoResizeModeControl() renamed createSelectAutoResizeModeControl()
- Controls.Builder.controls() parameter now Collection<? extends Control>.
- FilterTable.createSelectAutoResizeModeControl() bug fixed, was only enabled when column model was unlocked.
- FilterTable.createToggleAutoResizeModelControls() added.
### is.codion.framework.domain
- Entity.mapToPrimaryKey() renamed primaryKeyMap().
- Entity.entitiesByValue() removed.
- DefaultEntity bug fixed, no longer caches values of derived attributes without source attributes.
### is.codion.framework.domain.test
- EntityFactory.populateForeignKeys() removed, related refactoring.
- DomainTest now prevents transactions from being closed on the active connection during a test.
### is.codion.framework.db.core
- DefaultLocalEntityConnection.createValueString() bug fixed, now catches Exception instead of just SQLException, since creating a log message should never fail.
### is.codion.plugin.jasperreports
- JasperReports upgraded to 7.0.0.
### is.codion.swing.framework.ui
- EntityTablePanel.ControlKeys.COLUMN_AUTO_RESIZE_MODE renamed SELECT_AUTO_RESIZE_MODE.
- EntityTablePanel.ControlKeys.TOGGLE_AUTO_RESIZE_MODE_CONTROLS added along with AutoResizeModeSelection and Config.autoResizeModeSelection().
- EntityTablePanel.setupStandardControls() bug fixed, no longer overwrites previously configured controls.
### is.codion.tools.loadtest.ui
- LoadTestPanel now displays an indeterminate progress bar while shutting down.

## 0.18.5
### is.codion.common.core
- DefaultProxyBuilder.MethodKey now caches the hashCode.
- ProxyBuilder.ProxyMethod.invoke() now throws Throwable.
### is.codion.common.db
- AbstractConnectionPoolWrapper now uses ProxyBuilder.
### is.codion.framework.domain.test
- EntityTestUnit renamed DomainTest.
- DomainTest.EntityFactory refactored.
- DomainTest.EntityFactory.foreignKey() and createValue() renamed entity() and value().
### is.codion.plugin.imagepanel
- NavigableImagePanel bug fixed, now creates the navigation image when it is enabled for the first time.
### is.codion.tools.generator.model
- Module is.codion.tools.generator.domain split from model.
### is.codion.tools.monitor.ui
- HostMonitorPanel, refresh toolbar removed.
### is.codion.swing.common.ui
- DefaultFilterTableSearchModel bug fixed, no longer throws ArrayIndexOutOfBoundsException when searching through a table with one or more hidden columns.
- FilterTable.Builder.cellEditorFactory() added along with FilterTableCellEditor, FilterTableCellEditorFactory and DefaultFilterTableCellEditor.
### is.codion.swing.framework.ui
- EntityTablePanel bug fixed, refresh progress bar did not updateUI() when switching look and feel.
- EntityApplicationPanel.exit() now catches Throwable when trying to save preferences, logged as error, otherwise it can prevent application exit.
- EntityTablePanel.Config.cellEditorComponentFactories removed, functionality moved to FilterTable.
- EntityTableCellEditorFactory added.

## 0.18.4
### is.codion
- Load test, generator and server monitor modules moved to tools directory.
- Load test, generator and server monitor modules renamed.
- Load test, generator and server monitor module packages renamed to reflect module names.
### is.codion.swing.common.tools.model
- Module renamed to is.codion.swing.common.loadtest.model.
### is.codion.swing.common.tools.ui
- Module renamed to is.codion.swing.common.loadtest.ui.
### is.codion.framework.domain.entity.test
- EntityTestUtil replaced with EntityTestUnit.EntityFactory, related refactoring.
### is.codion.swing.framework.model.tools
- EntityLoadTestUtil removed.
- Module renamed to is.codion.swing.framework.generator.model.
### is.codion.swing.framework.ui.tools
- Module renamed to is.codion.swing.framework.generator.ui.
### is.codion.swing.framework.ui
- DefaultEntityApplicationPanelBuilder bug fixed, no longer tries to create a default login user when no default username is available in preferences.

## 0.18.3
### is.codion.common.db
- ConnectionPoolWrapper.poolDataSource() removed, getPool() renamed connectionPool(), related refactoring.
- AbstractConnectionPoolWrapper.connectionPool now final.
### is.codion.common.rmi
- RemoteClient.clientHost() no longer nullable, RemoteClient.UNKNOWN_HOST added.
- ServerConfiguration.rmiClientSocketFactory(), rmiServerSocketFactory() and objectInputFilterFactoryClassName() now return Optional.
### is.codion.common.model
- DefaultLoadTest.DefaultBuilder.user() null check added.
- ColumnConditionModel.format() now returns Optional.
### is.codion.swing.common.ui
- Controls.Config.standard() renamed control().
- NumberField.numberValue() renamed value().
- KeyEvents.Builder.enable() and disable() overloaded with Collection parameter.
- ControlKey.defaultKeyStroke() now Value based and configurable.
- Controls.Config.create(), ControlMap parameter added, related refactoring.
- Controls.Config renamed Layout, standard controls layouts can now be configured, related refactoring.
- ControlKeyStrokes removed, instance methods moved to ControlMap, static helper methods moved to KeyEvents, related refactoring.
- Controls.Layout no longer extends ControlsKey.
- ControlKey.name() added.
- Controls.Builder.controls(Collection<Control> controls) added, related cleanup.
- FilterTableColumn.toolTipText() now returns Optional.
- DefaultControlMap.control() and controls(), control key not found error message now contains the control key name, test improved.
### is.codion.swing.framework.ui
- EntityTablePanel bug fixed, summary panel toggle control displayed only if a summary panel is available.
- EntityApplicationPanel.createMainMenuControls() and related methods now Optional based.
- EntityApplicationPanel, control for opening log folder added to help menu, related refactoring.
- EntityPanel, EntityEditPanel, EntityTablePanel.Config.keyStroke() now consumer based providing access to the current keyStroke.
### is.codion.swing.framework.server.monitor
- ServerMonitorPanel, ClientUserMonitorPanel, shutdown and disconnect confirmation changed from OK/Cancel to Yes/No.

## 0.18.2
### is.codion.swing.common.model
- DefaultFilterTableModel now validates column identifier uniqueness.
### is.codion.swing.common.ui
- Control.control() renamed commandControl().
- Control.BuilderFactory.actionCommand() renamed action().
- FilterTable now validates column identifier uniqueness.
- FilterTableColumn.setIdentifier() now throws UnsupportedOperationException instead of IllegalStateException.
- ControlSet renamed ControlMap, ControlId renamed ControlKey.
- NumberDocument, NumberField.setRethrowValidationException() replaced with setSilentValidation().
### is.codion.framework.domain
- DefaultColumnDefinition.groupBy, aggregate, selectable and lazy no longer transient.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.createValueString() bug fixed, did not respect Column.Converter.handlesNull().
### is.codion.framework.model
- EntityConditionModelFactory, now creates condition models for all attributes, whether selectable or not.
### is.codion.swing.framework.ui
- EntityPanel.Config.editPanelConstraints() and EDIT_PANEL_CONSTRAINTS configuration value added.
- EntityPanel.Navigate bug fixed, navigating down always activated the first detail panel, instead of the currently linked one.

## 0.18.1
### is.codion.swing.common.ui
- TableConditionPanel.initializedEvent() added.
- FilterTable bug fixed, now configures the filter condition panels correctly.
- FilterTableCellRenderer, minor renaming of configuration value keys.
- FilterTableCellRendererFactory.tableCellRenderer() now returns FilterTableCellRenderer instead of TableCellRenderer.
- FilterColumnConditionPanel bug fixed, GREATER_THAN_OR_EQUAL was missing from LOWER_BOUND_OPERATORS.
- FilterTable, mouse click modifier for adding a sort column changed from Ctrl to Alt.
- Control now immutable, related refactoring.
- Controls now immutable, related refactoring.
- Control.BuilderFactory added, related refactoring.
- FilterTableColumn.identifier() added.
- FilterTable.model() added.
- Control related renaming and refactoring.
- ControlId, ControlShortcuts and ControlSet added, KeyboardShortcuts removed, related refactoring.
- KeyEvents, special handling added for JSpinner.
- AbstractSpinnerBuilder, now makes the spinner non-focusable only if editable, editor no longer focusable if not editable, no longer overrides enableTransferFocusOnEnter().
- AbstractControl.Enabler now acts on the EDT.
- AbstractComponentBuilder now always sets the initial value even if it is null, related refactoring.
- ControlShortcuts renamed ControlKeyStrokes.
### is.codion.swing.framework.model
- SwingEntityTableModel.EntityTableColumns, problematic override of comparable() removed.
### is.codion.swing.framework.model.tools
- DomainGeneratorModel bug fixed, sourceDirectorySpecified and domainPackageSpecified states now initialized properly.
- DomainGeneratorModel bug fixed, save now enabled only when a populated schema is selected.
### is.codion.swing.framework.ui
- EntityConditionFieldFactory.createInForeignKeyField() bug fixed, did not handle SwingForeignKeyConditionModel.
- DefaultEntityApplicationPanelBuilder bug fixed, did not close initialization frame on exception.
- EntityTablePanel no longer initializes the table condition panel lazily, now that FilterColumnConditionPanel is initialized lazily.
- EntityApplicationPanel.preferences removed.
- EntityTablePanel.conditionPanelStateChanged() bug fixed, did not initialize the condition scroll pane.
- EntityTablePanel.configureColumnConditionComponent() bug fixed, did not handle combo boxes.
- EntityTablePanel, minor optimization, now uses a single ScrollToColumn instance.
- EntityEditPanel bug fixed, modified warning no longer triggered when the active entity is replaced with an updated version of itself.
- EntityApplicationPanel.createHelpMenuControls() bug fixed, trailing separator removed.
- EntityDialogs.AddEntityDialogBuilder, EditEntityDialogBuilder.confirm() added, default false.
- EntityComboBox, EntityComboBoxPanel.Builder, EntitySearchField, EntitySearchFieldPanel.Builder.confirmAdd() and confirmEdit() added.
- EntityEditComponentPanel.onException() bug fixed, no longer displays cancel exceptions.
- EntityPanel, empty border added around edit panel when displayed in a window.

## 0.18.0
### is.codion
- ServiceConfigurationError caught, cause unwrapped and rethrown.
### is codion.common.core
- Text.SpaceAwareCollator bug fixed, now treats null values as an empty string.
- Nulls utility class added.
- MessageBundle added, Messages service provides a way to override default localization messages.
- is.codion.common.resources renamed resource.
- Value.mapNull() removed, no longer used.
- Messages renamed Resources. DefaultMessageBundle now throws correct exception in case of a missing resource.
- Resources.get() renamed getString(), consistent with ResourceBundle.
- Operator.IN and NOT_IN added.
- Operator, reordered to group single value operators.
- State.Group no longer uses weak references for member states.
- State.Group now enables the previously enabled state when the currently enabled state is disabled, instead of leaving all states disabled.
- State.Group bug fixed, now enables the next state when the currently enabled state is disabled and a previously active state is not available.
- Value.addValidator(), removeValidator(), validator type now ? super T.
### is codion.common.db
- Database.databaseException() renamed exception().
- Database.createConnectionPool() now returns the pool.
- ResultIterator now implementes Iterable.
- Database.COUNT_QUERIES configuration value added.
### is codion.common.model
- ColumnSummaryModel.SummaryValues removed, related refactoring.
- ColumnSummaryModel.SummaryValueProvider renamed SummaryValues, related renaming.
- FilteredModel.Refresher.itemSupplier() renamed items(), related renaming.
- FilteredModel renamed FilterModel.
- ColumnConditionModel.equalValues() replaced with equalValue() and inValues().
- ColumnConditionModel.Factory.supports() renamed includes().
- ColumnConditionModel.Factory.includes() removed, createConditionModel() now returns Optional.
### is.codion.swing.common.model
- FilteredComboBoxModel.ItemFinder.createPredicate() renamed predicate().
- FilteredComboBoxModel.sortVisibleItems() renamed sortItems(), now public.
- FilteredComboBoxModel.sortVisibleItems() bug fixed, now takes the null item into account.
- Controls.Builder.defaults(stopAt) now includes the specified stopAt control instead of stopping before it.
- DialogBuilder, FrameBuilder.titleProvider() renamed title().
- LookAndFeelProvider.addLookAndFeelProvider() renamed addLookAndFeel().
- FilteredTableCellRenderer.Builder.columnShadingEnabled() renamed columnShading().
- FilteredTableModel.Builder.itemValidator() renamed validator(), related renaming.
- Major surgery, FilteredTableModel.sortModel(), searchModel(), summaryModel() and columnModel() moved to FilteredTable, related refactoring.
- FilteredTableModel renamed FilterTableModel, related renaming.
- FilteredComboBoxModel renamed FilterComboBoxModel.
- FilteredTableModel.ColumnValueProvider renamed ColumnValues, related renaming.
- FilterComboBoxModel now interface, DefaultFilterComboBoxModel added.
### is.codion.swing.common.ui
- ProgressDialog.Builder, ProgressWorkerDialogBuilder.controls() replaced with control().
- ProgressDialog bug fixed, no longer adds an empty south panel when no controls are specified.
- KeyboardShortcut.Shortcut.keyStroke() now returns Optional.
- Control keyboard shortcut handling refactored.
- AbstractComponentBuilder bug fixed, now able to set size values to zero, validates size values.
- FilteredTable.MoveResizeColumnKeyListener bug fixed, now longer triggers when modifiers are added, restricted to the correct keys.
- FilteredTable, move and resize column controls added, default key stroke now configurable.
- FilteredTable, key strokes now configurable.
- FilteredTableCellRenderer.CollColorProvider renamed CellColors.
- FilteredTableCellRenderer.Builder.displayValueProvider() renamed values().
- LookAndFeelProvider.CROSS_PLATFORM and SYSTEM configuration values added.
- Control.copy() added, copying the control with the underlying command.
- EntityPanel.Config.editPanelState() and editPanelStates() renamed initialEditState() and enabledEditStates() respectively.
- TabbedDetailLayout.Builder.panelState() and panelStates() renamed initialDetailState() and enabledDetailStates() respectively.
- FilteredTable renamed FilterTable, related renaming.
- SearchHighlighter.nextSearchPosition() and previousSearchPosition() now public.
- SearchHighlighter default colors now based on the selection color of the component.
- ComponentBuilder.onBuildValue() added, related refactoring.
- LookAndFeelProvider.defaultLookAndFeelName() overloaded with a defaultLookAndFeel parameter.
- FilterTable.copyToClipBoard() bug fixed, always exported the whole table instead of the selected rows.
- ColumnConditionPanel now supports the IN operator.
- ListBoxBuilder added.
- ListBoxBuilder.string() added, providing the string values to render in the list.
- FilterTableCellRenderer.Builder.values() renamed string().
- AbstractColumnConditionPanel and AbstractFilterTableConditionPanel added, related refactoring.
- AbstractColumnConditionPanel, AbstractFilterTableConditionPanel.focusGainedEvent() removed.
- AbstractColumnConditionPanel and AbstractFilterTableConditionPanel replaced with interfaces FilterTable.ColumnConditionPanel and FilterTable.TableConditionPanel, related refactoring.
- TableConditionPanel.conditionPanel() now returns Optional.
- FilterTableConditionPanel.conditionPanels() bug fixed, now actually returns the panels.
- PersistMenuCheckBoxMenuItem and PersistMenuRadioButtonMenuItem bug fixed, responded to mouse events when disabled.
- ColumnConditionPanel.ConditionState and state() added, FilterTableConditionPanel.state() added, related refactoring.
- FilterTable.Builder.filterState() added.
- FilterColumnConditionPanel.columnConditionPanel() renamed filterColumnConditionPanel().
- TableConditionPanel.Factory added.
- FilterTableConditionPanel bug fixed, now overrides updateUI() in order to update hidden components.
- NumberDocument, NumberField.setRethrowValidationException() added, can now be turned off for the field to prevent invalid input without displaying the exception.
- TableConditionPanel.conditionPanel() no longer returns Optional.
- TableConditionPanel.selectCondition() added.
- TableConditionPanel and ColumnConditionPanel now abstract classes.
- ColumnConditionPanel.caption() added.
- TableConditionPanel.selectCondition() renamed selectConditionPanel() and implemented, related refactoring.
- ColumnConditionPanel.state() no longer abstract.
- ComponentBuilder.listener() and consumer() added.
- FilterTable bug fixed, sorting, column reordering and resizing key events were enabled even though the functionality had been disabled.
- TableConditionPanel.focusEvent() added.
- FilterColumnConditionPanel now initialized lazily.
- FilterTableConditionPanel.focusGainedEvent() moved to ColumnConditionPanel, related refactoring.
- TableConditionPanel.state() now final, controls() implemented, related refactoring.
- DefaultFilterTableColumnModel.setVisibleColumns() bug fixed, now resets the selected column to zero after the columns have been configured.
- LookAndFeelSelectionDialogBuilder, FontSizeSelectionDialogBuilder, selection method consumer parameter added, no longer return the selected value.
### is.codion.framework.domain
- DefaultDomain renamed DomainModel.
- Entity.valuesEqual() instance methods renamed equalValues(), static ones removed.
- Entity.Builder.withDefaultValues() renamed withDefaults().
- DomainModel.addAll() renamed add().
- AbstractQueriedKeyGenerator, IdentityKeyGenerator now remove any previous value from the entity before setting the key value, removing original value related memory churn.
- Entity.valuesAsString() removed.
- Entity.mapToValue(), mapToType() and mapKeysToType() renamed groupByValue(), groupByType() and groupKeysByType() respectively.
- DefaultEntity.createPrimaryKey() now creates a pseudo primary key, containing all column values, for entities without a defined primary key.
### is.codion.framework.json.domain
- EntityObjectMapper.serializeEntities() and serializeKeys() removed.
- ColumnConditionSerializer bug fixed, did not deserialize case insensitive IN conditions correctly.
- EntityDeserializer, EntityKeyDeserializer, minor backwards incompatible changes reverted.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.report() exception handling improved, now throws DatabaseException in case of an SQLException.
- DefaultLocalEntityConnection exception handling refactored in order to guarantee rollbacks in case of RuntimeExceptions.
### is.codion.framework.model
- EntityEditModel.editEvents() renamed postEditEvents, EntityTableModel.editEvents() renamed handleEditEvents().
- EntityEditEvents.notifyInserted(), notifyUpdated() and notifyDelete() renamed inserted(), updated() and deleted() respectively.
- EntityEditEvents, consumers now called listeners.
- EntityTableModel.HANDLE_EDIT_EVENTS configuration value added.
- EntityModel.activeDetailModels() renamed linkedDetailModels().
- EntitySearchConditionModel replaced with ForeignKeyConditionModel.
- EntityTableConditionModel type parameter removed, connectionProvider() added.
- DefaultEntityConditionModel.createConditionModels() bug fixed, did not respect Factory.include().
- EntityConditionModelFactory no longer excludes hidden attributes.
- AbstractForeignKeyConditionModel column identifier type now Attribute<Entity> instead of ForeignKey.
- ForeignKeyConditionModel.builder() added, replacing static factory method, available operators now configurable.
- ForeignKeyConditionModel.condition() added, a shorthand for adding a condition to both the IN and EQUAL search/combobox models.
- EntityTableConditionModel.setEqualConditionValue() added.
- DefaultForeignKeyDetailModelLink now uses the EQUAL operator in case of a single value when setting the foreign key condition.
- ForeignKeyConditionModel renamed DefaultForeignKeyConditionModel.
- AbstractForeignKeyConditionModel renamed ForeignKeyConditionModel.
- EntityApplicationModel.warnAboutUnsavedData() and containsUnsavedData() removed.
- EntityEditModel.WARN_ABOUT_UNSAVED_DATA removed, beforeEntityEvent() added.
- EntityComboBoxModel, inheritance replaced with composition.
- DefaultForeignKeyConditionModel renamed ForeignKeyConditionModel, abstract base class removed, inheritance replaced with composition. 
### is.codion.framework.servlet
- EntityService refactored.
### is.codion.swing.framework.model
- SwingEntityTableModel.UpdateListener now replaces updated entities.
- SwingEntityTableModel.replaceEntitiesByKey() now uses a key index map when looking up entities to replace, orders of magnitude faster.
- EntityComboBoxModel.HANDLE_EDIT_EVENTS configuration value added.
- EntityComboBoxConditionModel replaced with SwingForeignKeyConditionModel.
- SwingEntityTableModel EntityConditionModelFactory parameter replaced with EntityTableConditionModel.
- SwingForeignKeyConditionModel.builder() added, replacing static factory method, available operators now configurable.
- SwingEntityTableModel bug fixed, now uses a SwingEntityConditionModelFactory by default.
- EntityComboBoxModel now final.
- SwingForeignKeyConditionModel, inheritance replaced with composition.
### is.codion.swing.framework.model.tools
- DomainGenerator now uses com.squareup.javapoet to generate the source and generates a full domain implementation class.
- DomainToString now handles views correctly, refactoring.
- DomainToString now splits source up into api and implementation.
- DomainToString now highlights the selected entity definition in the source.
- DomainGeneratorModel.DEFAULT_DOMAIN_PACKAGE configuration value added.
- DomainGeneratorModel now orders class elements according to the entity dependency graph and disables strict foreign keys in case of cyclical dependencies.
- DomainToString, definition ordering improved.
### is.codion.swing.framework.ui
- EntityEditPanel, control configuration refactored, now consistent with EntityTablePanel.
- EntityTablePanel.PopupMenuConfig and ToolBarConfig removed, quite unnecessary.
- ControlConfig.control() overloaded for Control.Builder.
- ControlConfig now Controls.Config, related refactoring.
- EntityEditComponentPanel bug fixed, modified indicator now also added to labels of components set directly via component().set().
- EntityEditComponentPanel bug fixed, createLabel() no longer prevents subsequent component creation.
- EntityTablePanel, selection controls removed from default toolbar.
- EntityTablePanel, keyboard shortcuts added for moving the selection.
- EntityTablePanel.TableControl and EntityEditPanel.EditControl renamed EntityTablePanelControl and EntityEditPanelControl, merged with KeyboardShortcut, related refactoring.
- KeyboardShortcutPanel bug fixed, now displays the correct Add mnemonic.
- EntityEditPanel.configureControls() renamed setupControls() to prevent confusion. EntityTablePanel.configureControls() renamed setupControls() as well, for consistency.
- EntityEditPanel, EntityTablePanel, EntityPanel, control setup refactored.
- TabbedDetailLayout, keyboard shortcuts added for expanding the detail panel.
- TabbedDetailLayout, now shows the detail panel if hidden when activated.
- EntityTablePanel.createControls() bug fixed, now only relies on configuration.
- EntityTablePanel.Config bug fixed, now initializes includeSummaryPanel to false if no summary models are available.
- TabbedDetailLayout, now shows the parent panel if hidden when activated.
- TabbedDetailLayout.TabbedDetailLayoutControl.EXPAND_RIGHT and EXPAND_LEFT renamed COLLAPSE and EXPAND respectively, CTRL added to key event button combination, otherwise the table seemed to consume the key events.
- EntityTablePanel.Config.configureTable() added, createTableCellRenderer() removed.
- TabbedDetailLayout, expand/collapse improved, now stops in the middle when expanding/collapsing from the opposite extreme.
- TabbedDetailLayout now activates parent panel when detail panel is collapsed.
- EntityEditPanel, crud operation builders added, EntityDialogs refactored.
- EntityTableCellRendererFactory added, related refactoring.
- EntityTablePanel.StatusPanel.configureLimit() bug fixed, dialog now centered on table.
- EntityTablePanel.editPanel() added.
- EntityPanel control configuration refactored, now consistent with EntityEditPanel and EntityTablePanel.
- EntityPanel, TabbedDetailLayout, now possible to configure the available panel states.
- EntityComponents now final, constructor private, factory method added.
- EntityComponents parameter removed from EntityEditComponentPanel constructor.
- EntityTablePanel.savePreferences() no longer final.
- EntityTablePanel.selectConditionPanel() bug fixed, now sets locationRelativeTo() the table parent, otherwise the scrolling state seems to interfere with the dialog location calculation.
- EntityPanel.activeDetailPanels() renamed linkedDetailPanels().
- EntityPanel, can now navigate to hidden detail panels, TabbedDetailLayout shows a hidden detail panel when activated.
- EntityTablePanel.StatusPanel refactored to not use CardLayout, otherwise the progress bar keeps updating even when invisible.
- EntityTablePanel, refresh keystroke Alt-R added.
- EntityConditionPanelFactory now sets the string provider for the in values list box.
- EntityTablePanel now removes the condition and filter panels when they are hidden, related refactoring.
- EntityTablePanel.createConditionPanel() replaced with Config.tableConditionPanelFactory(), conditionPanel no longer initialized lazily.
- EntityTablePanel, condition panel field configuration moved to EntityFieldFactory.
- TabbedDetailLayout, detail model link now deactivated when the detail panel is hidden.
- EntityTablePanel bug fixed, now overrides updateUI() in order to update hidden components.
- EntityDialogs, add button caption now Add instead of Insert.
- EntityFieldFactory renamed EntityConditionFieldFactory, now public.
- EntityComboBox now displays a wait cursor while the model is refreshing.
- EntityTablePanel bug fixed, refresh toolbar visibility now initialized correctly.
- EntityTablePanel, table condition panel initialized lazily.
- EntityApplicationPanel, frame size and maximized state now saved in user preferences, Builder.defaultFrameSize() added.
- DefaultEntityApplicationPanelBuilder, now displays an empty frame while the application panel is being initialized.
- EntityApplicationPanel, user preferences functionality improved, related refactoring.
- EntityEditPanel.Config.modifiedWarning() added, related refactoring.
- EntityTablePanel.userPreferencesKey() now protected.
### is.codion.swing.framework.ui.tools
- DomainGeneratorPanel.DEFAULT_USERNAME configuration value added.
- DomainGeneratorPanel.DEFAULT_USERNAME renamed DEFAULT_USER, can include password.
- DomainGeneratorPanel, save implemented.
- DomainGeneratorPanel bug fixed, directory creation improved.

## 0.17.43
### is.codion.common.core
- Text.delimitedString() bug fixed, no header caused a line break.
- Text.randomString() removed.
- Text.textFileContents() removed.
- Text.delimitedString() removed.
- NullOrEmpty removed, nullOrEmpty(String) moved to Text.
### is.codion.common.rmi
- ConnectionRequest.clientVersion() now returns Optional.
### is.codion.swing.common.model
- FilteredTableModel.refreshStrategy() added, replacing mergeOnRefresh().
- FilteredTableModel.rowsAsDelimitedString() replaced with export().
- TableSelectionModel.beforeSelectionChangeEvent() renamed selectionChangingEvent().
### is.codion.swing.common.ui
- FilteredTable.copyRowsAsTabDelimitedString() replaced with copyToClipboard() and copySelectedToClipboard().
- Controls.empty() now ignores separators.
### is.codion.framework.domain
- Entity.referencedEntity() and referencedKey() renamed entity() and key().
- Attribute.denormalized() added.
- DefaultEntity now caches derived values.
- EntityDefinition.STRICT_FOREIGN_KEY moved to Entities.
- Domain.domains() now unwraps the ServiceConfigurationError thrown for a clearer error message.
- Unused module dependency on slf4j removed.
- DefaultEntityDefinition.EntityAttributes.foreignKeyColumnDefinition() error message now contains the foreign key.
### is.codion.swing.framework.model
- SwingEntityTableModel.replace() now triggers multiple targeted table row updated events, instead of one for all rows.
- SwingEntityTableModel.editEvents() removed, UpdateListener duplicated detail model link functionality by replacing foreign key values.
- SwingEntityTableModel.editEvents() reintroduced.
- DefaultForeignKeyDetailModelLink.onUpdate() now only replaces table model foreign keys if editEvents() are disabled.
### is.codion.swing.framework.ui
- EntityTablePanel.TableControls.COPY_TABLE_DATA renamed COPY, COPY_CELL and COPY_ROWS added.
- EntityTablePanel.TableControls.COPY, EDIT_ATTRIBUTE, CONFIGURE_COLUMNS renamed COPY_CONTROLS, EDIT_ATTRIBUTE_CONTROLS and COLUMN_CONTROLS respectively, PRINT_CONTROLS, CONDITION_CONTROLS and FILTER_CONTROLS added.
- EntityTablePanel controls configuration refactored.
- EntityTablePanel.configurePopupMenu() and configureToolBar() added.
- EntityTablePanel bug fixed, Config.popupMenuEditAttributeControl() added.
- EntityTablePanel bug fixed, now excludes the edit attribute control from the toolbar if an editPanel is available.
- EntityEditPanel, EntityTablePanel.setupControls() renamed configureControls().
- MenuConfig renamed ControlConfig, create() renamed createControls(), now public.
- EntityTablePanel.PopupMenuConfig and ToolBarConfig added, related refactoring.
- EntityTablePanel, popup menu and toolbar configuration refactored, overriding no longer required.
- EntityTablePanel.PopupMenuConfig and ToolBarConfig now protected.

## 0.17.42
### is.codion.common.core
- Values added, extended by ValueSet, related refactoring.
- ValueList added.
- Values now behaves like Collection in regards to remove() and removeAll(), related refactoring and javadoc fixes.
- Values.set(Collection<T>) now returns true if the value changed.
### is.codion.common.rmi
- WhitelistObjectInputFilterFactory renamed WhitelistInputFilterFactory.
### is.codion.framework.domain
- DefaultEntity refactored.
- TypeReference now throws exception if used to specify a non-parameterized type.
- DefaultDomain.add() now varargs based, related refactoring.
- Derived attributes no longer require source attributes.
### is.codion.framework.db.core
- EntityConnection.Insert renamed BatchInsert, Copy.Builder.conditions() added.
- EntityConnection.insertEntities() and copyEntities() renamed batchInsert() and batchCopy() respectively.
- EntityConnection.Copy renamed BatchCopy.
### is.codion.swing.common.ui
- ListBuilder migrated from using ValueSet to ValueList.
- AbstractComponentBuilder now supports multiple linked values.
- KeyEvents bug fixed, no longer uses the action name as action map key, always generates a unique one.
### is.codion.swing.framework.ui
- EntityDialogs.DefaultEditAttributeDialogBuilder bug fixed, didn't take null into account when counting distinct values.
- EntityTablePanel, TableControl.EDIT_SELECTED renamed EDIT_VALUE and now associated with an action for editing the selected items.
- EntityTablePanel.Config.editAttributeSelection() and includeEditValueControl() added.
- EntityTablePanel.TableControl.DELETE_SELECTED renamed DELETE, related renaming.
- EntityTablePanel, edit value control added to toolbar.
- EntityTablePanel, TableControl.EDIT_VALUE renamed EDIT_ATTRIBUTE, EDIT_SELECTED_ATTRIBUTE added, related renaming.
- EntityEditPanel.Config.keyStrokes() added.

## 0.17.41
### is.codion.common.core
- Value.clear() added, PropertyValue.clear() renamed remove() in order to not clash with method from supertype.
- Value.Builder, methods for adding listeners and consumers added.
- ValueSet.Builder, methods for adding listeners and consumers added.
- State.Builder added.
- ValueObserver.nullable() renamed isNullable(), now consistent with other method names.
- Value.nullable() factory method overloaded with no parameter.
### is.codion.common.rmi
- ObjectInputFilterFactory added, configured for ServiceLoader for pluggable object input filters, related refactoring.
### is.codion.framework.domain
- OrderBy.Builder, NullOrder now parameter.
- OrderBy.OrderByColumn.ignoreCase() added.
### is.codion.swing.common.model
- ProgressWorker.Task and ProgressTask renamed ResultTask and ProgressResultTask respectively.
- ProgressWorker refactored, no longer wraps ResultTask in a ProgressResultTask.
### is.codion.swing.common.ui
- InputDialogBuilder.inputValid() and inputValidator() renamed valid() and validator() respectively.
- DefaultProgressWorkerDialogBuilder refactored.
### is.codion.swing.framework.ui
- EntitySearchFieldPanel.Builder.includeAddButton() and includeEditButton() bug fixed, exception now thrown as per javadoc.
- EntityEditPanel.Config.editPanel() added.
### is.codion.swing.framework.server.monitor
- ConnectionPoolMonitor, pool cleanup interval now milliseconds based.

## 0.17.40
### is.codion.common.core
- EventObserver.addDataListener() renamed addConsumer(), related renaming.
- Value.Builder added, replaces a couple of static factory methods.
- Value.Builder.link() added.
- ValueSet.Builder added, replaces a couple of static factory methods.
### is.codion.framework.domain
- QueryKeyGenerator, SequenceKeyGenerator, now overwrite a current value instead of silently skipping it.
- AbstractQueriedKeyGenerator.selectAndPopulate() primary key column definition parameter removed.
### is.codion.swing.common.ui
- ListBuilder overhaul, ListBuilder.Factory added, provides list builders depending on whether the value should be represented by the list items or selected item(s).
- ComponentBuilder.linkedValue() renamed link().
### is.codion.swing.fraework.ui
- EntitySearchField.searchControl() added.
- EntitySearchFieldPanel, search button added.
- EntityPanel, EntityEditPanel, EntityTablePanel.Config now provides access the the panel being configured.
- EntityEditPanel.Confirmer.NONE added.
- EntityComboBoxPanel, EntitySearchFieldPanel.Builder.add() and edit() renamed addButton() and editButton().
- EntityComboBox.Builder added.
- EntityComboBox, EntitySearchField, add and edit actions moved from respective panel classes, Builder.editPanelSupplier() added.
- EntityComboBoxPanel, EntitySearchFieldPanel.Builder.addButton() and editButton() renamed includeAddButton() and includeEditButton().

## 0.17.39
### is.codion.common.core
- Version.metadata() now returns Optional.
- Version.build() added, parsing no longer supports space as metadata delimiter.
- Version, static factory methods replaced with a builder.
- Version.parsePropertiesFile() renamed parse().
- Configuration.ConfigurationFileNotFoundException now thrown instead of RuntimeException when a required configuration file is not found.
### is.codion.common.db
- DatabaseConnection.beginTransaction() renamed startTransaction().
### is.codion.framework.domain
- TypeReference added.
- Attribute.attribute(), Column.column(), EntityType.attribute() and column() overloaded with TypeReference.
### is.codion.framework.domain
- Column.Converter.handlesNull() added, default implementation returns false.
- DefaultColumnDefinition.get() now only uses the Converter to convert null values in case it handles null.
- DefaultColumn.BooleanConverter now throws exception if it comes across an unrecognized value.
### is.codion.framework.domain.test
- EntityTestUnit.testInsert() now asserts all inserted values.
### is.codion.framework.db.core
- EntityConnection.beginTransaction() renamed startTransaction().
### is.codion.framework.db.local
- DefaultLocalEntityConnection.setParameterValue() now only uses the Converter to convert null values in case it handles null.
### is.codion.swing.common.model
- DefaultFilteredTableColumnModel.setVisibleColumns() bug fixed, now throws IllegalArgumentException in case a column is not found, instead of NullPointerException.
### is.codion.swing.common.ui
- KeyboardShortcuts.Shortcut added, with defaultKeystroke(), keystroke enums must implement it.
### is.codion.swing.framework.ui
- EntityTablePanel, mnemonic removed from deleteSelected control.

## 0.17.38
### is.codion.common.core
- Event.listener() and dataListener() removed, no longer necessary.
### is.codion.framework.model
- EntityEditModel.valueEvent() added.
- EntitySearchModel.Settings.spaceAsWildcard() added.
### is.codion.swing.common.ui
- KeyboardShortcuts, default keystroke added to javadoc.
- FilteredTable, Metal Look and Feel related bug fixed, searchField minimum width also used as preferred width.
- HintTextField.hintText() renamed hint(), refactoring with minor improvements.
- TextFieldBuilder.hintText() renamed hint().
- DefaultListBuilder bug fixed, visibleRowCount was 0 by default.
### is.codion.swing.framework.ui
- EntityPanel.icon() added, used when panel is displayed in windows or tabbed panes.
- EntityPanel.Builder.icon() added.
- EntityPanel, caption, description and icon moved to Config, related changes.
- EntityPanel.disposeEditDialogOnEscape moved to Config.
- EntityPanel.updateEditPanelState() refactored, ShowHiddenEditPanel now brings window to front if available, minor related changes.
- EntityPanel.updateEditPanelState() refactoring mistake fixed. 
- DefaultEntityApplicationPanelBuilder, lambdas replaced with classes.
- EntityComponentValidators merged with EntityEditComponentPanel, FormattedTextValidator removed.
- EntityEditPanel bug fixed, insert, update and delete control exception handlers set.
- EntityEditPanel.KeyboardShortcut.DISPLAY_ENTITY_MENU added.
- EntityEditPanel.Config.includeEntityMenu added.
- EntityTablePanel.KeyboardShortcut.DISPLAY_ENTITY_MENU added.
- WindowDetailLayout.WindowType moved to EntityPanel, EntityPanel.Config.USE_FRAME_PANEL_DISPLAY replaced with WINDOW_TYPE.
- TabbedDetailLayout, WindowDetailLayout, windowType now defaults to the one specified by the EntityPanel.
- KeyboardShortcuts, default keystroke added to javadoc.
- EntityTablePanel.Config.includeToolBar added.
- EntityEditComponentPanel.addValidator() overloaded for combo boxes, now protected, validator added to all combo boxes.
- EntitySearchField.DefaultTableSelector refactored.
- EntitySearchField.DefaultListSelector refactored.
- EntityTablePanel constructor now throws exception if the edit models don't match.
- EntityTablePanel no longer creates Add and Edit controls if the edit model doesn't allow insert or update.
- EntitySearchField, spaceAsWildcard() setting added to settings panel.

## 0.17.37
### is.codion.common.core
- MethodLogger now Exception based instead of Throwable.
### is.codion.common.db
- AbstractDatabase.createConnection() bug fixed, did not use errorMessage() for authentication errors.
### is.codion.common.model
- FilteredModel.Refresher.refreshFailedEvent() now Exception based instead of Throwable.
- LoadTest.Result now Exception based instead of Throwable.
### is.codion.dbms.h2
- Localized error messages added for a few error types.
### is.codion.swing.common.model
- ProgressWorker.Builder.onException() now Exception based instead of Throwable.
### is.codion.swing.common.ui
- Control.Builder.onException() added.
- AbstractControl now uses a weak listener on the enabled state in order to prevent memory leaks.
- Control.Builder.onException() now handles Exception instead of Throwable.
- TemporalFieldPanel and TextFieldPanel, button now consistent with other input field related buttons.
- ProgressWorkerDialogBuilder.onException() now Exception based instead of Throwable.
### is.codion.framework.model
- EntityEditModel.revert() added.
- AbstractEntityEditModel.Insert, Update and Delete, refactoring and renaming.
### is.codion.swing.framework.ui
- FrameworkIcons.columns() added, used in EntityTablePanel popup menu control.
- EntityDialogs, edit panel now used as exception handler for the add and edit actions.
- EntityDialogs, lambdas replaced with named classes.
- EntityComboBoxPanel and EntitySearchFieldPanel bug fixed, builder() did not return correct type.
- EntityEditComponentPanel, EntityEditPanel, memory leak fixed, FocusActivationListener and FocusedInputComponentListener now static.
- EntityDialogs.DefaultEditEntityDialogBuilder now reverts all changes before dialog is shown when no entity is provided.
- EntityEditComponentPanel.onException() now Exception based instead of Throwable.
- EntityDialogs, exception handlers now Exception based instead of Throwable.
- EntityPanel.displayException() now Exception based instead of Throwable.
- EntityTablePanel.onException() and displayException() now Exception based instead of Throwable.

## 0.17.36
### is.codion.swing.common.ui
- ComponentBuilder.focusCycleRoot() added.
### is.codion.framework.domain
- AbstractCondition no longer validates that all columns are from the same entity type, custom conditions require more flexibility.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.definitions() now accepts conditions with columns from multiple entity types.
### is.codion.framework.model
- EntityEditModel.delete() now returns the deleted entities.
- EntityTableModel.deleteSelected() now returns the deleted entities.
- EntityEditModel.changeEvent() renamed valueEvent().
### is.codion.swing.framework.ui
- EntityPanel.DetailLayout.layout(), entityPanel parameter removed, now returns Optional, related changes.
- EntityPanel.DetailController reintroduced, related changes.
- WindowDetailLayout.WindowDetailController.select() bug fixed, null check added.
- WindowDetailLayout static factory methods removed.
- EntityPanel bug fixed, minimum panel size restricted detail split pane adjustment.
- EntityPanel.Selector removed.
- EntityPanel.DetailLayout.select() and EntityApplicationPanel.select() renamed activated().
- TabbedDetailLayout and WindowDetailLayout refactored and simplified.
- EntityPanel.detailController() added.
- EntityApplicationPanel applicationLayout constructor parameter now function based, related refactoring.
- EntityPanel.Config.editPanelState() added.
- EntityControls, OK button now only enabled when input is valid, refactoring.
- EntityDialogs.editDialog() renamed editAttributeDialog(), addEntityDialog() and editEntityDialog() added.
- EntityControls now uses EntityDialogs, related refactoring.
- EntityPanel.DetailLayout.NO_LAYOUT renamed NONE.
- EntityEditPanel.insertCommand(), updateCommand() and deleteCommand() added.
- EntityDialogs, minor improvements and refactoring.
- FrameworkMessages.insert() added.
- EntityTablePanel constructor overloaded with edit panel parameter, adds Add and Edit controls when one is provided.
- EntityEditPanel.KEYBOARD_SHORTCUTS added.
- TabbedApplicationLayout.applicationPanel() added.
- EntityTablePanel, add and edit controls added to toolbar.

## 0.17.35
### is.codion.common.model
- TableSelectionModel, add/removeListener methods replaced with methods that return the underlying event observer.
- ColumnConditionModel, add/removeListener methods replaced with methods that return the underlying event observer.
- TableConditionModel, add/removeListener methods replaced with methods that return the underlying event observer.
- FilteredModel.Refresher, add/removeListener methods replaced with methods that return the underlying event observer.
- LoadTest, add/removeListener methods replaced with methods that return the underlying event observer.
- ColumnSummaryModel.SummaryValueProvider, add/removeListener methods replaced with methods that return the underlying event observer.
### is.codion.framework.db
- EntityConnectionProvider, add/removeListener methods replaced with methods that return the underlying event observer.
### is.codion.framework.model
- EntityEditModel.setDefaults() renamed defaults().
- EntityEditModel.setDefault() renamed defaultValue(), now Value based.
- EntityEditModel.Insert, Update and Delete methods renamed.
- EntityEditModel.Insert, Update and Delete split into separate steps, related refactoring.
- EntityEditModel.refreshEntity() renamed refresh().
- EntityEditModel.referencedEntity() removed.
- EntityEditModel, add/removeListener methods replaced with methods that return the underlying event observer.
### is.codion.swing.common.model
- FilteredTableSortModel, add/removeListener methods replaced with methods that return the underlying event observer.
- FilteredTableSearchModel, add/removeListener methods replaced with methods that return the underlying event observer.
- FilteredComboBoxModel, add/removeListener methods replaced with methods that return the underlying event observer.
- FilteredTableModel, add/removeListener methods replaced with methods that return the underlying event observer.
- FilteredTableColumnModel, add/removeListener methods replaced with methods that return the underlying event observer.
- NullableToggleButtonModel, add/removeListener method replaced with stateObserver() method.
### is.codion.swing.common.ui
- TemporalField, add/removeListener methods replaced with methods that return the underlying event observer.
- CalendarPanel, add/removeListener methods replaced with methods that return the underlying event observer.
- ColumnConditionPanel, add/removeListener methods replaced with methods that return the underlying event observer.
- FilteredTable, add/removeListener methods replaced with methods that return the underlying event observer.
- FilteredTableConditionPanel, add/removeFocusGainedListener() methods replaced focusGainedObserver() method.
- NumberField.addListener() replaced with numberObserver() method.
### is.codion.swing.common.ui.tools
- LoadTestPanel, add/removeSelectedItemListener() methods replaced selectedItemsObserver() method.
### is.codion.swing.framework.ui
- EntityPanel, add/removeListener methods replaced with methods that return the underlying event observer.
- EntityApplicationPanel.addInitializationListener() replaced with initializedObserver().
- EntityApplicationPanel.addExitListener() replaced with exitObserver().
### is.codion.swing.framework.server.monitor
- ConnectionPoolMonitoring, add/removeStatisticsListener() methods replaced statisticsObserver() method.
- HostMonitor, add/removeServerAddedListener() and add/removeServerRemovedListener() methods replaced with serverAddedObserver() and serverRemovedObserver().
### is.codion.*
- Observer replaced with Event as suffix for methods returning EventObserver instances, related changes.

## 0.17.34
### is.codion.common.core
- ValueSetObserver added, related refactoring.
- ValueSetObserver now extends Iterable.
- ValueSetObserver.size() added.
- Primitives removed.
- Rounder removed.
### is.codion.framework.i18n
- FrameworkMessages.confirmDeleteSelected() removed.
### is.codion.swing.framework.model
- EntityModel.activeDetailModels() now returns ValueSetObserver, addActiveDetailModelsListener() and removeActiveDetailModelsListener() removed.
- EntityModel, EntityEditModel, EntityTableModel, EntityApplicationModel.connection() convenience method added.
### is.codion.swing.framework.ui
- EntityPanel.detailLayout() now protected instead of package private.
- EntityPanel.selectDetailPanel() removed for now.
- EntityPanel.containsDetailPanel() removed.
- EntityPanel.detailPanel(entityType) refactored, error message improved.
- EntityPanel bug fixed, editControlTablePanel was not created in case of no table panel, renamed mainPanel, tests added.
- TabbedDetailLayout, static factory methods removed.
- EntityEditPanel, confirmers moved to Config.
- EntityTablePanel, deleteConfirmer moved to Config.
- EntityTablePanel, unknown_dependent_records i18n message moved to EntityEditPanel.
- EntityPanel.DetailLayout.layout() now throws exception in case the panel has already been laid out.
- EntityApplicationPanel.ApplicationLayout.layout() now throws exception in case the panel has already been laid out.
- EntityApplicationPanel.ApplicationLayout.applicationTabPane() renamed tabbedPane().
- EntityTablePanel.StatusPanel.configureLimit() now uses an input validator.
- EntityPanel.DetailLayout.panelState() now throws exception in case the panel has not been laid out.

## 0.17.33
### is.codion.common.core
- ValueSet.addAll() and removeAll() overloaded with Collection parameter.
### is.codion.swing.framework.ui
- EntityPanel, initialization refactored.
- EntityPanel, initialization refactored further, PanelLayout renamed DetailLayout, now only handles laying out entity panels containing one or more detail panels.
- TabbedDetailLayout, bunch of renaming due to recent changes.
- DetailController merged with DetailLayout.
- TabbedDetailLayout resizing bug fixed.
- WindowDetailLayout added, used in SchemaBrowser demo.
- EntityPanel.description() now Value based, for consistency.
- EntityEditPanel.Config.focusActivation added, related refactoring.
- EntityPanel, initialization refactored for easier customization.
- EntityTablePanel, status message now updated dynamically while the selection is being adjusted.
- EntityTablePanel, static configuration values moved to Config.
- EntityPanel, static configuration values moved to Config.
- EntityEditPanel, static configuration values moved to Config.
- EntityTablePanel.Config.SUMMARY_PANEL_VISIBLE configuration value added.
- EntityPanel.editControlPanel() and editControlTablePanel() replaced with mainPanel(), related refactoring.
- EntityEditComponentPanel.excludeComponentFromSelection() replaced with selectableComponents().
- WindowDetailLayout now requests initial focus when the window is initialized.
- EntityEditComponentPanel, minor refactoring + javadoc improvements.

## 0.17.32
### is.codion.common.core
- ValueSet.contains() and containsAll() added.
### is.codion.swing.common.model
- DefaultFilteredTableModel bug fixed, did not trigger dataChanged events when removing items by index.
### is.codion.swing.common.ui
- ComponentBuilder implementations, lambdas replaced with static classes to prevent memory leaks.
- FilteredTableConditionPanel, now handles configuring the horizontal alignment of condition text fields according to the column cell renderer.
- FontSizeSelectionDialogBuilder.selectFontSize() now returns OptionalInt.
### is.codion.framework.i18n
- FrameworkMessages, confirm update and confirm insert messages improved.
- FrameworkMessages, no search results message improved.
### is.codion.framework.db.core
- EntityConnection.Select.limit(), offset() and fetchDepth() now return OptionalInt.
### is.codion.swing.framework.ui
- EntitySearchField.selectorFactory() now Value based.
- EntitySearchField.searchIndicator() now Value based.
- EntityEditComponentPanel.attribute(JComponent) bug fixed, did not take into account that the component is wrapped in a Value.
- EntityEditComponentPanel.setComponentBuilder() bug fixed, did not prevent the creation of a second component if the component had already been built.
- EntityEditComponentPanelTest added.
- EntityEditComponentPanel.excludeComponentsFromSelection() replaced with ValueSet based excludeComponentFromSelection().
- EntityComponents, range validation no longer added to number fields by default.
- EntityDialogs.DefaultEntityEditDialogBuilder.InputValidator now also uses the entity validator when validating input.
- EntityTablePanel refactored.
- EntityTablePanel, settings now configured in a constructor lambda.
- EntityPanel, settings now configured in a constructor lambda.
- EntityTablePanel.Settings.editableAttributes() renamed editable().
- EntityPanel.Settings and EntityTablePanel.Settings renamed Config.
- EntityPanel.configure() removed.
- EntityPanel.addDetailPanel() exceptions improved, test added.
- EntityPanel, EntityTablePanel, configuration instance now defensively copied.
- EntityTablePanel.setEditComponentFactory() and setTableCellEditorFactory() moved to Config.
- EntityTablePanel.referentialIntegrityErrorHandling() moved to Config.
- EntityTablePanel.refreshButtonVisible() moved to Config.
- EntityTablePanel.statusMessage() moved to Config.
- EntityTablePanel.showRefreshProgressBar() moved to Config.
- EntityEditPanel.Config added.

## 0.17.31
### is.codion.common
- DefaultValueSet, synchronization added.
### is.codion.framework.model
- EntityEditModel.Insert, Update and Delete added.
- AbstractEntityEditModel.createInsert(), createUpdate() and createDelete() added, providing support for async CRUD operations.
- EntityEditModel.Insert.validate() and Update.validate() removed, createInsert() and createUpdate() now perform the validation.
- DefaultEntityModel.onMasterSelectionChanged() bug fixed, no longer fetches the active entities in case of no detail models.
### is.codion.swing.common.model
- FilteredTableModel.RemovedRows removed.
- DefaultFilteredTableModel now removes or adds the default RemoveSelectionListener when a JTable is added or removed as a tableModelListener, in order to avoid duplicating the selection removal functionality.
- DefaultFilteredTableModel.removeItems() now calls setValueIsAdjusting() on the selection model to prevent a selection change event on each item removal.
- DefaultFilteredTableModel, dataChangeListener no longer notifies on each removal when removing multiple items, for real this time.
### is.codion.swing.common.ui
- FilteredTableCellRenderer.horizontalAlignment() added.
- ColumnSummaryPanel.columnSummaryPanel() horizontalAlignment parameter added.
### is.codion.swing.framework.ui
- EntityPanel.addKeyEvent() and removeKeyEvent() added, editControlPanel() accessor removed.
- EntityEditPanel, EntityTablePanel, EntityDialogs CRUD operations now performed in a background thread.
- TabbedPanelLayout refactored.
- TabbedPanelLayout.Builder.includeDetailTabPane() renamed includeDetailTabbedPane().
- EntityPanel, edit window location now relative to table panel, if one is available.
- EntityEditPanel bug fixed, did not validate before insert and update.
- EntityTablePanel.createSouthToolBar() renamed createToolBar().
- EntityTablePanel.Settings.includeSummaryPanel() added along with INCLUDE_SUMMARY_PANEL configuration value.
- EntityTablePanel, column summary field horizontal alignment no follows column cell renderer alignment.
- EntityTablePanel.Settings.includeEntityMenu() added.
- EntityTablePanel.INCLUDE_POPUP_MENU configuration value added.
- EntityTablePanel.table now initialized lazily.
- EntityTablePanel.delete(), deleteWithConfirmation() and editSelectedEntities() renamed deleteSelected(), deleteSelectedWithConfirmation() and editSelected() respectively.
- EntityTablePanel.printTable() removed.
- EntityTablePanel.setReferentialIntegrityErrorHandling() replaced with Value based referentialIntegrityErrorHandling().
### is.codion.swing.framework.server.monitor
- ServerMonitor and ServerMonitorPanel, tables migrated from plain JTable to FilteredTable.

## 0.17.30
### is.codion.common
- Text.underscoreToCamelCase() moved to DomainToString, no longer public.
### is.codion.common.model
- LoadTest, refactoring and renaming.
- UsageScenario renamed Scenario and moved to LoadTest.
- AbstractScenario, run counting removed.
- LoadTest.Scenario.maximumTime() removed.
- LoadTest.Scenario.Builder introduced along with LoadTest.Performer, AbstractScenario removed, related refactoring.
- LoadTest.Scenario, couple of scenario() factory methods added.
- LoadTest.title() renamed name(), related refactoring.
- DefaultLoadTest.stop() missing synchronization added, addApplicationBatch() superflous syncronization removed.
### is.codion.common.rmi
- SerializationWhitelist, now allows arrays but checks the component type.
- SerializationWhitelist.DryRun, now excludes arrays and includes the component type.
### is.codion.swing.common.ui
- CalendarPanel.Builder.initialValue() now accepts null.
- DefaultCalendarDialogBuilder refactored.
- CalendarPanel, day buttons now with zero margin insets, month spinner now displays short name.
- CalendarPanel.Builder.includeTodayButton() added.
### is.codion.swing.common.ui.tools
- LoadTestPanel.loadTestPanel() factory method added, constructor now private.
### is.codion.framework.domain
- IdentityKeyGenerator now a singleton.
- EntityInvoker removed.
- AttributeDefinition.beanProperty() removed.
- Entity, ForeignKeyCondition, method arguments simplified due to EntityInvoker removal.
- Entity.mapToPrimaryKey() now throws exception in case a non-unique primary key is encountered.
### is.codion.framework.db.core
- EntityConnection, method arguments simplified due to EntityInvoker removal.
### is.codion.framework.db.local
- LocalEntityConnection, method arguments simplified due to EntityInvoker removal.
### is.codion.framework.db.http
- HttpEntityConnection, method arguments simplified due to EntityInvoker removal.
### is.codion.framework.db.rmi
- RemoteEntityConnection, method arguments simplified due to EntityInvoker removal.
### is.codion.framework.model
- EntityEditModel, method arguments simplified due to EntityInvoker removal.
- EntityEditModel.containsSearchModel() removed.
### is.codion.swing.framework.model
- SwingEntityEditModel.containsComboBoxModel() removed.
### is.codion.swing.framework.ui
- EntityDialogs, method arguments simplified due to EntityInvoker removal.
- EntityTablePanel.beforeDelete() removed.
### is.codion.swing.framework.model.tools
- DomainToString bug fixed, now handles the mapping from an unknown column data type to an object based Column correctly, DatabaseDomain some renaming.
- DomainGeneratorModel, table type column moved.
- EntityLoadTestModel removed.
- LoadTest extracted from LoadTestModel and moved to common.model.loadtest, related refactoring.
- LoadTestModel, refactoring and renaming.
- LoadTestModel no longer extends LoadTest.
- LoadTestModel now handles all counting runs.
- LoadTestModel no longer counts runs exceeding maximum scenario time.
- AbstractEntityPerformer replaced with EntityLoadTestUtil.

## 0.17.29
### is.codion.common.db
- ReferentialIntegrityException.operation() added.
- AbstractDatabase and subclasses, null handling improved.
### is.codion.dbms.postgresql
- PostgreSQLDatabase.errorMessage() refactored, now handles referential integrity errors for update and insert as well as delete.
### is.codion.swing.common.ui
- FilteredTable, column tooltips now enabled when selecting columns.
- DefaultSelectionDialogBuilder bug fixed, did not set locationRelativeTo().
### is.codion.framework.domain
- DualValueColumnCondition bug fixed, null value checking too restrictive, prevented enabling of conditions when no values were specified.
### is.codion.swing.framework.model
- SwingEntityTableModel.setValueAt() bug fixed, no longer tries to update an unmodified entity.
### is.codion.swing.framework.model.tools
- DatabaseExplorerModel, caption based on table name, identity key generator, views readOnly by default.
- DatabaseExplorerModel renamed DomainGeneratorModel, moved to generator package.
- DomainToString, default IntelliJ indentation used.
### is.codion.swing.framework.ui
- EntityEditPanel.onReferentialIntegrityException() now only displays dependencies in case of a DELETE operation.
- EntityTablePanel.selectConditionPanel(), now only displays the condition panel in case one is selected.
- EntityDialogs.DefaultEntityEditDialogBuilder bug fixed, did not set locationRelativeTo().
- EntityDialogs.EntitySelectionDialog bug fixed, did not set locationRelativeTo().
### is.codion.swing.framework.ui.tools
- DatabaseExplorerPanel renamed DomainGeneratorPanel, moved to generator package.

## 0.17.28
### is.codion.common.core
- ValueObserver.equalTo() and notEqualTo() renamed isEqualTo() and isNotEqualTo() respectively, now consistent with isNull() and isNotNull() and less likely to be confused with equals().
### is.codion.common.db
- FunctionType, ProcedureType.execute() removed.
- ReportType.fill() removed.
### is.codion.common.dbms
- Modules h2database and db2database renamed h2 and db2 respectively.
### is.codion.common.model
- FilteredModel.Refresher.asyncRefresh() renamed async().
### is.codion.framework.domain
- DefaultColumn.BooleanConverter, now throws exception in case the values representing true and false are equal.
### is.codion.framework.db.core
- Update.columnValues() renamed values().
- DefaultUpdate.DefaultBuilder.build() now throws exception in case of no values to update.
### is.codion.framework.servlet
- Javalin upgraded to v6.
### is.codion.framework.domain.test
- EntityTestUnit.insertOrSelect() error message now includes entity being inserted.
### is.codion.swing.common.ui
- FilteredTableColumn.toolTipText() and FilteredTableColumn.Builder.toolTipText() added.
- FilteredTable now uses a custom header for displaying column tooltips.
- DefaultLookAndFeelProvider bug fixed, cross platform look and feel now takes precedence over system look and feel.
### is.codion.swing.framework.model
- SwingEntityColumnFactory now uses the attribute descriptions as column tooltips.
### is.codion.swing.framework.model.tools
- DatabaseExplorerModel, now displays the entity table type (view/table).
- DatabaseExplorerModel, now trims table and column comments.
- DatabaseExplorerModel, now escapes double quotes in table and column comments.
- DatabaseExplorerModel, refactoring and renaming of related classes.
### is.codion.swing.framework.ui.tools
- DatabaseExplorerPanel now with FlatLaf available.

## 0.17.27
### is.codion.common.core
- Value, default implementations added for accept() and map().
### is.codion.framework.domain
- DefaultEntityDefinition.validatePrimaryKeyAttributes(), key column indexes now sorted before being displayed in error message.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.delete(keys) bug fixed, maximum number of parameters taken into account.
- DefaultLocalEntityConnection.update() now throws UpdateException in case of unmodified entities.
- DefaultLocalEntityConnection bug fixed, maximum number of parameters did not take composite keys into account.
### is.codion.swing.framework.ui
- EntityTablePanel, popup menu for configuring the limit added to status message panel along with INCLUDE_LIMIT_MENU configuration value, default false.
### is.codion.framework.model
- AbstractEntityEditModel.insert(), update() and delete(), exception order now consistent.
- AbstractEntityEditModel refactored, events, states and related methods moved to separate inner classes.
- AbstractEntityEditModel.modified() now final, modifiedPredicate() should suffice.
- AbstractEntityEditModel.updateModifiedState() added.
- AbstractEntityEditModel.modifiedState() removed.
- AbstractEntityEditModel.modified(entities) removed.
- EntityEditModel.validator() removed.
- AbstractEntityEditModel.validator() now protected and Value based, overloaded constructor removed.
- AbstractEntityEditModel, validator, modifiedPredicate and existsPredicate values now trigger an update in their respective states when changed.
### is.codion.swing.framework.ui
- SwingEntityTableModel.handleEditEvents() renamed editEvents() for consistency.

## 0.17.26
### is.codion.common.core
- EventObserver now accepts data listeners for value type superclasses.
### is.codion.common.rmi
- Clients.resolveTrustStore() now uses the default 'changeit' truststore password when combining truststores instead of throwing an exception in case no truststore password is provided.
### is.codion.swing.common.ui
- Dialogs.createBrowseAction() removed.
- SelectionDialogBuilder.Selector renamed SingleSelector, Dialogs.selector() renamed singleSelector().
- SelectionDialogBuilder.MuliSelector added along with Dialogs.multiSelector().
### is.codion.framework.domain
- ColumnDefinition, ColumnDefinition.Builder.searchColumn() renamed searchable().
- EntityDefinition.Columns.searchColumns() renamed searchable().
- EntityDefinition.Builder.conditionProvider() renamed condition().
### is.codion.swing.framework.ui
- EntityPanel.setDisposeEditDialogOnEscape() replaced with State based disposeEditDialogOnEscape().
- EntityPanel.INCLUDE_DETAIL_PANEL_CONTROLS removed, replaced by TabbedPanelLayout.INCLUDE_DETAIL_CONTROLS.
- EntityDialogs.EditEntityComponentFactory.componentValue(), now sets the columns for text input panels, preventing multi-screen spanning dialogs in case of very long strings.
- EntityApplicationPanel.createRefreshAllControl() removed.

## 0.17.25
### is.codion.common.db
- Database.setConnectionProvider() renamed connectionProvider().
### is.codion.common.model
- DefaultColumnConditionModel, wildcard handling with regex improved.
### is.codion.swing.common.model
- DefaultFilteredTableModel.CombinedIncludeCondition now uses ColumnValueProvider.string() in case of String based conditions.
- DefaultFilteredTableModel.CombinedIncludeCondition bug fixed, now replaces empty string with null before comparing.
- FilteredTableModel.ColumnValueProvider.comparable() default implementation no longer returns a string for non-comparable values.
### is.codion.swing.common.ui
- Icons.setIconColor() renamed iconColor(), FontImageIcon.setColor() renamed color().
- FilteredTable.setAutoStartsEdit() renamed autoStartsEdit().
- SearchHighlighter.setHighlightColor() and setSelectedHighlightColor() renamed highlightColor() and highlightSelectedColor() respectively.
- TemporalFieldPanel, TextFieldPanel.setTransferFocusOnEnter() renamed transferFocusOnEnter().
### is.codion.framework.domain
- EntityDefinition.PrimaryKey.columnDefinitions() renamed definitions().
### is.codion.swing.framework.model
- SwingEntityTableModel.EntityFilterModelFactory now creates String based column condition models for entity, item and non-comparable based columns.
### is.codion.swing.framework.model
- SwingEntityModel.Builder.modelClass(), editModelClass(), tableModelClass(), modelFactory(), editModelFactory(), tableModelFactory() and detailModelBuilder() renamed model(), editModel(), tableModel() and detailModel().
- SwingEntityModel.Builder.buildEditModel() and buildTableModel() removed, buildModel() renamed build().
### is.codion.swing.framework.ui
- TabbedApplicationLayout bug fixed, now applies the border to the application panel, instead of only the tabbed pane.
- EntityTablePanel.DefaultStatusMessage bug fixed, no longer returns an empty message when all rows are filtered.
- EntityTablePanel.DefaultStatusMessage, 'hidden' replaced with 'filtered'.
- EntityPanel, minor refactoring.
- EntityDialogs.EditDialogBuilder.Updater now with generic edit model type parameter.
- EntitySearchField.Selector.setPreferredSize() renamed preferredSize().
- EntitySearchField.setSelectorFactory() renamed selectorFactory().
- EntityPanel.Builder.panelClass(), editPanelClass(), tablePanelClass(), detailPanelBuilder() and panelLayout() renamed panel(), editPanel(), tablePanel(), detailPanel() and layout().
- EntityPanel.Builder.buildEditPanel() and buildTablePanel() removed, buildPanel() renamed build().
- EntityTablePanel.setRefreshButtonVisible() replaced with Value based refreshButtonVisible().

## 0.17.24
### is.codion.common.core
- Text.collate() now returns the sorted list, Text.spaceAwareCollator() renamed collator(). Text.collateSansSpaces() removed.
- AbstractValue, DefaultValueSet and DefaultState fields now initialized lazily.
### is.codion.swing.common.ui
- Utilities.printFocusOwner() bug fixed, no longer keeps adding listeners on subsequent calls. Component string now includes identity hash code in order to distinguish between instances of the same class.
- ControlPanelBuilder, methods for configuring button builders added, related refactoring.
### is.codion.framework.model
- DefaultEntityModel.addDetailModel() bug fixed, no longer calls detailModelLink.selectionChanged() on all detail models each time the active detail model changes, only on the detail model being activated.
### is.codion.swing.framework.ui
- EntityPopupMenu bug fixed, cyclic reference detection was a bit too simplistic, each entity appeared only once, even though referenced via different foreign keys.
- EntityEditComponentPanel.component(attribute) now Value based, setComponent() removed.
- EntityPanel, TabbedPanelLayout, focus handling when navigating between panels improved, jumps less.
- EntityEditComponentPanel.transferFocusOnEnter, defaultTextFieldColumns and useModifiedIndicator now Value based.
- EntityEditComponentPanel.useModifiedIndicator() renamed modifiedIndicator().
- EntityEditPanel.setConfirmer() removed, confirmers now Value based and configured via confirmer().
- EntityTablePanel.setDeleteConfirmer() removed, deleteConfirmer now Values based and configured via deleteConfirmer().
- EntityComboBoxPanel, EntitySearchFieldPanel, add/edit buttons now transfer focus on enter when focusable.
- EntityEditComponentPanel.Defaults added with textFieldColumns() replacing defaultTextFieldColumns(), accessible via defaults().
- EntityEditComponentPanel.Defaults.foreignKeySearchFieldColumns(), comboBoxPreferredWidth(), itemComboBoxPreferredWidth() and foreignKeyComboBoxPreferredWidth() added.
- EntityComboBoxPanel.Builder.comboBoxPreferredWidth() added.
- EntityPanel, edit panel now activated on mouse click, not only when a subcomponent receives focus.

## 0.17.23
### is.codion.common.core
- LocaleDateTimePattern.timePattern() now returns Optional.
### is.codion.common.db
- AbstractDatabase, transaction isolation now a final field, instead of using the configuration value directly.
- AbstractDatabase, login timeout now set in a static initializer block, instead of during connection creation.
- Database.connectionPool(username) now throws IllegalArgumentException in case no connection pool is available for the given username.
- ResultPacker.get() no longer allowed to return null.
### is.codion.common.model
- ColumnConditionModel.setEqualValues() no longer accepts null values.
### is.codion.common.rmi
- SerializationWhitelist.writeToFile() improved a bit, javadocs fixed.
- SerializationWhitelist no longer public, refactored.
### is.codion.framework.domain
- EntityDefinition.orderBy() and selectQuery() now return Optional.
- AttributeDefinition.mnemonic() now primitive based, with 0 replacing null for no mnemonic.
- AbstractAttributeDefinition.validateItems() now returns an unmodifiable copy of the item list, minor refactoring.
### is.codion.framework.model
- EntityTableConditionModel.setEqualConditionValues() no longer accepts null values.
### is.codion.swing.common.model
- DefaultFilteredTableModel.DefaultSummaryValueProvider format no longer nullable.
- FilteredComboBoxModel.setItems() no longer accepts null.
### is.codion.swing.common.ui
- KeyboardShortcuts.copy() added.
- CalendarPanel.Builder added, replaces factory methods
- CalendarPanel.Builder.keyStroke() added for configuring keyboard shortcuts on an instance basis.
- TemporalField.Builder.incrementDecrementEnabled() added, for turning off keyboard based increment/decrement of date component under cursor.
- TemporalField.Builder.keyStroke() added for configuring keyboard shortcuts on an instance basis.
- TextFieldPanel.Builder.keyStroke() added for configuring keyboard shortcuts on an instance basis.
- CalendarPanel, button grid gaps removed for a more compact calendar.
### is.codion.swing.framework.ui
- EntityPanel, EntityTablePanel, keyboard shortcuts can now be configured on an instance basis, via configure().keyStroke().
- TabbedPanelLayout.Builder.keyboardShortcut() added for configuring keyboard shortcuts on an instance basis.
- EntitySearchField.KeyboardShortcut moved to EntitySearchFieldPanel, EntitySearchFieldPanel.Builder.keyStroke() added for configuring keyboard shortcuts on an instance basis.
- EntityComboBox.KeyboardShortcut moved to EntityComboBoxPanel, EntityComboBoxPanel.Builder.keyStroke() added for configuring keyboard shortcuts on an instance basis.
- TabbedPanelLayout.Builder.keyboardShortcut() renamed keyStroke() for consistency.
- EntityEditComponentPanel.selectInputComponent() bug fixed, now does nothing instead of throwing exception when no input components are selectable.
- TabbedPanelLayout.defaultKeyStroke() bug fixed, incorrect key used for RESIZE_RIGHT.

## 0.17.22
### is.codion.swing.common.core
- Value.map() added.
- Value.mapNull() added.
### is.codion.swing.common.model
- ProgressWorker.Task and ProgressTask.perform() renamed execute().
### is.codion.swing.common.ui
- AbstractButtonBuilder now sets the initial background, foreground and font specified by the action.
- AbstractControl now overrides putValue() and getValue() in order to prevent modification of the 'enabled' property.
- Control.Builder.value() added.
- AbstractControlBuilder added, related refactoring.
- Control and ToggleControl.copyBuilder() added.
- DefaultProgressWorkerDialogBuilder, bug fixed, did not set the locationRelativeTo for the progress dialog, it was always centered on application window. ProgressDialog bug fixed, didn't use the locationRelativeTo value provided by the builder.
- Control and ToggleControl.copyBuilder() renamed copy().
- Control.Command and ActionCommand.perform() renamed execute().
- KeyEvents.builder(KeyStroke) added.
- KeyEvents.Builder.enable() and disable() now with varargs.
- KeyboardShortcut added, first attempt at configurable keyboard shortcuts.
- KeyboardShortcut replaced with KeyboardShortcuts, second iteration of configurable keyboard shortcuts.
- KeyEvents and TransferFocusOnEnter moved to key package.
- KeyboardShortcuts factory method now throws exception in case of a missing default shortcut keyStroke.
### is.codion.framework.domain
- IdentityKeyGenerator now throws exception in case the generated keys result set is empty.
### is.codion.framework.db.local
- DefaultLocalEntityConnection.translateSQLException() renamed databaseException() and moved to Database.
### is.codion.framework.model
- AbstractEntityEditModel, edit event notifications now handled by afterInsert/afterUpdate/afterDelete events.
- AbstractEntityEditModel.insert() no longer calls save() on the entity being inserted, since exists() relies on the original primary key value and is used during validation.
### is.codion.swing.framework.model
- SwingEntityTreeModel.refreshSelect() bug fixed, now handles root nodes correctly.
- SwingEntityTreeModel removed, unused and buggy, may revisit at some point.
### is.codion.swing.framework.ui
- EntityEditPanel now overrides EntityEditComponentPanel.onException() and propagates the exception to the correct exception handler.
- EntityTablePanel.onException() now propagates the exception to the correct exception handler.
- EntityEditPanel.beforeInsert(), beforeUpdate() and beforeDelete() removed.
- EntityTablePanel bug fixed, no longer creates a condition panel if one should not be included.
- EntityEditPanel.confirmInsert(), confirmUpdate() and confirmDelete() now protected, useful when doing custom crud operations.
- EntityTablePanel.confirmDelete() added.
- EntityTablePanel.control() no longer Optional based, containsControl() added.
- EntityEditPanel, EntityTablePanel.setupControls() added for setting up custom controls, called after standard controls have been initialized.
- EntityDialogs.EditDialogBuilder.Updater added for customizing how the actual update is performed when multiple entities are edited, related refactoring.
- EntityTablePanel.editDialogBuilder() added.
- EntityEditPanel, EntityTablePanel.control() now returns a Value containing the control.
- EntityEditPanel.ControlCode and EntityTablePanel.ControlCode renamed EditControl and TableControl respectively.
- EntityEditPanel no longer caches the result of createControls().
- EntityEditPanel, EntityTablePanel no longer overwrite custom controls set before the panel is initialized.
- EntityPanel, EntityTablePanel.Settings added for settings that must be configured before initialization, accessed via configure(), which throws if the panel is initialized.
- EntityTree removed.
- EntityPanel, methods for creating standard controls (refresh, select input field etc.) made protected final.

## 0.17.21
### is.codion.swing.common.model
- FilteredComboBoxModel.allowSelectionPredicate() renamed validSelectionPredicate().
### is.codion.swing.common.ui
- Controls.SEPARATOR added, used instead of null to represent separators in Controls instances.
- HintTextField bug fixed, now adjusts the hint text length to prevent painting outside of bounds.
- FilteredTable search field now has a minimum size instead of columns.
- TextFieldBuilder.DEFAULT_TEXT_FIELD_COLUMNS configuration value removed.
- Utilities.updateComponentTreeUI() added.
- FilteredTableConditionPanel no longer overrides updateUI(), seems unnecessary.
### is.codion.framework.model
- EntitySearchModel.LIMIT renamed DEFAULT_LIMIT.
- EntityTableModel and EntityComboBoxModel.respondToEditEvents() renamed handleEditEvents().
### is.codion.swing.framework.model.tools
- ColumnPacker now creates an Object based column for columns with unknown types, instead of ignoring them.
- MetaDataModel bug fixed, now prevents schemas from being populated more than once.
### is.codion.swing.framework.ui
- EntityPanel bug fixed, table refresh control was always enabled, instead of only when the panel was active.
- EntityPanel.createControls() added, related refactoring.
- EntityPanel.createControlsComponent() renamed createControlComponent().
- EntityPanel.editPanel() and tablePanel() now throw IllegalStateException in case no edit panel or table panel is available.
- EntityTablePanel south panel split pane resize weight no longer specified, for a more consistent initial search field size.
- EntityPanel.INCLUDE_CONTROLS configuration value added.
- EntityEditComponentPanel.DEFAULT_TEXT_FIELD_COLUMNS configuration value added.
- EntityTablePanel no longer overrides updateUI(), calls updateComponentTreeUI() after initialization instead, in case the look and feel has changed since instantiation.

## 0.17.20
### is.codion.common.model
- DefaultColumnConditionModel.accept() no longer returns true in case the condition model is disabled.
- DefaultColumnConditionModel.accept() bug fixed, case insensitivity only worked if a wildcard was present, related refactoring.
- DefaultColumnConditionModel bug fixed, case insensitivity now applies to Character as well as String values.
### is.codion.framework.domain
- SingleValueColumnCondition bug fixed, useLikeOperator now included in equals() and hashCode().
- ColumnCondition.equalToIgnoreCase(Character value) and notEqualToIgnoreCase(Character value) added, related refactoring.
- AbstractAttributeDefinition, Character based attributes now with default maximum length of 1.
- SingleValueColumnCondition refactored to reduce complexity.
- EntityDefinition.staticData() removed.
### is.codion.framework.db.local
- DefaultLocalEntityConnection, optimistic locking now only compares values which are available in the entity being updated, otherwise excluding attributes when selecting entities prevents those entities from being updated, since optimistic locking would always fail due to the missing values.
### is.codion.framework.model
- EntityEditModel.refreshing() removed() along with related functionality in AbstractEntityEditModel.
### is.codion.swing.common.ui
- ColumnConditionPanel bug fixed, case sensitivity control now available for Character based condition panels.
- Components.textField() and textField(Value<String> linkedValue) renamed stringField().
- Components.characterField() and characterField(Value<Character> linkedValue) added.
- ColumnConditionPanel bug fixed, Character added to supported types.
- DefaultComboBoxBuilder now adds a Refresh control to the popup menu by default if the underlying model is a FilteredComboBoxModel, related refactoring.
### is.codion.swing.framework.model
- SwingEntityTableModel.EntityFilterModelFactory now creates String based filter condition models for Entity and Item based columns.
- SwingEntityTableModel.selectAttributes() bug fixed, always returned an empty collection.
- EntityComboBoxModel.staticData() removed along with forceRefresh().
### is.codion.swing.framework.model.tools
- DatabaseDomain, DomainToString, no longer sets the maximum column size for TEXT columns.
- MetaDataModel, DomainGeneratorModel, catalog now available for schemas.
- DatabaseDomain, DomainGeneratorModel, some refactoring.
### is.codion.swing.framework.ui
- EntityTablePanel, table status message now indicates whether the result is limited.
- EntityTablePanel.INCLUDE_CONDITION_PANEL added.
- EntitySearchField bug fixed, now uses the default text input cursor when replacing the wait cursor, instead of Cursors.DEFAULT_CURSOR (arrow).
- EntityConditionPanelFactory bug fixed, Character added to supported types.
- EntityPanel.setIncludeEditControls() renamed setIncludeControls(), setControlPanelConstraints() renamed setControlsComponentConstraints() and createEditControls() renamed createControlsComponent().
- EntityEditPanel.ControlCode.REFRESH removed, EntityPanel.createControlsComponent() now responsible for including the table panel refresh control.
- EntityComboBox.forceRefresh() removed.
### is.codion.swing.framework.ui.tools
- DatabaseExplorerPanel, schema having been populated no longer prevents it from being repopulated, in case of changes, popup menu added to schema table.
- DatabaseExplorerPanel, column selection and auto-resize popup menu controls added.

## 0.17.19
### is.codion.common.db
- AbstractConnectionPoolWrapper, prevent destroyed connection counter being called twice for each closed connection, see https://github.com/brettwooldridge/HikariCP/issues/2152.
### is.codion.framework.domain
- Condition.customCondition() renamed custom().
- BlobColumnDefinition removed, ColumnDefinition.lazy() added. Default behaviour for byte array columns being lazy and hidden removed. Related changes.
- DefaultEntityBuilder, defensive copying of value sets added.
- Entity.loaded(ForeignKey) removed, only used in tests.
### is.codion.framework.db
- EntityConnection.readBlob() and writeBlob() removed.
### is.codion.framework.model
- EntityTableModel.attributes() added, specifying the attributes to include when selecting. Implemented in SwingEntityTableModel, replacing overridable attributes() method. Related refactoring.
### is.codion.swing.framework.model
- SwingEntityTableModel.getColor() renamed toColor().
### is.codion.swing.framework.ui
- EntityPanel.createEditControlPanel() renamed createEditControls().

## 0.17.18
- Text.padString() deprecated for removal along with Text.ALIGNMENT, Text.leftPad() and rightPad() added.
- EntityTable.layoutPanel(), tablePanel parameter replaced with tableComponent, no longer restricted to JPanel.
- Jasper Reports and Apache Commons Logging upgraded.
- Logback and Spotless upgraded.
- EntityServerConfiguration, connectionPoolProvider renamed connectionPoolFactory
- ConnectionPoolFactory.createConnectionPoolWrapper() renamed createConnectionPool()
- WaitCursor replaced with Cursors utility class, wait cursor usage reduced and simplified throughout.
- EntityEditPanel.beforeInsert() and beforeUpdate() no longer throw ValidationException, now called outside of try/catch block along with beforeDelete(). EntityTablePanel.beforeDelete() moved outside of try/catch block, delete() added for deleting without confirmation.
- Commons Logging upgrade to 1.3.0 caused NoClassDefFoundError: org/apache/commons/logging/LogFactory in modular demo applications, reverted back to 1.2.
- Text.padString() removed along with Text.ALIGNMENT.
- EntityEditPanel.controls() added, public, can be used instead of the protected createControls().