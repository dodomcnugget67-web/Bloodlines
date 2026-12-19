package de.bloodlines;

import java.util.UUID;

/** Ein Kind, das "unterwegs" ist und beim naechsten Wiedergeborenen ankommt. */
public record PendingBirth(UUID a, UUID b, boolean bastard, long createdAt) {
}
