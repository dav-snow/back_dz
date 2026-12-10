package app.domain;

import java.util.EnumMap;
import java.util.Map;

public class Character {

    private final String id;
    private String name;
    private CharacterKind kind;
    private int hp;
    private final Map<Slot, String> equipped = new EnumMap<>(Slot.class);

    public Character(String id, String name, CharacterKind kind) {
        this.id = id;
        this.name = name;
        this.kind = kind;
        this.hp = kind.getMaxHp();
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public CharacterKind getKind() {
        return kind;
    }

    public int getHp() {
        return hp;
    }

    public int getMaxHp() {
        return kind.getMaxHp();
    }

    public Map<Slot, String> getEquipped() {
        return equipped;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setKind(CharacterKind kind) {
        this.kind = kind;
        if (hp > kind.getMaxHp()) {
            hp = kind.getMaxHp();
        }
    }

    public void equip(Slot slot, String itemId) {
        equipped.put(slot, itemId);
    }

    public String unequip(Slot slot) {
        return equipped.remove(slot);
    }

    public void heal(int amount) {
        hp = Math.min(getMaxHp(), hp + amount);
    }

    public void takeDamage(int amount) {
        hp = Math.max(0, hp - amount);
    }
}
