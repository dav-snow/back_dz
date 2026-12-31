package app.domain;

public enum CharacterKind {
    WARRIOR(120),
    MAGE(80);

    private final int maxHp;

    CharacterKind(int maxHp) {
        this.maxHp = maxHp;
    }

    public int getMaxHp() {
        return maxHp;
    }

    public boolean canUse(ItemKind itemKind) {
        if (this == WARRIOR) {
            return itemKind == ItemKind.SWORD || itemKind == ItemKind.PLATE;
        } else {
            return itemKind == ItemKind.STAFF || itemKind == ItemKind.ROBE;
        }
    }
}
