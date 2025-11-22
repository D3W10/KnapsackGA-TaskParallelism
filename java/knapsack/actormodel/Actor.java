package knapsack.actormodel;

@FunctionalInterface
public interface Actor {
    void receive(Object message);
}