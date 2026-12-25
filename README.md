# AudioLibera

Quinta app della suite di Davide: editor audio Android in stile Audacity,
gratuito, open source (GPL-3.0), tutto offline sul telefono.
Codice originale ispirato a progetti open source; nessun codice copiato
da Audacity/AudioMass.

Package `com.davide.audiolibera`, minSdk 26, targetSdk 35.

## Novità v1.4.4 — Round-trip stem VoceLibera

- Uno stem sincronizzato inviato da VoceLibera Strumenti (batteria,
  basso, altro, chitarra, pianoforte, voce, cori, base...) apre una
  card dedicata sopra le schede: titolo, metadati, progetto
  VoceLibera, durata/sample rate, avviso se tagli hanno cambiato la
  durata (sincronizzazione a rischio, dichiarato).
- Preset "Migliora strumento" con anteprima Prima/Dopo: DSP locale
  già presente (declip solo se c'è saturazione, denoise spettrale
  controllato max 3,5 dB saltato se non sicuro, EQ leggera per stem,
  compressore dolce, guadagno prudente — max +3 dB sugli stem deboli
  per non alzare gli artefatti — limiter −1 dB). Stessa durata,
  sample rate e canali; applicabile e annullabile. Nessun modello
  HTDemucs in app/sorgente: GPL-3.0 pulita.
- "Rimanda a VoceLibera": WAV 16 bit allo stesso sample rate, invio
  esplicito solo a VoceLibera con STEM_ID/STEM_LABEL/PROJECT_TOKEN,
  titolo e metadati intatti; errore chiaro se VoceLibera manca.
  Dettagli in CHANGELOG.md, test di logica in `tests/`.

## Novità v1.4.2 — Condividi app

- Aspetto (ingranaggio in header) > Condividi AudioLibera: invia l'APK
  installato (base + eventuali split insieme, dimensione e SHA-256
  copiabile) a un telefono senza app dal menu di sistema (Quick Share,
  Bluetooth o Wi-Fi Direct quando disponibili), salvalo in
  Download/AudioLibera (ZIP con LEGGIMI-installazione e SHA256SUMS se
  ci sono split) oppure mostra un QR locale temporaneo: stessa Wi-Fi
  o hotspot temporaneo, token casuale, scadenza 10 minuti, Ferma/
  Aggiorna indirizzo, conteggio download, ripresa Range.
- Requisiti ricevente: Android 8.0+, nessun modello da scaricare.
  Il permesso INTERNET serve solo al server locale del QR; editor,
  registrazione, media session ed export restano offline e invariati.
- "Le tue app" completa con KaraokeLibera (anche in `<queries>`).

## Novità v1.4.1 — Notifica/cuffie uscendo dall'app (audit)

- Cause trovate: `onStartCommand` poteva chiudere il servizio senza
  `startForeground()` (crash FGS Android 12+ a fine clip breve);
  audio avviato prima del servizio con fallimenti ingoiati in
  silenzio (anteprime async in background = audio senza notifica);
  permesso notifiche chiesto solo da alcuni percorsi e mai
  ripostata la notifica dopo la concessione; cuffie BT doppio
  tocco (next/previous) non gestite; swipe notifica in pausa =
  servizio zombie; richieste audio-focus duplicate mai abbandonate;
  worker player vecchio che azzerava lo stato della nuova
  riproduzione; rientro nell'app con editor vuoto.
- Ora: servizio foreground prima dell'audio (se non parte, niente
  audio zombie), `startForeground` sempre per primo, azioni
  -10s/Play-Pausa/+10s/Stop in notifica e lockscreen, skip
  next/previous cuffie mappati a ±10s, media button loggati,
  audio focus singolo con ducking/pausa/ripresa, pausa su
  scollegamento cuffie/BT (noisy + device callback), swipe
  notifica = Stop, timeout anti-zombie 30 min in pausa, log
  diagnostici chiari (permesso, canale, focus, azioni, lifecycle).
- Uscire dall'app non ferma la riproduzione: continua in
  background; rientrando l'editor ripristina la sessione.
