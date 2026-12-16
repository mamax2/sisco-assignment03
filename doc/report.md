# Assignment #03 - Inventario PDF asincrono e torneo di tris

Concurrent Systems, a.a. 2026-2027, ISI LM, UNIBO Cesena

**Autori:** Federica Guiducci, Sohail Mama

---

## 1. Organizzazione del progetto

Dentro `src/` c'è una cartella per ogni problema della consegna: `pdf-inventory` per i punti 1 e 2, `tictactoe-tournament` per il punto 3. Dentro, ogni versione richiesta è un progetto a sé, con le sue dipendenze. Come chiede la traccia, le versioni non condividono codice: anche le classi più semplici (per esempio `PdfEntry`) sono ripetute, così ognuna segue solo la disciplina del suo approccio.

| Cartella                          | Punto | Approccio                                       | Main                                    |
| --------------------------------- | ----- | ----------------------------------------------- | --------------------------------------- |
| `src/pdf-inventory/eventloop`     | 1     | programmazione asincrona, event-loop (Vert.x 5) | `sisco.ass03.eventloop.Main`            |
| `src/pdf-inventory/vthreads`      | 1     | Virtual Threads (Java 21)                       | `sisco.ass03.vthreads.Main`             |
| `src/pdf-inventory/rx`            | 2     | programmazione reattiva (RxJava 3) + GUI Swing  | `sisco.ass03.rx.GuiMain`, `ConsoleMain` |
| `src/tictactoe-tournament/pekko`  | 3     | attori (Apache Pekko 2)                         | `sisco.ass03.actors.TournamentMain`     |
| `src/tictactoe-tournament/go`     | 3     | message passing sincrono (Go)                   | `main.go`                               |

I progetti Java si compilano tutti insieme dal `pom.xml` nella cartella principale (`mvn package`), e ognuno produce un jar eseguibile in `target/`. Il torneo in Go si lancia con `go run . [m]` dalla sua cartella.

Per provare gli scanner senza cercare una cartella adatta, in `src/pdf-inventory/pdfsample` c'è una cartella di prova, unica per i tre progetti, con 5 PDF distribuiti in sottocartelle su più livelli (30 pagine in totale), più un PDF corrotto e un file di testo che devono essere saltati. Tutti i main la usano di default, sia lanciandoli dalla cartella del progetto sia dalla cartella principale. In `src/pdf-inventory/pdfdaspostarenellasim` ci sono invece alcuni PDF da copiare in `pdfsample` mentre la GUI è attiva, per vedere gli aggiornamenti del punto 2.

---

## 2. Analisi del problema

### 2.1 Inventario PDF

Il calcolo dell'inventario è fatto di due tipi di lavoro molto diversi:

- **visita delle cartelle**: è I/O sul file system, con una struttura ad albero di cui non si conosce in anticipo la forma né la dimensione;
- **lettura dei PDF**: PDFBox apre il file e ne analizza la struttura per contare le pagine. È un'operazione **bloccante**, in parte I/O e in parte CPU, e su file grandi può durare parecchio.

Ogni PDF si può leggere per conto suo, quindi anche qui c'è una **decomposizione sui dati**: un'attività per file, che produce un pezzo del risultato (_result parallelism_). La visita ha invece una struttura ricorsiva: il risultato di una cartella è l'unione dei risultati dei suoi elementi, e la cartella è finita solo quando sono finiti tutti. È lo schema _fork/join_ applicato a ogni livello dell'albero.

Gli aspetti che contano dal punto di vista della concorrenza sono:

- **non bloccare chi chiama**: il metodo è asincrono, quindi deve tornare subito e consegnare il risultato dopo. Nella versione event-loop in più nessuna operazione deve bloccare l'event-loop;
- **limitare le risorse**: le attività possono essere migliaia, ma aprire migliaia di PDF insieme vorrebbe dire memoria e file aperti senza limite, e il disco non va più veloce. Serve un tetto alle letture contemporanee;
- **errori locali**: un PDF corrotto o protetto, o una cartella senza permessi, non deve far fallire tutto l'inventario. Lo saltiamo e andiamo avanti con il resto;
- **link simbolici**: un link a una cartella più in alto creerebbe un ciclo nella visita. In tutte le versioni non seguiamo i link.

