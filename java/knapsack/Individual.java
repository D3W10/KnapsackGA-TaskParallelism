package knapsack;

import java.util.Random;

public class Individual {
    public static final int GENE_SIZE = 1000;
    public static int[] VALUES = new int[GENE_SIZE];
    public static int[] WEIGHTS = new int[GENE_SIZE];
    public static int WEIGHT_LIMIT = 300;

    static {
        Random r = new Random(1L);
        for (int i = 0; i < GENE_SIZE; i++) {
            VALUES[i] = r.nextInt(100);
            WEIGHTS[i] = r.nextInt(100);
        }
    }

    public boolean[] selectedItems = new boolean[GENE_SIZE];
    public int fitness;

    public static Individual createRandom(Random r) {
        Individual ind = new Individual();
        for (int i = 0; i < GENE_SIZE; i++) {
            ind.selectedItems[i] = r.nextBoolean();
        }
        return ind;
    }

    public void measureFitness() {
        int totalWeight = 0;
        int totalValue = 0;
        for (int i = 0; i < GENE_SIZE; i++) {
            if (selectedItems[i]) {
                totalValue += VALUES[i];
                totalWeight += WEIGHTS[i];
            }
        }
        if (totalWeight > WEIGHT_LIMIT) {
            this.fitness = -(totalWeight - WEIGHT_LIMIT);
        } else {
            this.fitness = totalValue;
        }
    }

    public Individual crossoverWith(Individual mate, Random r) {
        Individual child = new Individual();
        int crossoverPoint = r.nextInt(GENE_SIZE);
        for (int i = 0; i < GENE_SIZE; i++) {
            if (i < crossoverPoint) {
                child.selectedItems[i] = this.selectedItems[i];
            } else {
                child.selectedItems[i] = mate.selectedItems[i];
            }
        }
        return child;
    }

    public void mutate(Random r) {
        int mutationPoint = r.nextInt(GENE_SIZE);
        this.selectedItems[mutationPoint] = !this.selectedItems[mutationPoint];
    }
}
