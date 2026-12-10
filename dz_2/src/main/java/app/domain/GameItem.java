package app.domain;

public class GameItem {

    private final String id;
    private String name;
    private final ItemKind kind;
    private ItemRarity rarity;
    private int power;
    private String equippedBy;

    public GameItem(String id, String name, ItemKind kind, ItemRarity rarity, int power) {
        this.id = id;
        this.name = name;
        this.kind = kind;
        this.rarity = rarity;
        this.power = power;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public ItemKind getKind() {
        return kind;
    }

    public ItemRarity getRarity() {
        return rarity;
    }

    public int getPower() {
        return power;
    }

    public String getEquippedBy() {
        return equippedBy;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setRarity(ItemRarity rarity) {
        this.rarity = rarity;
    }

    public void setPower(int power) {
        this.power = power;
    }

    public void equipTo(String characterId) {
        this.equippedBy = characterId;
    }

    public void unequip() {
        this.equippedBy = null;
    }
}
