package knapsack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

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
    private List<Individual> population = new ArrayList<>(POP_SIZE);
    private final int[] values = new int[Individual.GENE_SIZE];
    private final int[] weights = new int[Individual.GENE_SIZE];

    public KnapsackGAActor() {
        Random dataRng = new Random(1L);
        for (int i = 0; i < Individual.GENE_SIZE; i++) {
            values[i] = dataRng.nextInt(100);
            weights[i] = dataRng.nextInt(100);
        }
        
        populateInitialPopulationRandomly();
    }

    private void populateInitialPopulationRandomly() {
        for (int i = 0; i < POP_SIZE; i++)
            population.add(Individual.createRandom(r));
    }

    public void run(boolean verbose) {
        int numWorkers = Runtime.getRuntime().availableProcessors();
        ActorSystem system = new ActorSystem(numWorkers);
        List<ActorRef> workers = new ArrayList<>();

        for (int i = 0; i < numWorkers; i++) {
            workers.add(system.actorOf(Behaviors.supervise(
                new Worker(values.clone(), weights.clone()), 
                SupervisionStrategy.RESTART
            )));
        }

        try {
            for (int generation = 0; generation < N_GENERATIONS; generation++) {
                // Step 1 - Calculate Fitness
                BlockingQueue<FitnessResult> fitnessQueue = new ArrayBlockingQueue<>(numWorkers);
                
                int chunkSize = (population.size() + numWorkers - 1) / numWorkers;
                int numChunks = 0;

                for (int i = 0; i < population.size(); i += chunkSize) {
                    int end = Math.min(i + chunkSize, population.size());
                    List<Individual> chunk = new ArrayList<>(end - i);
                    for (int j = i; j < end; j++) {
                        chunk.add(new Individual(population.get(j)));
                    }
                    
                    workers.get(numChunks % numWorkers).tell(new FitnessTask(chunk, fitnessQueue));
                    numChunks++;
                }

                List<Individual> newPop = new ArrayList<>(POP_SIZE);
                for (int i = 0; i < numChunks; i++) {
                    FitnessResult result = fitnessQueue.take();
                    newPop.addAll(result.individuals);
                }
                population = newPop;

                // Step 2 - Print the best individual so far
                Individual best = bestOfPopulation();
                if (!verbose && generation != 0) {
                    System.out.print("\033[1A");
                    System.out.print("\033[2K");
                }
                System.out.println("Progress " + generation + "/" + (N_GENERATIONS - 1) + "  |  " + best.fitness);

                // Step 3 & 4 - Find parents to mate (cross-over) and Mutate
                List<Individual> nextGen = new ArrayList<>(POP_SIZE);
                nextGen.add(best);

                int numChildrenNeeded = POP_SIZE - 1;
                List<Pair<Individual, Individual>> parents = new ArrayList<>(numChildrenNeeded);
                
                for (int i = 0; i < numChildrenNeeded; i++) {
                    Individual p1 = tournament(population, TOURNAMENT_SIZE, r);
                    Individual p2 = tournament(population, TOURNAMENT_SIZE, r);
                    parents.add(new Pair<>(p1, p2));
                }

                BlockingQueue<ReproductionResult> reproductionQueue = new ArrayBlockingQueue<>(numWorkers);
                int pairChunkSize = (parents.size() + numWorkers - 1) / numWorkers;
                int numPairChunks = 0;

                for (int i = 0; i < parents.size(); i += pairChunkSize) {
                    int end = Math.min(i + pairChunkSize, parents.size());
                    List<Pair<Individual, Individual>> chunk = new ArrayList<>(end - i);
                    for (Pair<Individual, Individual> pair : parents.subList(i, end)) {
                        chunk.add(new Pair<>(new Individual(pair.key), new Individual(pair.value)));
                    }
                    
                    workers.get(numPairChunks % numWorkers).tell(new ReproductionTask(chunk, reproductionQueue));
                    numPairChunks++;
                }

                for (int i = 0; i < numPairChunks; i++) {
                    ReproductionResult result = reproductionQueue.take();
                    nextGen.addAll(result.children);
                }
                
                population = nextGen;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            system.shutdown();
        }
    }

    private Individual bestOfPopulation() {
        Individual best = population.get(0);
        for (Individual other : population) {
            if (other.fitness > best.fitness) {
                best = other;
            }
        }
        return best;
    }

    private Individual tournament(List<Individual> population, int tournamentSize, Random r) {
        Individual best = population.get(r.nextInt(population.size()));
        for (int i = 0; i < tournamentSize; i++) {
            Individual other = population.get(r.nextInt(population.size()));
            if (other.fitness > best.fitness) {
                best = other;
            }
        }
        return best;
    }

    private static class Pair<K, V> {
        final K key;
        final V value;

        Pair(K key, V value) {
            this.key = key;
            this.value = value;
        }
    }

    private static class FitnessTask {
        final List<Individual> individuals;
        final BlockingQueue<FitnessResult> replyTo;

        FitnessTask(List<Individual> individuals, BlockingQueue<FitnessResult> replyTo) {
            this.individuals = individuals;
            this.replyTo = replyTo;
        }
    }

    private static class FitnessResult {
        final List<Individual> individuals;

        FitnessResult(List<Individual> individuals) {
            this.individuals = individuals;
        }
    }

    private static class ReproductionTask {
        final List<Pair<Individual, Individual>> parents;
        final BlockingQueue<ReproductionResult> replyTo;

        ReproductionTask(List<Pair<Individual, Individual>> parents, BlockingQueue<ReproductionResult> replyTo) {
            this.parents = parents;
            this.replyTo = replyTo;
        }
    }

    private static class ReproductionResult {
        final List<Individual> children;

        ReproductionResult(List<Individual> children) {
            this.children = children;
        }
    }

    private static class Worker implements Actor {
        private final Random r = new Random();
        private final int[] values;
        private final int[] weights;

        public Worker(int[] values, int[] weights) {
            this.values = values;
            this.weights = weights;
        }

        @Override
        public void receive(Object message) {
            if (message instanceof FitnessTask) {
                FitnessTask task = (FitnessTask) message;
                List<Individual> processed = task.individuals;
                
                for (Individual ind : processed) {
                    ind.measureFitness(values, weights);
                }
                
                try {
                    task.replyTo.put(new FitnessResult(processed));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            } else if (message instanceof ReproductionTask) {
                ReproductionTask task = (ReproductionTask) message;
                List<Individual> children = new ArrayList<>(task.parents.size());

                for (Pair<Individual, Individual> pair : task.parents) {
                    Individual child = pair.key.crossoverWith(pair.value, r);
                    if (r.nextDouble() < PROB_MUTATION) {
                        child.mutate(r);
                    }
                    children.add(child);
                }

                try {
                    task.replyTo.put(new ReproductionResult(children));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }
}