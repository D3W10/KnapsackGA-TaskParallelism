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
        ActorSystem system = new ActorSystem(numWorkers * 3);
        BlockingQueue<Individual> resultQueue = new ArrayBlockingQueue<>(POP_SIZE);
        List<ActorRef> crossoverActors = new ArrayList<>();

        for (int i = 0; i < numWorkers; i++) {
            ActorRef fitnessActor = system.actorOf(Behaviors.supervise(
                new FitnessActor(values.clone(), weights.clone(), resultQueue),
                SupervisionStrategy.RESTART
            ));

            ActorRef mutationActor = system.actorOf(Behaviors.supervise(
                new MutationActor(fitnessActor),
                SupervisionStrategy.RESTART
            ));

            ActorRef crossoverActor = system.actorOf(Behaviors.supervise(
                new CrossoverActor(mutationActor),
                SupervisionStrategy.RESTART
            ));
            
            crossoverActors.add(crossoverActor);
        }

        try {
            for (int generation = 0; generation < N_GENERATIONS; generation++) {
                // Step 1 - Calculate Fitness for initial population (only gen 0)
                for (Individual ind : population) {
                    ind.measureFitness(values, weights);
                }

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
                for (int i = 0; i < numChildrenNeeded; i++) {
                    Individual p1 = tournament(population, TOURNAMENT_SIZE, r);
                    Individual p2 = tournament(population, TOURNAMENT_SIZE, r);

                    crossoverActors.get(i % numWorkers).tell(new Pair<>(p1, p2));
                }

                for (int i = 0; i < numChildrenNeeded; i++) {
                    nextGen.add(resultQueue.take());
                }

                population = nextGen;
            }
        } catch (InterruptedException e) {
            e.printStackTrace();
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

    private static class CrossoverActor implements Actor {
        private final Random r = new Random();
        private final ActorRef nextStage;

        public CrossoverActor(ActorRef nextStage) {
            this.nextStage = nextStage;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void receive(Object message) {
            if (message instanceof Pair) {
                Pair<Individual, Individual> parents = (Pair<Individual, Individual>) message;
                Individual child = parents.key.crossoverWith(parents.value, r);
                nextStage.tell(child);
            }
        }
    }

    private static class MutationActor implements Actor {
        private final Random r = new Random();
        private final ActorRef nextStage;

        public MutationActor(ActorRef nextStage) {
            this.nextStage = nextStage;
        }

        @Override
        public void receive(Object message) {
            if (message instanceof Individual) {
                Individual ind = (Individual) message;
                if (r.nextDouble() < PROB_MUTATION) {
                    ind.mutate(r);
                }
                nextStage.tell(ind);
            }
        }
    }

    private static class FitnessActor implements Actor {
        private final int[] values;
        private final int[] weights;
        private final BlockingQueue<Individual> resultQueue;

        public FitnessActor(int[] values, int[] weights, BlockingQueue<Individual> resultQueue) {
            this.values = values;
            this.weights = weights;
            this.resultQueue = resultQueue;
        }

        @Override
        public void receive(Object message) {
            if (message instanceof Individual) {
                Individual ind = (Individual) message;
                ind.measureFitness(values, weights);
                try {
                    resultQueue.put(ind);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }
}