package de.bloodlines;

import net.kyori.adventure.text.format.NamedTextColor;

import java.util.UUID;

public final class Family {
    public final int id;
    public String name;
    public NamedTextColor color;
    public UUID head;

    public Family(int id, String name, NamedTextColor color) {
        this.id = id;
        this.name = name;
        this.color = color;
    }
}
