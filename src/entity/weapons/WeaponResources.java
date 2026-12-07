package entity.weapons;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import javax.imageio.ImageIO;

/** Shared classpath/res-folder loading and tolerant numeric parsing for weapon data. */
final class WeaponResources {
    private WeaponResources() { }

    static Properties loadProperties(Class<?> owner, String resource, String label) {
        Properties data = new Properties();
        try {
            var stream = owner.getResourceAsStream(resource);
            if (stream != null) {
                try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    data.load(reader);
                }
            } else {
                Path file = Path.of("res" + resource);
                if (Files.isRegularFile(file)) {
                    try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        data.load(reader);
                    }
                }
            }
        } catch (IOException | RuntimeException ex) {
            System.err.println(label + " data unavailable: " + ex.getMessage());
        }
        return data;
    }

    static BufferedImage loadImage(Class<?> owner, String resource, String label) {
        if (resource == null || resource.isBlank()) {
            return null;
        }
        try {
            var stream = owner.getResourceAsStream(resource);
            if (stream != null) {
                try (stream) {
                    return ImageIO.read(stream);
                }
            }
            return ImageIO.read(Path.of("res" + resource).toFile());
        } catch (IOException | RuntimeException ex) {
            System.err.println(label + " asset unavailable (" + resource + "): " + ex.getMessage());
            return null;
        }
    }

    static double number(Properties data, String key, double fallback) {
        try {
            return Double.parseDouble(data.getProperty(key, Double.toString(fallback)));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
