package entity.weapons;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** Loads weapon classes from data files, keeping weapon selection out of Player and GamePanel. */
public final class WeaponCatalog {
    private final Map<Integer, Weapon> slots = new TreeMap<>();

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
        try (var input = Files.newInputStream(file)) {
            data.load(input);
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
        } catch (IOException | ReflectiveOperationException | NumberFormatException ex) {
            System.err.println("Unable to load weapon " + file + ": " + ex.getMessage());
        }
    }

    public Weapon get(int slot) { return slots.get(slot); }
    public boolean has(int slot) { return slots.containsKey(slot); }
    public java.util.Collection<Weapon> all() { return slots.values(); }
}
