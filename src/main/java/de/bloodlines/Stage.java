package de.bloodlines;

public enum Stage {
    BABY("Baby", "baby"),
    CHILD("Kind", "child"),
    TEEN("Jugendlicher", "teen"),
    ADULT("Erwachsener", "adult");

    public final String label;
    public final String key;

    Stage(String label, String key) {
        this.label = label;
        this.key = key;
    }
}
