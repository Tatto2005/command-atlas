package uicmd.ui;

import javafx.application.Platform;
import java.awt.*;
import java.awt.image.BufferedImage;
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
                    BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = image.createGraphics();
                    g.setColor(new Color(0x17232b)); g.fillRoundRect(0, 0, 32, 32, 8, 8);
                    g.setColor(new Color(0x00eaff)); g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 23));
                    g.drawString(">", 8, 24); g.dispose();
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
                } catch (AWTException | RuntimeException ex) { icon = null; }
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
