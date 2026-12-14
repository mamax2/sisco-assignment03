package sisco.ass03.actors;

import static sisco.ass03.actors.TournamentProtocol.*;

import java.util.Random;

import org.apache.pekko.actor.AbstractActor;

/**
 * Giocatore bot. Non prende mai iniziativa: risponde solo ai messaggi dell'arbitro.
 * Gioca una partita alla volta, quindi gli basta ricordare simbolo e modalità di quella in corso.
 */
public class PlayerActor extends AbstractActor {

    private final Random rnd = new Random();
    private char mark;       // X o O nella partita in corso
    private boolean smart;   // modalità scelta per la partita in corso

    @Override
    public Receive createReceive() {
        return receiveBuilder()
                .match(NewGame.class, this::onNewGame)
                .match(YourTurn.class, this::onYourTurn)
                .build();
    }

    // a inizio partita scelgo a caso la modalità
    private void onNewGame(NewGame msg) {
        mark = msg.mark();
        smart = rnd.nextBoolean();
        log("nuova partita: gioco con " + mark + " in modalità " + (smart ? "smart" : "random"));
    }

    // scelgo la cella e rispondo a chi me l'ha chiesta (l'arbitro)
    private void onYourTurn(YourTurn msg) {
        int cell;
        if (smart) {
            cell = TicTacToe.smartMove(msg.board(), mark);
        } else {
            cell = TicTacToe.randomMove(msg.board(), rnd);
        }
        getSender().tell(new Move(cell), getSelf());
    }

    private void log(String msg) {
        System.out.println("[" + getSelf().path().name() + " | " + Thread.currentThread().getName().replace("tournament-system-pekko.actor.default-", "") + "] " + msg);
    }
}
