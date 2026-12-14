package sisco.ass03.actors;

import org.apache.pekko.actor.ActorRef;
import org.apache.pekko.actor.ActorSystem;
import org.apache.pekko.actor.Props;

import sisco.ass03.actors.TournamentProtocol.StartTournament;

/**
 * Avvio del torneo. 
 * Uso: TournamentMain [m], di default 2^3 giocatori
 */
public class TournamentMain {

    public static void main(String[] args) {
        int m = 3;
        if (args.length > 0) {
            m = Integer.parseInt(args[0]);
        }
        int nPlayers = (int) Math.pow(2, m);

        ActorSystem system = ActorSystem.create("tournament-system");
        ActorRef tournament = system.actorOf(Props.create(TournamentActor.class, nPlayers), "tournament");
        tournament.tell(new StartTournament(), ActorRef.noSender());
        //il programma resta vivo finché il torneo non chiama terminate()
    }
}
