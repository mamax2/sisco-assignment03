package pcd.ass03.actors;

import org.apache.pekko.actor.typed.ActorRef;
import org.apache.pekko.actor.typed.Behavior;
import org.apache.pekko.actor.typed.javadsl.AbstractBehavior;
import org.apache.pekko.actor.typed.javadsl.ActorContext;
import org.apache.pekko.actor.typed.javadsl.Behaviors;
import org.apache.pekko.actor.typed.javadsl.Receive;

// Arbitro di una singola partita

//riceve messaggi di tipo Move (mosse dei giocatori)
public final class GameActor extends AbstractBehavior<GameActor.Move> {

    // Messaggio che rappresenta la mossa di un giocatore
    public record Move(int cell, boolean smart) {}

    // Rappresenta un giocatore (contendente) con il suo nome e il riferimento all'attore del giocatore
    public record Contender(String name, ActorRef<PlayerActor.Command> ref) {}

    private final int match;
    private final Contender x;
    private final Contender o;
    private final ActorRef<TournamentActor.Command> tournament;

    private Board board;
    private char turn;
    private boolean xSmart;
    private boolean oSmart;
    private int replays = 0;

    // Factory method per creare un'istanza di GameActor
    public static Behavior<Move> create(int match, Contender x, Contender o,
                                        ActorRef<TournamentActor.Command> tournament) {
        return Behaviors.setup(ctx -> new GameActor(ctx, match, x, o, tournament));
    }

    // Costruttore privato per inizializzare l'attore del gioco
    private GameActor(ActorContext<Move> context, int match, Contender x, Contender o,
                      ActorRef<TournamentActor.Command> tournament) {
        super(context);
        this.match = match;
        this.x = x;
        this.o = o;
        this.tournament = tournament;
        startGame();
    }

    // Definisce come l'attore gestisce i messaggi di tipo Move
    @Override
    public Receive<Move> createReceive() {
        return newReceiveBuilder().onMessage(Move.class, this::onMove).build();
    }

    // Inizia una nuova partita
    private void startGame() {
        board = Board.empty();
        turn = 'X';
        x.ref().tell(new PlayerActor.NewGame());
        o.ref().tell(new PlayerActor.NewGame());
        askMove();
    }

    private void askMove() {
        Contender current = turn == 'X' ? x : o;
        current.ref().tell(new PlayerActor.YourTurn(board, turn, getContext().getSelf()));
    }

    // Gestisce la mossa ricevuta da un giocatore
    private Behavior<Move> onMove(Move move) {
        if (turn == 'X') xSmart = move.smart();
        else oSmart = move.smart();
        board = board.play(move.cell(), turn); //applica la mossa al tabellone

        char winner = board.winner();
        if (winner != ' ') { //se c'è un vincitore
            Contender won = winner == 'X' ? x : o;
            String summary = describe(x, xSmart) + " vs " + describe(o, oSmart)
                    + " -> vince " + won.name() + " (ripetizioni: " + replays + ")";
            tournament.tell(new TournamentActor.GameOver(match, won, summary));
            return Behaviors.stopped();
        }
        if (board.isFull()) { //pareggio
            replays++;
            startGame();
        } else {
            turn = turn == 'X' ? 'O' : 'X';
            askMove();
        }
        return this;
    }

    // Descrive il giocatore e se è intelligente o casuale
    private static String describe(Contender c, boolean smart) {
        return c.name() + (smart ? " [smart]" : " [random]");
    }
}
