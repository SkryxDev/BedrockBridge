<p align="center">
  <img src="docs/assets/banner.svg" alt="BedrockBridge: un ponte di blocchi tra console, telefono e server" width="100%">
</p>

<p align="center">
  <img alt="Stato: in progettazione" src="https://img.shields.io/badge/stato-in_progettazione-ffb36b?style=flat-square">
  <img alt="Core in Rust" src="https://img.shields.io/badge/core-Rust-39465a?style=flat-square&logo=rust&logoColor=white">
  <img alt="Android con Jetpack Compose" src="https://img.shields.io/badge/Android-Jetpack_Compose-39465a?style=flat-square&logo=jetpackcompose&logoColor=white">
  <img alt="iOS con SwiftUI" src="https://img.shields.io/badge/iOS-SwiftUI-39465a?style=flat-square&logo=swift&logoColor=white">
</p>

<p align="center">
  <a href="#come-funziona">Come funziona</a> ·
  <a href="#le-tre-modalità">Modalità</a> ·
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
> Il progetto è in fase di progettazione: **non c'è ancora nulla da installare**.
> Quello che leggi qui descrive l'obiettivo. Cosa è già pronto lo dice la [tabella di marcia](#tabella-di-marcia).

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

## Le tre modalità

| Modalità | Quando serve | Il telefono durante la partita |
|---|---|---|
| **Diretta** | Il server accetta HTTPS | Libero |
| **Gateway** | Il server parla solo HTTP e la console pretende HTTPS | Libero |
| **Ponte** | Le altre due non bastano | Deve restare acceso, con l'app aperta |

L'app proverà a scegliere da sola la più semplice che funziona. *Diretta* segue una strada già collaudata da altri
progetti; *Gateway* e *Ponte* sono da dimostrare, e il [piano](docs/PIANO.md) dice come.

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
        G["Gateway e Ponte"]
        P["Stato dei server"]
    end
    A --> F
    I --> F
    F --> CORE
    C --> CORE
```

```text
BedrockBridge/
├── crates/
│   ├── bridge-core/   rete, protocollo, modalità
│   ├── bridge-ffi/    ponte verso Kotlin e Swift
│   └── bridge-cli/    la stessa logica da terminale
├── android/           app Jetpack Compose
├── ios/               app SwiftUI
└── docs/              piano e note di protocollo
```

## Compatibilità prevista

| | Obiettivo | Note |
|---|---|---|
| **Xbox** | Prima console supportata | Con la 26.70 serve HTTPS sul server o il gateway |
| **PlayStation, Switch** | Dopo Xbox | Stesso meccanismo LAN, da provare su console vere |
| **Android** | Telefono di riferimento | Distribuito come APK |
| **iPhone** | Da confermare | Senza account Apple a pagamento iOS non riceve i broadcast della console: [dettagli](docs/PIANO.md#iphone-senza-account-a-pagamento) |
| **Mac, Linux, Windows** | Da terminale | Utile anche come alternativa all'iPhone |

Server: Bedrock Dedicated Server e Geyser con NetherNet attivo. I Realms non sono previsti.

## Tabella di marcia

- [x] Ricerca sul protocollo e piano
- [ ] **0 · Prova sul campo** con una Xbox vera, dal Mac
- [ ] **1 · Core Rust** con test automatici
- [ ] **2 · App Android**, prima versione usabile
- [ ] **3 · App iOS**
- [ ] **4 · Gateway e Ponte**
- [ ] **5 · Rifinitura e apertura del codice**

Cosa contiene ogni fase e quando si può dire finita: [docs/PIANO.md](docs/PIANO.md).

## Privacy

Nessun account, nessuna statistica, nessun servizio pubblicitario. L'elenco dei server resta sul telefono e l'app
parla solo con la tua rete locale e con i server che aggiungi tu. Se una modalità avrà bisogno di altro, sarà
spenta di default e spiegata prima di attivarla.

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