- Registrazione in background: causa del "continua ma silenziosa"
  era MicRecorder posseduto dalla UI senza foreground service
  microfono — RECORD_AUDIO e' while-in-use, in background Android
  silenzia l'ingresso senza errori, e i chunk solo in RAM si
  perdevano allo swipe/kill. Ora RecordingHub possiede il recorder
  fuori dalla UI e RecordingService e' un FGS separato di tipo
  microphone (permessi FOREGROUND_SERVICE_MICROPHONE + WAKE_LOCK,
  RECORD_AUDIO concesso prima di startForeground, servizio prima
  del microfono: se non parte, niente registrazione silenziosa).
  Notifica con tempo/livelli e Pausa/Riprendi/Stop e salva,
  indicatore microfono di sistema, wake lock CPU (rilasciato in
  pausa utente, microfono davvero fermo), audio focus transient
  (non richiesto se la base AudioLibera sta suonando: overdub),
  pausa automatica senza silenzio registrato su interruzione
  focus o silencing di sistema (isClientSilenced) con ripresa
  automatica, log periodico frame/RMS/picco/sorgente/ingresso.
  Campioni su disco durante la presa (niente OOM su registrazioni
  lunghe, recupero dopo kill), Stop da editor o notifica salva
  sempre il progetto autosave, rientro sincronizzato (pannello,
  tempo, livelli, risultato), niente servizi zombie.

## Novità v1.4.0 — Strumenti (accompagnamento DSP, NON IA)

- Scheda Strumenti: analisi accordi/tonalità/BPM dalla base
  (cromagramma FFT, template triadi maggiori/minori, smoothing,
  profili Krumhansl), confidenza mostrata, avviso se bassa.
- Accordi correggibili uno a uno, tonalità manuale (traspone gli
  strumenti), BPM correggibile, trasposizione strumenti ±12 st.
- Sintesi wavetable originale: basso, piano ad armoniche smorzate
  (arpeggio), archi/pad detunati; stili Ballata/Pop/Morbido, on/off
  e volume per strumento, volume base, humanize leggero, headroom
  automatico anti-clipping dichiarato.
- Anteprima A/B (originale / con strumenti, sulla selezione se
  presente), Applica mix o solo strumenti, poi export esistente.
- Perché non IA: ricerca 2026-12-18 — MusicGen/JASCO pesi
  CC BY-NC 4.0 (JASCO clip 10 s, 400M-1B); Stable Audio Open pesi
  Stability Community License, gated, max 47 s da testo; ACE-Step
  (Apache-2.0/MIT) e YuE (Apache-2.0 v1) multi-GB, runtime GPU,
  nessun ONNX Android validato, generano brani interi non allineati
  alla base. Nessun modello validabile onestamente sul telefono in
  questa fase: DSP dichiarato, niente etichetta IA.
- Limiti: solo triadi maggiori/minori, 4/4 assunto, timbri semplici.
  KaraokeLibera live non toccata in questa fase (latenza/stream):
  arricchisci la base qui e inviala a KaraokeLibera.

## Novità v1.2 — Allinea base e voce

- Progetto a due tracce Voce + Base karaoke: waveform opache, volumi,
  mute/solo, offset trascinando la base o ±1/10/100 ms, anteprima mix
  in loop sull'entrata voce, undo/redo regolazioni, autosave progetto.
- Analisi locale DSP (niente internet/cloud): inizio canto, attacchi
  (flusso spettrale), sezioni, BPM, cross-correlazione residuo base
  nella registrazione, DTW su onset, envelope frasi. Propone 2-3
  allineamenti con affidabilità e spiegazione; decide l'orecchio.
- Adattamento tempo base senza cambio tonalità (WSOLA originale,
  ±12%), marcatori sezione con correzione deriva, riverbero voce
  preset Karaoke, export mix/tracce WAV/FLAC/MP3, invio suite.
- Limite onesto: voce pulita + arrangiamento molto diverso =
  candidati da ascoltare, non certezza automatica.

