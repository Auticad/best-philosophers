# Best Philosophers

Filosofia e logica per allenare il ragionamento.

- **42 schede di filosofi** con vita, logica, pensiero, opere, estratti, legami ed esercizi. Ogni testo ha una fonte.
- **40 fallacie** con esempio, risposta e caso in cui il ragionamento è corretto.
- **Quiz** di 100 domande con spiegazione.
- **Chat** che risponde solo dalle fonti, con allegati PDF, DOCX e immagini, dettatura e ricerca su pochi siti ammessi.
- **Palestra:** analisi di un ragionamento, decisioni, dibattito.
- **Mappa 3D** di legami storici e somiglianze, tenuti distinti.

I contenuti si modificano e si stampano dall'app. Tetti di spesa predefiniti: 3 € a settimana e 20 domande al giorno, controllati prima di ogni chiamata.

Testi scritti con l'aiuto dell'AI e non rivisti da uno specialista. Decisioni e regole: [docs/progetto.md](docs/progetto.md).

## Avvio

Serve Docker Desktop.

- **Windows, consigliato:** doppio clic su `Crea icona sul Desktop.bat`, una volta sola. L'icona accende Docker, avvia l'app e la ferma quando chiudi la finestra.
- **Windows, con finestra di comando:** doppio clic su `Best-Philosophers.bat`.
- **A mano (PowerShell):**

```powershell
.\scripts\init-secrets.ps1
docker compose up -d --build
```

Poi apri <http://localhost:8095>. Utente `admin`, password nel file `secrets\admin_password`.

Le chiavi si leggono dalle variabili d'ambiente `OPENAI_API_KEY` e `APP_ANTHROPIC_API_KEY`; nella cartella `secrets\`, esclusa da Git, restano solo le password. Senza chiavi funzionano schede, fallacie, quiz e legami storici. La chat usa quella di Anthropic, oppure di OpenAI con `CHAT_PROVIDER=openai` nel file `.env`. La ricerca per significato usa quella di OpenAI.

## Struttura

| Cartella | Contenuto |
|---|---|
| `backend/` | Java 21, Spring Boot 4.2, Spring Security, Flyway |
| `frontend/` | React 19, TypeScript, Vite, Tabler, Three.js |
| `docs/` | progetto, guida di ogni fase, workflow da copiare in `.github/workflows` |

Database: PostgreSQL 17 con pgvector.

## Aggiungere o correggere una scheda

Le schede sono file YAML in `backend/src/main/resources/content/filosofi/`, le fonti in `content/fonti.yml`. Dopo una modifica: `docker compose up -d --build`. Una scheda senza fonti ferma l'avvio con un messaggio che indica il file. Dettagli in [docs/F1-schede.html](docs/F1-schede.html) e [docs/F2-contenuti.html](docs/F2-contenuti.html).

## Dimostrazione

`npm run build:demo` in `frontend/` produce un sito statico con schede, fallacie, quiz e mappa, pubblicato su GitHub Pages da `pages.yml`. I dati si aggiornano con `python scripts/esporta-demo.py`. Si installa sul telefono come app e funziona senza rete.

## Test

```bash
cd backend && mvn test          # con Docker acceso, oppure BP_TEST_JDBC_URL verso un PostgreSQL con pgvector
cd frontend && npm ci && npm run build
```

## Licenza

Codice: MIT, vedi [LICENSE](LICENSE). Fonte e licenza dei testi citati sono indicate in ogni scheda e in `content/fonti.yml`.
