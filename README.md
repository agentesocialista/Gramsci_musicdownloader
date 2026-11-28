# Gramsci

**La musica che scegli, sul tuo dispositivo. Anche senza connessione.**

Gramsci è un'app Android open source che scarica brani e playlist da YouTube con `yt-dlp` e li riproduce offline. Non chiede account, non usa servizi cloud e non indicizza i tuoi ascolti: i file finiscono nella cartella che decidi tu e restano sotto il tuo controllo.

[Repository](https://github.com/agentesocialista/Gramsci_musicdownloader) · [APK e release](https://github.com/agentesocialista/Gramsci_musicdownloader/releases/latest) · [Segnalazioni](https://github.com/agentesocialista/Gramsci_musicdownloader/issues)

---

## Un'app pensata per l'ascolto

Gramsci ha un'unica idea di interfaccia: Material 3, un solo accento rosso in tema chiaro e scuro, icone invece di emoji, nessun gradiente e nessun colore decorativo. Ogni schermata ha un compito preciso, così la musica resta al centro.

Il player è impaginato come quello di YouTube Music, senza la sezione testi: copertina grande, titolo e artista subito sotto, barra di avanzamento con i tempi, controlli di riproduzione in basso, a portata di pollice. Shuffle, brano precedente, play/pausa, brano successivo e ripeti sono sempre nella stessa posizione; preferito e coda sono raggiungibili senza cambiare schermata. Durante il trascinamento della barra la posizione non viene riscritta a ogni movimento: il salto viene applicato al rilascio, quindi lo scorrimento resta fluido.

---

## Cosa puoi fare

### Ascoltare
- Libreria con brani, album, preferiti e brani più ascoltati
- Suggerimenti calcolati localmente, senza inviare dati a nessuno
- Ricerca immediata per titolo, artista e album
- Riproduzione in background con notifica e MediaSession
- Player espandibile con copertina adattiva, seek con tempi, shuffle, ripeti tutto, ripeti uno e coda modificabile

### Scaricare
- Incolla l'URL di un brano o di una playlist
- Per le playlist scegli quali brani scaricare prima di avviare la coda
- Progresso in tempo reale, annulla e pulisci la coda
- Salvataggio tramite Storage Access Framework nella cartella `Music/Gramsci-Downloads`, suggerita al primo avvio e modificabile in qualsiasi momento da **Impostazioni**

### Mantenere la libreria
- Scansione della musica già presente sul dispositivo
- Esclusione automatica degli audio di messaggistica (WhatsApp, Telegram e simili), che non finiscono nell'elenco dei brani
- Titoli, artisti, album e copertine salvati accanto all'audio, non solo nel database dell'app
- Dopo una reinstallazione la scansione ripristina i metadati dei brani già scaricati; per i file più vecchi è disponibile **Recupera metadati mancanti**, che interroga YouTube
- Copertine e liste compatte attivabili separatamente

### Personalizzare
- Tema chiaro, scuro o di sistema
- Colori dell'app in rosso oppure Material You dinamici
- Controllo degli aggiornamenti all'avvio, attivabile e disattivabile

---

## I tuoi file restano tuoi

Quando scarichi un brano, Gramsci copia nella cartella scelta l'audio, un piccolo file `.gramsci-<id>.info.json` con titolo, artista, album e durata, e la copertina `.gramsci-<id>.jpg`. Sono file normali, nella tua cartella: se disinstalli l'app, il database e le copertine private spariscono, ma quei dati restano. Al primo avvio dopo la reinstallazione basta riselezionare la cartella e avviare la scansione: la libreria torna a mostrare i titoli veri invece dei nomi file e le copertine originali.

Per i brani scaricati prima che questo meccanismo esistesse, **Impostazioni → Recupera metadati mancanti** ricostruisce i file di supporto partendo dall'ID video presente nel nome del file.

---

## Come funziona

Il download è affidato a `yt-dlp`, integrato nell'app tramite Chaquopy: non serve installare Python o ffmpeg sul dispositivo. Gramsci scarica l'audio in una cartella privata, lo copia nella cartella scelta usando permessi SAF persistenti e registra il brano nel database locale, insieme ai suoi file di metadati.

La libreria usa Room per i metadati e DataStore per le preferenze. La scansione dei file esistenti passa da MediaStore e filtra i percorsi delle app di messaggistica. La riproduzione è gestita da Media3/ExoPlayer tramite MediaSession, così continua a schermo spento. L'URL del repository degli aggiornamenti è una costante compilata nell'app: l'utente può solo decidere se controllare all'avvio, non cambiare la fonte.

---

## Installazione

Scarica l'APK della [ultima release](https://github.com/agentesocialista/Gramsci_musicdownloader/releases/latest) e installalo direttamente sul dispositivo.

- Package: `com.gramsci.app`
- Android 8.0 (API 26) o successivo
- APK firmato, pensato per il sideload

Al primo avvio l'app chiede tre cose: la cartella in cui salvare la musica (obbligatoria, con suggerimento `Music/Gramsci-Downloads`), i permessi per scaricare e riprodurre a schermo spento (obbligatori) e l'aspetto (opzionale). La cartella può essere cambiata in seguito dalle impostazioni.

---

## Aggiornamenti

All'apertura Gramsci interroga la release più recente del repository e, se la versione pubblicata è più nuova di quella installata, propone il download e l'installazione dell'APK. Il repository di riferimento è `agentesocialista/Gramsci_musicdownloader` e non è modificabile dall'interfaccia. Il controllo automatico si può disattivare da **Impostazioni → Aggiornamenti → Controlla all'avvio**, dove è disponibile anche un pulsante per la verifica manuale.

---

## Costruito con

| | |
|---|---|
| Linguaggio | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Audio | Media3 / ExoPlayer |
| Dati | Room, DataStore |
| Download | Chaquopy + `yt-dlp` |
| File | Storage Access Framework, MediaStore |
| Aggiornamenti | GitHub Releases API |

---

## Sviluppo

Il progetto usa Gradle con JDK 17 e Android SDK 35. Se non sono già presenti sul sistema:

```bash
export JAVA_HOME=/path/to/jdk17
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew assembleRelease --no-daemon
```

L'APK viene generato in `app/build/outputs/apk/release/app-release.apk`.

```text
app/src/main/python     wrapper yt-dlp (probe, download, progresso, info.json)
app/src/main/java/.../python    bridge Chaquopy
app/src/main/java/.../data      Room, DataStore, SAF, MediaStore, metadati persistenti
app/src/main/java/.../download  coda download e foreground service
app/src/main/java/.../player    MediaSessionService e ViewModel
app/src/main/java/.../ui        onboarding, schede, player, impostazioni
app/src/main/java/.../update    controllo release GitHub
```

---

## Stato

Ultima release pubblicata: **0.1.2**. Il codice sorgente su `main` contiene ulteriori miglioramenti non ancora inclusi in una release: metadati persistenti accanto all'audio e recupero per i file vecchi, player impaginato come YouTube Music e seek fluido. Il progetto è collaudato su Waydroid (Android 13 x86_64): onboarding, download fino al completamento senza crash, salvataggio nella cartella scelta, libreria con scansione e filtro degli audio di messaggistica, riproduzione Media3, controllo aggiornamenti e dialog per l'ottimizzazione batteria. Restano da verificare su dispositivo fisico le sessioni lunghe a schermo spento, i provider SAF su SD card e eventuali cambiamenti dei formati audio di YouTube.

---

## Informazioni sul progetto

Gramsci è stata sviluppata con l'assistenza di intelligenza artificiale, che ha supportato la progettazione, l'implementazione e la verifica delle funzionalità. Il codice sorgente è pubblico e distribuito con licenza MIT.