## Novità v1.1.1

- Fix contrasto schermata principale: velo nero sopra tema chiaro
  rimosso, card vetro più opache e leggibili, toolbar senza etichette
  tagliate.

## Funzioni v1.0/v1.1

- Importa WAV/MP3/FLAC/M4A/AAC/OGG (anche "Apri con"/condividi),
  decodifica PCM float; registra dal microfono con livello live,
  indicatore saturazione, AGC opzionale, guadagno ingresso.
- Waveform professionale su pannello opaco ad alto contrasto: zoom pinch
  e pulsanti, pan, righello tempi, scala dB, playhead, selezione con
  maniglie e tempi editabili al ms, zoom selezione/tutto, marcatori
  clipping rossi, minimappa, loop selezione, seek al tocco.
- Editing: taglia/copia/incolla, elimina, ritaglia, inserisci silenzio,
  silenzia, fade in/out con curve, guadagno, normalizza picco/RMS,
  rimuovi DC, inverti, velocità (resample, cambia pitch), undo/redo,
  progetti con autosave e riapertura.
- Silenzi: rilevamento soglia/durata regolabili, elenco tappabile, trim
  inizio/fine, accorcia interni con margine, gate dolce.
- Rumore: riduzione spettrale con profilo dalla selezione (stile
  Audacity), anteprima. Denoise IA DeepFilterNet3 (MIT/Apache-2.0)
  pianificato per la v1.1, NON incluso in v1.0.
- Clipping: rilevamento zone sature, riparazione per interpolazione
  cubica, soft limiter anti-saturazione.
- Effetti: EQ 5 bande, compressore, limiter, passa-alto, anteprime.
- Analisi: picco, RMS, LUFS approssimato dichiarato, crest, DC,
  clipping, spettro FFT opaco.
- Export in Download/AudioLibera + condivisione: WAV 16/24 bit e
  32 float, FLAC 16/24 lossless (encoder originale, frame verbatim),
  MP3 64–320 kbps CBR (jump3r/LAME LGPL-2.1), sample rate
  16/22.05/32/44.1/48 kHz (96 se sorgente), mono/stereo, dither TPDF.

## Design suite

Ingranaggio quadrato frosted Material You in basso a destra, 4 sfondi
(Minimale Pixel, Cerchi vetro, Tech geometrico, Stile PS2 nerd),
Chiaro/Scuro/Sistema, palette, back coerente, "Le tue app", log
copiabile, nessuna zona morta inferiore. Eccezione: waveform e spettro
su pannelli opachi senza trasparenze.

Fondamenta desktop (v1.1): activity ridimensionabile, nessuna
orientazione bloccata, configChanges gestiti senza perdere stato,
layout responsive a due colonne su finestre larghe (≥840dp, desktop
mode/TV), scorciatoie tastiera (Spazio, Ctrl+Z/Y/A, Canc, +/-).

## Limiti onesti

- Progetto in RAM float: consigliati file fino a ~20 minuti stereo.
- LUFS approssimato, non certificato EBU R128.
- FLAC verbatim: lossless ma file grandi (niente compressione).
- MP3 solo CBR in v1.0.
- Pitch separato dalla velocità non incluso.
- Declipping = ricostruzione stimata, non segnale originale.

## Build

Gradle offline con mirror locale (`~/workspace/local-maven`, incluso
jump3r 1.0.5 jar+pom da Maven Central, SHA-256
89a5894eee514f9e86a61f01d59b2665af6eddcc25b01accc86514bae16f0054).
Firma stabile fuori dal sorgente (`una cartella privata fuori dal repository/audiolibera.*`):
chi compila da sorgente deve usare la propria chiave.

## Licenze

AudioLibera GPL-3.0 (LICENSE). Terze parti in NOTICE: jump3r/LAME
LGPL-2.1, AndroidX/Compose Apache-2.0, Kotlin Apache-2.0.

## v1.1

