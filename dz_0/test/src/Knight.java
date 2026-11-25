public class Knight extends Unit {
    public Knight(String name) {
        super(name, 9, 2);
    }

    @Override
    public void useAbil(Squad allies, Squad enemy) {
        int oldph = getHp();

        kHp(3);

        System.out.println(getName() + " : use heal " + oldph + "->" + getHp());
    }
}
