# Piano

Proposta del 23 dicembre 2026. Il principio è uno: **prima dimostrare su una Xbox vera ciò che può non funzionare,
poi costruire le app**.

## Decisioni prese

| Tema | Scelta |
|---|---|
| Prima console | Xbox |
| Server | Sia quelli che gestiamo noi sia quelli di altri |
| Distribuzione | Privata: APK per Android, installazione manuale su iPhone |
| Codice | Privato adesso, aperto quando funziona |
| Core | Rust, condiviso da tutte le app |
| Android | Kotlin con Jetpack Compose |
| iOS | Swift con SwiftUI |
| Collegamento Rust con Kotlin e Swift | UniFFI, che genera il codice per entrambi |
| RakNet | Non supportato: dalla 26.60 nessun client lo usa |
| Esperienza | Come BedrockTogether: indirizzo, Avvia, entri. Niente DNS, domini o configurazioni per chi la usa |

## Fase 0 · Prova sul campo

Un'app Android di prova, installata sul telefono di un amico che ha la Xbox. Le istruzioni per chi prova sono in
[PROVA.md](PROVA.md). Quattro domande:

1. **Il server compare** nella lista LAN della Xbox?
2. **Il Transfer funziona** verso un server con HTTPS?
3. **L'iPhone ha una possibilità?** Una versione apposta ignora i broadcast e scrive direttamente all'indirizzo della Xbox. Se
   il server compare lo stesso, la stessa tecnica può funzionare su iPhone.
4. **Come si entra in un server senza HTTPS?** Si prova un servizio di collegamento davanti a un server che parla solo
   HTTP.

**Risposte 1 e 2: sì.** Il 23 dicembre 2026, con l'APK di prova su Android, una Xbox vera ha trovato il telefono ed è
entrata sul server Coral. Resta da sapere se quel server ha HTTPS e con quale versione di Minecraft è stata fatta la prova.
Le domande 3 e 4 sono ancora aperte.

*Finita quando* le quattro risposte sono scritte in [PROTOCOLLO.md](PROTOCOLLO.md). Se la 1 o la 2 falliscono, il piano
va rivisto prima di proseguire.

## Fase 1 · Core Rust

- Scoperta LAN, compresi i messaggi con conferma della 26.70
- Sessione NetherNet, mini server e Transfer
- Stato dei server (`GET /v1/join`), anche più server insieme
- Errori spiegati in modo comprensibile, non codici numerici
- Compilazione per Android e iOS

*Finita quando* i test passano senza console, su pacchetti registrati, e il programma da terminale usa solo il core.

## Fase 2 · App Android

- Elenco dei server con nome, giocatori e stato in tempo reale
- Aggiunta e modifica, con verifica immediata dell'indirizzo
- Pulsante Avvia e indicazione chiara di cosa fare sulla console
- Servizio in primo piano, così il sistema non chiude l'app mentre aspetta la console
- Diagnosi quando qualcosa non va: Wi-Fi sbagliato, server spento, HTTPS mancante

*Finita quando* un amico installa l'APK ed entra nel server dalla Xbox senza aiuto. **È la prima versione usabile.**

## Fase 3 · App iOS

Stesse schermate in SwiftUI, sviluppate sul simulatore. Quanto funzionerà su un iPhone vero dipende dalla prova 3.

*Finita quando* le schermate sono complete sul simulatore e il comportamento su iPhone è verificato e documentato.

## Fase 4 · Server senza HTTPS

Rendere automatico ciò che la prova 4 avrà dimostrato: l'app verifica il server e, se manca HTTPS, usa il servizio di
collegamento senza chiedere nulla.

*Finita quando* basta l'indirizzo per entrare in un server che parla solo HTTP, oppure l'app spiega perché non si può.

## Fase 5 · Rifinitura e apertura

Traduzioni, accessibilità, APK firmato con una chiave definitiva, licenza, revisione della cronologia git prima di
rendere pubblica la repo.

## Rischi