- Redesign DAW funzionale: toolbar etichettata, Annulla/Ripristina grandi
  con nome modifica, Cronologia tappabile, confronto Prima/Dopo,
  transport fisso, modalità Cursore/Selezione, seek vero anche in
  riproduzione, pannello Consigli (analisi DSP locale dichiarata).
- Fix distorsione: overlap-add denoise senza padding esplodeva ai bordi
  (picco +38 dB); declip/EQ/guadagno oltre 0 dB senza limiter. Ora
  padding, crossfade selezione, anteprima identica al risultato,
  limiter di sicurezza -1 dB di default con avviso, preset sicuri.
- Riverbero algoritmico originale (preset Stanza/Sala/Chiesa/Karaoke/
  Voce calda) ed Eco/Delay con tap tempo e sync BPM, coda estendibile.
- Registrazione: selettore ingresso reale (telefono/USB/cablato/BT),
  UNPROCESSED, qualità massima negoziata, meter professionale con
  clip latch, guadagno manuale/automatico dolce/consigliato ibrido,
  protezione picchi look-ahead con trend detection, traccia sicurezza
  -12 dB. Guadagno digitale post-ADC dichiarato onestamente.
- Desktop/TV: layout largo con pannelli laterali, hover/right-click
  waveform, scorciatoie complete, focus D-pad sui controlli.

## Contratto intent suite (interconnessione app di Davide)

Le app della suite si scambiano audio così (riusabile da tutte):

- Action: `android.intent.action.SEND` (o `SEND_MULTIPLE`/`VIEW` in
  ricezione), mime `audio/*` (in ricezione anche `application/ogg` e
  `application/octet-stream` con sniffing del contenuto, per le note
  vocali WhatsApp `.opus` con mime generico).
- `EXTRA_STREAM`: URI `content://` da FileProvider con
  `FLAG_GRANT_READ_URI_PERMISSION`. Formato consigliato WAV 16 bit.
- Extra `com.davide.suite.ORIGIN`: nome app mittente (es.
  `"VoceLibera"`, `"AudioLibera"`).
- Extra `com.davide.suite.TITLE`: titolo da mostrare (es.
  `"Voce separata — Teorema"`).
- Invio diretto: `setPackage("com.davide.vocelibera")` /
  `com.davide.trascrivilibera` / `com.davide.audiolibera`; se l'app non
  è installata, dichiararlo e offrire la condivisione normale.
- In ricezione: copiare subito l'URI in cache (il permesso temporaneo
  scade), conservare nome originale, mai perdere modifiche non salvate
  (chiedere Nuovo/Sostituisci/Annulla), file extra in libreria.
- Stem sincronizzato VoceLibera -> AudioLibera (v1.4.4): oltre a
  ORIGIN/TITLE viaggiano `com.davide.suite.ARTIST`/`ALBUM`/`YEAR`/
  `TRACK`/`GENRE`/`COVER_URI` e `com.davide.suite.STEM_ID` (es.
  `batteria`, `basso`, `voce_strumenti`), `STEM_LABEL`,
  `PROJECT_TOKEN` (nome cartella progetto VoceLibera),
  `RETURN_PACKAGE` (`com.davide.vocelibera`). AudioLibera rimanda lo
  stem modificato con lo stesso contratto (`ORIGIN=AudioLibera`,
  stessi STEM_ID/PROJECT_TOKEN/metadati, più `DURATION_MS`), WAV
  16 bit a stessa durata/sample rate se non tagliato; durata cambiata
  dichiarata all'utente prima dell'invio.

## Pubblicazione GitHub

- Versione corrente: **1.4.4**
- Storico delle versioni: [CHANGELOG.md](CHANGELOG.md)
- Licenza: [GPL-3.0](LICENSE). Chi riusa o modifica il codice deve mantenere il progetto open source secondo i termini della licenza.
- La chiave di firma e le sue password non sono incluse: per compilare una release occorre configurare una propria firma in `keystore.properties` (file escluso da Git).
- Alcuni asset binari non sono inclusi nello snapshot sorgente: vedi [ASSETS.md](ASSETS.md).
