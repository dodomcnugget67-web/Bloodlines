package de.bloodlines;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Profile {
    public final UUID id;
    public String name;

    /** -1 = in keiner Familie (z.B. tot und wartet auf Wiedergeburt) */
    public volatile int familyId = -1;
    public int lastFamily = -1;

    /** Gespielte Sekunden seit der Geburt */
    public long ageSeconds;
    public Stage stage = Stage.ADULT;

    public boolean bastard;
    public UUID parentA;
    public UUID parentB;

    public UUID spouse;
    public final Set<UUID> consorts = ConcurrentHashMap.newKeySet();

    /** 0 = lebt; sonst Zeitpunkt (ms), ab dem die Wiedergeburt moeglich ist */
    public volatile long rebirthAt;
    public int deaths;
    public long lastChildAt;

    public Profile(UUID id, String name) {
        this.id = id;
        this.name = name;
    }
}
