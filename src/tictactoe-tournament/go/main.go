// Torneo di tris con message passing sincrono: canali Go senza buffer.
// Uso: go run . [m], di default 2^3 giocatori
package main

import (
	"fmt"
	"math/rand"
	"os"
	"strconv"
)

// la griglia è un array: quando la mando su un canale viene copiata
type Board [9]byte

// richiesta di mossa: la griglia e il canale su cui rispondere
type Turn struct {
	board Board
	reply chan int
}

// ogni giocatore ha due canali, uno per sapere che inizia una partita e uno per le mosse
type Player struct {
	name    string
	newGame chan byte // il simbolo con cui gioca (X o O)
	turn    chan Turn
}

type Result struct {
	game          int
	winner, loser *Player
	ties          int
}

var lines = [8][3]int{{0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}}

// 'X' o 'O' se qualcuno ha fatto tris, altrimenti 0
func winner(b Board) byte {
	for _, l := range lines {
		if b[l[0]] != 0 && b[l[0]] == b[l[1]] && b[l[0]] == b[l[2]] {
			return b[l[0]]
		}
	}
	return 0
}

func full(b Board) bool {
	for _, c := range b {
		if c == 0 {
			return false
		}
	}
	return true
}

func other(mark byte) byte {
	if mark == 'X' {
		return 'O'
	}
	return 'X'
}

// minimax: +1 se alla fine vinco io, -1 se vince l'altro, 0 se è pari
func minimax(b Board, me, turn byte) int {
	if w := winner(b); w != 0 {
		if w == me {
			return 1
		}
		return -1
	}
	if full(b) {
		return 0
	}
	best := 2
	if turn == me {
		best = -2
	}
	for i := range b {
		if b[i] == 0 {
			b[i] = turn // b è una copia, posso provare la mossa direttamente
			score := minimax(b, me, other(turn))
			b[i] = 0
			if turn == me {
				best = max(best, score)
			} else {
				best = min(best, score)
			}
		}
	}
	return best
}

// smart: la mossa con il punteggio minimax più alto, random: una cella libera a caso
func chooseMove(b Board, me byte, smart bool) int {
	free := []int{}
	for i := range b {
		if b[i] == 0 {
			free = append(free, i)
		}
	}
	if !smart {
		return free[rand.Intn(len(free))]
	}
	bestCell, bestScore := -1, -2
	for _, i := range free {
		b[i] = me
		if score := minimax(b, me, other(me)); score > bestScore {
			bestCell, bestScore = i, score
		}
		b[i] = 0
	}
	return bestCell
}

// il giocatore risponde solo all'arbitro, una partita alla volta
func (p *Player) run() {
	var mark byte
	var smart bool
	for {
		select {
		case mark = <-p.newGame:
			smart = rand.Intn(2) == 0 // a inizio partita scelgo a caso la modalità
			mode := "random"
			if smart {
				mode = "smart"
			}
			fmt.Printf("[%s] nuova partita: gioco con %c in modalità %s\n", p.name, mark, mode)
		case t := <-p.turn:
			t.reply <- chooseMove(t.board, mark, smart)
		}
	}
}

// arbitro di una partita: ha l'unica griglia vera e se è pari fa rigiocare scambiando X e O
func game(index int, p1, p2 *Player, results chan<- Result) {
	reply := make(chan int)
	for ties := 0; ; ties++ {
		players := [2]*Player{p1, p2} // [0] gioca con X, [1] con O
		if ties%2 == 1 {
			players = [2]*Player{p2, p1}
		}
		players[0].newGame <- 'X'
		players[1].newGame <- 'O'

		var board Board
		for move := 0; !full(board); move++ {
			current := players[move%2]
			// rendez-vous: mando la richiesta e aspetto la risposta
			current.turn <- Turn{board, reply}
			board[<-reply] = "XO"[move%2]
			if winner(board) != 0 {
				results <- Result{index, current, players[(move+1)%2], ties}
				return
			}
		}
	}
}

func main() {
	m := 3
	if len(os.Args) > 1 {
		m, _ = strconv.Atoi(os.Args[1])
	}

	players := []*Player{}
	for i := 1; i <= 1<<m; i++ {
		p := &Player{fmt.Sprintf("player-%d", i), make(chan byte), make(chan Turn)}
		go p.run()
		players = append(players, p)
	}

	for round := 1; len(players) > 1; round++ {
		nGames := len(players) / 2
		fmt.Printf("\nTURNO %d (partite: %d)\n", round, nGames)
		results := make(chan Result)
		for i := 0; i < nGames; i++ {
			go game(i+1, players[2*i], players[2*i+1], results)
		}

		// il turno dopo parte solo quando sono arrivati tutti i risultati
		winners := make([]*Player, nGames)
		for i := 0; i < nGames; i++ {
			r := <-results // arrivano in ordine casuale
			winners[r.game-1] = r.winner
			fmt.Printf("- turno %d, partita %d: %s batte %s (pareggi: %d)\n", round, r.game, r.winner.name, r.loser.name, r.ties)
		}
		players = winners
	}
	fmt.Printf("\nVINCITORE DEL TORNEO: %s\n", players[0].name)
}
