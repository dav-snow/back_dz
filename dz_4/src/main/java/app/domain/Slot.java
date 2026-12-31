package app.domain;

public enum Slot {
    WEAPON("weapon"),
    ARMOR("armor");

    private final String wireName;

    Slot(String wireName) {
        this.wireName = wireName;
    }

    public String getWireName() {
        return wireName;
    }

    public static Slot byName(String value) {
        if (value == null) {
            return null;
        }
        for (Slot slot : values()) {
            if (slot.wireName.equalsIgnoreCase(value) || slot.name().equalsIgnoreCase(value)) {
                return slot;
            }
        }
        return null;
    }
}
