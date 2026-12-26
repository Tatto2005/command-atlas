package uicmd.ui;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uicmd.platform.PlatformSupport;

class BrandAssetsTest {
    @Test void packagerProducesReadableNativeIcons(@TempDir Path directory) throws Exception {
        Process generator = new ProcessBuilder(PlatformSupport.javaExecutable().toString(),
                "-Djava.awt.headless=true", "packaging/GenerateIcons.java", directory.toString())
                .inheritIO().start();
        try {
            assertTrue(generator.waitFor(45, TimeUnit.SECONDS));
            assertEquals(0, generator.exitValue());
        } finally {
            if (generator.isAlive()) generator.destroyForcibly();
        }
        var logo = ImageIO.read(directory.resolve("store-logo.png").toFile());
        assertEquals(1080, logo.getWidth());
        assertEquals(1080, logo.getHeight());
        var bundled = ImageIO.read(App.class.getResource("command-atlas.png"));
        assertEquals(256, bundled.getWidth());
        assertEquals(256, bundled.getHeight());
        assertEquals(0, bundled.getRGB(0, 0) >>> 24);
        var icons = ByteBuffer.wrap(Files.readAllBytes(directory.resolve("command-atlas.ico")))
                .order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(0, icons.getShort());
        assertEquals(1, icons.getShort());
        assertEquals(9, icons.getShort());
        for (int size : new int[]{16, 20, 24, 32, 40, 48, 64, 128, 256}) {
            assertEquals((byte)size, icons.get());
            assertEquals((byte)size, icons.get());
            icons.position(icons.position() + 6);
            int length = icons.getInt(), offset = icons.getInt();
            var frame = ImageIO.read(new ByteArrayInputStream(icons.array(), offset, length));
            assertEquals(size, frame.getWidth());
            assertEquals(size, frame.getHeight());
        }
        var mac = ByteBuffer.wrap(Files.readAllBytes(directory.resolve("command-atlas.icns")));
        assertEquals(0x69636e73, mac.getInt());
        assertEquals(mac.capacity(), mac.getInt());
        for (int size : new int[]{256, 512, 1024}) {
            mac.getInt();
            int length = mac.getInt() - 8;
            var frame = ImageIO.read(new ByteArrayInputStream(mac.array(), mac.position(), length));
            assertEquals(size, frame.getWidth());
            assertEquals(size, frame.getHeight());
            mac.position(mac.position() + length);
        }
        assertFalse(mac.hasRemaining());
    }
}
