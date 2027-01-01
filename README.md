# JabraLibre

![JabraLibre — ANC, HearThrough, Off, fully offline](fastlane/metadata/android/en-US/images/featureGraphic.png)

A minimal, **fully offline**, open-source replacement for the Jabra Sound+ app
(`com.jabra.moments`) — starting with the feature that matters most:
switching **ANC / HearThrough / Off** on the Jabra Elite 10.

No internet permission. No tracking. No Google Play Services. No account.
Just Bluetooth.

## Why

The earbud button already cycles the modes — as long as you are wearing the
**left** bud. Listening with only the right one (in bed, for instance) leaves
no way to switch. That is what this app is for, which is also why it ships a
**Quick Settings tile**: pull down the shade, one tap cycles
ANC → HearThrough → Off. Works on the lock screen, no need to open the app.

## Status

Working prototype — protocol reverse-engineered from an HCI capture
(Pixel 8 Pro / Android 17, Jabra Elite 10, firmware 4.6.0).

- [x] RFCOMM channel 29 connection (Bluetooth Classic, no GATT involved)
- [x] Session init (ping + subscriptions)
- [x] Read current mode (topic `13be`)
- [x] Write mode: Off `01` / HearThrough `02` / ANC `04`
- [x] Push parsing (mode changes from the earbud button)
- [x] Quick Settings tile, three-mode UI, EN/DE
- [x] Connection state that does not lie: when the buds are not connected to
      the phone at all, the app says so within a second instead of spending
      ~45 s on a retry ladder that cannot succeed, the tile greys itself out,
      and no mode is shown as applied unless the buds confirmed it
- [x] Reconnects by itself while the app is open — put the buds back in and the
      mode and battery refresh without touching anything
- [x] **Battery: all three levels** — left bud, right bud and charging case,
      separately (topic `1202`). Android itself only exposes one combined
      number, which is why a single level would not have been worth showing.
- [x] **Button mapping** — what one, two or three presses do on each earbud, for
      media, incoming calls and active calls (topic `139a`)
- [x] **In-ear detection** on/off (topic `1392`)
- [ ] **EQ with presets** — planned, low priority. Topic not identified yet.
- ~~ANC strength~~ — dropped: the Elite 10 has no such setting in Sound+ either.
- ~~Firmware update~~ — deliberately out of scope. Flashing belongs in the
  official app, where it is at least guaranteed to work. Even a passive *update
  checker* would require the `INTERNET` permission in the manifest, and that
  permission not existing is the whole point of this app.

## Device support

Everything here was developed and tested against **one** pair of **Jabra
Elite 10** (firmware 4.6.0). It may well work on other Jabra earbuds that speak
the same RFCOMM protocol, and it may equally well not — different generations
use different transports (some are GATT-based) and different topic ids.

**If it does not work with your Jabra buds, I am happy to add support — but I
need your help to diagnose it**, since I only own the Elite 10:

