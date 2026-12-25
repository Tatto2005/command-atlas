import java.awt.*;
import java.awt.geom.Path2D;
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
        g.setColor(new Color(0x17232b)); g.fillRoundRect(8, 8, 240, 240, 52, 52);
        g.setColor(new Color(0x00d8e8)); g.setStroke(new BasicStroke(7)); g.drawOval(40, 40, 176, 176);
        Path2D needle = new Path2D.Double();
        needle.moveTo(181, 72); needle.lineTo(145, 146); needle.lineTo(76, 184);
        needle.lineTo(111, 110); needle.closePath(); g.fill(needle);
        g.setColor(new Color(0x17232b)); g.fillOval(117, 117, 22, 22);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }
    public static void main(String[] args) throws Exception {
        Path dir = Path.of(args[0]); Files.createDirectories(dir);
        byte[] small = png(256);
        Files.write(dir.resolve("command-atlas.png"), small);
        ByteBuffer ico = ByteBuffer.allocate(22 + small.length).order(ByteOrder.LITTLE_ENDIAN);
        ico.putShort((short) 0).putShort((short) 1).putShort((short) 1);
        ico.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0);
        ico.putShort((short) 1).putShort((short) 32).putInt(small.length).putInt(22).put(small);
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
