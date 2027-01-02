# Changelog

## [1.6.1] - 2027-01-02

- Interfaccia ibrida approvata da Davide (la card "Cosa vuoi fare?"
  di v1.6.0 occupava troppo schermo e la waveform non si vedeva):
  in Editor barra sottile sezione/stato con pulsante "Sezioni"
  collassabile e waveform massima subito sotto, transport sempre
  visibile sopra la navbar; nelle altre sezioni stato in una riga
  scorribile e chip piccoli scorrevoli. Header una riga, etichette
  intere, Annulla/Ripristina sotto l'onda, nessuna funzione rimossa.


## [1.6.0] - 2027-01-02

- Interfaccia "Cosa vuoi fare?" (piano UI suite): stato in testa
  sempre visibile e una sezione alla volta — Editor (prima
  schermata, con Consigli/Modifica/Effetti/Silenzi/Analisi/
  Cronologia), Strumenti, Allinea base e voce, Progetti, Export.
  Nessuna funzione rimossa; stato e campi conservati cambiando
  sezione; etichette intere, insets navbar, ingranaggio in header.


## [1.5.3] - 2026-12-31

- Pannello rapido: pressione lunga sull'ingranaggio in intestazione
  apre tema Chiaro/Scuro/Sistema, animazioni on/off +
  Morbido/Fluido/Vivace e i 4 sfondi con anteprima, con effetto
  immediato restando nell'editor (waveform, riproduzione e
  registrazione intatte). Chiusura con tocco fuori, trascino in
  giù o Indietro; suggerimento una tantum; tocco singolo invariato
  verso Aspetto completo.


## [1.5.2] - 2026-12-31

- Corretta la regressione SuiteMotion all'apertura: il progresso di
  transizione della prima schermata partiva da 1 e, non cambiando la
  chiave iniziale, non veniva mai animato a 0; il contenuto restava
  traslato a destra e tagliato fuori schermo.
- Ora la prima schermata parte già assestata
  (`INITIAL_SCREEN_PROGRESS = 0f`), con test di regressione dedicato.
- Stessa firma e package, aggiornamento diretto sopra la v1.5.1 con
  dati e preferenze preservati.


## [1.5.1] - 2026-12-31

- Nuova icona launcher adattiva con l'artwork suite approvato
  (waveform luminosa con forbici su navy glossy), a tutto campo nel
  layer 108dp; maschere tonda/squircle/quadrata verificate.
  L'artwork PNG resta fuori dallo snapshot sorgente come binario:
  vedi ASSETS.md per percorso e SHA-256.
- Solo icona: nessuna funzione, dato o permesso cambiato; stessa
  firma e package, aggiornamento diretto sopra la v1.5.0.


## [1.5.0] - 2026-12-31

- SuiteMotion: animazioni interfaccia a molla con taratura Fluido
  predefinita (preset Morbido/Fluido/Vivace e interruttore in
  Aspetto, scala animazioni di sistema rispettata, pre-riscaldamento
  anti-laggata al primo tocco).
- Pressione a molla con respiro su pulsanti, chip, icone e righe;
  barra delle 10 sezioni editor con indicatore a pillola che scorre
  e si allunga (etichette intere, sezione scelta portata in vista);
  transizione del pannello sezione ed espansione card a molla.
- Sfondo Cerchi ridisegnato in Canvas (stato letto in fase di
  disegno, niente blur a ogni frame) e sfondo animato in pausa
  automatica durante riproduzione, registrazione ed elaborazione.
- Volutamente non animati: waveform, playhead, selezione, meter e
  transport durante riproduzione/registrazione. Nessuna funzione,
  icona o dato cambiato; stessa firma e package, aggiornamento
  diretto sopra la v1.4.4.


## [1.4.4] - 2026-12-25

- Round-trip stem VoceLibera: import stem sincronizzato con extra
  suite (STEM_ID/STEM_LABEL/PROJECT_TOKEN/RETURN_PACKAGE), card stem
  con avviso disallineamento se durata/sample rate cambiano.
- Preset "Migliora strumento" con anteprima Prima/Dopo: DSP locale
  (declip condizionato, denoise controllato, EQ leggera per stem,
  compressore dolce, guadagno prudente, limiter -1 dB), stessa
  durata/sample rate/canali, annullabile.
- "Rimanda a VoceLibera": WAV con stesso contratto extra, errore
  chiaro se VoceLibera assente. Nessun peso di modelli di terzi.


## [1.4.3] - 2026-12-24

- Aggiornamenti OTA: sezione Aggiornamenti in Aspetto, controllo manuale via update.json, download con verifica SHA-256/package/firma e conferma Android (niente installazione silenziosa).


## [1.4.2] - 2026-12-21

- Prima pubblicazione pubblica del codice sorgente su GitHub.
- Repository pubblicato con licenza GPL-3.0.
- Le prossime versioni saranno aggiunte qui a ogni aggiornamento.
