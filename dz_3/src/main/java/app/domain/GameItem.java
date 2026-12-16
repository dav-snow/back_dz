package app.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

/**
 * Предмет. Хранит и «кто носит» (владелец связи), и занятый слот. Тип предмета
 * менять нельзя: от него зависят слот и совместимость с классом.
 */
@Entity
@Table(name = "game_items")
public class GameItem {

    @Id
    private UUID id;

    @Column(nullable = false, length = 64)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ItemKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ItemRarity rarity;

    @Column(nullable = false)
    private int power;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_character_id")
    private Character owner;

    @Enumerated(EnumType.STRING)
    @Column(name = "equipped_slot", length = 16, insertable = false, updatable = false)
    private Slot equippedSlot;

    @Version
    @Column(nullable = false)
    private long version;

    protected GameItem() {
        // для JPA
    }

    public GameItem(String name, ItemKind kind, ItemRarity rarity, int power) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.kind = kind;
        this.rarity = rarity;
        this.power = power;
    }

    public UUID getId() {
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

    public Character getOwner() {
        return owner;
    }

    public Slot getEquippedSlot() {
        return equippedSlot;
    }

    public boolean isFree() {
        return owner == null;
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

    /**
     * Слот определяется типом предмета, а не вызывающим кодом: так состояние в
     * памяти не может разойтись со сгенерированной колонкой в базе.
     */
    public void equipTo(Character character) {
        this.owner = character;
        this.equippedSlot = kind.getSlot();
    }

    public void unequip() {
        this.owner = null;
        this.equippedSlot = null;
    }
}
