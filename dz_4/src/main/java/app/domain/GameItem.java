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
 * Предмет. У предмета два разных владельца:
 * <ul>
 *   <li>{@code owner} — пользователь, которому предмет принадлежит;</li>
 *   <li>{@code wearer} — персонаж того же пользователя, на котором предмет
 *       надет (колонка {@code owner_character_id}, имя сохранено с ДЗ-3).</li>
 * </ul>
 * Тип предмета менять нельзя: от него зависят слот и совместимость с классом.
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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private AppUser owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_character_id")
    private Character wearer;

    @Enumerated(EnumType.STRING)
    @Column(name = "equipped_slot", length = 16, insertable = false, updatable = false)
    private Slot equippedSlot;

    @Version
    @Column(nullable = false)
    private long version;

    protected GameItem() {
        // для JPA
    }

    public GameItem(String name, ItemKind kind, ItemRarity rarity, int power, AppUser owner) {
        if (owner == null) {
            throw new IllegalArgumentException("У предмета должен быть владелец");
        }
        this.id = UUID.randomUUID();
        this.name = name;
        this.kind = kind;
        this.rarity = rarity;
        this.power = power;
        this.owner = owner;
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

    /** Пользователь, которому принадлежит предмет. */
    public AppUser getOwner() {
        return owner;
    }

    /** Персонаж, на котором надет предмет, или {@code null}. */
    public Character getWearer() {
        return wearer;
    }

    public Slot getEquippedSlot() {
        return equippedSlot;
    }

    public boolean isFree() {
        return wearer == null;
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
     * Предмет можно надеть только на персонажа того же пользователя — иначе
     * один пользователь получил бы доступ к чужому инвентарю.
     */
    public void equipTo(Character character) {
        if (character == null) {
            throw GameException.badRequest("Не указан персонаж для экипировки");
        }
        if (!owner.getId().equals(character.getOwner().getId())) {
            throw GameException.conflict("Предмет и персонаж принадлежат разным пользователям");
        }
        this.wearer = character;
        this.equippedSlot = kind.getSlot();
    }

    public void unequip() {
        this.wearer = null;
        this.equippedSlot = null;
    }

    /**
     * Смена пользователя-владельца. Разрешена только для свободного предмета:
     * экипированный предмет сначала снимают.
     */
    public void assignOwner(AppUser newOwner) {
        if (newOwner == null) {
            throw GameException.badRequest("Не указан новый владелец предмета");
        }
        if (!isFree()) {
            throw GameException.conflict("Нельзя сменить владельца экипированного предмета");
        }
        this.owner = newOwner;
    }
}
