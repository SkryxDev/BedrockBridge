# Trying it on an Xbox

Ten minutes are enough. It tells us whether the Xbox sees the phone and gets through to the server.

**Already done:** Android phone, Xbox with Minecraft 26.71, server without HTTPS. It worked. An iPhone, a PlayStation, a
Switch or a different server are still worth trying.

## What you need

- A phone with Android 8 or later, or an iPhone with iOS 18 or later
- A console with Minecraft up to date, **on the same network** as the phone (not the guest network)
- The address of a Bedrock server that is running

## Installing the app

**Android**

1. Open the `BedrockBridge-….apk` file on the phone.
2. Android asks you to allow installing from that app (WhatsApp, Files, Chrome): accept.
3. If Play Protect warns that the developer is unknown, that's normal: the app doesn't go through the Play Store.

**iPhone**: follow [this guide](IPHONE.md).

## Trying it

1. Turn off the VPN, if you use one, and close Minecraft on the phone.
2. Open BedrockBridge, press **+**, write the server's address and add it. Its name and players should appear.
3. Press **play** on the server. Accept the permissions: the one for nearby devices, or for the local network on
   iPhone, lets the console find the phone.
4. Wait for "Over to the Xbox".
5. On the console open Minecraft and look at the list of LAN games. Give it about ten seconds.
6. Join the server that shows up.

## What to send back

| Question | Answer |
|---|---|
| Minecraft version on the console | at the bottom of the title screen |
| Did the server show up in the list? | yes / no |
| What happened when you joined? | in / error / endless loading |
| If there was an error | a photo of the screen |
| Log | in the app: **Settings → Log → Share** |

The log contains the server's address and those of your home network. No passwords.

## Reading the result

| What you see | What it means |
|---|---|
| The app stays on "Over to the Xbox" | The console's search doesn't reach the phone: guest network, VPN, or a router that isolates devices |
| "Xbox found", but the list is empty | The console hears us and discards our answer |
| "The Xbox didn't get in" | Something broke while joining: the log says where |
| "Xbox sent to …", then an error on the console | The app did its part. If the server doesn't use HTTPS, that's probably why |
