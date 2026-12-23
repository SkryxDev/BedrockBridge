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

## Fase 0 · Prova sul campo

Un programma Rust da terminale, lanciato dal Mac sulla stessa rete della Xbox. Quattro domande:

1. **Il server compare** nella lista LAN della Xbox?
2. **Il Transfer funziona** verso un server con HTTPS?
3. **L'iPhone ha una possibilità?** Il programma ignora i broadcast e scrive direttamente all'indirizzo della Xbox. Se
   il server compare lo stesso, la stessa tecnica può funzionare su iPhone.
4. **Il gateway regge?** Un piccolo inoltro HTTPS davanti a un server che parla solo HTTP.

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

## Fase 4 · Gateway e Ponte

- **Gateway:** dà un indirizzo HTTPS valido a un server che non lo ha. Inoltra solo la segnalazione, senza toccarla;
  la partita resta diretta tra console e server. Serve un nome di dominio, anche gratuito.
- **Ponte:** tutto il traffico passa dal telefono. Funziona solo con i server che non pretendono l'identità del
  giocatore; per gli altri bisognerebbe accedere con un account Microsoft dall'app, scelta da discutere a parte.

*Finita quando* l'app sceglie da sola la modalità giusta, oppure spiega perché un server non è raggiungibile.

## Fase 5 · Rifinitura e apertura

Traduzioni, accessibilità, test automatici su GitHub, APK firmato, licenza, revisione della cronologia git prima di
rendere pubblica la repo.

## Rischi

| Rischio | Peso | Come lo affrontiamo |
|---|---|---|
| iPhone non riceve i broadcast | Alto | Prova 3 della fase 0; in alternativa Android o Mac |
| Xbox pretende HTTPS | Alto | Certificato sui nostri server; gateway per gli altri |
| Un aggiornamento di Minecraft rompe tutto | Medio | Protocollo isolato nel core, test su pacchetti registrati, controllo delle [note Mojang](https://github.com/Mojang/bedrock-protocol-docs) |
| La libreria `nethernet` è giovane | Medio | Versione bloccata; correzioni nostre proposte al progetto originale |
| Il Ponte viene respinto dai server con autenticazione | Medio | È l'ultima scelta, non la base del progetto |

## iPhone senza account a pagamento

**Installare l'app a mano funziona.** Con un account Apple gratuito valgono i [limiti ufficiali][apple-free]: il
profilo scade dopo 7 giorni e l'app va reinstallata, con al massimo 3 app per dispositivo.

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

## Cosa serve per partire

- [ ] Una Xbox aggiornata, sulla stessa rete del Mac
- [ ] Un server di prova: Geyser può girare sul Mac stesso
- [ ] Un nome di dominio per il certificato HTTPS, anche un sottodominio gratuito
- [ ] Android Studio con l'SDK, dalla fase 2 (sul Mac non risulta installato)

[apple-free]: https://developer.apple.com/support/compare-memberships/
[apple-multicast]: https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.networking.multicast
[apple-tn]: https://developer.apple.com/documentation/technotes/tn3179-understanding-local-network-privacy
[android-verifica]: https://developer.android.com/developer-verification
