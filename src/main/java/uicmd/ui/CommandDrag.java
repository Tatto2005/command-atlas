package uicmd.ui;

import java.util.function.*;
import javafx.css.PseudoClass;
import javafx.scene.control.*;
import javafx.scene.input.*;
import uicmd.model.CommandEntry;

/** Only in-process row drags are accepted. Command text never enters the dragboard. */
final class CommandDrag {
    private static final DataFormat ROW = new DataFormat("application/x-command-atlas-row");
    private final BooleanSupplier manual;
    private final BiConsumer<CommandEntry, Integer> reorder;
    private final BiConsumer<CommandEntry, String> collect;
    private ListCell<CommandEntry> source;
    private CommandEntry dragged;

    CommandDrag(BooleanSupplier manual, BiConsumer<CommandEntry, Integer> reorder,
                BiConsumer<CommandEntry, String> collect) {
        this.manual = manual;
        this.reorder = reorder;
        this.collect = collect;
    }

    private boolean local(DragEvent event) {
        return dragged != null && event.getGestureSource() == source && event.getDragboard().hasContent(ROW);
    }

    void attach(ListCell<CommandEntry> cell) {
        var above = PseudoClass.getPseudoClass("drop-above");
        var below = PseudoClass.getPseudoClass("drop-below");
        Runnable clear = () -> {
            cell.pseudoClassStateChanged(above, false);
            cell.pseudoClassStateChanged(below, false);
        };
        cell.setOnDragDetected(e -> {
            if (cell.isEmpty() || !e.isPrimaryButtonDown()) return;
            var board = cell.startDragAndDrop(TransferMode.MOVE);
            var content = new ClipboardContent();
            content.put(ROW, "move");
            if (board.setContent(content)) {
                source = cell;
                dragged = cell.getItem();
            }
            e.consume();
        });
        cell.setOnDragOver(e -> {
            if (!local(e) || !manual.getAsBoolean() || cell.isEmpty()) return;
            e.acceptTransferModes(TransferMode.MOVE);
            boolean top = e.getY() < cell.getHeight() / 2;
            cell.pseudoClassStateChanged(above, top);
            cell.pseudoClassStateChanged(below, !top);
            e.consume();
        });
        cell.setOnDragExited(e -> clear.run());
        cell.setOnDragDropped(e -> {
            clear.run();
            if (!local(e) || !manual.getAsBoolean() || cell.isEmpty()) return;
            int boundary = cell.getIndex() + (e.getY() < cell.getHeight() / 2 ? 0 : 1);
            reorder.accept(dragged, boundary);
            e.setDropCompleted(true);
            e.consume();
        });
        cell.setOnDragDone(e -> { source = null; dragged = null; clear.run(); });
    }

    void folder(Button folder, String name) {
        var highlight = PseudoClass.getPseudoClass("drop-folder");
        folder.setOnDragOver(e -> {
            if (!local(e) || dragged.category().equalsIgnoreCase(name)) return;
            folder.pseudoClassStateChanged(highlight, true);
            e.acceptTransferModes(TransferMode.MOVE);
            e.consume();
        });
        folder.setOnDragExited(e -> folder.pseudoClassStateChanged(highlight, false));
        folder.setOnDragDropped(e -> {
            folder.pseudoClassStateChanged(highlight, false);
            if (!local(e)) return;
            collect.accept(dragged, name);
            e.setDropCompleted(true);
            e.consume();
        });
    }
}