Nel punto 2 si aggiungono tre cose: il risultato non arriva tutto alla fine ma un pezzo alla volta, l'inventario deve seguire le modifiche della cartella anche dopo la prima visita, e il processo si deve poter fermare. Fermarlo vuol dire smettere di visitare cartelle, ma anche interrompere le letture già partite.

### 2.2 Torneo di tris

- Le partite di uno stesso turno sono **indipendenti** tra loro e possono girare in parallelo.
- Tra un turno e l'altro c'è una **dipendenza**: le coppie del turno `r+1` si conoscono solo quando sono finite _tutte_ le partite del turno `r`. È lo stesso vincolo di una barriera.
- Dentro una partita invece il gioco è strettamente sequenziale: i due giocatori muovono a turno e ogni mossa dipende dalla griglia aggiornata dalla mossa prima.
- Lo stato di una partita (la griglia) va tenuto in un solo posto. Se i giocatori la modificassero direttamente avremmo stato condiviso tra più flussi di controllo. Nelle nostre versioni la griglia la tiene solo l'**arbitro** della partita, e ai giocatori ne arriva una copia.
- Un pareggio fa rigiocare la partita. In teoria si potrebbe andare avanti all'infinito (due giocatori smart pareggiano sempre), ma la modalità si sceglie a caso a ogni partita, quindi prima o poi uno dei due gioca random e la partita finisce. Ogni partita quindi termina con probabilità 1.

---

## 3. Punto 1 - Versione event-loop (Vert.x)

### 3.1 Struttura

`MyLib` riceve l'istanza di `Vertx` e offre

```java
public Future<List<PdfEntry>> getPFDInventory(String dir)
```

Il metodo non fa niente subito: costruisce una catena di `Future` e la restituisce. La visita è scritta come composizione di operazioni asincrone:

```
visitDirectory(dir) = fs.readDir(dir)
                        .compose(figli -> Future.all(visitEntry(f) per ogni figlio))
                        .map(unisci le liste)

visitEntry(path)    = fs.lprops(path)
                        .compose(cartella -> visitDirectory(path)
                                 PDF      -> readPdf(path)
                                 altro    -> lista vuota)

readPdf(path)       = vertx.executeBlocking(conta le pagine, ordered = false)
```

- Per le cartelle usiamo il **file system asincrono** di Vert.x (`readDir`, `lprops`). `lprops` legge le proprietà del link e non del file a cui punta, quindi i link simbolici non vengono seguiti.
- PDFBox è bloccante, quindi la lettura dei PDF la mandiamo sui **worker thread** con `executeBlocking`. Il parametro `ordered = false` permette di eseguire più letture in parallelo invece di una alla volta. Il numero di letture contemporanee lo limita la dimensione del worker pool di Vert.x (20 di default).
- `Future.all` è il punto di _join_: il future della cartella si completa quando si sono completati quelli di tutti i suoi elementi.
- Gli errori li trasformiamo in liste vuote con `recover`, sia sulla singola voce che sulla cartella intera. Senza il `recover` sulla singola voce, un solo elemento non leggibile farebbe fallire `Future.all` e perderemmo tutta la cartella.

### 3.2 Chi esegue cosa

Il main deploya un verticle e chiede l'inventario dal suo `start()`. In questo modo tutte le callback (`compose`, `map`, `recover`, `onSuccess`) girano sull'**event-loop del verticle**, sempre lo stesso thread. Le uniche cose che girano altrove sono le letture dei PDF, sui worker:

```
[vert.x-eventloop-thread-0] chiedo l'inventario di ../pdfsample
[vert.x-eventloop-thread-0] richiesta fatta, l'event-loop è libero
[vert.x-worker-thread-0] leggo appunti.pdf
[vert.x-worker-thread-1] leggo esame25.pdf
[vert.x-worker-thread-2] leggo l2.pdf
...
[vert.x-eventloop-thread-0] PDF trovati: 5, pagine totali: 30
```

"richiesta fatta" viene stampato prima di qualsiasi risultato: `getPFDInventory` ritorna subito e l'event-loop resta libero di gestire altri eventi.

