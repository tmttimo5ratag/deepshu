<p align="center">
  <img src="docs/images/banner.jpg" alt="DeepSHU, a DeepSeek Harness client for Android" width="100%">
</p>

<h1 align="center">DeepSHU</h1>

<p align="center">
  <b>Seek · Harness · Uncensored</b>
</p>

<p align="center">
  A native Android client for a <a href="https://github.com/deepseek-ai/deepseek-harness">DeepSeek Harness</a> server:
  follow sessions, inspect subagents, read terminal output and approve commands from your phone.
</p>

<p align="center">
  <a href="https://github.com/tmttimo5ratag/deepshu"><img alt="Fork" src="https://img.shields.io/badge/fork-tmttimo5ratag%2Fdeepshu-4176E6?style=flat-square"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square">
  <img alt="Backend 0.2.3-alpha.4" src="https://img.shields.io/badge/backend-0.2.3--alpha.4-4B8BBE?style=flat-square">
  <a href="LICENSE"><img alt="MIT" src="https://img.shields.io/badge/license-MIT-blue?style=flat-square"></a>
</p>

<p align="center">
  <a href="README.md">Bahasa Indonesia</a> ·
  <b>English</b> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a> ·
  <a href="README.es.md">Español</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.th.md">ไทย</a> ·
  <a href="docs/dshu/FORK.md">Fork identity</a>
</p>

## About DeepSHU