| Rischio | Peso | Come lo affrontiamo |
|---|---|---|
| iPhone non riceve i broadcast | Alto | Prova 3 della fase 0; in alternativa Android o Mac |
| Xbox pretende HTTPS | Alto | Servizio di collegamento, da dimostrare nella fase 0 |
| Un aggiornamento di Minecraft rompe tutto | Medio | Protocollo isolato nel core, test su pacchetti registrati, controllo delle [note Mojang](https://github.com/Mojang/bedrock-protocol-docs) |
| La libreria `nethernet` è giovane | Medio | Versione bloccata; correzioni nostre proposte al progetto originale |

## Server senza HTTPS

Dopo il trasferimento la Xbox 26.70 chiama il server in HTTPS e pretende un certificato valido, che i server privati di
solito non hanno. BedrockTogether chiede comunque solo indirizzo e porta, e la sua [informativa][bt-privacy] cita un
servizio di segnalazione ospitato su Cloudflare che vede l'indirizzo del server. Ne deduciamo che faccia così:

```text
Xbox ──HTTPS──▶ servizio di collegamento ──HTTP──▶ server      solo i dati per connettersi
Xbox ◀════════════════ WebRTC ═══════════════▶ server          la partita, diretta
```

L'idea regge sulla carta perché l'identità del giocatore è legata al suo certificato DTLS, non a chi trasporta il
messaggio: il servizio lo consegna intatto. Un servizio del genere può stare su un indirizzo gratuito già dotato di
HTTPS, quindi nemmeno a noi serve un dominio.

**Perché non un ponte sul telefono.** Far passare tutta la partita dal telefono sembrava l'alternativa naturale, ma chi
entra dalla LAN non presenta la propria identità, e i server con l'autenticazione attiva lo respingono.

## iPhone senza account a pagamento

**Installare l'app a mano funziona.** Con un account Apple gratuito valgono i [limiti ufficiali][apple-free]: il profilo
scade dopo 7 giorni e l'app va reinstallata, con al massimo 3 app per dispositivo.

**Il problema è la rete.** La console cerca le partite con un broadcast, e su iOS per riceverlo serve il permesso
[`com.apple.developer.networking.multicast`][apple-multicast], che Apple concede su richiesta. Nessuna pagina
ufficiale letta finora dice in modo esplicito se un account gratuito possa averlo: pianifichiamo come se fosse no.
Senza, l'app si apre ma la console non vede il server. Il simulatore non segnala il problema, quindi vederla
funzionare lì non basta.

Vie d'uscita, in ordine:

1. **Scrivere direttamente alla Xbox** (prova 3). iOS lo consente senza quel permesso ([tabella Apple][apple-tn]).
   Resta da capire se la Xbox accetta una risposta che non ha chiesto.
2. **Annunciare da un altro dispositivo**: un telefono Android, o il Mac con il programma da terminale.
3. **Account a pagamento** (99 $ l'anno) e richiesta del permesso.

## Distribuire l'APK agli amici

Oggi in Italia basta inviare il file. Google sta introducendo la [verifica degli sviluppatori][android-verifica]: già
attiva in quattro Paesi da settembre 2026, nel resto del mondo dal 2027, senza una data per l'Italia. Per chi
distribuisce a pochi amici esiste un profilo gratuito fino a 20 dispositivi.

## Release

Si compila sul Mac, senza GitHub Actions. La **0.1.0** esce come release su GitHub quando l'app convince, con l'APK
allegato. Prima serve una chiave di firma definitiva: chi ha installato una versione di prova dovrà disinstallarla.

## Cosa serve adesso

- [x] Un amico con Android e una Xbox aggiornata, sulla stessa rete
- [ ] La scelta tra le bozze della nuova interfaccia Android
- [ ] L'indirizzo di un server, meglio se uno con HTTPS e uno senza

[bt-privacy]: https://bedrocktogether.net/privacy/
[apple-free]: https://developer.apple.com/support/compare-memberships/
[apple-multicast]: https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.networking.multicast
[apple-tn]: https://developer.apple.com/documentation/technotes/tn3179-understanding-local-network-privacy
[android-verifica]: https://developer.android.com/developer-verification
