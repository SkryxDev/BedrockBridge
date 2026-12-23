# Installing on iPhone

[🇮🇹 Italiano](IPHONE.it.md)

BedrockBridge is not on the App Store. Every release comes with an **IPA** file, which you install from a computer with
your own Apple Account. A free account is enough.

> [!NOTE]
> The iPhone app has only been tried in the simulator so far. On a real iPhone the console might not see the server:
> [here is why](PLAN.md#iphone-without-a-paid-account). If you try it, let us know how it goes.

## What you need

- An iPhone or iPad with iOS 18 or later, and its cable
- A Mac, a Windows PC or a Linux PC
- An Apple Account
- The `.ipa` file, from the [releases](https://github.com/SkryxDev/BedrockBridge/releases)

## The tool to install it: iloader

An IPA has to be signed before the iPhone accepts it. **[iloader](https://github.com/nab138/iloader)** does it for you:
it's open source, accepts any IPA, and works on macOS, Windows and Linux. Download it from its
[releases page](https://github.com/nab138/iloader/releases).

On Windows you also need iTunes, which brings the drivers for the iPhone. If you have a Mac with Xcode you can do
without iloader: open `ios/BedrockBridge.xcodeproj`, choose your account under *Signing & Capabilities* and press Run.

It asks for your Apple Account because it's Apple that issues the certificate. iloader is not ours: download it only
from the page above, and if you'd rather not use your main account, create another one just for this.

## Installing

1. Connect the iPhone to the computer, unlock it and tap **Trust**.
2. Open iloader and sign in with your Apple Account.
3. Choose the BedrockBridge `.ipa` file and install it.
4. On the iPhone, open **Settings → General → VPN & Device Management**, tap your account and trust it.
5. If iOS asks for it, turn on **Settings → Privacy & Security → Developer Mode** and restart.
6. Open BedrockBridge. When it asks to find devices on the local network, tap **Allow**: without it the console can't
   see the server.

## Every seven days

With a free Apple Account the app stops opening after **7 days**: it's an Apple limit, the same for every app installed
this way. Install the same IPA again over the old one and your servers stay where they were. A free account can also
have at most 3 apps of this kind on the same iPhone.

Updates work the same way: when the app tells you a new version is out, download the new IPA and install it over the
old one.
