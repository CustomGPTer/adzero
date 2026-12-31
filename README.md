<p align="center"><img src="screens/adzero-icon.svg" width="96" height="96" alt="AdZero icon"></p>

<h1 align="center">AdZero</h1>

<p align="center"><b>Block adverts and trackers across every app.</b><br>A free Android app. No adverts, no tracking.</p>

<p align="center"><a href="https://torusapps.com/adzero/"><b>Download AdZero APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/adzero/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/adzero-1.webp" width="220" alt="AdZero screen 1"> <img src="screens/adzero-2.webp" width="220" alt="AdZero screen 2"> <img src="screens/adzero-3.webp" width="220" alt="AdZero screen 3"></p>

## Open source

AdZero is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`AdZero/`](AdZero/) folder.
- **How it is secured:** [SECURITY.md](SECURITY.md) explains what it protects against and how.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds AdZero from this code and confirms the published APK matches it file for file (apart from its signature).
- **Forks are welcome,** but they must keep the credit "Based on AdZero by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK:

```
cd AdZero
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleRelease
python3 ../.github/verify_apk.py AdZero.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without the signing files the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

## About AdZero

AdZero blocks adverts, trackers and harmful sites across your whole phone by filtering DNS on the phone itself, with encrypted DNS, blocklists you choose, live activity and statistics. No account and no cloud.

### Protection

- **Every app:** Works in apps and browsers alike, on Wi-Fi and mobile data.
- **Encrypted DNS:** Allowed lookups go to the encrypted resolver you choose.
- **Blocklists:** Well-known community lists, updated in the background.

### Control

- **Live activity:** See blocked and allowed requests as they happen.
- **Statistics:** Blocked by category and over time.
- **Allow lists:** Let a trusted site or app through in a tap.
- **Eleven languages:** English, French, Spanish, German, Italian, Portuguese (Brazil), Russian, Turkish, Hindi, Indonesian and Simplified Chinese. It follows your phone, or pick one in Settings, under Appearance.

## Download the AdZero APK

- **Official download:** [torusapps.com/adzero](https://torusapps.com/adzero/), with the app's screens, release notes and privacy X-ray.
- **From GitHub:** the APK is attached to each release on the [Releases page](https://github.com/CustomGPTer/adzero/releases).
- **Needs:** Android 10 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Internet access |
| :---: | :---: | :---: |
| None | None | Yes |

Full details: [privacy policy](https://torusapps.com/adzero/privacy/) and [terms of use](https://torusapps.com/adzero/terms/).

---

AdZero is developed by Jonathan Jackson and is one of the free Android apps at [Torus Apps](https://torusapps.com/), all with no adverts and no tracking. Questions: [hello@torusapps.com](mailto:hello@torusapps.com).

If it's useful to you, you can [buy me a coffee](https://torusapps.com/coffee?from=github). Even one helps, and nothing is ever locked.
