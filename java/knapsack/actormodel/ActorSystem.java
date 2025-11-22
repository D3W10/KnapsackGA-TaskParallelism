package knapsack.actormodel;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import knapsack.actormodel.Behaviors.SupervisedBehavior;

public class ActorSystem {
    private final ExecutorService executorService;

    public ActorSystem(int poolSize) {
        this.executorService = Executors.newFixedThreadPool(poolSize);
    }

    public ActorRef actorOf(Actor actor) {
        ActorRef ref = new ActorRef(actor);
        submitter(ref);
        return ref;
    }

    private void submitter(ActorRef ref) {
        executorService.submit(() -> {
            if (ref.getActor() instanceof SupervisedBehavior supervised) {
                try {
                    while (!Thread.currentThread().isInterrupted())
                        supervised.getWrapped().receive(ref.getMailbox().take());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (Exception e) {
                    System.out.println("Error! Strategy: " + supervised.getStrategy());
                    if (supervised.getStrategy() == SupervisionStrategy.RESTART)
                        submitter(ref);
                }
            } else {
                try {
                    while (!Thread.currentThread().isInterrupted())
                        ref.getActor().receive(ref.getMailbox().take());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        });
    }

    public void shutdown() {
        executorService.shutdownNow();
    }
}