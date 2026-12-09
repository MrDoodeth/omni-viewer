package com.cgvsu.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.*;

class TextureReaderTest {
    @Test
    void readsPngPixelsInTopToBottomArgbOrder(@TempDir Path directory) throws Exception {
        var image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0x80112233);
        image.setRGB(1, 1, 0xffabcdef);
        Path path = directory.resolve("texture.png");
        ImageIO.write(image, "png", path.toFile());
        var texture = TextureReader.read(path);
        assertEquals(path.toAbsolutePath(), texture.path());
        assertEquals(2, texture.width());
        assertEquals(2, texture.height());
        assertEquals(0x80112233, texture.argb(0, 0));
        assertEquals(0xffabcdef, texture.argb(1, 1));
    }

    @Test
    void readsJpegAndRejectsUnsupportedOrMissingImages(@TempDir Path directory) throws Exception {
        Path path = directory.resolve("texture.jpg");
        ImageIO.write(new BufferedImage(2, 1, BufferedImage.TYPE_INT_RGB), "jpeg", path.toFile());
        assertEquals(2, TextureReader.read(path).width());
        Path bad = directory.resolve("bad.png");
        Files.writeString(bad, "not an image");
        assertThrows(IOException.class, () -> TextureReader.read(bad));
        assertThrows(IOException.class, () -> TextureReader.read(directory.resolve("missing.png")));
        Path gif = directory.resolve("texture.gif");
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB), "gif", gif.toFile());
        assertThrows(IOException.class, () -> TextureReader.read(gif));
    }

    @Test
    void rejectsOversizedDimensionsBeforeDecodingPixels(@TempDir Path directory) throws Exception {
        Path path = directory.resolve("huge.png");
        ImageIO.write(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), "png", path.toFile());
        byte[] bytes = Files.readAllBytes(path);
        ByteBuffer.wrap(bytes).putInt(16, 100_000).putInt(20, 100_000);
        CRC32 crc = new CRC32();
        crc.update(bytes, 12, 17);
        ByteBuffer.wrap(bytes).putInt(29, (int) crc.getValue());
        Files.write(path, bytes);
        assertTrue(assertThrows(IOException.class, () -> TextureReader.read(path)).getMessage().contains("limit"));
    }
}
