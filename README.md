# Gramsci

App Android per scaricare e ascoltare musica offline. Usa yt-dlp (tramite Chaquopy) per i download, SAF per la cartella scelta dall'utente e Media3 per la riproduzione in background.

## Build

L'ambiente di sviluppo non ha JDK e Android SDK di sistema; sono stati installati localmente in:

- JDK 17: `/home/alecre/.local/share/gramsci-tools/jdk`
- Android SDK 35: `/home/alecre/.local/share/gramsci-tools/android-sdk`

Comando per ricostruire l'APK:

```bash
export JAVA_HOME=/home/alecre/.local/share/gramsci-tools/jdk
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew assembleRelease --no-daemon
```

APK generato:

```
app/build/outputs/apk/release/app-release.apk
```

L'APK è firmato con il keystore debug di Android (`signingConfigs.debug`), sufficiente per installazione diretta. Package: `com.gramsci.app`, minSdk 26, targetSdk 35, versione 0.1.0.

## Struttura

- `app/src/main/python/gramsci_downloader.py`: wrapper yt-dlp (probe, download, progress).
- `app/src/main/java/com/gramsci/app/python`: bridge Chaquopy.
- `.../data`: Room, DataStore, Storage Access Framework.
- `.../download`: coda download e foreground service.
- `.../player`: MediaSessionService e ViewModel del player.
- `.../ui`: onboarding, scheda Download, scheda Ascolto, player comprimibile.

## Stato attuale

Implementati: onboarding in 3 passaggi, download di brani e playlist con selezione, copia nella cartella SAF, libreria locale con preferiti e statistiche, scansione della musica già presente sul dispositivo, player con mini player espandibile e coda, temi Material 3 (colori app o colori di sistema).

Correzioni dal `todo.txt`:

- crash dopo l'avvio del download: `DocumentsContract.createDocument` richiede un URI `document://` (non `tree://`); inoltre qualsiasi eccezione durante l'elaborazione di un elemento della coda viene ora convertita in errore della coda invece di terminare il processo.
- le icone dei permessi nell'onboarding mostrano lo stato (X quando non attivo, spunta quando attivo) e si aggiornano al ritorno dalle impostazioni di sistema.
- il contenuto dell'onboarding e della schermata principale è spostato sotto la barra di stato; il mini player è ancorato in basso sopra la barra di navigazione.
- scansione della musica esistente tramite MediaStore (icona nella barra superiore della scheda Ascolto).

Aggiornamenti automatici: il codice è preparato (controllo delle release GitHub all'apertura, configurabile e disattivabile dalle impostazioni) ma **non attivato**: nessun repository è stato creato e la funzionalità resta in sospesa finché non viene data conferma. Di default non viene effettuato alcun controllo perché il campo repository è vuoto.

## Collaudo

Eseguito su Waydroid (Android 13 x86_64) collegato via ADB: onboarding completo, download di un video YouTube fino al 100% senza crash, salvataggio del file nella cartella Musica, presenza del brano in libreria, riproduzione attiva con Media3, player espanso con coda/shuffle/ripeti, scansione della musica del dispositivo.

Da verificare su dispositivo reale: riproduzione a schermo spento, comportamento dei provider SAF su SD card, eventuali cambiamenti del formato audio di YouTube.
