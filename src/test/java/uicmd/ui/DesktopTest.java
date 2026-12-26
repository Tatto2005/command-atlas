package uicmd.ui;

import static org.junit.jupiter.api.Assertions.*;
import java.awt.GraphicsEnvironment;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.scene.AccessibleAttribute;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import uicmd.RunFixture;
import uicmd.model.CommandEntry;
import uicmd.platform.PlatformSupport;
import uicmd.runner.RunSettings;
import uicmd.storage.CommandStore;
import uicmd.storage.HistoryStore;

/** Exercises JavaFX on a desktop or virtual display. Never opens the user's command files. */
@EnabledIf("desktop")
class DesktopTest {
    @TempDir Path temp;
    private Preferences preferences;
    private App app;
    private Stage main;
    private CommandStore store;
    private final CommandEntry first = new CommandEntry("Zulu", List.of("sample", "{name}"), "Tools",
            true, "", Map.of(), 0, true);
    private final CommandEntry second = new CommandEntry("Alpha", List.of("other"));
    private final CommandEntry third = new CommandEntry("Beta", List.of("another"));

    static boolean desktop() { return !GraphicsEnvironment.isHeadless(); }

    @BeforeAll static void startToolkit() {
        Platform.startup(() -> Platform.setImplicitExit(false));
    }
    @AfterAll static void stopToolkit() { Platform.exit(); }

