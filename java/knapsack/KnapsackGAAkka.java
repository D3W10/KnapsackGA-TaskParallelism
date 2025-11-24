package knapsack;

import akka.actor.AbstractActor;
import akka.actor.ActorRef;
import akka.actor.ActorSystem;
import akka.actor.Props;
import akka.routing.RoundRobinPool;
import akka.pattern.Patterns;
import java.util.concurrent.CompletionStage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class KnapsackGAAkka {
    private static final int N_GENERATIONS = 500;
    private static final int POP_SIZE = 100000;
    private static final double PROB_MUTATION = 0.5;
    private static final int TOURNAMENT_SIZE = 3;

    private final Random r = new Random();
    private List<Individual> population = new ArrayList<>(POP_SIZE);
    private final int[] values = new int[Individual.GENE_SIZE];
    private final int[] weights = new int[Individual.GENE_SIZE];

    public KnapsackGAAkka() {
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
        ActorSystem system = ActorSystem.create("KnapsackSystem");
        ActorRef workerRouter = system.actorOf(
            new RoundRobinPool(numWorkers).props(Props.create(Worker.class, () -> new Worker(values, weights))),
            "workerRouter"
        );

        try {
            for (int generation = 0; generation < N_GENERATIONS; generation++) {
                // Step 1 - Calculate Fitness
                int chunkSize = (population.size() + numWorkers - 1) / numWorkers;
                List<CompletionStage<Object>> futures = new ArrayList<>();

                for (int i = 0; i < population.size(); i += chunkSize) {
                    int end = Math.min(i + chunkSize, population.size());
                    List<Individual> chunk = new ArrayList<>(end - i);
                    for (int j = i; j < end; j++) {
                        chunk.add(new Individual(population.get(j)));
                    }
                    
                    futures.add(Patterns.ask(workerRouter, new FitnessTask(chunk), java.time.Duration.ofSeconds(10)));
                }

                List<Individual> newPop = new ArrayList<>(POP_SIZE);
                for (CompletionStage<Object> stage : futures) {
                    FitnessResult result = (FitnessResult) stage.toCompletableFuture().join();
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

                int pairChunkSize = (parents.size() + numWorkers - 1) / numWorkers;
                futures.clear();

                for (int i = 0; i < parents.size(); i += pairChunkSize) {
                    int end = Math.min(i + pairChunkSize, parents.size());
                    List<Pair<Individual, Individual>> chunk = new ArrayList<>(end - i);
                    for (Pair<Individual, Individual> pair : parents.subList(i, end)) {
                        chunk.add(new Pair<>(new Individual(pair.key), new Individual(pair.value)));
                    }
                    
                    futures.add(Patterns.ask(workerRouter, new ReproductionTask(chunk), java.time.Duration.ofSeconds(10)));
                }

                for (CompletionStage<Object> stage : futures) {
                    ReproductionResult result = (ReproductionResult) stage.toCompletableFuture().join();
                    nextGen.addAll(result.children);
                }
                
                population = nextGen;
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            system.terminate();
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

    private static class FitnessTask {
        final List<Individual> individuals;

        FitnessTask(List<Individual> individuals) {
            this.individuals = individuals;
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

        ReproductionTask(List<Pair<Individual, Individual>> parents) {
            this.parents = parents;
        }
    }

    private static class ReproductionResult {
        final List<Individual> children;

        ReproductionResult(List<Individual> children) {
            this.children = children;
        }
    }

    static class Worker extends AbstractActor {
        private final Random r = new Random();
        private final int[] values;
        private final int[] weights;

        public Worker(int[] values, int[] weights) {
            this.values = values;
            this.weights = weights;
        }

        @Override
        public Receive createReceive() {
            return receiveBuilder()
                .match(FitnessTask.class, task -> {
                    List<Individual> processed = task.individuals;
                    for (Individual ind : processed)
                        ind.measureFitness(values, weights);

                    getSender().tell(new FitnessResult(processed), getSelf());
                })
                .match(ReproductionTask.class, task -> {
                    List<Individual> children = new ArrayList<>(task.parents.size());
                    for (Pair<Individual, Individual> pair : task.parents) {
                        Individual child = pair.key.crossoverWith(pair.value, r);
                        if (r.nextDouble() < PROB_MUTATION)
                            child.mutate(r);

                        children.add(child);
                    }
                    getSender().tell(new ReproductionResult(children), getSelf());
                })
                .build();
        }
    }
}
