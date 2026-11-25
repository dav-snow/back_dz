public class Archer extends Unit {
    public Archer (String name) {
        super(name, 3, 3);
    }

    @Override
    public Unit chooseTarg(Squad enemy) {
        return enemy.getRandom();
    }

    @Override
    public void useAbil(Squad allies, Squad enemy) {
        System.out.println(getName() + " use Rain");
        enemy.takeDmgAll(calcDmg(1));
    }
}
