package com.cgvsu.io;

import com.cgvsu.scene.TextureData;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Decode off the JavaFX thread; reject oversized images before allocating their pixel buffer.
 */
public final class TextureReader {
    public static final long MAX_PIXELS = 16_777_216;

    private TextureReader() {
    }

    public static TextureData read(Path path) throws IOException {
        try (var input = ImageIO.createImageInputStream(path.toFile())) {
            if (input == null) throw new IOException("Cannot open texture.");
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Texture must be a PNG or JPEG image.");
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("PNG") && !format.equalsIgnoreCase("JPEG"))
                    throw new IOException("Texture must be a PNG or JPEG image.");
                reader.setInput(input, true, true);
                int width = reader.getWidth(0), height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || (long) width * height > MAX_PIXELS)
                    throw new IOException("Texture exceeds the limit of " + MAX_PIXELS + " pixels.");
                var image = reader.read(0);
                return new TextureData(path, width, height, image.getRGB(0, 0, width, height, null, 0, width));
            } finally {
                reader.dispose();
            }
        }
    }
}
