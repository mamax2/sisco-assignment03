package sisco.ass03.actors;

import static sisco.ass03.actors.TournamentProtocol.*;

import java.util.ArrayList;
import java.util.List;

import org.apache.pekko.actor.AbstractActor;
import org.apache.pekko.actor.ActorRef;
import org.apache.pekko.actor.Props;

/**
 * Organizzatore del torneo
 * creo i giocatori e a ogni turno una partita per ogni coppia (pari vs dispari).
 * Le partite di un turno girano in parallelo; il turno dopo parte solo quando sono
 * arrivati TUTTI i risultati (stile barrier del secondo assignment ma fatta contando i messaggi).
 */
public class TournamentActor extends AbstractActor {

    private final int nPlayers;

    private int round;              // turno in corso
    private ActorRef[] winners;     // vincitori del turno, nella posizione della loro partita
    private int resultsReceived;    // quanti risultati del turno sono arrivati

    public TournamentActor(int nPlayers) {
        this.nPlayers = nPlayers;
    }

    @Override
    public Receive createReceive() {
        return receiveBuilder()
                .match(StartTournament.class, this::onStart)
                .match(GameResult.class, this::onGameResult)
                .build();
    }

    private void onStart(StartTournament msg) {
        List<ActorRef> players = new ArrayList<>();
        for (int i = 1; i <= nPlayers; i++) {
            players.add(getContext().actorOf(Props.create(PlayerActor.class), "player-" + i));
        }
        startRound(players);
    }

    // coppie dispari vs pari, creo tutte le partite del turno, che partono subito in parallelo
    private void startRound(List<ActorRef> players) {
        round++;
        int nGames = players.size() / 2;
        winners = new ActorRef[nGames];
        resultsReceived = 0;

        System.out.println("\nTURNO " + round + " (" + nGames + (nGames == 1 ? " partita" : " partite") + ")");
        for (int i = 0; i < nGames; i++) {
            ActorRef p1 = players.get(2 * i);
            ActorRef p2 = players.get(2 * i + 1);
            getContext().actorOf(Props.create(GameActor.class, p1, p2, i + 1), "round" + round + "-game" + (i + 1));
        }
    }

    private void onGameResult(GameResult r) {
        winners[r.gameIndex() - 1] = r.winner();   // i risultati arrivano in ordine casuale
        resultsReceived++;

        String line = "turno " + round + ", partita " + r.gameIndex() + ": "
                + r.winner().path().name() + " batte " + r.loser().path().name();
        if (r.ties() > 0) {
            line += " (dopo " + r.ties() + (r.ties() == 1 ? " pareggio)" : " pareggi)");
        }
        System.out.println("- " + line);

        if (resultsReceived < winners.length) {
            return;   // mancano ancora dei risultati
        }

        // turno finito
        if (winners.length == 1) {
            System.out.println("\nVINCITORE DEL TORNEO: " + winners[0].path().name() + "\n");
            getContext().getSystem().terminate();   
        } else {
            startRound(List.of(winners));
        }
    }
}
