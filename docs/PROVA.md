# Prova sulla Xbox

Bastano dieci minuti. Serve a scoprire se la Xbox vede il telefono e se riesce a passare al server.

## Cosa serve

- Un telefono con Android 8 o più recente
- Una Xbox con Minecraft aggiornato, **sulla stessa rete** del telefono (non la rete ospiti)
- L'indirizzo di un server Bedrock acceso

## Installare l'app

1. Apri il file `BedrockBridge-0.1.0-prova1.apk` sul telefono.
2. Android chiede di autorizzare l'installazione da quell'app (WhatsApp, File, Chrome): accetta.
3. Se Play Protect avvisa che lo sviluppatore è sconosciuto è normale, perché l'app non passa dal Play Store.

## Provare

1. Spegni la VPN, se ne usi una, e chiudi Minecraft sul telefono.
2. Apri BedrockBridge, scrivi l'indirizzo del server e premi **Avvia**. Accetta i permessi: quello per i dispositivi
   vicini, chiesto da Android 17, serve a farsi trovare dalla console.
3. Aspetta «Ora tocca alla console».
4. Sulla Xbox apri Minecraft e guarda la lista delle partite LAN. Lascia passare una decina di secondi.
5. Entra nel server che compare.

## Cosa mandare indietro

| Domanda | Risposta |
|---|---|
| Versione di Minecraft sulla Xbox | in basso nella schermata iniziale |
| Il server è comparso nella lista? | sì / no |
| Cosa è successo entrando? | dentro / errore / caricamento infinito |
| Se c'è un errore | una foto dello schermo |
| Registro | nell'app: **Registro → Condividi** |

Il registro contiene l'indirizzo del server e quelli della rete di casa. Nessuna password.

## Come leggere il risultato

| Cosa si vede | Cosa vuol dire |
|---|---|
| L'app resta su «Ora tocca alla console» | La ricerca della Xbox non arriva al telefono: rete ospiti, VPN o router che isola i dispositivi |
| «Console trovata», ma la lista è vuota | La Xbox ci sente e scarta la nostra risposta |
| «La console non è entrata» | Si è rotto qualcosa durante l'ingresso: il registro dice dove |
| «Console mandata al server», poi errore sulla Xbox | L'app ha fatto la sua parte. Se il server non usa HTTPS è probabile che la causa sia quella |
