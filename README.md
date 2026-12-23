<p align="center">
  <img src="docs/assets/banner.svg" alt="BedrockBridge: un ponte di blocchi tra console, telefono e server" width="100%">
</p>

<p align="center">
  <img alt="Stato: in prova" src="https://img.shields.io/badge/stato-in_prova-ffb36b?style=flat-square">
  <img alt="Core in Rust" src="https://img.shields.io/badge/core-Rust-39465a?style=flat-square&logo=rust&logoColor=white">
  <img alt="Android con Jetpack Compose" src="https://img.shields.io/badge/Android-Jetpack_Compose-39465a?style=flat-square&logo=jetpackcompose&logoColor=white">
  <img alt="iOS con SwiftUI" src="https://img.shields.io/badge/iOS-SwiftUI-39465a?style=flat-square&logo=swift&logoColor=white">
</p>

<p align="center">
  <a href="#come-funziona">Come funziona</a> ·
  <a href="#cosa-serve">Cosa serve</a> ·
  <a href="#architettura">Architettura</a> ·
  <a href="#tabella-di-marcia">Tabella di marcia</a> ·
  <a href="docs/PIANO.md">Piano</a> ·
  <a href="docs/PROTOCOLLO.md">Protocollo</a>
</p>

---

Le console non permettono di aggiungere un server Minecraft Bedrock scrivendone l'indirizzo.
**BedrockBridge** trasforma il telefono nel pezzo mancante: annuncia il tuo server sulla rete di casa,
la console lo vede tra le partite LAN e tu entri.

Niente pubblicità, niente tracciamento, niente DNS da cambiare sulla console.

> [!IMPORTANT]
> La versione di prova per Android **ha funzionato su una Xbox vera**: un primo test, su un solo server.
> Non c'è ancora una release. Cosa è già pronto lo dice la [tabella di marcia](#tabella-di-marcia).

## Com'è fatta

Il ponte si costruisce davvero: la parte destra quando il server risponde, la sinistra quando la console trova il
telefono. A ponte finito, la console passa.

<p align="center">
  <img src="docs/assets/ponte.gif" alt="Il ponte si completa man mano che server e console vengono trovati" width="396">
</p>

<p align="center">
  <img src="docs/assets/android-inizio.png" alt="Schermata iniziale con l'indirizzo del server e i server recenti" width="24%">
  <img src="docs/assets/android-attesa.png" alt="Il server risponde e l'app aspetta la console" width="24%">
  <img src="docs/assets/android-ingresso.png" alt="La console sta entrando" width="24%">
  <img src="docs/assets/android-trasferita.png" alt="La console è stata mandata al server" width="24%">
</p>

## Perché adesso

Il 27 ottobre 2026 Minecraft **26.60** ha tolto dal gioco RakNet, il protocollo usato da sempre per trovare le
partite in rete locale. Gli strumenti che parlano solo RakNet non compaiono più nella lista.

| | Prima | Dalla 26.60 | Dalla 26.70 |
|---|---|---|---|
| **Ricerca in LAN** | RakNet, UDP 19132 | NetherNet, UDP 7551 | come 26.60, con conferma di ricezione |
| **Partita** | RakNet | WebRTC (ICE, DTLS, SCTP) | WebRTC |
| **Ingresso in un server** | UDP | HTTP o HTTPS, poi WebRTC | su Xbox **solo HTTPS** con certificato valido |

BedrockBridge nasce direttamente su NetherNet, senza eredità RakNet.

## Come funziona

```mermaid
sequenceDiagram
    autonumber
    participant X as Console
    participant B as BedrockBridge
    participant S as Server
    B->>S: Come ti chiami? Quanti giocatori?
    S-->>B: Nome, versione, 3/20
    X->>B: C'è qualcuno in LAN? (UDP 7551)
    B-->>X: Sì, ecco il server
    X->>B: Entro
    B-->>X: Transfer: vai a play.esempio.it
    X->>S: Mi collego con il mio account
    Note over X,S: Da qui il telefono non serve più
```

La console entra per un istante in un mondo vuoto creato dal telefono, che la trasferisce subito al server vero.
L'accesso avviene direttamente tra console e server: l'app non vede né chiede la password o l'account.

## Cosa serve

Un indirizzo e una porta. Nient'altro: niente DNS da cambiare, niente domini, niente impostazioni sulla console.

1. Scrivi l'indirizzo del server e premi **Avvia**.
2. Sulla console apri la lista delle partite LAN ed entra.
3. Quando sei nel server puoi chiudere l'app.

