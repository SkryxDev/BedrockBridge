<p align="center">
  <img src="docs/assets/banner-it.svg" alt="BedrockBridge: un ponte di blocchi tra console, telefono e server" width="100%">
</p>

<p align="center">
  <img alt="Stato: beta" src="https://img.shields.io/badge/stato-beta-ffb36b?style=flat-square">
  <img alt="Core in Rust" src="https://img.shields.io/badge/core-Rust-39465a?style=flat-square&logo=rust&logoColor=white">
  <img alt="Android con Jetpack Compose" src="https://img.shields.io/badge/Android-Jetpack_Compose-39465a?style=flat-square&logo=jetpackcompose&logoColor=white">
  <img alt="iOS con SwiftUI" src="https://img.shields.io/badge/iOS-SwiftUI-39465a?style=flat-square&logo=swift&logoColor=white">
  <img alt="Licenza: GPL 3.0" src="https://img.shields.io/badge/licenza-GPL_3.0-39465a?style=flat-square">
</p>

<p align="center">
  <a href="#perché-esiste">Perché esiste</a> ·
  <a href="#come-funziona">Come funziona</a> ·
  <a href="#come-si-usa">Come si usa</a> ·
  <a href="#a-che-punto-è">A che punto è</a> ·
  <a href="README.md">🇬🇧 English</a>
</p>

---

Le console non permettono di aggiungere un server Minecraft Bedrock scrivendone l'indirizzo. **BedrockBridge**
trasforma il telefono nel pezzo mancante: annuncia il tuo server sulla rete di casa, la console lo trova tra le partite
LAN e tu entri.

Niente pubblicità, niente tracciamento, niente DNS da cambiare sulla console.

<p align="center">
  <img src="docs/assets/screens-it.png" alt="La lista dei server, il pannello di play, la scelta della console e un server condiviso con un codice QR" width="100%">
  <br><em>Android</em>
</p>

<p align="center">
  <img src="docs/assets/iphone-it.png" alt="L'app su un iPhone 17 Pro: la lista dei server, l'attesa della console, la console mandata sul server e gli sfondi" width="100%">
  <br><em>iPhone</em>
</p>

## Perché esiste

Ho sempre avuto amici che giocano con me da Bedrock, e sempre con lo stesso problema: far entrare la loro console nel
mio server. Le app per farlo ci sono, ma quelle che abbiamo usato erano piene di pubblicità e telemetria, e pure
brutte. Ogni volta, per giocare insieme, se ne andavano cinque minuti solo tra pubblicità e altro.

Allora me ne sono fatta una io. BedrockBridge fa una cosa sola, la fa in fretta ed è bella da vedere: la apri, premi
play e i tuoi amici sono dentro. È open source, così chiunque può controllare che dentro non ci sia altro.

## Come funziona

1. L'app chiede al server come si chiama e quanti giocatori ha.
2. Quando la console cerca partite sulla rete di casa, il telefono risponde: «eccone una».
3. La console entra per un istante in un mondo vuoto creato dal telefono, che la manda subito al server vero.

Da lì in poi il telefono non serve più. L'accesso avviene direttamente tra console e server: l'app non vede né chiede
la password o l'account.

<p align="center">
  <img src="docs/assets/bridge.gif" alt="Il ponte si completa man mano che server e console vengono trovati" width="396">
</p>

Il ponte nell'app si costruisce davvero: la metà destra quando il server risponde, la sinistra quando la console trova
il telefono. A ponte finito, la console passa.

## Come si usa

Serve l'indirizzo, e la porta se non è la solita 19132. Nient'altro.

1. Aggiungi un server con **+**. Nome e giocatori compaiono da soli.
2. Premi **play** e sulla console apri la lista delle partite LAN.
3. Entra. Quando sei nel server puoi chiudere l'app.

**Per installarla:** su Android apri l'APK, su iPhone segui la [guida con iloader](docs/IPHONE.it.md).

### Cos'altro fa

