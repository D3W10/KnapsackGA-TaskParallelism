package knapsack.actormodel;

public final class Behaviors {
    public static Actor supervise(Actor behavior, SupervisionStrategy strategy) {
        return new SupervisedBehavior(behavior, strategy);
    }

    public static class SupervisedBehavior implements Actor {
        private final Actor wrapped;
        private final SupervisionStrategy strategy;

        public SupervisedBehavior(Actor wrapped, SupervisionStrategy strategy) {
            this.wrapped = wrapped;
            this.strategy = strategy;
        }

        @Override
        public void receive(Object message) {
            wrapped.receive(message);
        }

        public Actor getWrapped() {
            return wrapped;
        }

        public SupervisionStrategy getStrategy() {
            return strategy;
        }
    }
}