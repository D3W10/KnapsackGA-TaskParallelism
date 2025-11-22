package knapsack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;

import knapsack.actormodel.Actor;
import knapsack.actormodel.ActorRef;
import knapsack.actormodel.ActorSystem;
import knapsack.actormodel.Behaviors;
import knapsack.actormodel.SupervisionStrategy;

public class KnapsackGAActor {
    private static final int N_GENERATIONS = 500;
    private static final int POP_SIZE = 100000;
    private static final double PROB_MUTATION = 0.5;
    private static final int TOURNAMENT_SIZE = 3;

    private final Random r = new Random();
    private Individual[] population = new Individual[POP_SIZE];

    public KnapsackGAActor() {
        populateInitialPopulationRandomly();
    }

    private void populateInitialPopulationRandomly() {
        for (int i = 0; i < POP_SIZE; i++)
            population[i] = Individual.createRandom(r);
    }

    public void run(boolean verbose) {
        int numWorkers = Runtime.getRuntime().availableProcessors();
        ActorSystem system = new ActorSystem(numWorkers);
        List<ActorRef> workers = new ArrayList<>();

        for (int i = 0; i < numWorkers; i++) {
            workers.add(system.actorOf(Behaviors.supervise(new Worker(), SupervisionStrategy.RESTART)));
        }

        try {
            for (int generation = 0; generation < N_GENERATIONS; generation++) {
                // Step 1 - Calculate Fitness
                CountDownLatch fitnessLatch = new CountDownLatch(numWorkers);
                int chunkSize = POP_SIZE / numWorkers;
                
                for (int i = 0; i < numWorkers; i++) {
                    int start = i * chunkSize;
                    int end = (i == numWorkers - 1) ? POP_SIZE : (i + 1) * chunkSize;
                    workers.get(i).tell(new FitnessTask(start, end, population, fitnessLatch));
                }
                fitnessLatch.await();

                // Step 2 - Print the best individual so far
                Individual best = bestOfPopulation();
                if (!verbose && generation != 0) {
                    System.out.print("\033[1A");
                    System.out.print("\033[2K");
                }
                System.out.println("Progress " + generation + "/" + (N_GENERATIONS - 1) + "  |  " + best.fitness);

                // Step 3 & 4 - Find parents to mate (cross-over) and Mutate
                Individual[] newPopulation = new Individual[POP_SIZE];
                newPopulation[0] = best;

                CountDownLatch reproductionLatch = new CountDownLatch(numWorkers);

                int totalToProcess = POP_SIZE - 1;
                int reproductionChunkSize = totalToProcess / numWorkers;
                
                for (int i = 0; i < numWorkers; i++) {
                    int start = 1 + i * reproductionChunkSize;
                    int end = (i == numWorkers - 1) ? POP_SIZE : 1 + (i + 1) * reproductionChunkSize;
                    
                    if (start < POP_SIZE)
                        workers.get(i).tell(new ReproductionTask(start, end, population, newPopulation, reproductionLatch));
                    else
                        reproductionLatch.countDown();
                }
                reproductionLatch.await();

                population = newPopulation;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            system.shutdown();
        }
    }

    private Individual bestOfPopulation() {
        Individual best = population[0];
        for (Individual other : population) {
            if (other.fitness > best.fitness) {
                best = other;
            }
        }
        return best;
    }

    private static class FitnessTask {
        final int start;
        final int end;
        final Individual[] population;
        final CountDownLatch latch;

        FitnessTask(int start, int end, Individual[] population, CountDownLatch latch) {
            this.start = start;
            this.end = end;
            this.population = population;
            this.latch = latch;
        }
    }

    private static class ReproductionTask {
        final int start;
        final int end;
        final Individual[] oldPopulation;
        final Individual[] newPopulation;
        final CountDownLatch latch;

        ReproductionTask(int start, int end, Individual[] oldPopulation, Individual[] newPopulation, CountDownLatch latch) {
            this.start = start;
            this.end = end;
            this.oldPopulation = oldPopulation;
            this.newPopulation = newPopulation;
            this.latch = latch;
        }
    }

    private static class Worker implements Actor {
        private final Random r = new Random();

        @Override
        public void receive(Object message) {
            if (message instanceof FitnessTask) {
                FitnessTask task = (FitnessTask) message;

                for (int i = task.start; i < task.end; i++)
                    task.population[i].measureFitness();

                task.latch.countDown();
            } else if (message instanceof ReproductionTask) {
                ReproductionTask task = (ReproductionTask) message;
                for (int i = task.start; i < task.end; i++) {
                    Individual parent1 = tournament(task.oldPopulation, TOURNAMENT_SIZE, r);
                    Individual parent2 = tournament(task.oldPopulation, TOURNAMENT_SIZE, r);

                    Individual child = parent1.crossoverWith(parent2, r);
                    
                    if (r.nextDouble() < PROB_MUTATION)
                        child.mutate(r);

                    task.newPopulation[i] = child;
                }
                task.latch.countDown();
            }
        }

        private Individual tournament(Individual[] population, int tournamentSize, Random r) {
            Individual best = population[r.nextInt(POP_SIZE)];
            for (int i = 0; i < tournamentSize; i++) {
                Individual other = population[r.nextInt(POP_SIZE)];
                if (other.fitness > best.fitness) {
                    best = other;
                }
            }
            return best;
        }
    }
}