Visto che tutto il nostro codice gira su un solo thread, **non serve nessuna sincronizzazione**: le liste dei risultati le costruisce e le unisce sempre l'event-loop. Il risultato di `executeBlocking` torna all'event-loop come un nuovo evento, e Vert.x garantisce che quello che ha scritto il worker sia visibile.

Quando l'inventario è pronto il main chiude Vert.x con `vertx.close()` e il programma termina.

---

## 4. Punto 1 - Versione Virtual Threads

### 4.1 Struttura

```java
public CompletableFuture<List<PdfEntry>> getPFDInventory(Path dir)
```

Qui l'idea è opposta: il codice è **bloccante e sequenziale**, come lo scriveremmo senza concorrenza, e la concorrenza viene dal creare tanti thread. I virtual thread costano poco, e quando uno si blocca sull'I/O libera il _carrier thread_ sotto, che può eseguire un altro virtual thread.

- `getPFDInventory` crea un virtual thread che fa la visita, e restituisce subito un `CompletableFuture` che quel thread completerà con il risultato (o con l'errore).
- `visitDirectory(dir)` scorre la cartella e per ogni sottocartella e ogni PDF fa partire un **virtual thread nuovo**, con `Executors.newVirtualThreadPerTaskExecutor()`, come nel lab 8. Poi chiude l'executor: la `close()` aspetta che tutti i thread che ha creato siano finiti. Solo a quel punto raccoglie i risultati dai `Future` (con `resultNow()`, che non aspetta perché sono già pronti).

```java
try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
     DirectoryStream<Path> children = Files.newDirectoryStream(dir)) {
    for (Path p : children) {
        if (Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)) {
            parts.add(executor.submit(() -> visitDirectory(p)));
        } else if (isPdf(p)) {
            parts.add(executor.submit(() -> readPdf(p)));
        }
    }
}   // qui la close dell'executor aspetta tutti i sotto-thread
```

È una forma di **concorrenza strutturata**: ogni thread ha un "padre" che lo aspetta, nessun thread sopravvive alla visita della sua cartella e i risultati risalgono l'albero come valori di ritorno.

### 4.2 Limitare le risorse

Con i virtual thread non ha senso usare un pool di dimensione fissa per limitare il parallelismo: i thread non sono una risorsa scarsa. Quello che va limitato è la **risorsa vera**, cioè i PDF aperti nello stesso momento. Per questo `readPdf` prende un permesso da un `Semaphore(8)` prima di aprire il file e lo rilascia nel `finally`. I thread restano tanti quanti sono i file, ma al massimo 8 stanno leggendo, gli altri aspettano sul semaforo senza occupare un carrier thread.

8 è più o meno il numero di core di un computer normale: abbastanza per tenerli occupati, non così tanti da riempire memoria e disco.

### 4.3 Il main

Il main chiede l'inventario, stampa che la richiesta è partita e poi aspetta il risultato con `join()`. In questo approccio bloccarsi in attesa va bene: è proprio lo stile che i virtual thread rendono conveniente.

```
[main] chiedo l'inventario di ../pdfsample
[main] richiesta fatta, il main può fare altro
[VirtualThread[#24]/runnable@ForkJoinPool-1-worker-3] leggo appunti.pdf
[VirtualThread[#32]/runnable@ForkJoinPool-1-worker-4] leggo l2.pdf
[VirtualThread[#39]/runnable@ForkJoinPool-1-worker-6] leggo mod3.pdf
...
[main] PDF trovati: 5, pagine totali: 30
```

I virtual thread non hanno un nome, quindi nel log stampiamo il thread intero: si vede il virtual thread (`VirtualThread[#24]`) e il _carrier thread_ del `ForkJoinPool` su cui sta girando in quel momento (`worker-3`).

### 4.4 Confronto con la versione event-loop

|                          | Event-loop (Vert.x)                                    | Virtual Threads                                     |
| ------------------------ | ------------------------------------------------------ | --------------------------------------------------- |
| stile del codice         | catene di `Future` e callback (`compose`, `recover`)   | codice bloccante e sequenziale                      |
| visita delle cartelle    | file system asincrono, sull'event-loop                 | un virtual thread per cartella                      |
| lettura dei PDF          | `executeBlocking` sui worker                           | un virtual thread per PDF                           |
| limite alle letture      | dimensione del worker pool                             | `Semaphore(8)`                                      |
| _join_ dei risultati     | `Future.all`                                           | `close()` dell'executor                             |
| sincronizzazione         | nessuna, il nostro codice gira su un solo thread       | nessuna esplicita, i risultati passano dai `Future` |
| errori                   | `recover` che trasforma l'errore in lista vuota        | `try/catch` normale                                 |

Le due versioni fanno lo stesso lavoro: le abbiamo provate su una cartella con 300 PDF in 60 sottocartelle e trovano tutte e due 300 PDF e 2250 pagine. Cambia il modo di pensarle. Con l'event-loop bisogna spezzare il programma in passi non bloccanti e ricordarsi che ogni operazione lunga va spostata altrove; in cambio c'è un solo thread che tocca i dati. Con i virtual thread il codice si legge dall'alto in basso, ma i thread sono tanti e bisogna pensare esplicitamente a quante risorse usano.

---

## 5. Punto 2 - Estensione reattiva (RxJava)

### 5.1 API

La libreria (`ReactiveMyLib`) invece di restituire l'inventario completo alla fine espone due stream:

```java
Flowable<PdfEntry>          getPDFInventoryStream(Path dir)  // una scansione sola
Flowable<InventorySnapshot> getInventoryUpdates(Path dir)    // e poi sorveglia
```

La traccia chiede di poter ricevere dinamicamente aggiornamenti sull'inventario. `getInventoryUpdates` li manda sia **durante** la prima visita, man mano che trova i PDF, sia **dopo**, quando un PDF viene aggiunto, modificato o rimosso. È lo stream che usa la GUI. `getPDFInventoryStream` invece serve a chi vuole solo l'inventario di adesso.

Ogni modifica è un `InventoryChange(removed, added)`: se il PDF è nuovo c'è solo `added`, se è sparito solo `removed`, se è cambiato tutti e due. `InventorySnapshot(files, totalPages, lastChange)` è lo stato dell'inventario dopo quella modifica. Sono tutti e due record immutabili. Gli snapshot li produciamo con l'operatore `scan`: a ogni modifica ne nasce uno nuovo, ottenuto dal precedente più la modifica. Chi lo riceve (la GUI) ha in mano un oggetto che non cambierà più, quindi non può vedere dati a metà.

Gli stream sono **cold**: finché nessuno fa `subscribe` non succede niente, e ogni `subscribe` fa partire una scansione nuova e indipendente.

### 5.2 La pipeline

```
findPdfFiles(dir)                        // Flowable<Path>, visita ricorsiva
  .subscribeOn(Schedulers.io())          // la visita gira su un thread io
  .filter(isNewOrModified)               // solo i PDF nuovi o cambiati
  .flatMap(readChange, 8)                // al massimo 8 PDF letti in parallelo
  .concatWith(PDF spariti)               // poi quelli che non ci sono più
  .repeatWhen(delay 2 secondi)           // e si ricomincia
  .scan(EMPTY, InventorySnapshot::apply) // uno snapshot per ogni modifica
```

- **Visita pigra.** `findPdfFiles` è ricorsiva con `concatMap`: per ogni elemento di una cartella, se è una sottocartella restituisce `findPdfFiles` su di lei, se è un PDF lo emette. Il contenuto di una cartella lo legge `Flowable.using` attorno a un `DirectoryStream`, e `using` garantisce che lo stream venga chiuso sia alla fine, sia in caso di errore, sia quando la sottoscrizione viene cancellata. Con `concatMap` una sottocartella la apriamo solo quando a valle chiedono altri elementi.
- **Letture in parallelo.** `readChange` legge un PDF dentro `Flowable.fromCallable(...).subscribeOn(Schedulers.io())`, quindi su un thread del pool io. Il secondo argomento di `flatMap` (8) dice quante letture possono essere in corso insieme. Senza, `flatMap` ne farebbe partire fino a 128 e il pool io, che non ha un limite di thread, creerebbe un thread per ognuna.
- **Backpressure.** `Flowable` rispetta le richieste di chi sta a valle. Quando ci sono già 8 letture in corso `flatMap` smette di chiedere percorsi a `findPdfFiles`, e quindi la visita si ferma finché non si libera un posto. La visita non va mai più veloce delle letture e non si accumulano percorsi in coda.
- **Errori.** Una cartella non leggibile diventa uno stream vuoto (`onErrorResumeNext`). Un PDF corrotto lo gestiamo direttamente dentro la callable, che restituisce un `Optional` vuoto: il motivo è spiegato nel paragrafo 5.5.

### 5.3 Sorveglianza della cartella

Finita una visita lo stream non si chiude: `repeatWhen` aspetta 2 secondi e poi la rilancia. Per sapere cosa è cambiato teniamo una mappa con i PDF già visti, la loro data di modifica e la dimensione:

- un PDF che non è nella mappa, o che ha data o dimensione diverse, è **nuovo o modificato** e va letto. Gli altri li scarta il `filter`, quindi dopo la prima visita si rileggono solo i PDF cambiati;
- un PDF della mappa che non esiste più sul disco è stato **rimosso**;
- un PDF che non si riesce a leggere resta nella mappa senza contenuto. Se è corrotto non lo rileggiamo a ogni giro, se invece lo stavano ancora copiando cambiano data o dimensione e al giro dopo lo leggiamo.

La mappa nasce dentro `Flowable.defer`, quindi ogni `subscribe` ha la sua e gli stream restano cold e indipendenti. È una `ConcurrentHashMap` perché la aggiornano i thread io che leggono in parallelo. Ogni percorso però lo tocca una sola lettura per giro, e un giro comincia solo quando il precedente è finito, quindi non servono altre sincronizzazioni.

L'alternativa era `WatchService`, che riceve gli eventi dal sistema operativo. Controlla però una sola cartella alla volta: bisognerebbe registrare ogni sottocartella, comprese quelle create dopo, e gestire i PDF aggiunti prima della registrazione. Rifacendo la visita tutto questo non serve, e riusiamo la pipeline che c'era già. In cambio gli aggiornamenti arrivano con un ritardo di circa 2 secondi, e a ogni giro si ripercorrono tutte le cartelle, cosa che su alberi molto grandi avrebbe un costo.

### 5.4 GUI

La GUI segue lo schema MVC, come nell'assignment 02:

- **View** (`InventoryView`): una finestra Swing passiva, con il campo per la cartella, i pulsanti Start e Stop, una tabella con i PDF trovati (nome, posizione, pagine) e una riga di stato con il numero di file e di pagine. Quando un PDF viene rimosso sparisce la sua riga. Mentre il processo è attivo si può premere solo Stop.
- **Controller** (`InventoryController`): collega la libreria alla vista. Start fa `subscribe` a `getInventoryUpdates(dir)`, Stop fa `dispose` della sottoscrizione.

La scansione gira sui thread io, mentre la view si può toccare solo dall'**Event Dispatch Thread**. Per passare da uno all'altro usiamo uno scheduler costruito sull'EDT:

```java
private static final Scheduler EDT = Schedulers.from(SwingUtilities::invokeLater);

currentScan = lib.getInventoryUpdates(dir)
        .observeOn(EDT)
        .subscribe(view::showSnapshot, view::scanFailed);
```

Con `observeOn(EDT)` tutte le notifiche (nuovo snapshot, errore) arrivano sull'EDT. Il controller e la view quindi non hanno bisogno di sincronizzazione: la variabile `currentScan` e la tabella le tocca solo l'EDT. L'EDT a sua volta non fa mai lavoro pesante, solo aggiungere o togliere una riga dalla tabella, quindi la GUI resta reattiva anche durante scansioni lunghe.

### 5.5 Stop

Lo stream degli aggiornamenti non finisce da solo, quindi lo Stop è l'unico modo per chiuderlo. Fermarlo vuol dire semplicemente chiamare `dispose()` sulla sottoscrizione. La cancellazione **risale la catena** da valle a monte:

- `observeOn` smette di consegnare notifiche all'EDT;
- `repeatWhen` non rilancia più la visita, anche se era in attesa del giro successivo;
- `flatMap` cancella le letture in corso, e i thread io che stanno leggendo vengono interrotti;
- `concatMap` smette di visitare cartelle e `using` chiude il `DirectoryStream` aperto.

Dopo lo Stop nella tabella non arrivano più righe: l'abbiamo verificato con una cartella di 300 PDF, fermando più volte la scansione a metà e controllando che poi il numero di righe restasse uguale. Lo stesso vale durante la sorveglianza: un PDF aggiunto dopo lo Stop non compare.

Nel farlo abbiamo incontrato un problema. Un thread interrotto mentre PDFBox legge produce una `ClosedByInterruptException`. Se l'errore lo gestissimo con un operatore nella catena, arriverebbe quando la sottoscrizione è già cancellata e non c'è più nessuno a cui consegnarlo, e RxJava lo segnala come `UndeliverableException`. Per questo l'eccezione la catturiamo dentro la callable (`tryCountPages`) e restituiamo un `Optional` vuoto: così nessun errore esce dalla lettura e lo Stop è pulito.

Si poteva anche rappresentare lo Stop come uno stream di click e usare `takeUntil(stopClicks)`. Il risultato sarebbe lo stesso (anche `takeUntil` cancella a monte), ma per una GUI così semplice ci è sembrato più chiaro tenere il `Disposable` nel controller.

---

## 6. Punto 3 - Torneo di tris: parte comune

Le due versioni del torneo hanno la stessa struttura e la stessa logica di gioco, così si possono confrontare direttamente.

**Ruoli.**

- **Torneo**: crea gli `N = 2^m` giocatori, a ogni turno crea una partita per ogni coppia (1 contro 2, 3 contro 4, ...), raccoglie i risultati e quando li ha tutti fa partire il turno dopo con i vincitori.
- **Partita (arbitro)**: una per ogni coppia. Ha l'unica copia vera della griglia, chiede la mossa al giocatore di turno, la applica e controlla se c'è un vincitore. Se la partita finisce pari la fa rigiocare, scambiando chi gioca con X, perché X muove per primo ed è avvantaggiato.
- **Giocatore**: non prende mai iniziativa, risponde solo all'arbitro. Gioca una partita alla volta, quindi gli basta ricordare il simbolo e la modalità della partita in corso.

**Protocollo di una partita.**

```
arbitro -> X: NewGame('X')            arbitro -> O: NewGame('O')
ripeti:
  arbitro -> giocatore di turno: YourTurn(copia della griglia)
  giocatore -> arbitro: Move(cella)
  arbitro: applica la mossa; vittoria -> fine | pari -> si rigioca | se no cambia turno
arbitro -> torneo: GameResult(vincitore, perdente, pareggi)
```

**Strategia.** A ogni `NewGame` il giocatore sceglie a caso la modalità:

- **random**: una cella libera a caso;
- **smart**: valuta ogni mossa possibile con **minimax** (+1 se alla fine vince lui, -1 se perde, 0 se è pari, supponendo che l'avversario giochi al meglio) e gioca quella con il punteggio più alto. Il tris ha al massimo 9 mosse, quindi visitare tutto l'albero è immediato.

Il giocatore stampa la modalità scelta a ogni nuova partita, così dall'output si vede come ha giocato.

**Output.** A ogni turno stampiamo il risultato di ogni partita appena arriva, e alla fine il vincitore:

```
TURNO 1 (4 partite)
- turno 1, partita 3: player-6 batte player-5
- turno 1, partita 4: player-7 batte player-8 (dopo 1 pareggio)
- turno 1, partita 1: player-1 batte player-2
- turno 1, partita 2: player-3 batte player-4 (dopo 1 pareggio)

TURNO 2 (2 partite)
...
VINCITORE DEL TORNEO: player-3
```

Questo è l'output della versione Pekko; quella in Go stampa le stesse informazioni in forma più semplice (per esempio `(pareggi: 1)`). L'ordine delle partite nell'output cambia da un'esecuzione all'altra: è la prova che le partite di un turno girano davvero in parallelo e finiscono in ordine casuale.

---

## 7. Versione ad attori (Pekko)

### 7.1 Struttura

Usiamo l'API classica di Pekko (`AbstractActor`), come negli esempi del corso. Ci sono tre tipi di attore, uno per ruolo:

| Attore            | Creato da       | Riceve                          | Manda                                  |
| ----------------- | --------------- | ------------------------------- | -------------------------------------- |
| `TournamentActor` | main            | `StartTournament`, `GameResult` | (crea giocatori e partite)             |
| `GameActor`       | TournamentActor | `Move`                          | `NewGame`, `YourTurn`, `GameResult`    |
| `PlayerActor`     | TournamentActor | `NewGame`, `YourTurn`           | `Move`                                 |

I messaggi sono record immutabili (`TournamentProtocol`). L'unico che contiene un oggetto modificabile è `YourTurn`, che porta la griglia (`char[]`): per questo l'arbitro manda sempre una **copia** (`board.clone()`) e la sua griglia non esce mai dall'attore.

### 7.2 Comportamento

- **Niente stato condiviso.** Ogni attore ha il suo stato privato (il torneo i vincitori del turno, l'arbitro la griglia, il giocatore simbolo e modalità) e lo tocca solo mentre elabora un messaggio. Pekko garantisce che un attore elabori un messaggio alla volta, quindi non servono lock, anche se gli attori girano sui thread del dispatcher di Pekko.
- **Le partite partono da sole.** Il `GameActor` fa partire la partita nel `preStart()`, cioè appena viene creato. Il torneo crea tutti i `GameActor` del turno uno dopo l'altro e questi partono in parallelo senza bisogno di altri messaggi.
- **Ordine dei messaggi.** L'arbitro manda `NewGame` e subito dopo `YourTurn` allo stesso giocatore senza aspettare risposte. Funziona perché Pekko garantisce che i messaggi tra la stessa coppia mittente-destinatario arrivino nell'ordine in cui sono stati mandati: il giocatore riceve sempre prima `NewGame` e poi `YourTurn`.
- **Risposte.** Il giocatore risponde con `getSender().tell(new Move(...), getSelf())`: non ha bisogno di sapere chi è l'arbitro, risponde a chi gli ha chiesto la mossa.
- **Fine di un turno.** È una barriera fatta contando i messaggi. Il torneo tiene un array dei vincitori grande quanto il numero di partite e un contatore dei risultati arrivati. I risultati arrivano in ordine casuale, quindi ogni vincitore lo mettiamo nella posizione della sua partita: così l'abbinamento del turno dopo non dipende dall'ordine di arrivo. Quando il contatore arriva al numero di partite parte il turno successivo.
- **Terminazione.** Finita la partita l'arbitro manda il risultato al padre (`getContext().getParent()`) e si ferma (`getContext().stop(getSelf())`). Quando resta un solo vincitore il torneo lo stampa e chiama `getContext().getSystem().terminate()`, che ferma tutti gli attori e fa finire il programma.

Abbiamo provato il torneo con `m = 6` (64 giocatori, 63 partite) più volte: ogni esecuzione gioca tutte le 63 partite, finisce con un solo vincitore e senza _dead letters_.

---

## 8. Versione con message passing sincrono (Go)

### 8.1 Struttura

In Go ogni giocatore e ogni partita è una **goroutine**, e comunicano con canali **senza buffer**. Su un canale senza buffer chi manda resta bloccato finché l'altro non riceve: ogni invio è un _rendez-vous_, cioè una comunicazione sincrona.

Tutto il codice sta in un solo file, `main.go`.

- **Giocatore** (`Player.run`): ha due canali, `newGame` (con il simbolo con cui gioca) e `turn`, e gira in un ciclo con una `select` su tutti e due. Su `turn` arriva un `Turn`, che contiene la griglia e il canale su cui rispondere con la cella scelta (`reply chan int`).
- **Partita** (`game`): gira nella sua goroutine. Per ogni mossa manda un `Turn` al giocatore di turno e poi aspetta la risposta sul canale `reply`.
- **Torneo** (`main`): a ogni turno crea un canale `results`, lancia una goroutine `game` per ogni coppia e poi riceve esattamente `nGames` risultati da quel canale.

```go
current.turn <- Turn{board, reply} // rendez-vous con il giocatore
board[<-reply] = "XO"[move%2]       // aspetto la cella e la segno
```

### 8.2 Comportamento

- **Niente stato condiviso.** La griglia (`type Board [9]byte`) è un array, e in Go gli array si copiano quando si passano per valore o si mandano su un canale. Ogni giocatore riceve quindi la sua copia senza bisogno di farla a mano, e la griglia vera resta solo nella goroutine della partita.
- **Sincronizzazione implicita.** Con i canali sincroni non serve nessun meccanismo in più per l'ordine: l'arbitro manda il simbolo a X, poi a O, poi la prima richiesta di mossa, e ogni invio si completa solo quando il giocatore lo ha ricevuto. Mentre aspetta la mossa l'arbitro è fermo sul canale `reply`, quindi non può succedere che due mosse si sovrappongano.
- **Fine di un turno.** Come in Pekko, è una barriera fatta contando i messaggi: il main fa `nGames` ricezioni dal canale `results` e mette ogni vincitore nella posizione della sua partita. Solo dopo passa al turno successivo.
- **Terminazione.** Le goroutine delle partite finiscono da sole quando mandano il risultato. Quelle dei giocatori restano ferme sulla `select` e finiscono insieme al main, dopo che ha stampato il vincitore.

Anche questa versione l'abbiamo provata con `m = 6` più volte (sempre 63 partite e un vincitore) e con il _race detector_ di Go (`go run -race`), che non ha segnalato accessi concorrenti alla memoria.

### 8.3 Attori e message passing sincrono a confronto

|                       | Attori (Pekko)                                          | Message passing sincrono (Go)                           |
| --------------------- | ------------------------------------------------------- | ------------------------------------------------------- |
| comunicazione         | asincrona: `tell` non aspetta, il messaggio va nella mailbox | sincrona: l'invio aspetta che l'altro riceva         |
| a chi si manda        | a un attore (`ActorRef`)                                | su un canale, che non sa chi c'è dall'altra parte       |
| risposta              | a `getSender()`                                         | su un canale passato nel messaggio (`reply`)            |
| ordine dei messaggi   | garantito per coppia mittente-destinatario              | dato dal rendez-vous                                    |
| copia della griglia   | esplicita (`board.clone()`)                             | automatica (gli array si copiano)                       |
| flusso di controllo   | reattivo: ogni attore risponde a un messaggio alla volta | sequenziale: ogni goroutine è un normale ciclo        |
| barriera tra i turni  | contatore dei `GameResult` nel `TournamentActor`        | `nGames` ricezioni dal canale `results`                 |
| terminazione          | `system.terminate()`                                    | fine del main                                           |

Il protocollo è lo stesso, cambia chi si blocca. Con gli attori nessuno si blocca mai: l'arbitro manda una richiesta e "si ricorda" a che punto è la partita nei suoi campi, finché non gli arriva la mossa come nuovo messaggio. In Go la partita è scritta come un normale ciclo che si ferma ad aspettare la mossa, e lo stato della partita è semplicemente nelle variabili locali della funzione. Il codice Go si legge più facilmente dall'alto in basso; quello ad attori invece non ha mai thread fermi ad aspettare, e i messaggi asincroni lo rendono più adatto a sistemi distribuiti, dove gli attori potrebbero stare su macchine diverse.

---

## 9. Conclusioni

- **Inventario PDF, punto 1.** Abbiamo scritto la stessa libreria con due approcci senza condividere codice. Con l'event-loop tutto il nostro codice gira su un solo thread e le operazioni bloccanti vanno spostate esplicitamente sui worker; con i virtual thread il codice resta bloccante e sequenziale, si crea un thread per ogni attività e si limita con un semaforo la risorsa vera, cioè i PDF aperti. In tutte e due il _join_ dei risultati segue la struttura ad albero delle cartelle.
- **Estensione reattiva, punto 2.** Con RxJava l'inventario diventa uno stream di snapshot immutabili, che continua anche dopo la prima visita e segue i PDF aggiunti, modificati e rimossi. La backpressure di `Flowable` e il limite di `flatMap` tengono sotto controllo sia la visita sia le letture, `observeOn` porta gli aggiornamenti sull'EDT senza sincronizzazione esplicita, e lo Stop si riduce a un `dispose` che cancella tutta la catena, chiudendo anche le cartelle aperte.
- **Torneo, punto 3.** In tutte e due le versioni nessuno stato è condiviso: la griglia la tiene solo l'arbitro, i giocatori ne ricevono una copia, e la dipendenza tra un turno e l'altro è una barriera fatta contando i risultati. Gli attori comunicano in modo asincrono e non si bloccano mai; in Go la comunicazione è sincrona e ogni partita è un semplice ciclo sequenziale.
