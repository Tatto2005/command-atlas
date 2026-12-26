import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Generates the Command Atlas compass icon for native packagers. */
public class GenerateIcons {
    static byte[] png(int size) throws IOException {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.scale(size / 256.0, size / 256.0);
        g.setPaint(new GradientPaint(30, 10, new Color(0x294963), 200, 240, new Color(0x091428)));
        g.fillRoundRect(4, 4, 248, 248, 62, 62);
        g.setColor(new Color(0x638797));
        g.setStroke(new BasicStroke(4));
        g.drawRoundRect(5, 5, 246, 246, 60, 60);
        // A terminal prompt with a folded compass needle.
        g.setPaint(new GradientPaint(50, 50, new Color(0xaaffea), 150, 140, new Color(0x50e6c3)));
        g.fillPolygon(new int[]{47, 105, 166, 81}, new int[]{47, 47, 128, 95}, 4);
        g.setPaint(new GradientPaint(60, 210, new Color(0x24acae), 150, 130, new Color(0x6de4c5)));
        g.fillPolygon(new int[]{47, 105, 166, 81, 106}, new int[]{209, 209, 128, 95, 128}, 5);
        g.setColor(new Color(0xedfbff));
        g.fillRoundRect(137, 178, 72, 31, 9, 9);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }
    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]); Files.createDirectories(dir);
        byte[] small = png(256);
        Files.write(dir.resolve("command-atlas.png"), small);
        Files.write(dir.resolve("store-logo.png"), png(1080));
        int[] sizes = {16, 20, 24, 32, 40, 48, 64, 128, 256};
        int header = 6 + sizes.length * 16;
        ByteArrayOutputStream pixels = new ByteArrayOutputStream();
        ByteBuffer directory = ByteBuffer.allocate(header).order(ByteOrder.LITTLE_ENDIAN);
        directory.putShort((short) 0).putShort((short) 1).putShort((short) sizes.length);
        for (int size : sizes) {
            byte[] data = size == 256 ? small : png(size);
            directory.put((byte) size).put((byte) size).putShort((short) 0);
            directory.putShort((short) 1).putShort((short) 32).putInt(data.length).putInt(header + pixels.size());
            pixels.write(data);
        }
        ByteBuffer ico = ByteBuffer.allocate(header + pixels.size());
        ico.put(directory.array()).put(pixels.toByteArray());
        Files.write(dir.resolve("command-atlas.ico"), ico.array());
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        try (DataOutputStream chunks = new DataOutputStream(content)) {
            for (int size : new int[]{256, 512, 1024}) {
                byte[] data = size == 256 ? small : png(size);
                chunks.writeBytes(size == 256 ? "ic08" : size == 512 ? "ic09" : "ic10");
                chunks.writeInt(data.length + 8); chunks.write(data);
            }
        }
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(dir.resolve("command-atlas.icns")))) {
            out.writeBytes("icns"); out.writeInt(content.size() + 8); content.writeTo(out);
        }
    }
}
