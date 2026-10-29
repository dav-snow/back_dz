import java.util.Random;

public abstract class Unit {
    private String name;
    private int hp;
    private int dmg;
    private int abilRound;
    private boolean abilUsed = false;
    private boolean stuned = false;
    private int dmgBonus = 0;
    private int hpBonus = 0;

    public Unit(String name, int hp, int dmg) {
        this.name = name;
        this.hp = hp;
        this.dmg = dmg;
        this.abilRound = new Random().nextInt(3) + 1;
    }

    public String getName() {
        return name;
    }

    public int getHp() {
        return hp + hpBonus;
    }

    public boolean live() {
        return hp > 0;
    }

    public int getAbilRound() {
        return abilRound;
    }

    public void takeDmg (int amount) {
        hp -= amount;

        if (hp < 0) {
            hp = 0;
        }
    }

    public void attack(Unit target) {
        if (live() && target.live()) {
            int totDmg = calcDmg(dmg);

            System.out.println(name + " attack " + target.name + ": dmg = " + totDmg);

            target.takeDmg(totDmg);
        }
    }

    public void useAbil(Squad allies, Squad enemy) {
        Unit target = chooseTarg(enemy);

        if (target != null) {
            attack(target);
        }
    }

    public Unit chooseTarg(Squad enemy) {
        return enemy.getFirst();
    }

    public void takeTurn(Squad allies, Squad enemy, int round) {
        if (!live()) {
            return;
        }

        if (stuned) {
            System.out.println(name + " cant move");
            stuned = false;
            return;
        }

        if (round == abilRound && !abilUsed) {
            abilUsed = true;
            useAbil(allies, enemy);
        } else {
            Unit target = chooseTarg(enemy);

            if (target != null) {
                attack(target);
            }
        }
    }

    public void stun() {
        if (live()) {
            stuned = true;

            System.out.println(name + " is stunned");
        }
    }

    public void setDmgBonus(int amount) {
        dmgBonus = amount;
    }

    public int calcDmg(int baseDmg) {
        return  baseDmg + dmgBonus;
    }

    public void kHp(int amount) {
        if (live()) {
            hp+=amount;
        }
    }

    public int priestHial(int amount) {
        return hp + amount;
    }

}
