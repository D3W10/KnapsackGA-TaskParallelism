package knapsack;

import java.util.Random;

public class KnapsackGA {
    private static final int N_GENERATIONS = 500;
    private static final int POP_SIZE = 100000;
    private static final double PROB_MUTATION = 0.5;
    private static final int TOURNAMENT_SIZE = 3;

    private final Random r = new Random();
    private Individual[] population = new Individual[POP_SIZE];
    private final int[] values = new int[Individual.GENE_SIZE];
    private final int[] weights = new int[Individual.GENE_SIZE];

    public KnapsackGA() {
        Random dataRng = new Random(1L);
        for (int i = 0; i < Individual.GENE_SIZE; i++) {
            values[i] = dataRng.nextInt(100);
            weights[i] = dataRng.nextInt(100);
        }
        
        populateInitialPopulationRandomly();
    }

    private void populateInitialPopulationRandomly() {
        for (int i = 0; i < POP_SIZE; i++)
            population[i] = Individual.createRandom(r);
    }

    public void run(boolean verbose) {
        for (int generation = 0; generation < N_GENERATIONS; generation++) {
            // Step 1 - Calculate Fitness
            for (int i = 0; i < POP_SIZE; i++) {
                population[i].measureFitness(values, weights);
            }

            // Step 2 - Print the best individual so far
            Individual best = bestOfPopulation();
            if (!verbose && generation != 0) {
                System.out.print("\033[1A");
                System.out.print("\033[2K");
            }
            System.out.println("Progress " + generation + "/" + (N_GENERATIONS - 1) + "  |  " + best.fitness);

            // Step 3 - Find parents to mate (cross-over)
            Individual[] newPopulation = new Individual[POP_SIZE];
            newPopulation[0] = best;

            for (int i = 1; i < POP_SIZE; i++) {
                Individual parent1 = tournament(TOURNAMENT_SIZE, r);
                Individual parent2 = tournament(TOURNAMENT_SIZE, r);

                newPopulation[i] = parent1.crossoverWith(parent2, r);
            }

            // Step 4 - Mutate
            for (int i = 1; i < POP_SIZE; i++) {
                if (r.nextDouble() < PROB_MUTATION) {
                    newPopulation[i].mutate(r);
                }
            }
            population = newPopulation;
        }
    }

    private Individual tournament(int tournamentSize, Random r) {
        /*
         * In each tournament, we select tournamentSize individuals at random, and we
         * keep the best of those.
         */
        Individual best = population[r.nextInt(POP_SIZE)];
        for (int i = 0; i < tournamentSize; i++) {
            Individual other = population[r.nextInt(POP_SIZE)];
            if (other.fitness > best.fitness) {
                best = other;
            }
        }
        return best;
    }

    private Individual bestOfPopulation() {
        /*
         * Returns the best individual of the population.
         */
        Individual best = population[0];
        for (Individual other : population) {
            if (other.fitness > best.fitness) {
                best = other;
            }
        }
        return best;
    }
}