<p align="center"><img src="screens/delistme-icon.svg" width="96" height="96" alt="Delist Me icon"></p>

<h1 align="center">Delist Me</h1>

<p align="center"><b>Take your name back.</b><br>A free Android app. No adverts, no tracking, no account.</p>

<p align="center"><a href="https://torusapps.com/delistme/"><b>Download Delist Me APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/delistme/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/delistme-1.webp" width="200" alt="Home, with requests sent and what to do next"> <img src="screens/delistme-2.webp" width="200" alt="A letter ready to send"> <img src="screens/delistme-3.webp" width="200" alt="The list of firms"> <img src="screens/delistme-6.webp" width="200" alt="The internet switch, off"></p>

## Open source

Delist Me is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`DelistMe/`](DelistMe/) folder.
- **How it is secured:** [SECURITY.md](SECURITY.md) explains what it protects against and how.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds Delist Me from this code and confirms the published APK matches it file for file. Only the signature may differ, and two start-up speed hints that hold no code.
- **Forks are welcome,** but they must keep the credit "Based on Delist Me by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **A firm's contact out of date?** They are in [`firms.json`](DelistMe/app/src/main/assets/firms.json). Please tell us in the community below.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK:

```
cd DelistMe
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew assembleRelease
python3 ../.github/verify_apk.py DelistMe.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without the signing files the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

The wording for each language is in `tools/lang/`. After changing one, run `python3 tools/lang/build.py`.

## About Delist Me

Companies collect your name, address and phone number and sell them to anyone who'll pay. The law lets you stop them. Delist Me finds the firms likely to have you, writes the right letter to each one and keeps track of the replies.

You see every word before it goes, and it's sent from your own email. Your details are encrypted on your phone, and the app stays offline until you choose otherwise.

### Getting your name off

- **A targeted list:** 35 firms in the UK and Europe: people-search sites, marketing data firms and work-contact databases. The ones that probably don't know you are left out, because writing would hand them your details.
- **Checked contacts:** Every contact was checked on 26 December 2026: 33 on the firm's own website, and two from other published sources. The app shows which is which.
- **Letters in the firm's language:** Written in English, German, French, Italian or Spanish, with an English copy to read.
- **The open register:** Shows you how to stop your address being sold from the UK's open electoral register.
- **Add your own firms:** Any company you think holds your details can go on the list.

### After you've written

- **Deadlines:** See when each reply is due, with discreet reminders if you want them.
- **Reads the replies:** Paste or share a firm's reply and the app suggests what it means, all on your phone. You always decide.
- **The next letter, ready:** Reminders, an answer when a firm asks for ID or a form, a challenge to a refusal, a formal complaint and a complaint to the regulator.
- **A PDF record:** Every letter and reply in one file, ready for the regulator.
- **Rounds:** Asks again every few months, because firms can add you back.

### Useful extras

- **Junk mail and sales calls:** Free official lists, such as the Mailing Preference Service and the Telephone Preference Service, and how to join them.
- **Connect your mailbox, if you like:** Gmail, Yahoo, iCloud, Virgin Media, AOL, Fastmail and others can send every letter in one go and find the replies. Outlook and Hotmail use the Outlook app instead.
- **App lock:** Fingerprint, phone PIN or a password of its own.
- **Locked backups:** One password-locked file for a new phone.
- **Tablets and foldables:** The list and the page side by side on a big screen.
- **Eleven languages:** English, German, Spanish, French, Italian, Portuguese (Brazil), Russian, Turkish, Indonesian, Hindi and Simplified Chinese. It follows your phone, or pick one in Settings > Language.

## What it can't do

No app can promise to get you off every list. Some firms may keep certain records by law, and nobody can list every firm that holds data. The letters use your rights under UK and EU data protection law, but they aren't legal advice.

## Download the Delist Me APK

- **Official download:** [torusapps.com/delistme](https://torusapps.com/delistme/), with the app's release notes and privacy X-ray.
- **From GitHub:** the APK is attached to each release on the [Releases page](https://github.com/CustomGPTer/delistme/releases).
- **Needs:** Android 10 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Account |
| :---: | :---: | :---: |
| None | None | None |

Full details: [privacy policy](https://torusapps.com/delistme/privacy/) and [terms of use](https://torusapps.com/delistme/terms/).

---

Developed by Jonathan Jackson · [hello@torusapps.com](mailto:hello@torusapps.com)
