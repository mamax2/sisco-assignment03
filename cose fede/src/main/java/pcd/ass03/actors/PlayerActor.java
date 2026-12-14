package pcd.ass03.actors;

import org.apache.pekko.actor.typed.ActorRef;
import org.apache.pekko.actor.typed.Behavior;
import org.apache.pekko.actor.typed.javadsl.Behaviors;

import java.util.concurrent.ThreadLocalRandom;

public final class PlayerActor {

    // Comandi che il PlayerActor può ricevere
    public interface Command {}

    // Comando per iniziare una nuova partita
    public record NewGame() implements Command {}

    // Comando per indicare che è il turno del giocatore
    public record YourTurn(Board board, char symbol, ActorRef<GameActor.Move> replyTo)
            implements Command {}

    // Factory method per creare il comportamento iniziale del PlayerActor
    public static Behavior<Command> create() {
        return playing(false);
    }

    //creazione giovatore intelligente o meno
    private static Behavior<Command> playing(boolean smart) {
        return Behaviors.receive(Command.class)
                // Gestione dei messaggi ricevuti dal PlayerActor
                .onMessage(NewGame.class,
                        msg -> playing(ThreadLocalRandom.current().nextBoolean()))
                .onMessage(YourTurn.class, msg -> {
                    int cell = Strategy.choose(msg.board(), msg.symbol(), smart);
                    msg.replyTo().tell(new GameActor.Move(cell, smart));
                    return Behaviors.same();
                })
                .build();
    }
}
