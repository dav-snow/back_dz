import java.util.Random;

public class Main {
    public static void main(String[] args){
        Unit[] firstUnits = {new Knight("Art"), new Archer("Robin"), new Priest("Pluto")};
        Unit[] secondUnits = {new Orc("Bub"), new Knight("Pari"), new Sling("Golf")};

        Squad firstSQ = new Squad("Squad A", firstUnits);
        Squad secondSQ = new Squad("Squad B", secondUnits);

        Random random = new Random();

        int round = 1;
        int maxR = 3;

        while (firstSQ.isAlive() && secondSQ.isAlive() && round <= maxR) {
            firstSQ.setDmgBonus(0);
            secondSQ.setDmgBonus(0);

            System.out.println();
            System.out.println("Round " + round);

            boolean goes = random.nextBoolean();

            if (goes) {
                firstSQ.takeTurn(secondSQ, round);
                if (secondSQ.isAlive()) {
                    secondSQ.takeTurn(firstSQ, round);
                }
            } else {
                secondSQ.takeTurn(firstSQ, round);
                if (firstSQ.isAlive()) {
                    firstSQ.takeTurn(secondSQ, round);
                }
            }

            System.out.println();
            firstSQ.Status();
            secondSQ.Status();

            round++;
        }

        System.out.println();
        System.out.println("Fight ended");

        int flive = firstSQ.getAlive();
        int slive = secondSQ.getAlive();

        if (flive > slive) {
            System.out.println("Winner is - " + firstSQ.getName());
        } else if (flive < slive) {
            System.out.println("Winner is - " + secondSQ.getName());
        } else {
            System.out.println("No winner");
        }
    }
}