- **La tua console.** Xbox, PlayStation o Nintendo Switch: ne scegli una e l'app parla della tua. Il ponte funziona con
  tutte.
- **Condividere un server.** Lo tieni premuto e scegli *Condividi*: il tuo amico inquadra il codice QR o apre il link
  che gli mandi.
- **Partire dalla schermata Home.** Tieni premuta l'icona dell'app per trovare i tuoi primi server. Su Android un
  server può avere un'icona tutta sua.
- **La lista come vuoi tu.** Trascini un server per spostarlo. Lo tieni premuto per modificarlo, toglierlo o cambiargli
  sfondo, con uno dei dieci paesaggi o con una tua foto.
- **Aggiornamenti.** L'app ti dice quando esce una versione nuova. Su Android la scarica e la installa anche.
- **Per tutti.** Italiano e inglese, secondo la lingua del telefono. Testi molto grandi, lettori di schermo e tablet.

### Cosa funziona con cosa

| | Stato | Note |
|---|---|---|
| **Xbox** | ✅ Funziona | Provata su una Xbox vera con Minecraft 26.71 |
| **PlayStation** | Da provare | Stesso meccanismo LAN, da Minecraft 26.60 |
| **Nintendo Switch** | Da provare | Stesso meccanismo LAN, da Minecraft 26.70 |
| **Android** | ✅ Funziona | Da Android 8 in poi, telefoni e tablet, come APK |
| **iPhone** | Funziona sul simulatore | Si [installa a mano](docs/IPHONE.it.md) come IPA. Con una console vera non è ancora stato provato: [cosa può cambiare](docs/PLAN.md#iphone-without-a-paid-account) (in inglese) |
| **Mac, Linux, Windows** | Da terminale | Stesso core, senza interfaccia |

Server: Bedrock Dedicated Server e Geyser con NetherNet attivo. Ha funzionato anche uno senza HTTPS, che
[secondo altri](docs/PROTOCOL.md#5-https-from-2670) la Xbox potrebbe rifiutare. I Realms non sono previsti.

## A che punto è

- [x] Ricerca sul protocollo e [piano](docs/PLAN.md)
- [x] Core Rust, con test automatici e una console simulata
- [x] Prova sul campo: una Xbox vera è entrata nel server da Android
- [x] Server senza HTTPS: si entra con Minecraft 26.71, sull'unico server provato finora
- [x] App Android
- [x] App iOS, sul simulatore
- [x] Scelta della console, condivisione, scorciatoie, aggiornamenti da dentro l'app
- [ ] iPhone con una console vera
- [ ] PlayStation e Switch
- [ ] Prima release pubblica

Architettura, istruzioni per compilare e note di protocollo sono nel [README inglese](README.md#architecture). Se vuoi
dare una mano, parti da [CONTRIBUTING.md](CONTRIBUTING.md) (in inglese): la cosa più utile è una prova con una console
che non abbiamo.

## Privacy

Nessun account, nessuna statistica, nessuna pubblicità. L'elenco dei server resta sul telefono. L'app parla con la tua
rete locale, con i server che aggiungi tu e, quando la apri, con GitHub per sapere se è uscita una versione nuova.
Quest'ultima cosa si può spegnere dalle impostazioni.

Un link condiviso porta l'indirizzo del server dopo un `#`, una parte che i browser non inviano: la pagina che lo apre
non dice né a GitHub né a noi di quale server si tratta.

## Licenza

[GPL 3.0](LICENSE), creata da [SkryxDev](https://github.com/SkryxDev). Puoi usarla, studiarla e modificarla; se
distribuisci una versione modificata, anche il suo codice deve restare aperto. Il codice di terzi è elencato in
[THIRD_PARTY.md](THIRD_PARTY.md).

---

<sub>Progetto indipendente, non affiliato a Mojang Studios, Microsoft, Xbox, Sony o Nintendo. *Minecraft* è un marchio di Mojang Synergies AB.</sub>
