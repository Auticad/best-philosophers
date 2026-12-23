# Best Philosophers: progetto e decisioni

Approvato il 22 dicembre 2026.

## Scopo

Potenziare il pensiero critico, riconoscere gli inganni nei ragionamenti, migliorare problem solving e decisioni, allenare il dibattito. I filosofi sono il materiale con cui ci si allena: l'app non è solo un'enciclopedia.

L'app funziona se, davanti a un ragionamento, aiuta a dire quali sono le premesse, dove cede e quale obiezione regge.

## Decisioni

| Tema | Scelta |
|---|---|
| Filosofi | 42, elencati in `V2__filosofi_scelti.sql` |
| 100 domande | quiz di autovalutazione |
| Recinto | logica e filosofia, più discipline vicine purché con taglio filosofico |
| Ricerca esterna | automatica se il database non basta, solo su siti ammessi |
| Pubblicazione | repo pubblico e demo su GitHub Pages |
| Chat | Anthropic fino all'8 gennaio 2027, poi OpenAI |
| Contenuti | modificabili e stampabili dall'app; l'originale si può sempre ripristinare |
| Allegati | PDF, DOCX, PNG e JPG, per un confronto o per creare un appunto |
| Embedding | sempre OpenAI: Anthropic non offre un modello di embedding |
| Tetti | 3 € a settimana (da lunedì) e 20 domande al giorno |

## Regole

1. **Provenienza.** Ogni testo nel database ha fonte e licenza. Senza, non entra.
2. **Diritti.** Estratti solo se autore e traduttore sono morti da oltre 70 anni. Per Russell, Carnap, Gödel, Heidegger, Popper, Sartre, Camus, Kuhn e Foucault si scrivono sintesi originali. Dove possibile si usa il testo in lingua originale con traduzione del progetto: così non ci sono diritti di traduttori.
3. **Chi non ha scritto.** Socrate e Buddha non hanno lasciato opere: gli estratti riportano il nome del testimone o del canone.
4. **Legami.** Un legame storico ha una fonte. La somiglianza tra vettori è mostrata a parte e non prova un'influenza.
5. **Consumi.** I tetti si controllano prima di ogni chiamata, ricerca esterna compresa. Una domanda vale una richiesta anche se genera più chiamate interne; il costo si somma tutto. Le card già salvate non consumano.
6. **Guardrail.** Controllo della domanda, risposta vincolata alle fonti, testi esterni trattati come dati e mai come istruzioni. Si misurano con domande fuori tema e tentativi di aggiramento.
7. **Dibattito.** L'app sostiene una tesi per esercizio e lo dichiara. A fine turno indica i punti deboli di entrambe le parti, compresi i propri.

## Strade valutate

- **Derivare da EMBEDDING (scelta).** Accesso, pgvector, chat e mappa sono già collaudati. Si copia solo ciò che serve a ogni fase.
- **Estendere EMBEDDING.** Meno codice, ma due scopi diversi nella stessa app e nello stesso database.
- **Partire da zero.** Più libertà, ma si rifà lavoro già collaudato.

Qdrant è escluso: per qualche migliaio di frammenti pgvector basta.

## Fasi

| Fase | Contenuto | Si chiude quando |
|---|---|---|
| F0 | Docker, database, accesso, pagina iniziale | l'app si avvia sul PC |
| F1 | Schema dei contenuti e 5 schede pilota | il formato è approvato |
| F2 | 42 schede e catalogo delle fallacie | nessun testo è senza provenienza |
| F3 | Embedding e ricerca | la fonte giusta è tra le prime 5 in almeno l'85% delle prove |
| F4 | Chat Markdown, voce, guardrail, tetti | i limiti bloccano davvero le chiamate |
| F5 | Card: vita, logica, opere, collegamenti | ogni card mostra le sue fonti |
| F6 | Quiz: 100 domande | tutte riviste, ciascuna con spiegazione e fonte |
| F7 | Palestra: analisi di un ragionamento, decisioni, dibattito | trova le fallacie in un gruppo di casi già risolti |
| F8 | Ricerca esterna automatica | usa solo i siti ammessi e rispetta i tetti |
| F9 | Mappa 3D con 5-8 collegamenti | legami storici e somiglianze sono distinti |
| F10 | Prove finali, demo su Pages | il push è di Pietro |
| F11 | Icona che avvia tutto, demo installabile sul telefono | un clic apre l'app; la demo funziona senza rete |

## Le 100 domande

40 su fallacie e inganni, 25 di logica, 20 su decisioni e problemi, 15 sui filosofi.

## Stato

Tutte le fasi sono scritte e provate senza chiavi vere. Da misurare con le chiavi: ricerca (F3, obiettivo 85%), controllo di tema (90%) e analisi delle fallacie (80%), dalla pagina Stato. Una guida per fase è in questa cartella, da `F0-fondamenta.html` a `F11-icona-e-telefono.html`.
