package app.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Персонаж. Аннотации JPA — часть стандарта Jakarta, поэтому домен по-прежнему
 * не знает ни про Spring, ни про HTTP и тестируется обычным {@code new}.
 */
@Entity
@Table(name = "characters")
public class Character {

    @Id
    private UUID id;

    @Column(nullable = false, length = 64)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CharacterKind kind;

    @Column(nullable = false)
    private int hp;

    @Column(nullable = false)
    private int level;

    /**
     * Пользователь-владелец ресурса. Живёт в базе как owner_user_id с
     * ON DELETE CASCADE: удаление учётной записи удаляет её персонажей.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private AppUser owner;

    /**
     * Оптимистичная блокировка: вместо прежних synchronized-методов сервиса
     * два одновременных запроса, меняющих одного персонажа, теперь разводит база.
     */
    @Version
    @Column(nullable = false)
    private long version;

    /**
     * Надетые предметы. Владелец связи — GameItem.wearer, поэтому в ответах и
     * правилах фигурируют они же, но слот и «свободен ли» хранятся там.
     */
    @OneToMany(mappedBy = "wearer", fetch = FetchType.LAZY)
    private List<GameItem> items = new ArrayList<>();

    protected Character() {
        // для JPA
    }

    public Character(String name, CharacterKind kind, AppUser owner) {
        if (owner == null) {
            throw new IllegalArgumentException("У персонажа должен быть владелец");
        }
        this.id = UUID.randomUUID();
        this.name = name;
        this.kind = kind;
        this.hp = kind.getMaxHp();
        this.level = 1;
        this.owner = owner;
    }

    public UUID getId() {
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

    public int getLevel() {
        return level;
    }

    public AppUser getOwner() {
        return owner;
    }

    public List<GameItem> getItems() {
        return items;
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

    public void setLevel(int level) {
        this.level = level;
    }

    public Optional<GameItem> equippedIn(Slot slot) {
        return items.stream().filter(item -> item.getEquippedSlot() == slot).findFirst();
    }

    public void heal(int amount) {
        hp = Math.min(getMaxHp(), hp + amount);
    }

    public void takeDamage(int amount) {
        hp = Math.max(0, hp - amount);
    }
}
