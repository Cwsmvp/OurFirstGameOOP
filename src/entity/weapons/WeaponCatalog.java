package entity.weapons;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** Loads weapon classes from data files, keeping weapon selection out of Player and GamePanel. */
public final class WeaponCatalog {
    private final Map<Integer, Weapon> slots = new TreeMap<>();
    private final Map<Weapon, BufferedImage> icons = new IdentityHashMap<>();

    public WeaponCatalog() {
        Path directory = Path.of("res/data/weapons");
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (var files = Files.list(directory)) {
            files.filter(path -> path.getFileName().toString().endsWith(".properties"))
                    .sorted()
                    .forEach(this::load);
        } catch (IOException ex) {
            System.err.println("Unable to scan weapon data: " + ex.getMessage());
        }
    }

    private void load(Path file) {
        Properties data = new Properties();
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            data.load(reader);
            String className = data.getProperty("weapon.class");
            int slot = Integer.parseInt(data.getProperty("weapon.slot", "1"));
            if (className == null || className.isBlank() || slot < 1 || slot > 9) {
                System.err.println("Invalid weapon configuration: " + file);
                return;
            }
            if (slots.containsKey(slot)) {
                System.err.println("Duplicate weapon slot " + slot + "; skipping " + file);
                return;
            }
            Class<?> type = Class.forName(className);
            if (!Weapon.class.isAssignableFrom(type)) {
                System.err.println("Configured class is not a Weapon: " + className);
                return;
            }
            Weapon instance = (Weapon) type.getDeclaredConstructor().newInstance();
            slots.put(slot, instance);
            BufferedImage customIcon = instance.icon();
            if (customIcon != null) {
                icons.put(instance, customIcon);
            } else {
                String spritePath = data.getProperty("sprite");
                if (spritePath == null || spritePath.isBlank()) {
                    spritePath = data.getProperty("sprite.form1");
                }
                if (spritePath != null && !spritePath.isBlank()) {
                    BufferedImage img = WeaponResources.loadImage(type, spritePath, instance.name());
                    if (img != null) {
                        icons.put(instance, img);
                    }
                }
            }
        } catch (IOException | ReflectiveOperationException | NumberFormatException ex) {
            System.err.println("Unable to load weapon " + file + ": " + ex.getMessage());
        }
    }

    public Weapon get(int slot) { return slots.get(slot); }
    public boolean has(int slot) { return slots.containsKey(slot); }
    public java.util.Collection<Weapon> all() { return slots.values(); }
    public BufferedImage icon(Weapon weapon) {
        if (weapon == null) return null;
        BufferedImage custom = weapon.icon();
        return custom != null ? custom : icons.get(weapon);
    }
}
