package pcd.ass03.actors;

import org.apache.pekko.actor.typed.Behavior;
import org.apache.pekko.actor.typed.javadsl.AbstractBehavior;
import org.apache.pekko.actor.typed.javadsl.ActorContext;
import org.apache.pekko.actor.typed.javadsl.Behaviors;
import org.apache.pekko.actor.typed.javadsl.Receive;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class TournamentActor extends AbstractBehavior<TournamentActor.Command> {

    //tipo di messaggio che il TournamentActor può ricevere
    public interface Command {}

    //messaggio inviato dai GameActor al TournamentActor quando una partita è terminata
    public record GameOver(int match, GameActor.Contender winner, String summary)
            implements Command {}

    private int round = 0;
    private int pending;
    private GameActor.Contender[] winners;
    private String[] summaries;

    //factory method per creare un TournamentActor
    public static Behavior<Command> create(int m) {
        return Behaviors.setup(ctx -> new TournamentActor(ctx, m));
    }

    //inizializza il torneo creando i giocatori e avviando il primo turno
    private TournamentActor(ActorContext<Command> context, int m) {
        super(context);
        List<GameActor.Contender> players = new ArrayList<>();
        for (int i = 1; i <= (1 << m); i++) {
            players.add(new GameActor.Contender(
                    "P" + i, context.spawn(PlayerActor.create(), "player-" + i)));
        }
        startRound(players);
    }

    //riceve i messaggi inviati dai GameActor e li gestisce
    @Override
    public Receive<Command> createReceive() {
        return newReceiveBuilder().onMessage(GameOver.class, this::onGameOver).build();
    }

    private void startRound(List<GameActor.Contender> players) {
        round++;
        pending = players.size() / 2;
        winners = new GameActor.Contender[pending];
        summaries = new String[pending];
        for (int i = 0; i < pending; i++) {
            getContext().spawn(
                    GameActor.create(i, players.get(2 * i), players.get(2 * i + 1),
                            getContext().getSelf()),
                    "game-" + round + "-" + i);
        }
    }

    //gestisce il messaggio GameOver inviato dai GameActor
    //aggiorna lo stato del torneo e avvia il prossimo turno se necessario
    private Behavior<Command> onGameOver(GameOver msg) {
        winners[msg.match()] = msg.winner();
        summaries[msg.match()] = msg.summary();
        if (--pending > 0) return this;

        System.out.println("--- Turno " + round + " ---");
        Arrays.stream(summaries).forEach(System.out::println);

        if (winners.length == 1) {
            System.out.println("Vincitore del torneo: " + winners[0].name());
            return Behaviors.stopped();
        }
        startRound(List.of(winners));
        return this;
    }
}