DeepSHU is an independent Android fork of [DSH Mobile](https://github.com/sorsama/deepseek-harness-mobile).
It is the mobile companion for a DeepSeek Harness server: the phone holds no model and no agent logic
of its own, it renders and drives a session that lives on the server.

The fork exists to pair this client with **DSH-U**, the uncensored Indonesian harness backend, and to
keep the client honest about what it can and cannot do: every capability below is either backed by a
real test run or explicitly marked as untested.

This is a community project. It is not affiliated with DeepSeek.

## Identity

| Item | Value |
|---|---|
| Application ID (release) | `com.deepshu.mobile` |
| Application ID (debug) | `com.deepshu.mobile.debug` |
| Kotlin namespace | `com.labteto.dshmobile` (unchanged from upstream) |
| Fork repository | `https://github.com/tmttimo5ratag/deepshu`, working branch `fork/dev` |
| Upstream project | `https://github.com/sorsama/deepseek-harness-mobile`, base SHA `9f90da4214f0446aaab3486eb310c41d226337af` |
| Reference backend | `https://github.com/tmttimo5ratag/deepseek-harness-uncensored-id`, SHA `29ec5f30b18beb6350cc1fe69034ac6c53d91e8c`, version `0.2.3-alpha.4` |
| Android support | Android 8.0 or newer, 64-bit for the built-in harness |
| License | MIT, with upstream attribution preserved |

The release and debug package names differ on purpose, so a test build can be installed next to a
release build on the same phone. The Kotlin namespace is kept as it is upstream: renaming it would
touch every source file and buy nothing a user can see.

## What the fork changes

- **Package identity.** The installed package on release and debug builds is `com.deepshu.mobile`
  and `com.deepshu.mobile.debug`, as listed above; neither build installs under the upstream
  application ID.
- **Backend alignment.** The client is built and tested against DSH-U `0.2.3-alpha.4`, and the
  compatibility notes in [docs/dshu/COMPATIBILITY.md](docs/dshu/COMPATIBILITY.md) describe that pairing
  instead of the upstream server.
- **Fork-owned CI.** `.github/workflows/fork-build.yml` builds the debug APK on every push to
  `fork/dev`, so the fork is verifiable on its own instead of by upstream status.
- **Fork documentation.** [`docs/dshu/`](docs/dshu/) holds the build notes, the fork history and the
  verification records. Upstream pages that describe a different product do not apply.
- **Unchanged by design.** The UI, the `sharedUi/` module, the main screens, the protocol layer and
  the upstream license and third-party notices stay as they are. The fork is a packaging and
  documentation fork, not a redesign.

What the app gives you, unchanged from upstream and verified on this fork: streaming chat with
reasoning and tool calls, a trajectory view of every turn, subagent transcripts you can reply to, a
terminal on the server, sessions with custom ordering and grouping, previews for CSV, JSON, notebooks,
PDF, images, video, audio and archives, approvals, questions and plan reviews, notifications for
finished turns and blocked goals, and eleven interface languages including right-to-left support.

## Architecture

```mermaid
flowchart LR
  subgraph Phone["Android phone"]
    UI["Compose UI<br/>chat · trajectory · files · settings"]
    Core["core/<br/>wire types · RPC · stream client · reconnect · session fold"]
    UI --> Core
  end

  Core -->|"HTTP + SSE<br/>token auth"| LAN["DSH-U on a computer<br/>local network"]
  Core -->|"pairing + pinned TLS"| Relay["dsh-relay plugin<br/>reachable from anywhere"]
  Core -->|"adb reverse tcp:3080"| USB["DSH-U over USB"]
  LAN --> Host["Harness host<br/>sessions · models · shell · workspace"]
  Relay --> Host
  USB --> Host
```

The client never decides anything the host owns. Session state, goals, plans, model choice and
approvals come from the server; the app renders them and sends intent back. Local network mode
authenticates with the token the harness prints; relay mode adds a password, encryption and device
pairing.

## Screenshots

| Connect | Chat | Trajectory | Details |
|:--:|:--:|:--:|:--:|
| <img src="docs/images/home.png" width="200" alt="Connect screen with the harness address filled in"> | <img src="docs/images/chat.png" width="200" alt="A reply streaming in with the stop button showing"> | <img src="docs/images/trajectory.png" width="200" alt="Trajectory tab listing every tool call of a turn"> | <img src="docs/images/session-info.png" width="200" alt="Details panel with session, model, context use and activity"> |
| Paste the sign-in link and you are connected. | Replies stream in, tool calls fold into one row. | Every tool call, turn by turn. | Model, context, goal, plan mode and jobs. |

| Subagents | Terminal | Sessions | Preview |
|:--:|:--:|:--:|:--:|
| <img src="docs/images/subagent.png" width="200" alt="A subagent transcript with findings and a follow-up box"> | <img src="docs/images/terminal.png" width="200" alt="A terminal on the harness host showing a passing test run"> | <img src="docs/images/sessions.png" width="200" alt="The sessions drawer sorted by last update"> | <img src="docs/images/preview.png" width="200" alt="A README in full-screen preview drawn like GitHub"> |
| Read a subagent's work and reply to it. | A real shell on the harness host. | See what runs and what needs you. | A README drawn the way GitHub draws it. |

| Appearance | Accent picker | Light | Dark |
|:--:|:--:|:--:|:--:|
| <img src="docs/images/appearance.png" width="200" alt="Appearance settings with accent, text size and haptics"> | <img src="docs/images/accent-picker.png" width="200" alt="Custom colour picker with hue strip and hex field"> | <img src="docs/images/light.png" width="200" alt="The chat in the light theme"> | <img src="docs/images/dark.png" width="200" alt="The chat in the dark theme"> |
| Accent presets, text size, haptics. | Pick with the strip or type a hex code. | Warm paper light theme. | Dark, or follow the system. |

*These screenshots show the sample views of the upstream project; the fork keeps the same UI.*

## Installation

The Android client and the backend server are released separately. Do not mix a backend download
page with an app download page.

**Android app (DeepSHU).** No release has been published yet. Builds will appear at
`https://github.com/tmttimo5ratag/deepshu/releases` once they are uploaded. Until then, an APK from a
`fork-build.yml` GitHub Actions run is an explicitly labelled **temporary test build, not a stable
release**, and it has to be installed manually. Building it yourself takes one command; see
[Building from source](#building-from-source).

**Backend server (DSH-U).** The harness runs on a computer or on the phone. Its releases live in its
own repository, `https://github.com/tmttimo5ratag/deepseek-harness-uncensored-id/releases`.

The app needs Android 8.0 or newer, and the built-in harness additionally needs a 64-bit phone.

## Connecting the app

A harness only listens on its own machine by default. Pick the path that fits where the phone is.

### USB cable or emulator

The shortest path, and the one used for verification: no network configuration, no firewall.

```sh
dsh web                                  # on the computer
adb reverse tcp:3080 tcp:3080            # forward the phone's port to the computer
```

With USB debugging authorised, open the app, choose **This phone**, and sign in with the link
`dsh web` printed. Replace `3080` in both places if your server uses another port. If the connection
drops, re-run the `adb reverse` command; it does not survive a cable unplug.

### Tailscale (private network)

When the computer and the phone are on the same tailnet, the server's Tailscale address is reachable
from anywhere without exposing a port to the internet.

```sh
dsh web --host 100.x.y.z                 # the computer's Tailscale address
```

Then choose **Local network** in the app and paste the full `http://100.x.y.z:3080/?token=…` link.
The token in the link signs the phone in. An older harness needs the small patch described in
[`harness/README.md`](harness/README.md) instead of `--host`.

Tailscale encrypts the transport, but the harness still trusts anyone who holds the link, so keep it
private. For a setup with a password, encryption and device pairing, install
[dsh-relay](https://github.com/sorsama/deepseek-harness-relay) and choose **Relay** instead.

### Same Wi-Fi as the computer

```sh
dsh web --host 192.168.1.20              # the computer's real LAN address
```

Choose **Local network**, paste the link, connect. Local network mode checks the token but does not
encrypt anything, so use it only on a network you trust.

### On the phone itself

Choose **This phone** and tap **Set up**: the app downloads the harness, verifies it and runs it, then
signs in. This is a beta — it was tested on emulators and one Samsung phone, so it may not work on
every device. See [`harness/ON-DEVICE.md`](harness/ON-DEVICE.md).

## Building from source

JDK 17 and Android SDK 35, from the repository root. No sudo, no extra tooling.

```sh
export JAVA_HOME=<jdk-17>
export ANDROID_HOME=<android-sdk>

./gradlew --no-daemon :app:assembleGithubDebug      # debug APK (what the fork CI ships)
./gradlew --no-daemon :app:assembleGithubRelease    # release APK, signed when the keystore env is set
```

The debug output lands in `app/build/outputs/apk/github/debug/app-github-debug.apk` (about 32.7 MB)
and installs with `adb install -r`.

To check the app against a real harness, build a harness checkout and run the conformance suite:

```sh
DSH_HARNESS_SRC=/path/to/deepseek-harness ./gradlew --no-daemon :conformance:test
```

Release builds take their version from the git tag. [`docs/dshu/BUILD.md`](docs/dshu/BUILD.md) has the
local steps including signing and the checksum, and [CONTRIBUTING.md](CONTRIBUTING.md) covers the
development loop, the module layout and the release steps.

| Path | Contents |
|---|---|
| `app/` | The Android app: screens, connection, notifications, translations |
| `core/` | Plain Kotlin protocol code: wire types, RPC and stream clients, reconnect logic, the session event fold |
| `conformance/` | Tests that start a real harness and check every call the app makes |
| `mock-harness/` | A small fake harness server for tests |
| `tools/capture/` | Records real harness traffic as test fixtures |
| `harness/` | Setup guides for the built-in harness, local network and Termux |
| `docs/dshu/` | Fork build notes, fork history, identity and compatibility records for this fork |

## Troubleshooting

| Symptom | What to check |
|---|---|
| App cannot reach the harness on the LAN | `dsh web --host <LAN-IP>` was used, not the default loopback; the PC firewall allows port 3080; phone and PC are on the same subnet |
| USB connection fails after unplugging | Re-run `adb reverse tcp:3080 tcp:3080`; confirm `adb devices` lists the phone as `device`, not `unauthorized` |
| Tailscale address does not answer | Server started with `--host` set to the Tailscale IP, Tailscale is up on both devices, and the tailnet ACL allows the port |
| Sign-in rejected | The token in the pasted link is stale after a harness restart; copy the freshly printed link |
| Gradle build fails on SDK | `ANDROID_HOME` points at a SDK with platform 35 and build-tools installed, and `JAVA_HOME` is JDK 17 |
| Built-in harness stops in the background | Android battery optimisation and the background process limit; the harness page checklist covers both, and some phone makers need their own setting |
| Unit test flake in `RuntimeEngineTest` | A known upstream flake; re-run that test in isolation |

Failures are surfaced in the UI with the reason, so start from the message the app shows.

## Compatibility

The fork is built and tested against **DSH-U `0.2.3-alpha.4`**. The app tracks the harness protocol,
so an older harness still works for the basic session flow, but newer features need a newer harness.
[docs/dshu/COMPATIBILITY.md](docs/dshu/COMPATIBILITY.md) records the pairing used for this fork.

## Test status

Real runs on this fork, not estimates:

| Check | Result |
|---|---|
| `./gradlew --no-daemon :core:jvmTest` | 1373 tests, 0 failures |
| `./gradlew --no-daemon :app:testGithubDebugUnitTest` | 1208 tests |
| `./gradlew --no-daemon :app:testPlayDebugUnitTest` | 939 tests |
| Conformance suite | 24 of 24 |
| Local APK builds | 3 APKs, exit code 0 |
| CI `.github/workflows/fork-build.yml` | last run SUCCESS (run 49685742161) |

Not verified, and marked as such:

- Starting a new conversation on a physical device: **UNTESTED**.
- A confirmation dialog for the security-entry preset: **not implemented yet**.
- Uploading an APK release: **none published**; `gh release list` is empty.

## Contributing

Issues and pull requests go to the fork: `https://github.com/tmttimo5ratag/deepshu/issues`. Read
[CONTRIBUTING.md](CONTRIBUTING.md) first for the setup, build and test loop, the module layout and the
conventions. Keep the upstream attribution in place; a change that removes it will not be merged.

## Security

Read [SECURITY.md](SECURITY.md) and [docs/SECURITY.md](docs/SECURITY.md) before connecting over a
network. A signed-in phone can do anything the agent can do, and the agent runs commands on the host.
Treat signing in like handing out shell access.

- Local network mode checks the token but does not encrypt traffic.
- Relay mode adds encryption, a pinned certificate and device pairing.
- The `dsh web` link is a credential: anyone holding it can sign in until the harness restarts.
- Report problems privately through the fork's advisory channel,
  `https://github.com/tmttimo5ratag/deepshu/security/advisories/new`, never in a public issue.

## Credits and license

The Android client is a fork of [DSH Mobile](https://github.com/sorsama/deepseek-harness-mobile) by
`@sorsama` and its contributors, at base commit `9f90da4214f0446aaab3486eb310c41d226337af`. Upstream
copyright and attribution are preserved throughout this repository.

[LICENSE](LICENSE) is MIT. Third-party material bundled with the app is listed in
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). DeepSeek Harness and its brand belong to their
owners; this project is not affiliated with them.

<!-- sponsors:start -->
<!-- sponsors:end -->

## Links

- Fork: `https://github.com/tmttimo5ratag/deepshu` (default branch `fork/dev`)
- Fork history and identity: [docs/dshu/FORK.md](docs/dshu/FORK.md)
- Backend DSH-U: `https://github.com/tmttimo5ratag/deepseek-harness-uncensored-id`
- Upstream client: `https://github.com/sorsama/deepseek-harness-mobile`
- Relay plugin: `https://github.com/sorsama/deepseek-harness-relay`
