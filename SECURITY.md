# AdZero security

This page explains how AdZero blocks adverts and trackers, in plain terms, with pointers to the code so anyone can check it.

## How it works

AdZero uses a DNS-only local VPN on your phone. Only DNS requests go through it; other traffic is untouched and nothing is decrypted. Blocked domains get an empty answer. Allowed requests go to your chosen resolver over encrypted DNS (DNS over HTTPS or TLS) (`Upstream.kt`, `FilterService.kt`).

## What AdZero protects against

- **Adverts, trackers and harmful sites**, using the lists you choose, downloaded from their publishers.
- **Your DNS being read on the network**, through encrypted DNS. A backup resolver is used only if you approve it.
- **Someone picking up your phone.** An optional app lock, and an option to need device authentication before protection can be stopped from widgets, quick settings or notifications.

## What AdZero keeps

Request history stays on the phone, for as long as you choose, and can be switched off or cleared. Encrypted backups use a key stretched from your password with PBKDF2-HMAC-SHA256 (310,000 rounds) (`BackupStream.kt`). Android backup is switched off.

## Permissions

VPN, internet (encrypted DNS and list downloads), the list of installed apps (per-app rules), notifications, starting after a restart, and fingerprint (optional). No account, adverts, analytics or crash reporting.

## Check the APK matches this code

Every release is checked automatically: the **Verify release** workflow builds AdZero from this source and compares every file inside the published APK with its own build. The only files allowed to differ are the signature files, which only the original signing key can make, and Android's start-up speed hints in `assets/dexopt/`, which the build tools write slightly differently on each machine. You can run the same check yourself with `.github/verify_apk.py`.

## Reporting a problem

If you find a security problem, please email **hello@torusapps.com** with "AdZero security" in the subject, rather than opening a public issue. Reports are read by the developer, and confirmed issues are fixed and credited (with your permission) on torusapps.com.
