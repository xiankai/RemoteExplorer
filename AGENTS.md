# Remote Explorer

An Android and iOS SMB/CIFS browser aimed at media: save Samba connections, browse folders as a
gallery, get thumbnails for images and video, swipe through images, hand other file types to
external apps, and browse by tags from gallery-dl's rolled-up index on the share.

Tags come from a `TagSource`. Every connection runs the same `CombinedTagSource`: the index
(`IndexFileTagSource`), the alias layer (`AliasFileTagSource`) and author captions
(`AnnotationFileTagSource`). It is a union, not a fallback chain — each reads its own part of
the index, and a share can have any of them or none. Whichever fills the tables, reads always
come back out of Room, so browsing by tag stays offline.

XMP sidecars are not read any more (#112). Their tags reach the app through the index's
`scope: file` records. `FileType.TAG` and `LocalFile.tagStatus` stay in the schema only so rows
cached before the change still load; nothing writes them.

Written pre-agentically between Nov 2024 and Apr 2025, dormant until Mar 2026. Treat older
code as deliberate but undocumented — several oddities below turned out to be load-bearing.

## Architecture

Two Gradle modules and an Xcode host, Kotlin Multiplatform + Compose Multiplatform + Material3, manual DI, roughly
clean-architecture (#141):

- **`:shared`** holds everything portable in `commonMain`: UI, view models, repositories, Room
  and the tag index. `androidMain` has what is Android's alone: SMBJ, the local-folder source,
  Keystore, WorkManager, the thumbnail decoders and the Jetty engine.
- **`:androidApp`** is `MainActivity`, the manifest, launcher resources, signing, Sentry's
  plugin and the FFmpeg native build, which the multiplatform library plugin cannot do.
- **`iosApp/`** is the Xcode project. Its build runs Gradle for the `Shared` framework, and its
  Swift supplies what Kotlin cannot reach: SMB through AMSMB2 (`SmbConnector`) and the
  credential key in the Keychain (`KeychainCredentialCipher`).

Common code reaches the platform through `AppPlatform` (`AppGraph.kt`), which hands over whole
services, and through small `expect` functions in `utils/`, `data/` and `ui/platform/`. Nothing
in `commonMain` may name `java.*` or `android.*`; `:shared:compileKotlinIosSimulatorArm64` is what catches it,
on a Mac only, because CI runs on Linux.

```
MainActivity ── AppGraph (hand-wired DI, commonMain) ── AppPlatform (AndroidPlatform)
  ├ ExplorerViewModel   path/nav stack, files, connections, tags, thumbnails, sort/filter
  └ SettingsViewModel
       Repositories: File / Server / Connection / Tag / Settings / ThumbnailManager
       DataSources:  RoutingFileDataSource ─┬ SambaFileDataSource (SMBJ)
                                            └ LocalFileDataSource (java.io.File)
                     LocalDatabaseDataSource (Room v28)
```

**iOS supports SMB shares only.** `supportsLocalFolders` is false there, which hides the
local-folder connection type, pairing, the thumbnail cache location and the "SD card or NAS"
toggle; `NoLocalRoots` stands in for the local source. The loopback server runs on Ktor's CIO
engine, so Sketch and the in-app AVPlayer read the same URLs as on Android. Containers
AVFoundation cannot open (AVI, MKV) keep the placeholder icon. There is no signing setup: it is
built for the simulator, and only tried there.

**Two kinds of connection.** A `Connection` is an SMB share or, with `type = LOCAL`, a folder
on the device itself — a Syncthing'd copy of a share (#51). Both get a `connectionId`, so every
table keyed by connection works for either, and everything that reads a file holds the one
`RoutingFileDataSource` and never asks which kind it has. A local root is read with plain
`java.io.File` under all-files access (`MANAGE_EXTERNAL_STORAGE`), confined to its folder, and
never lists or opens Syncthing's own files (`.stfolder`, `.stversions`, temp files). It indexes
no tags of its own.

**Pairing** says a local folder is a copy of a remote one, matched by relative path.
`Pairings.canonicalize` names a paired local file as its remote twin, and it is the one name
for a file everywhere that identifies one: the view model applies it before `constructUrl`
(Sketch keys its cache by URL) and the server applies it again on receipt, before the
thumbnail cache key and the recorded thumbnail outcome. Where the bytes come from is a
separate question — `SourceResolver` reads the local copy when it has the file and the share
otherwise, whichever side the request came from, opening that connection on demand. Keep
the two apart: a key computed from the *served* identity splits the cache again. Pairings are
edited from the local root's connection screen and shown, read-only, on the share's.

A paired pair is **one entry** on the connections list (#190): a share copied to a local root
whose folder is there and readable is left off the list (`ConnectionList`), since the local
root's listing already merges both sides. Pull the card or revoke all-files access and the
share is listed again. The share stays reachable from the local root's connection screen
(Open / Edit), a remembered location on it restores into the local copy, and browsing a paired
folder schedules the tag scan for the share — a hidden share is never opened, so nothing
else would refresh its tags.

**The central trick.** `ServerRepository` runs an embedded Ktor/Jetty HTTP server on
localhost that re-serves SMB files over HTTP with `Range` support. Everything downstream
then consumes plain URLs — Sketch loads thumbnails, `ACTION_VIEW` hands video to external
players — without downloading files first. URLs look like
`http://127.0.0.1:<port>/<path>?connectionId=N&token=T[&thumbnail=true]`. `T` is
`LoopbackToken`, 256 random bits made once per install and kept in the `loopback_server`
shared preferences; the server answers 403 to any request without it, HEAD and OPTIONS
included. It must stay stable across launches, because the URL is Sketch's cache key.

**Room is a mirror, not just preferences.** `LocalFile` caches the remote listing with
per-file `tagStatus` / `thumbnailStatus` state machines. `listFiles` serves from the DB and
only hits SMB when the DB is empty or you pull-to-refresh.

**What has been viewed is user data, not cache** (#76). `FileView` holds one row per file
actually opened or watched, keyed by the canonical identity, and nothing but `ViewRecorder`
writes it: never put a view column on `LocalFile`, which the reconcile deletes and resets.
An image counts after `IMAGE_DWELL_MILLIS` on a settled page in the viewer. Anything handed
to another app counts as a launch, and video and audio add `watchedSeconds` from the bytes
the loopback server sends (`PlaybackSessions`: ranges merged per session, converted by the
container's duration, clamped by wall clock). Folders and tags are queries over the table,
never stored rollups. A viewing day starts at a configured time (noon) in a configured zone
(`Asia/Tokyo`), both read at write time.

**The tag index protocol.** Files live under `gallery-dl/_index/` relative to the share
root. Three independent parts, each with its own contract:

- `index.ndjson` (+ `.gz`) and `index.meta.json` — an append-only log of directory-scoped
  records, last record per path wins. Same `generation` → range-read from the stored byte
  offset (`TagIndexIngest`); a different one → full pull that *replaces* the connection's
  rows. A resume whose first line will not parse means the log was replaced underneath,
  and re-pulls.
  A directory record also carries where it came from: `url`, `original` on a duplicate, and
  `file_urls` for files that came from elsewhere. `SourceLink` holds one row per folder
  (empty `filename`) or file, and "Open original" uses a file's own link before its folder's.
- `aliases.ndjson` and `aliases.meta.json` — groups of raw tags that mean the same thing
  (`眼鏡` ↔ `female:glasses`). Rewritten whole on every build and the generation bumps
  every time, so there is no offset: a new generation replaces the connection's `TagAlias`
  rows. Resolved at **query time**: opening a tag lists everything carrying any member of
  its group, one hop, never chained. `canonical` is the group's key and nothing parses it,
  but since the curated digiKam tags became the canonicals it reads as a
  name, so the list shows it — minus the `?/` the editor puts on one still waiting for a root.
  The meta also carries `hidden`: tags hidden in the editor, groups already expanded. They
  arrive with the groups into `TagHidden` and are left out of the tag list, not out of a
  gallery's own tags. It also carries `labels`, pixiv's own English for its tags. A labelled
  tag in no group becomes a provisional one at ingest (`translatedGroups`), stored as
  `translated/騎乗位 · cowgirl position`, so it lists as one entry and any raw tag spelling
  that English joins it. A tag whose English only names an existing group is not merged: that
  is a question for the editor.

- `annotations.ndjson` and `annotations.meta.json` — author captions,
  read with the same generation/byte-offset protocol as the index, keyed by `path` + `id`,
  last record wins. Only a live `quality: narration` record is kept; a tombstone or any other
  verdict (`not`, `minor`) removes it. An `llm:translate-en:*` record with `derived_from` is
  the English shown first, and only while its source is live. The index record's
  `annotations: ["narration"]` drives the tile badge. Both are behind the off-by-default
  "Show author captions" setting. The text is the authors' own words: never put real
  caption text in a commit, test or fixture.

All three metas spell `generation` as an integer and `built_at` as an ISO string. The fixture once
spelled them differently, the parser matched the fixture, and the real index silently read as
absent — an unreadable meta is deliberately treated as no meta. The tag list shows one entry
per alias group, labelled by its canonical, and counts what opening it lists across the whole
group.

**Native.** Prebuilt FFmpeg 7.1.1 (`androidApp/src/main/cpp/ffmpeg/`, LGPL, rebuilt from source by `tools/ffmpeg/build.sh`; see `THIRD_PARTY_NOTICES.md`) plus a JNI wrapper that decodes the
first video frame. It is the *second* video decoder: `PlatformVideoThumbnailSource` goes
first and is cheaper, and FFmpeg covers what the device has no codec for — about 7.6% of the
real library is DivX/Xvid `.avi`, which is why the native build cannot be deleted (#41).

Both decoders read through one `RemoteRandomAccess`, a seekable ranged reader over whichever
source the connection has:
Android's `MediaDataSource` and FFmpeg's AVIO callbacks are the same abstraction spelled
differently. Nothing copies a prefix of the file any more.

## Running it

```bash
tools/fixture/up.sh up -d                                                   # once
tools/dev-seed-connection.sh                                                # once per emulator
tools/dev-run.sh --shot /tmp/app.png                                        # every change
```

On iOS, `tools/ios-run.sh --shot /tmp/app.png` does the same in a simulator. The first build
takes several minutes, later ones under one. Reach the fixture at `127.0.0.1`, port 1445.

`.claude/skills/run/SKILL.md` carries the detail. A green build proves nothing about this
app — read the screenshot.

Requires: JDK 21, SDK 37, NDK 27.2.12479018, cmake 3.22.1, and an **arm64** device. The
`rex-api36` AVD is arm64-v8a.

## Things that will bite you

- **arm64 only.** The bundled FFmpeg ships `arm64-v8a` and nothing else, so `abiFilters` is
  pinned in `defaultConfig`. An x86_64 emulator installs fine and then dies inside
  `System.loadLibrary("ffmpeg")`. `dev-run.sh` refuses early.
- **Release-only bugs are a recurring class here.** The 16 KB page-size fix, the ktor/Jetty
  breakage and an NDK segfault all reproduced only in release. Check anything touching
  ffmpeg/JNI, the Ktor server or packaging with `--variant releaseDebug`, which installs
  side by side under a `.releasedebug` application id. It departs from `release` in exactly
  two ways, both so it can be run at all on a dev machine: it is `isDebuggable` (otherwise
  `run-as` is refused and `dev-seed-connection.sh` cannot write the fixture connection, and
  a Play-image emulator has no `adb root`), and it falls back to the debug keystore. Neither
  touches packaging or the native build, which is what the variant is for.
- **Signing is optional by design.** `keystore.properties` and the `.jks` are gitignored;
  the build registers the release signing config only when both exist, so a plain clone can
  build `debug`. CI writes both before building. Consequence: a `release` task with no
  signing material produces an *unsigned* artifact rather than failing loudly — and an
  unsigned APK builds fine and then dies at install with
  `INSTALL_PARSE_FAILED_NO_CERTIFICATES`. `releaseDebug` is exempt, per above.
- **macOS ships bash 3.2.** No `mapfile`, no `${var^}`. Scripts in `tools/` target 3.2.
- **Port 445 is taken on macOS** by its own SMB server, which is why the fixture publishes
  1445 and why `Connection.port` exists.
- **Do not drive the connection form by tapping coordinates.** The form scrolls to keep the
  focused field above the keyboard, so every pre-captured coordinate goes stale
  mid-sequence and values land in the wrong fields silently. Tap the first field once, then
  move between fields with `input keyevent KEYCODE_TAB`. To just get a working connection,
  `tools/dev-seed-connection.sh` writes the row into Room instead.
- **Tap by real bounds**, never by eyeballing a screenshot: `adb shell uiautomator dump`,
  then tap the node's centre. While the mobile MCP is connected that dump is killed and
  writes nothing; take the bounds from `mobile_list_elements_on_screen` and tap with
  `adb shell input tap` instead (`.claude/skills/run/SKILL.md`). Cold start is ~10s; `am start -W` blocks until drawn.
- **A trailing `moov` atom is handled now, and used to be fatal.** Neither decoder needs
  `+faststart` any more — both seek to the end for the index. It was fatal because our AVIO
  shim answered `AVSEEK_SIZE` with the length of the 2 MB prefix it had copied, so the
  demuxer was told the file ended before its own index. `no-faststart.mp4` in the bench
  fixture is the regression test: it must come back 200, not 404.
- **There is no Firebase.** The `google-services` plugin is applied nowhere, so a
  `google-services.json` would be inert — one was committed for a long time and never read.
  Adding the file alone does nothing; adding the plugin is the actual decision. Its API key
  is still in git history, but the Firebase project behind it was shut down on 2026-09-27
  (#15), so the string is inert. Note the general rule it illustrates: deleting a secret from
  `HEAD` does not remove it from history, so a real credential is rotated at the source,
  never just deleted.
- **Credentials are encrypted by a Room type converter, not by callers.** `Connection.password`
  is a `SecretText`, and `CredentialConverters` is the single place it changes form — so no
  call site can forget. Two traps live here. `SecretText` must NOT become a `@JvmInline value
  class`: Room unwraps those itself, which silently persists the plaintext and skips the
  converter, and the failure looks exactly like success. And rows written outside the app stay
  in the clear on purpose — `tools/dev-seed-connection.sh` talks to SQLite directly and cannot
  reach the Keystore — so anything without the `enc:v1:` prefix is read back as-is rather than
  decrypted into garbage. The 8→9 migration rewrites the plaintext already on disk and is
  idempotent, because a re-run that double-encrypted would strand a user outside their share.
- **The thumbnail cache is not always in `cacheDir`.** A setting can point it at an SD card
  (#43), so anything that clears or counts it has to ask where it is —
  `tools/bench/thumbnails.sh --cache-dir`. A harness that assumes `cache/thumbnails` clears
  nothing, passes its own "cache is empty" check, and then measures cache hits as if they
  were work.
- **Never pass a suspend call as an argument to an Objective-C subclass's constructor.**
  Kotlin/Native 2.4.21 crashes at link time ("Expected a constructor call"), long after the
  compile passed. Call it first, then construct from a plain function (`presentPlayer`).
- **DAO functions are `suspend` or return a `Flow`.** Room refuses a blocking one in
  `commonMain` as soon as a non-Android target exists.
- **Room schema directories are named after the database CLASS**, e.g.
  `shared/schemas/com.bespectacledcyborg.remoteexplorer.data.db.AppDatabase/`. Room reads only
  the directory matching the current fully-qualified name, so schemas left behind by a
  package rename are unreachable, not history. The live ones are load-bearing: deleting
  `5.json` would break `AutoMigration(5, 6)` at compile time.

## CI and release

Two systems, deliberately:

| | where | trigger | does |
|---|---|---|---|
| Pre-merge checks | **GitHub**, `.github/workflows/ci.yml`, relayed into Forgejo's `build / checks` | push to any branch (the mirror carries every branch) | shellcheck, unit tests, lint |
| Automated review | Forgejo, `.forgejo/workflows/review.yml` | CODEOWNERS auto-request | `stack-reviewer` posts findings |
| Sideload publish | Forgejo, `.forgejo/workflows/publish.yml` | daily at noon (skipped if master is unchanged), `publish-*` tag, or run by hand | signed APK → the sideload file server (one copy, overwritten) + Forgejo release (latest 3 kept) |
| Release | **GitHub** `xiankai/RemoteExplorer` | push to `master` | `bundleRelease` → Play internal, draft |
| Release tag | Forgejo, `.forgejo/workflows/release-tag.yml` | push to `master`, while `ANDROID_CI_LOCAL` is unset | tags master `release-<versionCode>`, unless only Markdown changed since the last tag |
| Sideload release | **GitHub**, `.github/workflows/release.yml` | a `release-*` tag pushed to Forgejo (the mirror carries it), or run by hand with that tag | APK signed with the sideload key → GitHub release, for Obtainium |

A change that touches only Markdown skips the checks and the release. The reviewer still
runs.

**The checks run on GitHub-hosted runners** (#179). Forgejo's `checks` job only waits for the
`ci.yml` run on the PR's head SHA and passes or fails with it, linking the run. Set the repo
Actions variable `ANDROID_CI_LOCAL=1` to run them on a self-hosted Forgejo runner labelled `android` instead
(`checks-local`); `checks` then passes that job's result through, so the required status
never changes name. The relay reads GitHub without a token, which needs the repo public; for a private one, pass a read-only token as `RELAY_GITHUB_TOKEN` in the relay step. It waits 8 minutes before its first call and then polls every 2, which keeps several PRs at once inside GitHub's 60 anonymous calls an hour.

Turning `ANDROID_CI_LOCAL=1` on? Also turn the `android` runner's Actions cache back on first,
or the Gradle cache steps restore nothing: one homelab-infra PR that sets `cache.enabled: true`
in `stacks/act-runner/runner-config-android.yml` and restores its `172.17.0.1:40716` publish
(homelab-infra README, "Runner scopes"; homelab-infra#234). Turn both off again when the
variable is unset.

**The sideload build runs daily at noon** (#118, #123): merging doesn't publish, because each
release build costs the self-hosted runner 20-odd minutes. At 12:00 Asia/Tokyo the job builds master, unless
the newest release already is master, in which case it stops before the build. To ship sooner:

```bash
t=publish-$(date +%Y%m%d-%H%M); git fetch origin && git tag "$t" origin/master && git push origin "$t"
```

The job builds the tagged commit, refuses one that isn't on master or would install as a
downgrade, then overwrites the APK on the sideload file server and makes the `v<versionCode>` release. Obtainium
sees the new file at the same URL.

**The GitHub sideload release** (#179) takes the tag from Forgejo because the push mirror
prunes any ref GitHub has that Forgejo lacks: a tag GitHub made itself would vanish on the
next push. Every merge to master ships: `release-tag.yml` tags it on Forgejo with the
commit's timestamp, which is also its versionCode. To ship by hand, tag master on Forgejo:

```bash
t=release-$(date +%Y%m%d-%H%M); git fetch origin && git tag "$t" origin/master && git push origin "$t"
```

It signs with the same `sideload` key, held in GitHub Actions secrets `SIDELOAD_KEYSTORE_*`,
so a GitHub build installs over one from the sideload file server. `publish.yml` now runs
only while `ANDROID_CI_LOCAL=1`, and uploads to the repo Actions variable
`SIDELOAD_UPLOAD_URL`: the full URL of the APK file on a server that accepts `PUT` and WebDAV
`MOVE`. The step fails if it is unset.

The sideload job is the one that pays for the NDK, holds a signing key of its own
(`SIDELOAD_KEYSTORE_*`, generated 2026-09-19, alias `sideload`) and cannot be moved to GitHub,
because the sideload file server is only reachable from the runner's network. Obtainium
installs from that file's URL; it
could read the Forgejo releases instead only if this repo were public, since its Forgejo
source has no token field.

`origin` is Forgejo; the release pipeline lives on GitHub and holds the only copy of the
release keystore (as Actions secrets, which cannot be read back).

**The local workflows run in the registry's `android-ci:live`**, an image with the SDK, NDK,
cmake, shellcheck and Node already in it. Nothing is installed per run. It is built into the
Forgejo registry and promoted to `:live` after a reviewed merge. The runner never pulls it:
it has no registry login and runs the copy the `android-ci` stack keeps on the host, so the
repo Actions variable `ANDROID_CI_IMAGE`, which both workflows name, must hold the full ref
exactly.

**The PR checks skip the native build and the APK.** The arm64-only prebuilts mean CI could
not run the result anyway. `assembleDebug` is covered on a developer machine by
`tools/dev-run.sh`.

`-Prex.skipNative` is what achieves that, and it is load-bearing. Inspecting the task graph
is **not** sufficient to conclude the NDK is unused: no CMake task enters the graph for
`lintDebug` or the unit tests, yet merely *declaring* `externalNativeBuild` makes AGP
resolve `ndkVersion` at configuration time, so an unguarded run downloads the whole NDK to
compile nothing. That mistake shipped once and was caught by reading a CI log. Measured on
`lintDebug --dry-run --info`: 76 NDK references without the flag, zero with it.

Never use the flag to produce an installable artifact — the APK would ship without
`libffmpeg.so` and die inside `System.loadLibrary` at the first video thumbnail.

Workflows here follow these conventions: `pull_request` rather than
`pull_request_target` for anything executing PR code, no third-party Actions, the ephemeral
run token unset before PR code runs, and jobs combined because the runner pool is capacity 2.

### The reviewer

`stack-reviewer` reviews every PR. Settle its findings **in the same commit**: fix genuine
bugs, and mark accept-by-design items with a `stack-reviewer-ignore: <reason>` pragma on the
line — an unsettled item returns with a fresh fingerprint every round. Pushing re-triggers a
pass; the second pass is incremental and cheap.

## Known issues

Not yet fixed, roughly by user-visible impact:

1. **Any app handed a loopback URL can read every connection through it.** Each request
   needs the per-install token as well as a `connectionId` (#127), so an app that only
   knows the port gets 403. But the token is in every URL given to an external player by
   `ACTION_VIEW`, and it is one token for every connection and every path, kept for the
   install. A local root widens what such an app can reach: with all-files access, anything
   under a configured root. `LocalFileDataSource` confining every path to its root is what
   keeps that to the root rather than the whole of shared storage.
2. **Tests are thin.** `FileRepositoryTest` covers the cached-and-filtered path and
   `AppDatabaseMigrationTest` covers the v5→v13 chain, and the tag index, alias layer and
   their queries have DAO tests against a real Room database. `LoopbackServerTest` drives the
   Ktor range server's own routes (GET, ranges, HEAD, 403/404s, thumbnails) in-process and once
   through real Jetty. The JNI decoder is still untested, and there is no `androidTest/`
   source set at all.

   The migration tests run under **Robolectric as JVM unit tests**, not on a device, because
   `MigrationTestHelper` needs an `Instrumentation` but CI has no emulator — so they sit
   inside `:shared:testAndroidHostTest`, which CI already runs. Robolectric serves the host
   test's merged assets, which is why `shared/build.gradle.kts` adds the exported schemas to
   the host test's `sources.assets`; adding them to `androidMain` would ship them in the APK.

The entries that used to live here — search doing nothing, stacked collectors, tags not
refreshing in-session, the two inert settings, `fallbackToDestructiveMigration()`, the dead
code and the stale `com.example.remoteexplorer.*` schema directory — were cleared by PRs #6,
#7, #9, #11 and #12, and the Firebase key in history by shutting its project down (#15). The
reasoning is in those commits; this file tracks what is still true.
