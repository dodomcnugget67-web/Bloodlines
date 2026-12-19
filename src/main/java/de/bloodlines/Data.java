package de.bloodlines;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** Haelt alle Daten im Speicher und schreibt sie in data.yml. */
public final class Data {
    private final Bloodlines plugin;
    private final File file;

    public final Map<Integer, Family> families = new ConcurrentHashMap<>();
    public final Map<UUID, Profile> profiles = new ConcurrentHashMap<>();
    public final List<PendingBirth> births = new CopyOnWriteArrayList<>();
    public int nextFamilyId = 1;

    public Data(Bloodlines plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        nextFamilyId = y.getInt("nextFamilyId", 1);

        ConfigurationSection fs = y.getConfigurationSection("families");
        if (fs != null) {
            for (String k : fs.getKeys(false)) {
                ConfigurationSection s = fs.getConfigurationSection(k);
                if (s == null) continue;
                int id;
                try {
                    id = Integer.parseInt(k);
                } catch (NumberFormatException e) {
                    continue;
                }
                Family f = new Family(id, s.getString("name", "?"), Msg.color(s.getString("color", "white")));
                f.head = Msg.uuid(s.getString("head"));
                families.put(id, f);
                if (id >= nextFamilyId) nextFamilyId = id + 1;
            }
        }

        ConfigurationSection ps = y.getConfigurationSection("profiles");
        if (ps != null) {
            for (String k : ps.getKeys(false)) {
                UUID id = Msg.uuid(k);
                ConfigurationSection s = ps.getConfigurationSection(k);
                if (id == null || s == null) continue;
                Profile p = new Profile(id, s.getString("name", "?"));
                p.familyId = s.getInt("family", -1);
                p.lastFamily = s.getInt("lastFamily", -1);
                p.ageSeconds = s.getLong("age", 0);
                p.bastard = s.getBoolean("bastard", false);
                p.parentA = Msg.uuid(s.getString("parentA"));
                p.parentB = Msg.uuid(s.getString("parentB"));
                p.spouse = Msg.uuid(s.getString("spouse"));
                for (String c : s.getStringList("consorts")) {
                    UUID cu = Msg.uuid(c);
                    if (cu != null) p.consorts.add(cu);
                }
                p.rebirthAt = s.getLong("rebirthAt", 0);
                p.deaths = s.getInt("deaths", 0);
                p.lastChildAt = s.getLong("lastChildAt", 0);
                profiles.put(id, p);
            }
        }

        for (Map<?, ?> m : y.getMapList("births")) {
            UUID a = Msg.uuid(String.valueOf(m.get("a")));
            UUID b = Msg.uuid(String.valueOf(m.get("b")));
            if (a == null || b == null) continue;
            boolean bastard = Boolean.TRUE.equals(m.get("bastard"));
            Object cr = m.get("created");
            long created = cr instanceof Number n ? n.longValue() : System.currentTimeMillis();
            births.add(new PendingBirth(a, b, bastard, created));
        }
    }

    public synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("nextFamilyId", nextFamilyId);

        for (Family f : families.values()) {
            String b = "families." + f.id + ".";
            y.set(b + "name", f.name);
            y.set(b + "color", Msg.colorName(f.color));
            y.set(b + "head", f.head == null ? null : f.head.toString());
        }

        for (Profile p : profiles.values()) {
            String b = "profiles." + p.id + ".";
            y.set(b + "name", p.name);
            y.set(b + "family", p.familyId);
            y.set(b + "lastFamily", p.lastFamily);
            y.set(b + "age", p.ageSeconds);
            y.set(b + "bastard", p.bastard);
            y.set(b + "parentA", p.parentA == null ? null : p.parentA.toString());
            y.set(b + "parentB", p.parentB == null ? null : p.parentB.toString());
            y.set(b + "spouse", p.spouse == null ? null : p.spouse.toString());
            List<String> cs = new ArrayList<>();
            for (UUID c : p.consorts) cs.add(c.toString());
            y.set(b + "consorts", cs);
            y.set(b + "rebirthAt", p.rebirthAt);
            y.set(b + "deaths", p.deaths);
            y.set(b + "lastChildAt", p.lastChildAt);
        }

        List<Map<String, Object>> bl = new ArrayList<>();
        for (PendingBirth pb : births) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("a", pb.a().toString());
            m.put("b", pb.b().toString());
            m.put("bastard", pb.bastard());
            m.put("created", pb.createdAt());
            bl.add(m);
        }
        y.set("births", bl);

        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Konnte data.yml nicht speichern: " + e.getMessage());
        }
    }
}
