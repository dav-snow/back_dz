public class Orc extends Unit{
    public Orc(String name) {
        super(name, 6, 3);
    }

    @Override
    public void useAbil(Squad allies, Squad enemy) {
        System.out.println(getName() + " will use Brave");

        allies.setDmgBonus(calcDmg(1));
    }
}
