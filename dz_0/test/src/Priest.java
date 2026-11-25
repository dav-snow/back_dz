public class Priest extends Unit {
    public Priest(String name) {
        super(name, 3, 1);
    }
    @Override
    public void useAbil(Squad allies, Squad enemy) {
        System.out.println(getName() + " will heal squad");

        allies.sethpBonus(3);
    }
}
