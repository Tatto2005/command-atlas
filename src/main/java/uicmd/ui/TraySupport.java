package uicmd.ui;

import javafx.application.Platform;
import java.awt.*;
import javax.imageio.ImageIO;
import java.util.function.BooleanSupplier;

/** Optional desktop tray integration. The main window remains available when unsupported. */
final class TraySupport {
    private TrayIcon icon;
    private final BooleanSupplier supported;
    TraySupport() { this(SystemTray::isSupported); }
    TraySupport(BooleanSupplier supported) { this.supported = supported; }
    boolean available() {
        try { return supported.getAsBoolean(); }
        catch (RuntimeException | LinkageError ex) { return false; }
    }
    boolean enable(Runnable show, Runnable exit) {
        if (!available()) return false;
        try {
            EventQueue.invokeAndWait(() -> {
                try {
                    var size = SystemTray.getSystemTray().getTrayIconSize();
                    Image image = ImageIO.read(TraySupport.class.getResource("command-atlas.png"))
                            .getScaledInstance(size.width, size.height, Image.SCALE_SMOOTH);
                    PopupMenu menu = new PopupMenu();
                    MenuItem open = new MenuItem("Open");
                    open.addActionListener(e -> Platform.runLater(show));
                    MenuItem quit = new MenuItem("Exit");
                    quit.addActionListener(e -> Platform.runLater(exit));
                    menu.add(open); menu.add(quit);
                    icon = new TrayIcon(image, "Command Atlas", menu);
                    icon.setImageAutoSize(true);
                    icon.addActionListener(e -> Platform.runLater(show));
                    SystemTray.getSystemTray().add(icon);
                } catch (AWTException | java.io.IOException | RuntimeException ex) { icon = null; }
            });
            return icon != null;
        } catch (Exception | LinkageError ex) { icon = null; return false; }
    }
    void disable() {
        if (icon != null) {
            SystemTray.getSystemTray().remove(icon);
            icon = null;
        }
    }
    boolean enabled() { return icon != null; }
}