    private static <T> T fx(Callable<T> task) throws Exception {
        var future = new FutureTask<>(task);
        Platform.runLater(future);
        return future.get(20, TimeUnit.SECONDS);
    }
    private static void await(Callable<Boolean> condition) throws Exception {
        for (int i = 0; i < 200; i++) {
            if (fx(condition)) return;
            Thread.sleep(50);
        }
        fail("Desktop condition did not become true");
    }
    private static Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> text.equals(b.getText())).findFirst().orElseThrow();
    }

    @BeforeEach void prepare() throws Exception {
        preferences = Preferences.userRoot().node("atlas-tests-" + UUID.randomUUID());
        store = new CommandStore(temp.resolve("commands.txt"));
        store.save(List.of(first, second, third));
        fx(() -> {
            app = new App(store, new HistoryStore(temp.resolve("history.json")), preferences);
            main = new Stage();
            app.start(main);
            return null;
        });
    }
    @AfterEach void cleanup() throws Exception {
        try {
            fx(() -> {
                for (Window window : List.copyOf(Window.getWindows())) window.hide();
                if (app != null) app.stop();
                return null;
            });
        } finally {
            preferences.removeNode();
        }
    }

    @Test void sortingAndCombinedFiltersPreserveSavedOrder() throws Exception {
        fx(() -> {
            Parent root = main.getScene().getRoot();
            var list = (ListView<?>)root.lookup(".command-list");
            var options = (MenuButton)root.lookup(".view-options");
            list.getSelectionModel().select(0);
            ((RadioMenuItem)options.getItems().get(1)).setSelected(true);
            assertEquals(List.of(second, third, first), list.getItems());
            assertEquals(first, list.getSelectionModel().getSelectedItem());
            app.reorder((CommandEntry)list.getItems().getFirst(), 3);
            ((CheckMenuItem)options.getItems().get(5)).setSelected(true);
            ((CheckMenuItem)options.getItems().get(6)).setSelected(true);
            assertEquals(List.of(first), list.getItems());
            ((TextField)root.lookup(".text-field")).setText("missing");
            assertTrue(list.getItems().isEmpty());
            assertTrue(list.getSelectionModel().isEmpty());
            button(root, "Reset").fire();
            assertEquals(List.of(first, second, third), list.getItems());
            return null;
        });
        assertEquals(List.of(first, second, third), store.load());
    }

    @Test void confirmationsDefaultToDeclineAndInvalidInputGetsFocus() throws Exception {
        fx(() -> {
            var alert = App.styleDialog(new Alert(Alert.AlertType.CONFIRMATION, "Review",
                    ButtonType.YES, ButtonType.NO), new Appearance(preferences));
            var pane = alert.getDialogPane();
            assertTrue(((Button)pane.lookupButton(ButtonType.NO)).isDefaultButton());
            assertFalse(((Button)pane.lookupButton(ButtonType.YES)).isDefaultButton());
            var check = inDialog(editor -> {
                button(editor, "Save").fire();
                var focused = assertInstanceOf(TextField.class, editor.getScene().getFocusOwner());
                assertEquals("Command is required", focused.getAccessibleHelp());
                assertEquals("", focused.getText());
                focused.setText("example");
                assertNull(focused.getAccessibleHelp());
                assertFalse(editor.lookup(".validation-error").isManaged());
                button(editor, "Cancel").fire();
            });
            button(main.getScene().getRoot(), "Add command").fire();
            check.join();
            return null;
        });
    }

    @Test void referenceAndHistoryKeyboardNavigation() throws Exception {
        fx(() -> {
            for (String name : List.of("History", "Command library")) {
                button(main.getScene().getRoot(), name).fire();
                Window window = Window.getWindows().getLast();
                var scene = window.getScene();
                var accelerators = scene.getAccelerators();
                accelerators.get(javafx.scene.input.KeyCombination.keyCombination("Shortcut+F")).run();
                var search = assertInstanceOf(TextField.class, scene.getFocusOwner());
                assertFalse(search.getAccessibleHelp().isBlank());
                search.setText("local query");
                assertEquals(search.getText(), search.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                accelerators.get(new javafx.scene.input.KeyCodeCombination(KeyCode.ESCAPE)).run();
                assertFalse(window.isShowing());
            }
            return null;
        });
    }

    @Test void libraryAnnouncesFilterNamesAndSelections() throws Exception {
        fx(() -> {
            button(main.getScene().getRoot(), "Command library").fire();
            var root = Window.getWindows().getLast().getScene().getRoot();
            var filters = root.lookupAll(".combo-box").stream().filter(ComboBox.class::isInstance).toList();
            assertEquals(2, filters.size());
            for (var node : filters) {
                var box = (ComboBox<?>)node;
                var name = box.getItems().contains("macOS") ? "Operating system" : "Category";
                for (int index : List.of(1, 0)) {
                    box.getSelectionModel().select(index);
                    assertEquals(name + ", " + box.getValue(), box.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                }
            }
            return null;
        });
    }

    @Test void assistiveTextTracksDashboardSearchAndHistoryOutput() throws Exception {
        fx(() -> {
            var scene = main.getScene();
            scene.getAccelerators().get(javafx.scene.input.KeyCombination.keyCombination("Shortcut+F")).run();
            var search = assertInstanceOf(TextField.class, scene.getFocusOwner());
            search.setText("Résumé");
            assertEquals("Résumé", search.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            button(scene.getRoot(), "History").fire();
            var root = Window.getWindows().getLast().getScene().getRoot();
            var area = (TextArea)root.lookup(".output-area");
            area.setText("First line\n第二行");
            assertEquals(area.getText(), area.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            var find = (TextField)root.lookup("#find-output");
            find.setText("line");
            assertEquals("line", find.queryAccessibleAttribute(AccessibleAttribute.TEXT));
            button(root, "Find next").fire();
            assertEquals("line", area.getSelectedText());
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"Command library", "History"})
    void escapeClosesWindowFromSearchField(String name) throws Exception {
        fx(() -> {
            button(main.getScene().getRoot(), name).fire();
            Window window = Window.getWindows().getLast();
            var search = (TextField)window.getScene().getRoot().lookup(".text-field");
            search.requestFocus();
            search.setText("sample");
            assertSame(search, window.getScene().getFocusOwner());
            // Dispatch through the control so its own key handling participates.
            search.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                    false, false, false, false));
            assertFalse(window.isShowing(), name);
            return null;
        });
    }

    @Test void compactHistoryKeepsLargeTextControlsReadable() throws Exception {
        fx(() -> {
            button(main.getScene().getRoot(), "History").fire();
            Parent root = Window.getWindows().getLast().getScene().getRoot();
            root.setStyle("-fx-font-size: 16px;");
            root.resize(624, 420);
            root.applyCss();
            root.layout();
            for (String name : List.of("Find next", "Wrap", "Copy", "Save output")) {
                var action = root.lookupAll("*").stream()
                        .filter(ButtonBase.class::isInstance).map(ButtonBase.class::cast)
                        .filter(control -> name.equals(control.getText())).findFirst().orElseThrow();
                assertFalse(action.isTextTruncated(), name);
                var bounds = action.localToScene(action.getLayoutBounds());
                assertTrue(bounds.getMaxX() <= 625 && bounds.getMaxY() <= 421, name);
            }
            return null;
        });
    }

    @Test void closingDashboardStopsActiveProcessAndItsChild() throws Exception {
        String classes = Path.of(RunFixture.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        var fixture = List.of(PlatformSupport.javaExecutable().toString(), "-cp", classes, "uicmd.RunFixture", "parent");
        store.save(List.of(new CommandEntry("Test tree", fixture)));
        Tab tab = fx(() -> {
            main.hide();
            app.stop();
            app = new App(store, new HistoryStore(temp.resolve("close.json")), preferences);
            main = new Stage();
            app.start(main);
            var root = main.getScene().getRoot();
            ((ListView<?>)root.lookup(".command-list")).getSelectionModel().selectFirst();
            ((SplitMenuButton)root.lookup(".split-menu-button")).fire();
            var pane = (TabPane)Window.getWindows().getLast().getScene().getRoot();
            pane.getScene().getAccelerators().get(javafx.scene.input.KeyCombination.keyCombination("Shortcut+F")).run();
            assertEquals("find-output", pane.getScene().getFocusOwner().getId());
            return pane.getTabs().getFirst();
        });
        await(() -> output(tab).contains("\n"));
        long child = Long.parseLong(fx(() -> output(tab)).strip());
        assertTrue(RunFixture.isRunning(child));
        fx(() -> { main.close(); return null; });
        await(() -> !RunFixture.isRunning(child));
    }

    @Test void rowAndCollectionMovesPersistWithoutChangingSettings() throws Exception {
        fx(() -> {
            var list = (ListView<?>)main.getScene().getRoot().lookup(".command-list");
            CommandEntry item = (CommandEntry)list.getItems().getFirst();
            app.reorder(item, 3);
            assertEquals(List.of(second, third, first), list.getItems());
            app.collect(item, "General");
            return null;
        });
        assertEquals(List.of(second, third, new CommandEntry("Zulu", first.commandLine(), "General",
                true, "", Map.of(), 0, true)), store.load());
    }

    @Test void themeAndTextSizeReachExistingWindows() throws Exception {
        fx(() -> {
            Parent root = main.getScene().getRoot();
            button(root, "Command library").fire();
            Parent library = Window.getWindows().getLast().getScene().getRoot();
            Menu view = ((MenuBar)root.lookup(".menu-bar")).getMenus().get(2);
            ((Menu)view.getItems().get(1)).getItems().getLast().fire();
            ((Menu)view.getItems().get(2)).getItems().getLast().fire();
            for (var node : List.of(root, library)) {
                node.applyCss();
                assertTrue(node.getStyleClass().contains("violet"));
                assertTrue(node.getStyle().contains("16px"));
            }
            assertEquals(16, preferences.getInt("fontSize", 0));
            assertEquals("Violet", preferences.get("accent", ""));
            var search = (TextField)library.lookup(".text-field");
            search.setText("PiNg");
            var commands = (ListView<?>)library.lookup(".command-list");
            assertTrue(commands.getItems().size() >= 2);
            search.setText("no-result-987654321");
            assertTrue(commands.getItems().isEmpty());
            assertFalse(button(library, "Copy example").isVisible());
            return null;
        });
    }

    private static String output(Tab tab) {
        return ((TextArea)tab.getContent().lookup(".output-area")).getText();
    }

    private static CompletableFuture<Void> inDialog(java.util.function.Consumer<DialogPane> action) {
        return CompletableFuture.runAsync(() -> {
            Window window = Window.getWindows().getLast();
            try { action.accept((DialogPane)window.getScene().getRoot()); }
            finally { if (window.isShowing()) window.hide(); }
        }, Platform::runLater);
    }

    @Test void singleFormDeduplicatesTemplateInputs() throws Exception {
        fx(() -> {
            var sample = new CommandEntry("Template", List.of("sample", "{name}", "{name}"),
                    "General", false, "{folder}", Map.of("VALUE", "{name}"), 0, false);
            var check = inDialog(pane -> {
                var fields = pane.lookupAll(".text-field");
                assertEquals(2, fields.size());
                for (var node : fields) {
                    TextField input = (TextField)node;
                    input.setText(input.getPromptText().contains("name") ? "two words" : "folder");
                }
                button(pane, "Continue").fire();
            });
            var result = RunDialogs.parameters(sample, new Appearance(preferences), main);
            check.join();
            assertEquals(Map.of("name", "two words", "folder", "folder"), result.orElseThrow());
            return null;
        });
    }

    @Test void shortcutEditorBlocksConflictsAndAppliesChanges() throws Exception {
        fx(() -> {
            var check = inDialog(pane -> {
                var fields = pane.lookupAll(".combo-box").stream().map(n -> (ComboBox<?>)n).toList();
                assertEquals(8, fields.size());
                var field = fields.getFirst();
                field.getSelectionModel().select(field.getItems().indexOf(fields.get(1).getValue()));
                assertTrue(button(pane, "Save").isDisabled());
                field.getSelectionModel().select(field.getItems().indexOf("Shift+J"));
                button(pane, "Save").fire();
            });
            var bar = (MenuBar)main.getScene().getRoot().lookup(".menu-bar");
            bar.getMenus().get(2).getItems().stream().filter(i -> i.getText().startsWith("Keyboard")).findFirst().orElseThrow().fire();
            check.join();
            assertTrue(main.getScene().getAccelerators().containsKey(
                    javafx.scene.input.KeyCombination.keyCombination("Shortcut+Shift+J")));
            assertFalse(main.getScene().getAccelerators().containsKey(
                    javafx.scene.input.KeyCombination.keyCombination("Shortcut+F")));
            assertTrue(preferences.get("shortcuts.v1", "").startsWith("Shift+J,"));
            return null;
        });
    }

    @Test void workflowAdvancesOnSuccessAndStopsAtFirstFailure() throws Exception {
        String classes = Path.of(RunFixture.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        var fixtures = new ArrayList<CommandEntry>();
        for (String code : List.of("0", "7", "0")) {
            fixtures.add(new CommandEntry("Step " + fixtures.size(), List.of(
                    PlatformSupport.javaExecutable().toString(), "-cp", classes, "uicmd.RunFixture", "silent", code)));
        }
        store.save(fixtures);
        TabPane tabs = fx(() -> {
            main.hide();
            app.stop();
            app = new App(store, new HistoryStore(temp.resolve("sequence.json")), preferences);
            main = new Stage();
            app.start(main);
            var check = inDialog(pane -> {
                assertTrue(button(pane, "Run workflow").isDisabled());
                button(pane, "Add all").fire();
                button(pane, "Run workflow").fire();
            });
            button(main.getScene().getRoot(), "Workflow…").fire();
            check.join();
            return (TabPane)Window.getWindows().getLast().getScene().getRoot();
        });
        await(() -> tabs.getTabs().size() >= 2 && tabs.getTabs().get(1).getGraphic() instanceof Label);
        fx(() -> {
            assertEquals(2, tabs.getTabs().size());
            assertTrue(tabs.getTabs().getFirst().getTooltip().getText().endsWith("Exit 0"));
            assertTrue(tabs.getTabs().getLast().getTooltip().getText().endsWith("Exit 7"));
            return null;
        });
    }

    @Test void stoppingWorkflowDuringStartupDoesNotAdvance() throws Exception {
        var history = new HistoryWindow(new HistoryStore(temp.resolve("stop.json")), preferences, Assertions::fail);
        var outputs = fx(() -> new OutputTabs(history, new Appearance(preferences)));
        var next = new java.util.concurrent.atomic.AtomicBoolean();
        String classes = Path.of(RunFixture.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        var command = List.of(PlatformSupport.javaExecutable().toString(), "-cp", classes, "uicmd.RunFixture", "sleep");
        try {
            Tab tab = fx(() -> {
                outputs.open(new CommandEntry("Wait", command), command, RunSettings.defaults(),
                        StandardCharsets.UTF_8, false, "Step 1 of 2", () -> next.set(true));
                Tab selected = ((TabPane)Window.getWindows().getLast().getScene().getRoot()).getTabs().getFirst();
                button((Parent)selected.getContent(), "Stop").fire();
                return selected;
            });
            await(() -> tab.getGraphic() instanceof Label);
            assertFalse(next.get());
            assertTrue(fx(() -> tab.getTooltip().getText().endsWith("Stopped")));
        } finally {
            fx(() -> { outputs.closeAll(); return null; });
            history.shutdown();
        }
    }

    @Test void inputTabSendsLinesAndClosesStdin() throws Exception {
        var history = new HistoryWindow(new HistoryStore(temp.resolve("input.json")), preferences, Assertions::fail);
        var outputs = fx(() -> new OutputTabs(history, new Appearance(preferences)));
        String classes = Path.of(RunFixture.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        var command = List.of(PlatformSupport.javaExecutable().toString(), "-cp", classes, "uicmd.RunFixture", "lines");
        try {
            Tab tab = fx(() -> {
                outputs.open(new CommandEntry("Input", command), command, RunSettings.defaults(),
                        StandardCharsets.UTF_8, true, "", null);
                Tab selected = ((TabPane)Window.getWindows().getLast().getScene().getRoot()).getTabs().getFirst();
                var send = button((Parent)selected.getContent(), "Send");
                var input = (TextField)send.getParent().lookup(".text-field");
                input.setText("check");
                assertEquals("check", input.queryAccessibleAttribute(AccessibleAttribute.TEXT));
                send.fire();
                button((Parent)selected.getContent(), "End input").fire();
                return selected;
            });
            await(() -> tab.getGraphic() instanceof Label);
            assertEquals("received [check]\nend", fx(() -> output(tab)));
            assertEquals("received [check]\nend", fx(() ->
                    tab.getContent().lookup(".output-area").queryAccessibleAttribute(AccessibleAttribute.TEXT)));
        } finally {
            fx(() -> { outputs.closeAll(); return null; });
            history.shutdown();
        }
    }

    @Test void compactHeaderFitsLargeText() throws Exception {
        fx(() -> {
            Parent root = main.getScene().getRoot();
            Menu view = ((MenuBar)root.lookup(".menu-bar")).getMenus().get(2);
            ((Menu)view.getItems().get(1)).getItems().getLast().fire();
            root.resize(784, 470);
            root.applyCss();
            root.layout();
            assertFalse(root.lookup(".sidebar").isManaged());
            var header = (Parent)root.lookup(".header");
            for (var node : header.getChildrenUnmodifiable()) {
                if (!node.isManaged() || node.getClass() == javafx.scene.layout.Region.class) continue;
                assertTrue(node.getLayoutBounds().getWidth() >= node.prefWidth(-1) - 1);
            }
            assertTrue(button(header, "History").isVisible());
            assertTrue(button(header, "Command library").isVisible());
            return null;
        });
    }

    @Test void silentRunsKeepTheirOwnResultsAndElapsedTime() throws Exception {
        preferences.putBoolean("recordHistory", false);
        assertEquals("01:01:01", OutputTabs.elapsed(3661));
        var history = new HistoryWindow(new HistoryStore(temp.resolve("silent.json")), preferences, Assertions::fail);
        var outputs = fx(() -> new OutputTabs(history, new Appearance(preferences)));
        String classes = Path.of(RunFixture.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        try {
            List<Tab> tabs = fx(() -> {
                for (String code : List.of("0", "7")) {
                    var command = List.of(PlatformSupport.javaExecutable().toString(), "-cp", classes,
                            "uicmd.RunFixture", "silent", code);
                    outputs.open(new CommandEntry("Silent", command), command, RunSettings.defaults(), StandardCharsets.UTF_8);
                }
                var pane = (TabPane)Window.getWindows().getLast().getScene().getRoot();
                return List.copyOf(pane.getTabs());
            });
            assertEquals(2, tabs.size());
            await(() -> tabs.stream().allMatch(tab -> tab.getGraphic() instanceof Label));
            fx(() -> {
                assertTrue(tabs.getFirst().getTooltip().getText().endsWith("Exit 0"));
                assertTrue(tabs.getLast().getTooltip().getText().endsWith("Exit 7"));
                assertTrue(tabs.stream().allMatch(tab -> output(tab).isEmpty()));
                var pane = tabs.getFirst().getTabPane();
                pane.getSelectionModel().selectFirst();
                pane.setStyle("-fx-font-size: 16px;");
                pane.resize(674, 360);
                pane.applyCss();
                pane.layout();
                var header = (Parent)tabs.getFirst().getContent().lookup(".header");
                for (var node : header.getChildrenUnmodifiable()) {
                    if (node instanceof Labeled control && !node.getStyleClass().contains("row-title")) {
                        assertFalse(control.isTextTruncated(), control.getText());
                        assertTrue(control.localToScene(control.getLayoutBounds()).getMaxX() <= 675, control.getText());
                    }
                }
                assertTrue(tabs.getFirst().getContent().lookupAll(".label").stream().anyMatch(node ->
                        node instanceof Label l && l.getText() != null && l.getText().contains("Command succeeded")));
                assertTrue(tabs.getLast().getContent().lookupAll(".label").stream().anyMatch(node ->
                        node instanceof Label l && l.getText() != null && l.getText().contains("Command failed")));
                return null;
            });
        } finally {
            fx(() -> { outputs.closeAll(); return null; });
            history.shutdown();
        }
    }

    @Test void stoppingAndClosingTabsOnlyCancelsTheirOwnTrees() throws Exception {
        String classes = Path.of(RunFixture.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        var fixture = List.of(PlatformSupport.javaExecutable().toString(), "-cp", classes, "uicmd.RunFixture", "parent");
        var history = new HistoryWindow(new HistoryStore(temp.resolve("runs.json")), preferences, Assertions::fail);
        var outputs = fx(() -> new OutputTabs(history, new Appearance(preferences)));
        try {
            TabPane pane = fx(() -> {
                for (int i = 0; i < 3; i++) outputs.open(new CommandEntry("Fixture", fixture),
                        fixture, RunSettings.defaults(), StandardCharsets.UTF_8);
                return (TabPane)Window.getWindows().getLast().getScene().getRoot();
            });
            List<Tab> tabs = fx(() -> List.copyOf(pane.getTabs()));
            assertEquals(3, tabs.size());
            await(() -> tabs.stream().allMatch(tab -> output(tab).contains("\n")));
            var children = fx(() -> tabs.stream().map(tab ->
                    Long.parseLong(output(tab).strip())).toList());
            fx(() -> { button((Parent)tabs.getFirst().getContent(), "Stop").fire(); return null; });
            await(() -> !RunFixture.isRunning(children.getFirst()));
            assertTrue(RunFixture.isRunning(children.get(1)));
            fx(() -> { button((Parent)tabs.get(1).getContent(), "Close").fire(); return null; });
            await(() -> !RunFixture.isRunning(children.get(1)));
            assertTrue(RunFixture.isRunning(children.getLast()));
            fx(() -> {
                assertEquals(2, pane.getTabs().size());
                pane.getScene().getWindow().hide();
                assertTrue(pane.getTabs().isEmpty());
                return null;
            });
            await(() -> !RunFixture.isRunning(children.getLast()));
        } finally {
            fx(() -> { outputs.closeAll(); return null; });
            history.shutdown();
        }
    }
}
