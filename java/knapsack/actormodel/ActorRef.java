package knapsack.actormodel;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class ActorRef {
    private final BlockingQueue<Object> mailbox = new LinkedBlockingQueue<>();
    private final Actor actor;

    public ActorRef(Actor actor) {
        this.actor = actor;
    }

    public void tell(Object message) {
        try {
            mailbox.put(message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    BlockingQueue<Object> getMailbox() {
        return mailbox;
    }

    public Actor getActor() {
        return actor;
    }
}