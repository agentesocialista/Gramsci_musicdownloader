# Gramsci

**La musica che scegli, sul tuo dispositivo. Anche senza connessione.**

Gramsci è un'app Android open source che scarica brani e playlist da YouTube con `yt-dlp` e li riproduce offline. Non chiede account, non usa servizi cloud e non indicizza i tuoi ascolti: la musica finisce nella cartella che decidi tu e resta sotto il tuo controllo.

[Repository](https://github.com/agentesocialista/Gramsci_musicdownloader) · [APK e release](https://github.com/agentesocialista/Gramsci_musicdownloader/releases/latest) · [Segnalazioni](https://github.com/agentesocialista/Gramsci_musicdownloader/issues)

---

## Un'app per ascoltare, non per raccogliere dati

Gramsci nasce con due idee semplici: quello che scarichi deve essere un file normale, accessibile anche senza l'app; quello che ascolti deve restare a portata di pollice.

L'interfaccia usa Material 3 con un solo accento rosso, in tema chiaro e scuro. L'icona è un ritratto con le cuffie, centrato sul volto. Al posto delle emoji ci sono icone, niente gradienti e nessun colore decorativo: ogni elemento visivo ha una funzione. Le animazioni sono quelle del sistema, fluide e senza effetto.

Al primo avvio l'app chiede tre cose: la cartella in cui salvare la musica (obbligatoria, con il suggerimento `Music/Gramsci-Downloads`), i permessi per scaricare e riprodurre a schermo spento (obbligatori) e l'aspetto (opzionale). La cartella si può cambiare in qualsiasi momento dalle impostazioni.

---

## Ascoltare

La scheda **Ascolto** raccoglie la libreria: brani, album, preferiti, brani più ascoltati e suggerimenti calcolati sul dispositivo. La ricerca filtra per titolo, artista e album. La riproduzione continua in background con notifica e MediaSession.

La sezione **Album** mostra solo album veri, raggruppati per nome e non per singolo artista: toccandone uno si apre la pagina con copertina, elenco dei brani, **Riproduci tutto** e **Aggiungi alla coda**. Lo stesso menu **⋯** di ogni brano include **Vai all'album**, che apre quella stessa pagina. I video senza un album reale non finiscono nell'elenco.

Il player si apre toccando il mini player in basso ed è impaginato come quello di YouTube Music, senza la sezione testi: copertina grande, titolo, artista e album, barra di avanzamento con tempo trascorso e rimanente, shuffle, precedente, play/pausa, successivo e ripeti in basso. Preferito e coda sono subito sotto. Durante il trascinamento della barra la posizione non viene riscritta a ogni movimento: il salto si applica al rilascio, così lo scorrimento resta fluido. Quando un brano non ha copertina, al suo posto compare una freccia di riproduzione dentro un riquadro discreto.

### La coda

La coda si comporta come su YouTube Music. Dal menu di ogni brano puoi scegliere **Riproduci ora**, **Riproduci dopo** per inserirlo subito dopo quello in riproduzione, oppure **Aggiungi alla coda** per metterlo in fondo. Dalla scheda **Coda** del player il pulsante **Aggiungi brani** apre la libreria con la ricerca e permette di aggiungere più brani in una volta, uno alla volta, senza chiudere la finestra.

I brani che scegli tu non si mescolano con quelli che l'app mette in coda da sola: nella coda compaiono sotto **Aggiunti da te**, con l'etichetta *Riproduci dopo* o *Aggiunto da te*, mentre il resto della sequenza sta sotto **Dalla tua libreria**. Puoi toccare un brano per passarli subito, spostarli su e giù, rimuoverli singolarmente o usare **Rimuovi tutti** per pulire solo la coda personale. I numeri di posizione non ci sono: contano i titoli e l'ordine.

---

## Scaricare

Nella scheda **Download** incolli l'URL di un brano o di una playlist. Per le playlist scegli quali brani scaricare prima di avviare la coda. Il progresso è in tempo reale e la coda si può annullare o pulire.

Gramsci scarica l'audio in una cartella privata e lo copia nella cartella scelta tramite Storage Access Framework, con permessi persistenti. Non serve installare Python o ffmpeg sul dispositivo: `yt-dlp` è integrato nell'app tramite Chaquopy.

---

## I tuoi file restano tuoi

Ogni download genera tre file nella cartella che hai scelto: l'audio, `.gramsci-<id>.info.json` con titolo, artista, album e durata, e `.gramsci-<id>.jpg` con la copertina. Sono file normali: se disinstalli l'app, il database e le copertine private spariscono, ma quei dati restano. Dopo una reinstallazione basta riselezionare la cartella e avviare la scansione per ritrovare titoli e copertine originali.

**I metadati sono dentro il file audio.** Titolo, artista, artista dell'album, album, anno, genere, numero di traccia e copertina vengono scritti negli atomi MP4 standard (`ilst`) dell'M4A, senza ffmpeg né librerie aggiuntive. Così i brani scaricati si aprono correttamente in qualsiasi lettore, per esempio **Musicolet**, che mostra il titolo vero invece del nome casuale basato sull'ID video e l'artista giusto invece di *unknown*. La copertina viene convertita in JPEG prima di essere incorporata.

Per i file scaricati con una versione precedente, **Impostazioni → Scrivi tag nei file scaricati** riscrive i tag dentro l'audio usando i file di supporto già presenti, senza scaricare nulla. **Recupera metadati mancanti** ricostruisce invece i file di supporto partendo dall'ID video presente nel nome del file. La scansione della libreria esclude gli audio di messaggistica, come WhatsApp, Telegram, Signal e simili.

---

## Personalizzare

Dalle impostazioni puoi scegliere tema chiaro, scuro o di sistema, usare i colori Material You dinamici oppure il rosso dell'app, attivare le liste compatte e decidere se mostrare le copertine. La versione installata è indicata accanto a **Aggiornamenti**. Il controllo automatico all'avvio si può disattivare ed è disponibile anche la verifica manuale.

Il repository degli aggiornamenti è `agentesocialista/Gramsci_musicdownloader`, fissato nell'app: non si può cambiare dall'interfaccia. Se è disponibile una release più nuova, Gramsci propone il download e l'installazione dell'APK.

---

## Come funziona

| | |
|---|---|
| Linguaggio | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Audio | Media3 / ExoPlayer |
| Dati | Room, DataStore |
| Download | Chaquopy + `yt-dlp` |
| File | Storage Access Framework, MediaStore |
| Aggiornamenti | GitHub Releases API |

La libreria usa Room per i metadati e DataStore per le preferenze. La scansione passa da MediaStore e filtra i percorsi delle app di messaggistica. La riproduzione è gestita da Media3/ExoPlayer, così continua a schermo spento.

---

## Installazione e sviluppo

Gramsci è distribuita solo come APK firmato per il sideload: non è presente negli store. Richiede Android 8.0 (API 26) o successivo; il package è `com.gramsci.app`.

Per costruire l'APK serve Gradle con JDK 17 e Android SDK 35.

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
app/src/main/java/.../player    MediaSessionService, coda utente e ViewModel
app/src/main/java/.../ui        onboarding, schede, player, impostazioni
app/src/main/java/.../update    controllo release GitHub
```

Il progetto è collaudato su Waydroid (Android 13 x86_64). Restano da verificare su dispositivo fisico le sessioni lunghe a schermo spento, i provider SAF su scheda SD ed eventuali cambiamenti dei formati audio di YouTube.

---

## Informazioni sul progetto

Gramsci è stata sviluppata con l'assistenza di intelligenza artificiale, che ha supportato progettazione, implementazione e verifica delle funzionalità. Il codice sorgente è pubblico e distribuito con licenza MIT.

L'ultima release pubblicata è **0.1.6**. Il sorgente su `main` può essere più avanti rispetto all'APK pubblicato: per provare le ultime modifiche serve costruire l'app dal codice. Nessuna nuova versione viene pubblicata senza approvazione esplicita.