1. Open JabraLibre, expand **Diagnostics**.
2. Tap **Channel scan** and let it finish (~30 s).
3. Tap **Topic scan**.
4. Tap **Export log** and attach the log to a
   [GitHub issue](https://github.com/pLum0/JabraLibre/issues), together with the
   exact model name and the firmware version from the Sound+ app.

The log contains the Bluetooth address and serial of your buds — strip those
lines if you would rather not publish them.

## Protocol notes

The Elite 10 talks to Sound+ over **Bluetooth Classic RFCOMM (server channel 29)**,
not BLE/GATT. The Elite Active 75t speaks the same protocol over its SPP
service (channel 3 on the pair that was captured).

```
phone → buds   04 09 <seq> <type> <topic:2> <payload…>
buds → phone   09 04 <seq> <type> <topic:2> <payload…>
```

The type byte carries the frame length: its **low 6 bits are the total length
of the frame**, header included (true for every frame in a 574-frame capture of
the 75t, and for the Elite 10's frames). The top 2 bits are the class: `00`
push, `01` read, `10` write, `11` reply. So `47` is a 7-byte read and `d1` a
17-byte reply.

Command types seen so far: `46`/`47` read (without/with index), `88` write,
`8a` subscribe. Reply types: `c7` single byte, `c8` two bytes, `c9` index list,
`d1`/`d3`/`d4`/`d5` records and strings, `cb` **error** (`fe fa` followed by an
echo of the rejected request), `09`/`11` unsolicited push.

`cb` is what makes the protocol explorable: reading a topic/index that does not
exist answers with an error instead of silence, so a sweep cleanly separates
real topics from noise. That is what the **Topic scan** in *Diagnostics* does.

### Mode — topic `13be`

Index `01`: `01` Off, `02` HearThrough, `04` ANC. Valid indices are `00`-`04`
and `07`. A write is answered by a *transition* push carrying the old value, so
the app reads the topic back ~600 ms later — same as Sound+ does.

### Battery — topic `1202`

One record holds all three levels; the index is ignored. Read with `47`
(reply type `d1`), and pushed unsolicited as type `11` whenever something
changes:

```
80 5a 00 00 02 | 15 00 50 | 05 00 55
^  ^        ^    ^^ ^^ ^^
|  |        |    one entry per component: id, flags, percent
|  |        number of entries that follow
|  percent of the primary bud
flags
```

The header level belongs to the **primary** bud, the one currently holding the
link to the phone; entry `05` is the other bud and `15` the charging case. The
primary role moves between the buds, and the two levels trade places when it
does. Push class `07` on topic `0d4c` names the primary side (`00` left, `01`
right) and is sent right after subscribing and whenever the role moves. Topic
`0228` follows the same order: index `04` is the primary bud's Bluetooth
address, `05` the other one's, `15` all zeros (the case has none).

The Elite Active 75t answers a read without index (`46 12 02`) with a shorter
record, type `ce`: `94 29 0e bf 01 | 15 00 64` — one bud level and the case.

Verified against Sound+ with three different levels (85 / 90 / 80), and by
putting the right bud into the case: only the `05` entry rose while it charged
(the left bud was primary then).

### Button mapping — topic `139a`

```
read a situation   47 139a <situation>                             → de, six 4-byte entries
read one slot      49 139a <situation> <side> <presses>            → ca, one entry
write one slot     8a 139a <situation> <side> <presses> <action>   → ca ff04 (ack)
```

| Field | Values |
|---|---|
| situation | `00` media, `01` incoming call, `02` active call |
| side | `00` left, `01` right |
| presses | `00` one, `01` two, `02` three |
| action, media | `01` play/pause, `02` next, `03` restart/previous, `04` assistant, `05` sound mode |
| action, incoming | `06` reject, `07` accept, `08` accept and hold the active call, `0b` mute, `0c` sidetone |
| action, active | `09` end, `0a` hold, `0b` mute, `0c` sidetone |
| action, any | `00` none |

Found on the Elite 10. In the Elite Active 75t capture Sound+ reads the slots
one by one (`49`) and gets the same layout and action codes; writing has not
been seen there.

Topic `139b` has the same layout and presumably holds the factory defaults.

### In-ear detection — topic `1392`

Read with `46`, write with `87`: `01` on, `00` off.

### Acks

A write is answered by `ca ff 04 09 <seq> …`, an error by `cb fe <code> 04 09 <seq> …`
(code `fa` on the Elite 10, `f3` on the 75t).
Both echo the start of the request, so the sequence number is what identifies it.

### Identity — topic `02xx`

`0200` device name, `0201` serial, `0203` firmware version (`4.6.0`),
`0228` the component directory described above.

### Subscriptions — topic `0d4c`

Session init writes the mask `00000296` with command `8a`; mode changes then
arrive as pushes `09 04 00 09 0d4c <class> 01 <value>` with class `09`.
Widening the mask to `ffffffff` adds no new classes on this firmware.

Capture methodology and further details: see the commit history.

Inspiration & prior art: [mormegil6/jabra-elite10-re](https://github.com/mormegil6/jabra-elite10-re)
(Gen 2 GATT/head-tracking writeup — different generation, different transport,
but excellent methodology).

## Build

```sh
./gradlew assembleDebug      # signed with the committed debug keystore
./gradlew assembleRelease    # unsigned, this is what F-Droid builds
```

Needs JDK 17. GitHub Actions builds a debug APK on every push (see *Actions*
tab → artifact `JabraLibre-debug-apk`) and publishes it as a GitHub Release.

## F-Droid

Everything F-Droid needs is in the repository:

| What | Where |
|---|---|
| Listing texts, icon, screenshots (EN + DE) | `fastlane/metadata/android/` |
| Build recipe to submit | `fdroid/com.plum0.jabralibre.yml` |
| Filled-in MR checklist | `fdroid/INCLUSION_REQUEST.md` |
| Gradle version for their build server | `gradle/wrapper/gradle-wrapper.properties` |

F-Droid builds `assembleRelease` and compares the result, byte for byte,
against the APK published on the GitHub release for the same tag — that is what
`Binaries:` and `AllowedAPKSigningKeys:` in the recipe are for. If the bytes
match, F-Droid publishes **this project's own signed APK**; if they do not, it
publishes nothing. So the app you install from F-Droid carries the same
signature as the one from GitHub, and either can update the other.

Three things keep that working, and all three are easy to break:

* CI builds through `./gradlew`, never a CI-chosen Gradle version, because
  F-Droid builds with the version pinned in `gradle-wrapper.properties`.
* The release APK is signed with `apksigner --alignment-preserved`. Without
  that flag apksigner re-aligns every entry while signing, rewriting the zip
  padding, and then no rebuild can reproduce the bytes. AGP has already
  zipaligned the APK, so there is nothing to gain by letting it redo the work.
* `dependenciesInfo` is disabled, so the APK carries no opaque Google-signed
  dependency blob.
* `vcsInfo` is disabled on the release build type. AGP otherwise writes the git
  commit of the build tree into `META-INF/version-control-info.textproto`, so
  the same sources built from a different commit yield a different APK — and
  F-Droid builds the *tagged* commit, not whatever came after it.
* CI never republishes the APK of a release that already exists, so the
  artefact F-Droid verified against cannot be swapped out under it.

The listing texts are read from `fastlane/` at the commit being built, so those
files have to be committed *before* the tag F-Droid builds.

To submit: fork [fdroiddata](https://gitlab.com/fdroid/fdroiddata), copy
`fdroid/com.plum0.jabralibre.yml` to `metadata/com.plum0.jabralibre.yml`, check
it with `fdroid lint` and `fdroid build`, then open a merge request titled
*"New app: JabraLibre"* with `fdroid/INCLUSION_REQUEST.md` as its description.

Two things to expect from review:

* **Releases before 0.3.3 were signed with the debug key.** From 0.3.3 on they
  are signed with a real release key, which is what makes the reproducible-build
  verification meaningful. Android refuses a signature change as an update, so
  anyone who installed 0.3.2 or earlier has to uninstall once. Nothing is lost
  but the app's own settings.
* **The name contains a trademark.** F-Droid reviewers do sometimes ask about
  that. The disclaimer above is the honest answer — no affiliation, no Jabra
  code, findings from observing one's own hardware — but be prepared for the
  question, and for the possibility of being asked to rename.

## Install via Obtainium

Add **`pLum0/JabraLibre`** as a GitHub source in
[Obtainium](https://github.com/ImranR98/Obtainium). Each new version gets a
GitHub Release with `JabraLibre-<version>.apk`, signed with the release key, so
Obtainium picks up updates automatically. F-Droid builds the app reproducibly
and ships it under that same signature, so you can switch between the two
sources without uninstalling.

## Disclaimer

Not affiliated with Jabra / GN Audio. Protocol findings are the result of
observing one's own devices. Use at your own risk.

## License

GPL-3.0-or-later
