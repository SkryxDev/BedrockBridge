# Installare su iPhone

[🇬🇧 English](IPHONE.md)

BedrockBridge non è sull'App Store. Con ogni release esce un file **IPA**, da installare con un computer e il proprio
account Apple. Basta un account gratuito.

> [!NOTE]
> L'app per iPhone finora è stata provata solo sul simulatore. Su un iPhone vero la console potrebbe non vedere il
> server: [qui c'è il perché](PLAN.md#iphone-without-a-paid-account) (in inglese). Se la provi, facci sapere com'è andata.

## Cosa serve

- Un iPhone o un iPad con iOS 18 o più recente, e il suo cavo
- Un Mac, un PC Windows o un PC Linux
- Un account Apple
- Il file `.ipa`, dalle [release](https://github.com/SkryxDev/BedrockBridge/releases)

## Il programma per installarla: iloader

Un IPA va firmato prima che l'iPhone lo accetti. Ci pensa **[iloader](https://github.com/nab138/iloader)**: è open
source, accetta qualsiasi IPA e funziona su macOS, Windows e Linux. Scaricalo dalla sua
[pagina delle release](https://github.com/nab138/iloader/releases).

Su Windows serve anche iTunes, che porta i driver per l'iPhone. Con un Mac e Xcode puoi fare a meno di iloader: apri
`ios/BedrockBridge.xcodeproj`, scegli il tuo account in *Signing & Capabilities* e premi Run.

Chiede l'account Apple perché è Apple a rilasciare il certificato. iloader non è un programma nostro: scaricalo solo
dalla pagina qui sopra e, se non vuoi usare il tuo account principale, creane un altro apposta.

## Installare

1. Collega l'iPhone al computer, sbloccalo e tocca **Autorizza**.
2. Apri iloader ed entra con il tuo account Apple.
3. Scegli il file `.ipa` di BedrockBridge e installalo.
4. Sull'iPhone apri **Impostazioni → Generali → VPN e gestione dispositivi**, tocca il tuo account e autorizzalo.
5. Se iOS lo chiede, attiva **Impostazioni → Privacy e sicurezza → Modalità sviluppatore** e riavvia.
6. Apri BedrockBridge. Quando chiede di trovare i dispositivi sulla rete locale tocca **Consenti**: senza, la console
   non può vedere il server.

## Ogni sette giorni

Con un account Apple gratuito l'app smette di aprirsi dopo **7 giorni**: è un limite di Apple, uguale per tutte le app
installate così. Installa di nuovo lo stesso IPA sopra quello vecchio e i tuoi server restano al loro posto. Con un
account gratuito si possono avere al massimo 3 app di questo tipo sullo stesso iPhone.

Gli aggiornamenti funzionano allo stesso modo: quando l'app ti dice che è uscita una versione nuova, scarica il nuovo
IPA e installalo sopra quello vecchio.
