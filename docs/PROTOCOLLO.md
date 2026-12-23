# Note di protocollo

Appunti raccolti il 23 dicembre 2026. Nulla di quanto segue è stato ancora provato da noi: ogni punto riporta la
fonte, e le prove della fase 0 serviranno a confermarlo.

## Cosa è cambiato

| Versione | Data | Effetto | Fonte |
|---|---|---|---|
| 26.50 | settembre 2026 | NetherNet diventa il trasporto predefinito del server dedicato | [NetherNetProxy][nnp] |
| 26.60 | 27 ottobre 2026 | Il client non usa più RakNet, né per i server né per la LAN | [BedrockConnect #723][bc723], [Geyser #6853][g6853] |
| 26.70 | dicembre 2026 | Messaggi LAN con conferma; Xbox si collega ai server solo in HTTPS | [NetherNetProxy][nnp], [Cloudburst #117][cb117] |

Una cattura riportata in [Geyser #6853][g6853] mostra un client 26.60 per Windows che manda un broadcast di 64 byte
alla porta UDP 7551 ogni 2 secondi, e niente alla vecchia 19132.

## 1. Scoperta in LAN (UDP 7551)

La console manda una richiesta in broadcast, chi ospita risponde con la scheda del mondo. Ogni pacchetto è:

```text
HMAC-SHA256 (32 byte) || AES-256-ECB, PKCS#7 ( lunghezza u16 | tipo u16 | mittente u64 | versione u64 | corpo )
chiave = SHA-256( 0xdeadbeef come u64 little-endian )
```

| Tipo | Nome | Note |
|---|---|---|
| 0 | Richiesta | corpo vuoto |
| 1 | Risposta | scheda del mondo in esadecimale |
| 2 | Messaggio | segnalazione, massimo circa 1140 byte |
| 3 | Messaggio affidabile | dalla 26.70, ripetuto finché non arriva la conferma |
| 4 | Conferma | dalla 26.70, 42 byte in chiaro, 80 cifrati |

La conferma (tipo 4) scambia mittente e destinatario e ricopia sessione e numero di sequenza. Senza, la Switch
ripete la richiesta e chiude dopo circa tre secondi ([Cloudburst #117][cb117]).

## 2. Segnalazione

Testo semplice, `TIPO idConnessione dati`: `CONNECTREQUEST` porta l'offerta SDP, `CONNECTRESPONSE` la risposta,
`CANDIDATEADD` un candidato ICE, `CONNECTERROR` un errore.

Verso un server remoto si usa invece HTTP ([guida ufficiale Mojang][guida]):

- `GET /v1/join` restituisce nome, versione, giocatori. Serve anche a noi per compilare la scheda LAN.
- `POST /v1/join/{networkId}` scambia offerta e risposta SDP.

## 3. Sessione

WebRTC con due canali dati, `ReliableDataChannel` e `UnreliableDataChannel`. I messaggi grandi sono divisi in
segmenti, ciascuno con un byte iniziale che conta quelli rimanenti.

## 4. Identità: il vincolo che decide l'architettura

Quando entra in un **server remoto**, la console allega un'identità firmata e legata al certificato DTLS di *quella*
connessione. Quando entra in una partita **LAN** non la manda. Ne segue che:

- un semplice inoltro del traffico viene respinto dai server che la richiedono (`IDENTITY_NOT_ALLOWED`, codice 37, [NetherNetProxy][nnp]);
- l'identità non si può copiare né riutilizzare;
- con il pacchetto **Transfer** il problema sparisce, perché è la console a collegarsi al server.

Il Transfer viene ignorato se arriva prima che la console creda di essere in un mondo. Serve quindi un piccolo server
che reciti la sequenza iniziale, fino a `StartGame` e oltre ([dettagli][how]).

## 5. HTTPS dalla 26.70

Xbox 26.70, dopo il Transfer, contatta il server solo in HTTPS e rifiuta i certificati autofirmati. Lo riporta
[NetherNetProxy][nnp], e un utente ha risolto proprio aggiungendo un certificato a Geyser ([issue #12][nnp12]).
Per i server che gestiamo noi basta un certificato Let's Encrypt, con Caddy o nelle
[impostazioni di Geyser][geyser-https].

## Librerie Rust

[`nethernet`](https://crates.io/crates/nethernet) 0.1.1 (Apache-2.0) copre scoperta, segnalazione, ICE, DTLS, SCTP e
identità, senza dipendere da un runtime. Al 23 dicembre 2026 il ramo principale conosce solo i tipi 0, 1 e 2: per la
26.70 mancano il 3 e il 4. Esiste una [correzione in corso in un fork][fork], non ancora proposta al progetto.

[nnp]: https://github.com/FlowLabsWorks/NetherNetProxy
[nnp12]: https://github.com/FlowLabsWorks/NetherNetProxy/issues/12
[how]: https://github.com/FlowLabsWorks/NetherNetProxy/blob/main/docs/HOW-IT-WORKS.md
[cb117]: https://github.com/CloudburstMC/Network/issues/117
[g6853]: https://github.com/GeyserMC/Geyser/issues/6853
[bc723]: https://github.com/Pugmatt/BedrockConnect/issues/723
[guida]: https://github.com/Mojang/bedrock-protocol-docs/blob/main/additional_docs/NetherNetOnboardingGuide.md
[geyser-https]: https://geysermc.org/wiki/geyser/nethernet-https/
[fork]: https://github.com/michelbb/nethernet/tree/fix/1-reliable-lan-packets
