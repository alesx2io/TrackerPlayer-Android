# Ye Player: confronto iOS → Android

Elenco di tutte le funzioni aggiunte alla versione iOS e cosa diventano su Android.
Su Android si segue lo stile Google (Material 3 Expressive, Material You), non quello Apple.

Legenda: ✅ c'era già su Android · 🆕 aggiunta ora · 🔧 da fare in questo giro · ⛔ non ha senso su Android

## Tracker

| Funzione iOS | Android |
|---|---|
| Sezioni: schede scorrevoli, selettore compatto, pannello con tutte | ✅ |
| Nascondere e riordinare le sezioni (Modifica) | 🆕 pannello Sezioni → Modifica, e Impostazioni → Ye Player |
| Vista Album / Elenco per sezione | ✅ |
| Copertine da 1 a 5 per riga, quadrate e arrotondate | 🆕 menu ⋮ e Impostazioni |
| Barra di scorrimento veloce per era | 🆕 |
| Pagina dell'era immersiva o classica | 🆕 colori estratti con Palette (Material), sfumati su tutta la pagina |
| Margini del titolo e della didascalia dell'era | 🆕 |
| Badge e avanzamento del download nelle righe | ✅ |
| Menu sulla pressione lunga (riproduci, scarica, video, info, condividi) | 🆕 |
| Icone diverse per video, immagini, brano non disponibile | ✅ |
| Toccare un video apre subito il video | ✅ |
| Informazioni della versione (note, date, file, link) | ✅ dettagli che si aprono nella riga |
| Art, Tracklists, Groupbuys (+ Samples) | ✅ |
| Visualizzatore immagini con zoom e scorrimento | ✅ |
| Animazioni d'ingresso delle righe e delle copertine | ⛔ le liste Material non le usano e costano fluidità nello scorrimento |
| Ricerca nella sezione | ✅ |

## Player

| Funzione iOS | Android |
|---|---|
| Pulsanti in stile Apple Music | ⛔ su Android resta il player Material Expressive |
| Swipe in basso per chiudere, a destra/sinistra per cambiare brano | ✅ (PixelPlayer) |
| Informazioni della versione nel player (pulsante e menu) | 🆕 pulsante Info |
| Scorrere verso l'alto per arrivare alle informazioni | ⛔ su Android lo swipe verso l'alto sul player apre già la coda (gesto di PixelPlayer); le informazioni si aprono con il pulsante Info |
| Badge della qualità con dati a scelta (formato, frequenza, kbps) | 🆕 esteso l'"Info sul file audio" di PixelPlayer (Aspetto → In riproduzione) |
| Nascondere/mostrare i pulsanti del player | 🆕 Aspetto → In riproduzione: casuale, ripeti, preferiti, info, scarica |
| Pulsante Scarica nel player | 🆕 (spento di base) |
| Stili della barra di avanzamento | ✅ PixelPlayer ha già i suoi |
| Video che continua nel mini player | 🆕 Picture-in-Picture (equivalente Android) |
| Video in orizzontale | 🆕 |

## Aspetto

| Funzione iOS | Android |
|---|---|
| Colori dalla copertina in tutta l'app | ✅ "Usa i colori del brano in tutta l'app" |
| Copertine in bianco e nero → colore neutro | ✅ PixelPlayer usa già uno schema neutro |
| Colore scelto da te (predefiniti + selettore libero) | 🆕 integrato nella pagina Colori di PixelPlayer: fonte Copertina / Sistema / Manuale, e gli stili Material You (Tonal Spot, Vibrant, Expressive, Fruit Salad) valgono anche per il colore manuale |
| Liquid Glass, intensità e colore del vetro | ⛔ solo iOS |
| Stili delle barre (Apple Music, vetro, classico) | ⛔ solo iOS; su Android ci sono stile e angoli della barra |
| Sfondo animato dietro le pagine (seta, aurora, mesh, onde…) | ⛔ non è nello stile Material; il player ha già lo sfondo "lava lamp" |
| Foto come sfondo, editor, effetto prospettiva | ⛔ non è nello stile Material (si può fare a parte se lo vuoi) |
| Icona dell'app a scelta | ✅ su Android c'è l'icona a tema del sistema (segue i colori del telefono) |

## Schede e navigazione

| Funzione iOS | Android |
|---|---|
| Nascondere schede della barra (Home, Libreria, Cerca) | 🆕 Aspetto → Barra di navigazione |
| Solo icone / icone con nome | ✅ modalità compatta della barra |
| Ricerca in alto a destra | ⛔ su Android la ricerca è una scheda |
| Impostazioni come scheda | ⛔ su Android si aprono dalla Home, come PixelPlayer |

## App

| Funzione iOS | Android |
|---|---|
| Impostazioni Ye Player in un'unica pagina | 🆕 |
| Download: elenco, spazio, rimuovi tutti | ✅ Impostazioni → Download |
| Spazio e cache con svuotamento | 🆕 |
| Italiano e inglese secondo la lingua del telefono | 🆕 tutto il tracker |
| Versione allineata | 🆕 1.2.7 |
| Niente richieste di donazioni | 🆕 |
| Cache delle miniature su disco | ✅ Coil |
| Scorrimento fluido nelle griglie | ✅ liste lazy di Compose |

## Funzioni che si sovrappongono a PixelPlayer: cosa ho tenuto

| Area | PixelPlayer | Ye Player (iOS) | Scelta su Android |
|---|---|---|---|
| Colori | Colori di sistema, preset AMOLED, colori del brano in tutta l'app, stile della tavolozza | Colore dalla copertina o scelto da te, con selettore | Tengo tutto PixelPlayer e **aggiungo** il colore scelto nella stessa sezione |
| Qualità nel player | Interruttore "Info sul file audio" | Badge con dati a scelta | Tengo l'interruttore e **aggiungo** sotto la scelta dei dati |
| Barra in basso | Stile, modalità compatta, angoli | Schede nascoste, solo icone | Tengo le sue opzioni e **aggiungo** le schede da nascondere |
| Player | Player Material Expressive con sfondo animato | Player stile Apple Music | Tengo il player di PixelPlayer e **aggiungo** pulsanti a scelta, Info, Scarica |
| Download | Pagina Download | Pagina Download | Tengo quella di PixelPlayer |
| Cache | Limite della cache delle copertine (nella libreria, nascosta) | Spazio e cache | Uso la mia pagina in Impostazioni → Ye Player |
