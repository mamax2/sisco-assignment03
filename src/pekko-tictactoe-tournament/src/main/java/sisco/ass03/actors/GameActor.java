package sisco.ass03.actors;

import static sisco.ass03.actors.TournamentProtocol.*;

import org.apache.pekko.actor.AbstractActor;
import org.apache.pekko.actor.ActorRef;

import sisco.ass03.actors.TournamentProtocol.GameResult;
import sisco.ass03.actors.TournamentProtocol.Move;
import sisco.ass03.actors.TournamentProtocol.NewGame;
import sisco.ass03.actors.TournamentProtocol.YourTurn;

/**
 * Arbitro di una partita, ne viene creato uno per ogni partita.
 * l'unico che ha la vera griglia, gli altri hanno la copia che gli viene mandata
 * Se la partita finisce pari la fa ripetere, scambiando chi gioca con X.
 */
public class GameActor extends AbstractActor {

    private final ActorRef player1, player2;
    private final int gameIndex;   // posizione della partita nel turno (1, 2, ...)

    private ActorRef playerX, playerO;
    private char[] board;
    private char turn;    // 'X' o 'O', chi deve muovere
    private int ties;     // quante volte è finita pari

    public GameActor(ActorRef player1, ActorRef player2, int gameIndex) {
        this.player1 = player1;
        this.player2 = player2;
        this.gameIndex = gameIndex;
    }

    // preStart viene chiamato appena l'attore è creato poi faccio partire la partita
    @Override
    public void preStart() {
        startGame();
    }

    @Override
    public Receive createReceive() {
        return receiveBuilder()
                .match(Move.class, this::onMove)
                .build();
    }

    private void startGame() {
        // a ogni pareggio scambio i simboli, così X (che muove per primo) non è sempre lo stesso
        if (ties % 2 == 0) {
            playerX = player1;
            playerO = player2;
        } else {
            playerX = player2;
            playerO = player1;
        }
        board = TicTacToe.newBoard();
        turn = 'X';

        playerX.tell(new NewGame('X'), getSelf());
        playerO.tell(new NewGame('O'), getSelf());
        // posso chiedere subito la mossa: i messaggi tra me e lo stesso giocatore arrivano
        // nell'ordine in cui li mando, quindi riceve NewGame prima di YourTurn
        askMove();
    }

    private void askMove() {
        currentPlayer().tell(new YourTurn(board.clone()), getSelf());   //mando una copia
    }

    private void onMove(Move msg) {
        board[msg.cell()] = turn;

        if (TicTacToe.winner(board) != TicTacToe.EMPTY) {
            endGame();
        } else if (TicTacToe.isFull(board)) {
            ties++;
            log("pareggio, si rigioca");
            startGame();
        } else {
            turn = TicTacToe.other(turn);
            askMove();
        }
    }

    // ha vinto chi ha appena mosso: lo comunico al torneo e mi fermo
    private void endGame() {
        ActorRef winner = currentPlayer();
        ActorRef loser = (winner == playerX) ? playerO : playerX;
        log("vince " + winner.path().name() + "\n" + TicTacToe.toText(board));
        getContext().getParent().tell(new GameResult(gameIndex, winner, loser, ties), getSelf());
        getContext().stop(getSelf());
    }

    private ActorRef currentPlayer() {
        return turn == 'X' ? playerX : playerO;
    }

    private void log(String msg) {
        System.out.println("[" + getSelf().path().name() + " | " + Thread.currentThread().getName().replace("tournament-system-pekko.actor.default-", "") + "] " + msg);
    }
}