Dalla 26.70 la Xbox accetta solo server raggiungibili in **HTTPS**, e molti non lo sono. Per questi l'app userà un
piccolo servizio di collegamento, che passa alla console i dati per connettersi e poi si toglie di mezzo. La partita
non ci passa mai. È la parte ancora da dimostrare: il [piano](docs/PIANO.md#server-senza-https) dice come.

## Architettura

Tutta la logica sta in un unico core Rust. Le app sono solo interfaccia.

```mermaid
flowchart TB
    subgraph UI["Interfacce"]
        A["Android<br/>Kotlin + Jetpack Compose"]
        I["iOS<br/>Swift + SwiftUI"]
        C["CLI<br/>macOS, Linux, Windows"]
    end
    F["bridge-ffi<br/>UniFFI"]
    subgraph CORE["bridge-core (Rust)"]
        D["Scoperta LAN"]
        N["Sessione NetherNet"]
        H["Handshake e Transfer"]
        P["Stato dei server"]
    end
    A --> F
    I --> F
    F --> CORE
    C --> CORE
    R["Servizio di collegamento<br/>(solo server senza HTTPS)"]
    CORE -.-> R
```

```text
BedrockBridge/
├── crates/
│   ├── bridge-core/   rete e protocollo
│   ├── bridge-ffi/    ponte verso Kotlin e Swift
│   └── bridge-cli/    la stessa logica da terminale
├── android/           app Jetpack Compose
├── ios/               app SwiftUI
└── docs/              piano e note di protocollo
```

## Compilare

Servono Rust, un JDK 21, l'SDK Android con NDK `28.2.13676358` e [`cargo-ndk`](https://github.com/bbqsrc/cargo-ndk).

```bash
cd android && ./gradlew assembleRelease
```

L'APK finisce in `android/app/build/outputs/apk/release/`. Gradle compila anche il core Rust e genera il codice Kotlin
che lo chiama.

```bash
cargo test                                          # core, con una console simulata
cargo run -p bridge-cli -- start play.esempio.it    # la stessa logica, da terminale
```

## Compatibilità prevista

| | Obiettivo | Note |
|---|---|---|
| **Xbox** | Prima console supportata | Con la 26.70 serve HTTPS, del server o del servizio di collegamento |
| **PlayStation, Switch** | Dopo Xbox | Stesso meccanismo LAN, da provare su console vere |
| **Android** | Telefono di riferimento | Distribuito come APK |
| **iPhone** | Da confermare | Senza account Apple a pagamento iOS non riceve i broadcast della console: [dettagli](docs/PIANO.md#iphone-senza-account-a-pagamento) |
| **Mac, Linux, Windows** | Da terminale | Utile anche come alternativa all'iPhone |

Server: Bedrock Dedicated Server e Geyser con NetherNet attivo. I Realms non sono previsti.

## Tabella di marcia

- [x] Ricerca sul protocollo e piano
- [x] **1 · Core Rust** con test automatici e una console simulata
- [ ] **0 · Prova sul campo**: da Android si entra; restano iPhone e server senza HTTPS ([istruzioni](docs/PROVA.md))
- [ ] **2 · App Android**: funziona, l'interfaccia si sta ridisegnando
- [ ] **3 · App iOS**
- [ ] **4 · Server senza HTTPS**
- [ ] **5 · Rifinitura e apertura del codice**

Cosa contiene ogni fase e quando si può dire finita: [docs/PIANO.md](docs/PIANO.md).

## Privacy

Nessun account, nessuna statistica, nessun servizio pubblicitario. L'elenco dei server resta sul telefono e l'app
parla solo con la tua rete locale e con i server che aggiungi tu. L'unica eccezione prevista è il servizio di
collegamento, usato solo per i server senza HTTPS: vede l'indirizzo del server, non la partita.

## Ringraziamenti

Questo progetto si appoggia al lavoro di chi ha studiato NetherNet in pubblico:
[Mojang/bedrock-protocol-docs](https://github.com/Mojang/bedrock-protocol-docs),
[df-mc/nethernet-spec](https://github.com/df-mc/nethernet-spec),
[bedrock-crustaceans/nethernet](https://github.com/bedrock-crustaceans/nethernet) e
[FlowLabsWorks/NetherNetProxy](https://github.com/FlowLabsWorks/NetherNetProxy).
L'idea viene da BedrockTogether, [BedrockConnect](https://github.com/Pugmatt/BedrockConnect) e
[phantom](https://github.com/jhead/phantom).

## Licenza

Non ancora scelta: per ora tutti i diritti sono riservati. Verrà decisa prima di rendere pubblico il codice.

---

<sub>Progetto indipendente, non affiliato a Mojang Studios, Microsoft, Xbox, Sony o Nintendo. *Minecraft* è un marchio di Mojang Synergies AB.</sub>
