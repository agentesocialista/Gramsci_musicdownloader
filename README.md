# Gramsci

**La tua musica, ovunque. Anche senza rete.**

Gramsci è un'app Android open source che scarica brani e playlist da YouTube con `yt-dlp` e li riproduce offline. Nessun account, nessun servizio cloud: i file finiscono nella cartella che scegli tu, sul tuo dispositivo.

[Repository](https://github.com/agentesocialista/Gramsci_musicdownloader) · [Release e APK](https://github.com/agentesocialista/Gramsci_musicdownloader/releases/latest) · [Segnala un problema](https://github.com/agentesocialista/Gramsci_musicdownloader/issues)

---

## L'app in immagini

| La libreria | I download |
|:---:|:---:|
| ![Schermata Ascolto](docs/screenshots/01-ascolto.png) | ![Schermata Download](docs/screenshots/02-download.png) |

| Il player | Le impostazioni |
|:---:|:---:|
| ![Player espanso](docs/screenshots/03-player.png) | ![Impostazioni](docs/screenshots/04-impostazioni.png) |

<details>
<summary>Primo avvio</summary>

| Scelta della cartella | Permessi |
|:---:|:---:|
| ![Onboarding cartella](docs/screenshots/00-onboarding-cartella.png) | ![Onboarding permessi](docs/screenshots/00b-onboarding-permessi.png) |

</details>

---

## Cosa fa

**Ascolta**
- Libreria con brani, album, EP, preferiti, "Più ascoltati" e suggerimenti calcolati localmente
- Ricerca istantanea per titolo, artista e album
- Scansione della musica già presente sul dispositivo
- Copertine e liste compatte, configurabili

**Scarica**
- Incolla un link di un brano o di una playlist
- Per le playlist scegli quali brani scaricare prima di avviare la coda
- Progresso in tempo reale, annulla e pulisci la coda
- Salvataggio nella cartella scelta tramite Storage Access Framework

**Riproduci**
- Mini player espandibile in stile Spotify / YouTube Music
- Copertina, seek, coda, brano successivo/precedente
- Shuffle, ripeti tutto e ripeti uno, preferiti
- Riproduzione in background con notifica e MediaSession

**Personalizza**
- Tema chiaro, scuro o di sistema
- Colori dell'app in rosso oppure Material You dinamici
- Aggiornamenti automatici dalle release GitHub, attivabili e disattivabili

---

## Installazione

Scarica l'APK della [ultima release](https://github.com/agentesocialista/Gramsci_musicdownloader/releases/latest) e installalo direttamente sul dispositivo.

- Package: `com.gramsci.app`
- Android 8.0 (API 26) o successivo
- APK firmato, adatto al sideload

Al primo avvio l'app chiede tre cose: la cartella in cui salvare la musica (obbligatoria), i permessi per scaricare e riprodurre a schermo spento (obbligatori) e l'aspetto (opzionale).

---

## Aggiornamenti

All'apertura Gramsci controlla la release più recente del repository e, se è più nuova della versione installata, propone il download e l'installazione dell'APK. Il controllo può essere disattivato da **Impostazioni → Aggiornamenti → Controlla all'avvio**, dove è anche possibile cambiare il repository (`owner/repo`).

---

## Costruito con

| | |
|---|---|
| Linguaggio | Kotlin |
| UI | Jetpack Compose, Material 3 |
| Audio | Media3 / ExoPlayer |
| Dati | Room, DataStore |
| Download | Chaquopy + `yt-dlp` |
| File | Storage Access Framework |

---

## Sviluppo

Il progetto usa Gradle con JDK 17 e Android SDK 35. Se non sono presenti a livello di sistema:

```bash
export JAVA_HOME=/path/to/jdk17
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew assembleRelease --no-daemon
```

L'APK viene generato in `app/build/outputs/apk/release/app-release.apk`.

Struttura del sorgente:

```
app/src/main/python     wrapper yt-dlp (probe, download, progresso)
app/src/main/java/.../python    bridge Chaquopy
app/src/main/java/.../data      Room, DataStore, SAF, MediaStore
app/src/main/java/.../download  coda download e foreground service
app/src/main/java/.../player    MediaSessionService e ViewModel
app/src/main/java/.../ui        onboarding, schede, player, impostazioni
app/src/main/java/.../update    controllo release GitHub
```

---

## Stato

Versione corrente: **0.1.1** ( corregge il pulsante "Ignora ottimizzazione batteria" ). Collaudata su Waydroid (Android 13 x86_64): onboarding, download fino al completamento senza crash, salvataggio nella cartella Musica, libreria, riproduzione Media3, player espanso, scansione dei file presenti, controllo aggiornamenti e dialog "Ignora ottimizzazione batteria" (con fallback alla lista completa per le ROM che non supportano il dialog diretto).

Da verificare su dispositivo fisico: riproduzione a schermo spento per sessioni lunghe, provider SAF su SD card, eventuali variazioni dei formati audio di YouTube.
