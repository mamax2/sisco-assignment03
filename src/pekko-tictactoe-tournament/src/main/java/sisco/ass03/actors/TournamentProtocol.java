package sisco.ass03.actors;

import org.apache.pekko.actor.ActorRef;

/**
 * I messaggi del torneo.
 *   main -> Tournament: StartTournament
 *   Game -> Player: NewGame, YourTurn
 *   Player -> Game: Move
 *   Game -> Tournament : GameResult
 */
public interface TournamentProtocol {

    // fa partire il torneo
    record StartTournament() {}

    // inizia una partita (anche una ripetuta dopo un pareggio)
    record NewGame(char mark) {}

    // board è una COPIA della griglia, il giocatore non tocca quella dell'arbitro
    record YourTurn(char[] board) {}

    // la cella scelta dal giocatore (0-8)
    record Move(int cell) {}

    // com'è finita una partita
    record GameResult(int gameIndex, ActorRef winner, ActorRef loser, int ties) {}
}
