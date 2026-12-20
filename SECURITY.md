# Auditly security

This page explains how Auditly checks your apps without sending anything anywhere, in plain terms, with pointers to the code so anyone can check it.

## No internet

Auditly's manifest removes the internet permission, so nothing in Auditly can go online. Links to torusapps.com open in your own browser.

## What Auditly does

- Reads the permissions and details of the apps on your phone from Android, and scores them on the phone (`data/`).
- Optionally checks for changes about once an hour and records them in the Timeline, on the phone only.
- Optional Shizuku support shows extra details that Android normally hides; it is off unless you set it up.

## What Auditly keeps

Its records are encrypted with AES-256-GCM using a key held in Android Keystore, which can't be copied off the phone (`data/Vault.kt`). An optional fingerprint or screen-lock check guards the app, the recent-apps preview can be hidden, and Android backup is switched off.

## Permissions

The list of installed apps, usage access, notifications, starting after a restart for change checks, and asking Android to uninstall an app when you choose to. No adverts, trackers or analytics.

## Check the APK matches this code

Every release is checked automatically: the **Verify release** workflow builds Auditly from this source and compares every file inside the published APK with its own build. The only files allowed to differ are the signature files, which only the original signing key can make, and Android's start-up speed hints in `assets/dexopt/`, which the build tools write slightly differently on each machine. You can run the same check yourself with `.github/verify_apk.py`.

## Reporting a problem

If you find a security problem, please email **hello@torusapps.com** with "Auditly security" in the subject, rather than opening a public issue. Reports are read by the developer, and confirmed issues are fixed and credited (with your permission) on torusapps.com.
