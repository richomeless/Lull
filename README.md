# Lull

Quiet the apps that keep running — and spending data — in the background.

Lull lets you decide, per app, whether it may **run in the background** and
whether it may use **background data**, without root. It works through
[Shizuku](https://shizuku.rikka.app/), using Android's own shell commands —
the same mechanisms the system Settings app uses, exposed for every app in
one list.

## Features

- **Per-app background running**, three ways:
  - **Reduced** — the app is kept from running freely in the background.
  - **Auto** — Android decides based on how you use the app (the default).
  - **Unrestricted** — the app is exempt from battery restrictions.
- **Per-app background data** toggle (metered networks only, see below).
- Quick toggles right in the app list, plus a detail screen with the
  three-way mode picker, package/UID info, shared-UID and Data Saver
  exemption warnings.
- Search, optional system apps, restricted-first sorting, bulk
  restrict/allow for everything currently shown, and a summary of how many
  apps are restricted.
- Material You dynamic color, English and Arabic (full RTL support).
- Every change is verified by re-reading the system state afterwards; if a
  command fails, Lull shows the real error instead of pretending it worked.

## Requirements

- Android 12 (API 31) or newer.
- [Shizuku](https://shizuku.rikka.app/) installed, running, and permission
  granted to Lull. Shizuku can be started via wireless debugging (no root,
  no computer needed on Android 11+) or with root. Note that after a reboot
  Shizuku must be started again before Lull can change anything — the
  policies you already set stay in effect either way.

## How it works

Lull binds a small Shizuku *UserService* that runs shell commands in the
privileged (shell/root) context. No reflection into Shizuku internals, no
hidden APIs — only documented shell commands:

**Reading the current state** (in bulk, four commands for all apps):

```sh
cmd appops query-op RUN_ANY_IN_BACKGROUND ignore     # packages set to Reduced
dumpsys deviceidle whitelist                         # battery-whitelist entries (type,package,uid)
cmd netpolicy list restrict-background-blacklist     # UIDs with background data restricted
cmd netpolicy list restrict-background-whitelist     # Data Saver exemptions
```

An app on the battery whitelist reads as *Unrestricted* (Lull notes when the
entry was added by the system rather than by you); otherwise, an app in the
`ignore` list reads as *Reduced*; everything else is *Auto*.

**Writing:**

| Action | Commands |
|---|---|
| Reduced | `cmd appops set <pkg> RUN_ANY_IN_BACKGROUND ignore` + `dumpsys deviceidle whitelist -<pkg>` |
| Auto | `cmd appops set <pkg> RUN_ANY_IN_BACKGROUND default` + `dumpsys deviceidle whitelist -<pkg>` |
| Unrestricted | `cmd appops set <pkg> RUN_ANY_IN_BACKGROUND default` + `dumpsys deviceidle whitelist +<pkg>` |
| Restrict background data | `cmd netpolicy add restrict-background-blacklist <uid>` |
| Allow background data | `cmd netpolicy remove restrict-background-blacklist <uid>` |

*Auto* deliberately writes the app-op back to `default` rather than `allow`,
so Android's own usage-based standby logic stays in charge.

> **Note on background data:** the restrict-background blacklist only applies
> to **metered networks** (such as mobile data). On unmetered Wi-Fi the app
> can still use data in the background. This is how Android's network policy
> works; Lull cannot change that.

After each write, Lull re-reads the state to confirm the change actually
took effect and reports the command's real output if it did not.

## Building

You need JDK 17 and the Android SDK (platform 35, build-tools 35). Gradle
8.9 is used; the repository intentionally ships only
`gradle/wrapper/gradle-wrapper.properties` (no wrapper jar), so use a local
Gradle 8.9 installation or let CI provide it:

```sh
gradle assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions (`.github/workflows/build.yml`) builds the debug APK on every
push to `main` and on manual dispatch, and uploads it as an artifact. There
are no signed/release builds yet.

## Inspiration & originality

Lull is **functionally inspired** by
[adil192/no_more_background](https://github.com/adil192/no_more_background),
which showed that these background policies can be managed per app through
Shizuku. Lull is an original, clean-room implementation written from the
documented Android shell commands above: **no code, assets, or text were
copied** from that project. The app icon is an original vector drawing.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).
