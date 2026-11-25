import java.util.Random;

public class Squad {
    private String name;
    private Unit[] units;
    private Random random = new Random();

    public Unit getRandom() {
        int liveCount = getAlive();

        if (liveCount == 0) {
            return null;
        }

        Unit[] liveUnits = new Unit[liveCount];
        int index = 0;

        for (Unit unit : units) {
            if (unit.live()) {
                liveUnits[index] = unit;
                index++;
            }
        }

        int randomIndex = random.nextInt(liveUnits.length);

        return liveUnits[randomIndex];
    }

    public Squad(String name, Unit[] units) {
        this.name = name;
        this.units = units;
    }

    public String getName() {
        return name;
    }

    public int getAlive() {
        int count = 0;

        for (Unit unit : units) {
            if (unit.live()) {
                count++;
            }
        }

        return count;
    }

    public boolean isAlive() {
        return getAlive() > 0;
    }

    public Unit getFirst() {
        for (Unit unit : units) {
            if (unit.live()) {
                return unit;
            }
        }

        return null;
    }

    public void takeTurn(Squad enemy, int round) {
        System.out.println("Go " + name);

        for (Unit unit : units) {
            unit.takeTurn(this, enemy, round);
        }
    }

    public void Status() {
        System.out.println(name + ":");
        for (Unit unit : units) {
            System.out.println(unit.getName() + " : hp " + unit.getHp() + ", abil round - " + unit.getAbilRound());
        }
        System.out.println("How much: " + getAlive());
    }

    public void takeDmgAll(int amount) {
        for (Unit unit : units) {
            if (unit.live()) {
                System.out.println(unit.getName() + " take dmg = " + amount);
                unit.takeDmg(amount);
            }
        }
    }

    public void setDmgBonus(int amount) {
        for (Unit unit : units) {
            unit.setDmgBonus(amount);
        }
    }

    public void sethpBonus(int amount) {
        for (Unit unit : units) {
            unit.priestHial(amount);
        }
    }

}
