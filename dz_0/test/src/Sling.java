public class Sling extends Unit{
    public Sling(String name) {
        super(name, 5, 1);
    }

    @Override
    public Unit chooseTarg(Squad enemy) {
        return enemy.getRandom();
    }

    @Override
    public void useAbil(Squad allies, Squad enemy) {
        Unit target =chooseTarg(enemy);

        if (target == null) {
            return;
        }

        System.out.println(getName() + " use stun on - " + target.getName());

        target.takeDmg(1);
        target.stun();
    }
}
