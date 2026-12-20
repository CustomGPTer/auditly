<p align="center"><img src="screens/auditly-icon.svg" width="96" height="96" alt="Auditly icon"></p>

<h1 align="center">Auditly</h1>

<p align="center"><b>See what every app on your phone can really do.</b><br>A free Android app. No adverts, no tracking, no internet access.</p>

<p align="center"><a href="https://torusapps.com/auditly/"><b>Download Auditly APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/auditly/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/auditly-1.webp" width="220" alt="Auditly screen 1"> <img src="screens/auditly-2.webp" width="220" alt="Auditly screen 2"> <img src="screens/auditly-3.webp" width="220" alt="Auditly screen 3"></p>

## Open source

Auditly is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`Auditly/`](Auditly/) folder.
- **How it is secured:** [SECURITY.md](SECURITY.md) explains what it protects against and how.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds Auditly from this code and confirms the published APK matches it file for file (apart from its signature).
- **Forks are welcome,** but they must keep the credit "Based on Auditly by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK:

```
cd Auditly
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleRelease
python3 ../.github/verify_apk.py Auditly.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without the signing files the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

## About Auditly

Auditly grades every app on your phone for privacy, explains each permission in plain English, finds the trackers built into apps and gives you a short list of fixes. It has no internet access, so nothing leaves your phone.

### The audit

- **A grade for every app:** A to F, with every reason shown and the points it costs, so you can see exactly why.
- **A score for your phone:** Out of 100, from all your apps plus the phone's own settings, with the change since last time.
- **Apps that don't fit:** A torch that reads your contacts or a game that wants your location is flagged as out of place.
- **Monitoring software:** Apps that combine the abilities stalkerware relies on are picked out and explained.

### In plain English

- **Every permission explained:** What it allows, how it can be misused and who normally needs it, before you are asked anything.
- **Special access:** Accessibility, notification access, device admin, usage access, display over other apps and more, in one place.
- **Trackers inside apps:** Advertising, analytics and crash reporting libraries found in each app's code, without running it.
- **The full detail:** Signing certificate, install source, components and the full manifest, for those who want it.

### Fix and keep watch

- **Fix it:** The changes that matter most, one at a time, each opening the right page in Android's settings.
- **The watcher:** Optional alerts when an app is installed or updated with new risky permissions, checked about hourly.
- **Timeline:** Every install, update, removal and permission change, kept encrypted on the phone.
- **Unused apps:** Apps you have not opened in months that still hold sensitive permissions.

### Your way

- **Reports:** A PDF privacy report, a spreadsheet and the full data as JSON, saved where you choose.
- **Compare:** Any two apps side by side.
- **App lock and privacy:** Fingerprint or screen lock, and hidden from the recent apps screen.
- **Themes and a widget:** Dark, light, match your phone or your wallpaper's colours, and a privacy score widget.

## Download the Auditly APK

- **Official download:** [torusapps.com/auditly](https://torusapps.com/auditly/), with the app's screens, release notes and privacy X-ray.
- **From GitHub:** the APK is attached to each release on the [Releases page](https://github.com/CustomGPTer/auditly/releases).
- **Needs:** Android 10 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Internet access |
| :---: | :---: | :---: |
| None | None | No |

Full details: [privacy policy](https://torusapps.com/auditly/privacy/) and [terms of use](https://torusapps.com/auditly/terms/).

---

Auditly is developed by Jonathan Jackson and is one of the free Android apps at [Torus Apps](https://torusapps.com/), all with no adverts and no tracking. Questions: [hello@torusapps.com](mailto:hello@torusapps.com).

If it's useful to you, you can [buy me a coffee](https://torusapps.com/coffee?from=github). Even one helps, and nothing is ever locked.
