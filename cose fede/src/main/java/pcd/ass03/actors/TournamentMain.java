package pcd.ass03.actors;

import org.apache.pekko.actor.typed.ActorSystem;


public class TournamentMain {

    public static void main(String[] args) {
        int m = args.length > 0 ? Integer.parseInt(args[0]) : 3;
        if (m < 1) throw new IllegalArgumentException("m deve essere almeno 1");

        var system = ActorSystem.create(TournamentActor.create(m), "torneo");
        system.getWhenTerminated().toCompletableFuture().join();
    }
}
