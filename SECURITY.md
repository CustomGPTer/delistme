# Delist Me security

Delist Me holds your name, addresses and the letters you've sent, so this page explains how it protects them, in plain terms, with pointers to the code so anyone can check it. The files below are in `DelistMe/app/src/main/java/uk/jj/removal/`.

## What it protects against

- **Someone copying the app's files.** Everything the app knows about you is in one encrypted file that only opens on your phone.
- **Leaks over the network.** Internet use is off until you turn it on. Even then the app only connects to your own email provider.
- **Giving firms more than they need.** Every letter shows exactly which details the firm will get, and you see it before it goes.
- **Leaks through the system.** Android backup is switched off, copied details are marked as private so the clipboard preview hides them, and the keyboard is asked not to learn what you type.
- **Someone picking up your phone,** if you turn on the app lock. It is off to begin with.

## How your details are encrypted

1. **One file, AES-256-GCM,** under a random key made on your phone (`security/Store.kt`).
2. **That key is sealed by Android Keystore,** in the StrongBox security chip where the phone has one (`security/Store.kt`).
3. **With an app password set,** the key is also locked by your password, stretched with Argon2id: 64 MB of memory and 3 passes, or 32 MB and 4 passes on a phone short of memory (`security/PasswordBox.kt`, `security/Argon2.kt`). Wrong passwords bring growing waits.
4. **Fingerprint unlock** uses a Keystore key that needs a strong fingerprint or face match, and stops working if the phone's fingerprints change (`security/Lock.kt`).
5. **Backup files** are locked with a password you choose, in the same way (`data/Backup.kt`). They leave out your mailbox password, the app lock and unread replies.

With only the phone's own lock chosen (fingerprint or phone PIN), the app asks for it before showing anything, but the file isn't locked with a password of its own.

## The internet switch

- Only `mail/Wire.kt` can open a connection, and only while the switch is on. A test in the project fails if any other file tries to.
- Connections use TLS 1.2 or newer with the phone's own list of trusted certificates, and the server's name is checked.
- Folders are opened read-only and mail is read without marking it as read. The app looks only for the firms you've written to.
- The app password for your mailbox is kept in the encrypted file above. It can open your whole mailbox, so cancel it with your email provider if you stop using it.

## What it doesn't do

It can't protect a phone that is already controlled by someone else, and it can't stop a firm misusing a letter once it has been sent.

## Check the APK matches this code

The **Verify release** workflow builds Delist Me from this source and compares every file inside the published APK with its own build. Two things are allowed to differ: `META-INF`, which holds the build and signature notes, and two start-up speed hints in `assets/dexopt`, which hold no code. You can run the same check yourself with `.github/verify_apk.py`.

## Reporting a problem

If you find a security problem, please email **hello@torusapps.com** with "Delist Me security" in the subject, rather than opening a public issue. Reports are read by the developer, and confirmed issues are fixed and credited (with your permission) on torusapps.com.
