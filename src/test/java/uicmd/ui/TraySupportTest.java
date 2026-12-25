package uicmd.ui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TraySupportTest {
    @Test void unsupportedTrayLeavesWindowFallbackAvailable() {
        TraySupport tray = new TraySupport(() -> false);
        assertFalse(tray.available());
        assertFalse(tray.enable(() -> {}, () -> {}));
        assertFalse(tray.enabled());
        tray.disable();
    }
    @Test void unavailableDesktopIsHandled() {
        TraySupport tray = new TraySupport(() -> { throw new UnsupportedOperationException(); });
        assertFalse(tray.available());
    }
}
