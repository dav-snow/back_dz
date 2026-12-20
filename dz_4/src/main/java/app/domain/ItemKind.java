package app.domain;

public enum ItemKind {
    SWORD(Slot.WEAPON),
    STAFF(Slot.WEAPON),
    PLATE(Slot.ARMOR),
    ROBE(Slot.ARMOR),
    POTION(null);

    private final Slot slot;

    ItemKind(Slot slot) {
        this.slot = slot;
    }

    public Slot getSlot() {
        return slot;
    }
}
