package uicmd.ui;

import static uicmd.ui.AtlasView.*;
import java.nio.charset.Charset;
import java.time.Instant;
import java.util.*;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;
import uicmd.model.CommandEntry;
import uicmd.runner.CommandRunner;
import uicmd.runner.RunSettings;
import uicmd.storage.HistoryStore;

/** One output window with independently cancellable runs. */
final class OutputTabs {
    private final TabPane tabs = new TabPane();
    private final Map<Tab, Runnable> cleanup = new HashMap<>();
    private final HistoryWindow history;
    private final Appearance appearance;
    private Stage stage;
    private int sequence;

    OutputTabs(HistoryWindow history, Appearance appearance) {
        this.history = history;
        this.appearance = appearance;
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.ALL_TABS);
        tabs.setTabMaxWidth(215);
        tabs.getTabs().addListener((javafx.collections.ListChangeListener<Tab>) change -> {
            while (change.next()) for (Tab tab : change.getRemoved()) {
                Runnable close = cleanup.remove(tab);
                if (close != null) close.run();
            }
            if (tabs.getTabs().isEmpty() && stage != null && stage.isShowing()) stage.hide();
        });
    }

    private void ensureWindow() {
        if (stage != null) return;
        stage = new Stage();
        stage.setTitle("Command output");
        brandWindow(stage);
        stage.setMinWidth(690);
        stage.setMinHeight(400);
        appearance.apply(tabs);
        Scene scene = fittedScene(stage, tabs, 920, 560);
        scene.getAccelerators().put(javafx.scene.input.KeyCombination.keyCombination("Shortcut+F"), () -> {
            Tab active = tabs.getSelectionModel().getSelectedItem();
            if (active != null) active.getContent().lookup("#find-output").requestFocus();
        });
        scene.getStylesheets().add(Objects.requireNonNull(App.class.getResource("uicmd.css")).toExternalForm());
        stage.setScene(scene);
        stage.setOnHidden(e -> tabs.getTabs().clear());
    }

    void closeAll() {
        tabs.getTabs().clear();
    }

    static String elapsed(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    void open(CommandEntry entry, List<String> commandLine, RunSettings settings, Charset charset) {
        open(entry, commandLine, settings, charset, false, "", null);
    }

    void open(CommandEntry entry, List<String> commandLine, RunSettings settings, Charset charset,
              boolean interactive, String step, Runnable next) {
        ensureWindow();
        String title = ++sequence + "  " + entry.description();
        Tab tab = new Tab(title);
        tab.setTooltip(new Tooltip(entry.description()));
        TextArea area = new TextArea();
        area.setEditable(false);
        area.setWrapText(true);
        area.setAccessibleHelp("Live command output");
        area.getStyleClass().add("output-area");
        long token = history.begin();
        Label status = label("Running", "tag");
        Label clock = label(elapsed(0), "code");
        clock.setAccessibleHelp("Elapsed time in hours, minutes and seconds");
        Button stop = new Button("Stop");
        stop.getStyleClass().add("danger");
        Button close = new Button("Close");
        close.setTooltip(new Tooltip("Close this tab and stop its command"));
        ProgressIndicator busy = new ProgressIndicator();
        busy.setMaxSize(15, 15);
        busy.setPrefSize(15, 15);
        tab.setGraphic(busy);
        Label heading = label(step + entry.description(), "row-title");
        heading.setMinWidth(0);
        HBox top = row(heading, spacer(), status, clock, stop, close);
        if (token < 0) top.getChildren().add(2, label("History off", "muted"));
        top.getStyleClass().add("header");
        Label message = label("", "muted");
        message.setWrapText(true);
        message.visibleProperty().bind(message.textProperty().isNotEmpty());
        message.managedProperty().bind(message.visibleProperty());
        VBox bottom = new VBox(8, message, OutputTools.bar(area, stage));
        HBox inputBar = new HBox(8);
        CommandRunner.Input input = interactive ? inputBar(inputBar, message) : null;
        if (interactive) bottom.getChildren().addFirst(inputBar);
        bottom.setPadding(new Insets(0, 14, 14, 14));
        BorderPane pane = new BorderPane(area, top, null, bottom, null);
        BorderPane.setMargin(area, new Insets(14));
        tab.setContent(pane);

        long start = System.nanoTime();
        Runnable tick = () -> clock.setText(elapsed((System.nanoTime() - start) / 1_000_000_000L));
        Timeline timer = new Timeline(new KeyFrame(Duration.seconds(1), e -> tick.run()));
        timer.setCycleCount(Animation.INDEFINITE);
        UiOutput output = new UiOutput(area);
        CommandRunner runner = new CommandRunner();
        cleanup.put(tab, () -> {
            timer.stop();
            output.close();
            inputBar.setDisable(true);
            runner.cancel();
        });
        stop.setOnAction(e -> {
            status.setText("Stopping…");
            inputBar.setDisable(true);
            stop.setDisable(true);
            runner.cancel();
        });
        close.setOnAction(e -> tabs.getTabs().remove(tab));
        tabs.getTabs().add(tab);
        tabs.getSelectionModel().select(tab);
        stage.show();
        stage.setIconified(false);
        stage.toFront();
        timer.play();
        runner.run(commandLine, settings, charset, input, output::accept, (code, failure) -> {
            if (failure != null) output.accept("\nError executing command: " + failure + "\n");
            boolean timedOut = runner.timedOut(), stopped = runner.cancelled();
            long millis = (System.nanoTime() - start) / 1_000_000L;
            String result = timedOut ? "Timed out" : failure != null ? "Failed" : stopped ? "Stopped" : "Exit " + code;
            Platform.runLater(() -> {
                boolean stillOpen = cleanup.containsKey(tab);
                if (stillOpen) cleanup.put(tab, output::close);
                timer.stop();
                clock.setText(millis < 1000 ? millis + " ms" : elapsed(millis / 1000));
                if (millis < 1000) clock.setAccessibleHelp("Elapsed time in milliseconds");
                boolean success = result.equals("Exit 0");
                tab.setGraphic(label(success ? "✓" : "!", success ? "success" : "warning"));
                tab.setTooltip(new Tooltip(entry.description() + " · " + result));
                if (failure == null && !stopped && !timedOut && area.getText().isBlank()) {
                    message.setText(success
                            ? "Command succeeded. Some programs do not print terminal output."
                            : "Command failed without printing any output. Check the arguments and working directory.");
                }
                status.setText(success ? "Succeeded · Exit 0" : result);
                if (!success) status.getStyleClass().setAll("warning");
                stop.setDisable(true);
                inputBar.setDisable(true);
                history.finish(token, new HistoryStore.Entry(Instant.now().toString(), entry.description(), result, area.getText()));
                if (next != null && stillOpen) {
                    if (success && !runner.cancelled()) next.run();
                    else message.setText("Workflow stopped. " + message.getText());
                }
            });
        });
    }

    private static CommandRunner.Input inputBar(HBox bar, Label message) {
        TextField line = new TextField();
        line.setPromptText("Send a line to this program. Avoid passwords.");
        line.setAccessibleHelp("Program input");
        HBox.setHgrow(line, Priority.ALWAYS);
        var input = new CommandRunner.Input(reason -> Platform.runLater(() -> {
            bar.setDisable(true);
            message.setText(reason);
        }));
        Button send = new Button("Send");
        send.getStyleClass().add("primary");
        send.setAccessibleHelp("Send the line to the current program. Its output may be saved in history.");
        send.setOnAction(e -> {
            if (input.send(line.getText())) {
                line.clear();
                message.setText("");
                line.requestFocus();
            } else message.setText("Input is busy or closed. Your line was not sent.");
        });
        line.setOnAction(e -> send.fire());
        Button end = new Button("End input");
        end.setAccessibleHelp("Close standard input for this run. The program may continue printing output.");
        end.setOnAction(e -> {
            if (input.end()) {
                line.clear();
                bar.setDisable(true);
                message.setText("Input closed. The program can still print output.");
            } else message.setText("Could not close input. Try again when the queue drains.");
        });
        bar.getChildren().addAll(line, send, end);
        return input;
    }

    /** Coalesce output updates and retain a bounded tail in the text area. */
    private static final class UiOutput {
        private static final int PENDING_LIMIT = 65536, DISPLAY_LIMIT = 250000;
        private final TextArea area;
        private final StringBuilder pending = new StringBuilder();
        private boolean scheduled, closed, dropped;
        UiOutput(TextArea area) { this.area = area; }
        synchronized void accept(String text) {
            if (closed) return;
            pending.append(text);
            if (pending.length() > PENDING_LIMIT) {
                pending.delete(0, pending.length() - PENDING_LIMIT);
                dropped = true;
            }
            if (!scheduled) {
                scheduled = true;
                Platform.runLater(this::flush);
            }
        }
        private void flush() {
            String text;
            synchronized (this) {
                if (closed) return;
                text = (dropped ? "\n[Output truncated]\n" : "") + pending;
                pending.setLength(0);
                dropped = false;
                scheduled = false;
            }
            area.appendText(text);
            if (area.getLength() > DISPLAY_LIMIT) area.deleteText(0, area.getLength() - DISPLAY_LIMIT);
        }
        synchronized void close() { closed = true; pending.setLength(0); }
    }

}
