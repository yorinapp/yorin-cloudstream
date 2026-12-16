# Yorin CloudStream add-on

Imported into yorin-server from yorinapp/yorin-cloudstream at commit c90fa76a5ddd0b3e0fa5fed1e6de25cd4d2225c3
(2026-12-14) as a plain copy; its history stays in that repository. Its engine is the shared `engine/` module of this
repository (the same code Yorin Server runs on the JVM); what is Android-only is here.

**Not affiliated with CloudStream.** "CloudStream" is used only to say what this app is compatible with.

A small Android companion app for [Yorin](https://yorin.app). It installs CloudStream extensions (`.cs3`) from
CloudStream repositories, loads them, and serves each one to Yorin as an ordinary
[Stremio add-on](https://github.com/Stremio/stremio-addon-sdk) over HTTP on the device itself. Yorin stays
Apache-2.0 and ships no CloudStream code; this app is GPL-3.0 because it bundles CloudStream's GPL-3.0 library.

It has **no launcher icon**. The only screen is an extension's own settings, opened from Yorin. It ships no
extension, no repository and no site: users add the repositories they choose.

Application id `app.yorin.cloudstream` (the Nightly build uses `app.yorin.cloudstream.nightly`).

## How Yorin talks to it ("Bridge interface v1")

- **Permission.** `app.yorin.cloudstream.permission.BRIDGE` (`protectionLevel="signature"`), declared here and in
  Yorin. Both apps are signed with the same key, so only Yorin can use the bridge.
- **Handshake.** `query(content://app.yorin.cloudstream.bridge/handshake)` returns one row: `port`, `token`
  (43 random URL-safe characters, new on every process start), `apiVersion` (1), `versionName`. The authority is
  `app.yorin.cloudstream.nightly.bridge` in the Nightly build.
- **Keep-alive.** Yorin binds the exported service with action `app.yorin.cloudstream.BRIDGE`. The server runs while
  anything is bound, and for two minutes after a handshake or the last unbind.
- **HTTP**, on `127.0.0.1:<port>` only, every path under `/<token>/` (a wrong token is a plain 404):
  - `GET status`
  - `GET repos` (`?refresh=1` re-reads the repository), `POST repos {"url"}`, `DELETE repos?url=...`
  - `POST extensions/install`, `POST extensions/update` with `{"repoUrl","internalName"}`,
    `DELETE extensions/<internalName>`
  - `GET addons` lists `{internalName, name, manifestUrl}` for each extension that loaded
  - the Stremio add-on of each extension under `x/<internalName>/`: `manifest.json`, `catalog/...`, `meta/...`,
    `stream/...`, `subtitles/...`
- **Settings.** Yorin starts the activity with action `app.yorin.cloudstream.SETTINGS` and extra `internalName`.

### Mapping

| CloudStream (`MainAPI`) | Stremio |
| --- | --- |
| `mainPage` rows, `getMainPage(page)` | `catalog` per row and type (`a<api>r<row>`); `skip` is converted to a page number with the first page's size |
| `search(query, page)` | `catalog` `a<api>s` with the `search` extra |
| `load(url)` | `meta`; series and anime episodes become `videos` |
| `loadLinks(data)` | `stream`: quality and source in `name`, headers in `behaviorHints.proxyHeaders.request` (and `notWebReady`), magnets as `infoHash` |
| subtitle callback | `subtitles` (language as ISO 639-2) |

Ids are `cs3:<internalName>:<base64url>`. For metas the payload is the title url; for a series video it is the
episode's `data`; a movie's stream request carries the title url, so the add-on calls `load` first and then
`loadLinks(dataUrl)`. `GET catalog` for a movie row returns only movie-typed items, and the same row exists once
per Stremio type the provider supports.

## The engine

CloudStream's own code, not a rewrite (all from `recloudstream/cloudstream` at the commit in `NOTICE`):

- The **`library` module**, as the `library-android` artifact JitPack builds from that commit
  (`com.github.recloudstream.cloudstream:library-android`): `MainAPI`, `APIHolder`, `ExtractorApi` and all its
  extractors, `app` (NiceHttp), `AppUtils`, `ExtractorLink`, `WebViewResolver`, the JS helpers. This is the same
  library extensions are compiled against.
- The **app-side classes** extensions link against, copied into `android-addon/compat/` with a header naming their upstream
  path: `Plugin`, `CloudflareKiller`, `DdosGuardKiller`, the OkHttp client setup, `CloudStreamApp` (context and
  key/value helpers), `AcraApplication`, `DataStore`, and the parts of `CommonActivity` extensions call
  (`showToast`, the current activity). Upstream's UI (Compose, fragments, player, sync) is not included.
- Plugin loading (`src/main/kotlin/app/yorin/cloudstream/engine/DexPluginLoader.kt`) follows upstream's `PluginManager`: a `PathClassLoader` over the `.cs3`, the class named in
  `manifest.json`, then `load(context)`; read-only files for Android 14+; resources when `requiresResources`.

New code: repository parsing, installed-state storage, the Stremio mapping and the admin API in the shared
`engine/` module (with their tests); the HTTP server, the plugin loader and the bridge components under
`android-addon/src`.

### Why NanoHTTPD

One dependency of about 100 KB, no coroutine or Netty machinery, binds to a given address (`127.0.0.1`) in one
constructor argument, and a thread per connection is right for a handful of local clients. Ktor CIO would need
engine, content negotiation and a larger dependency tree for no gain here; the request handlers are plain suspend
functions called with `runBlocking` on NanoHTTPD's worker threads.

## Build

Needs JDK 21 and the Android SDK (`ANDROID_HOME`); without an SDK these modules are left out of the build (see
`settings.gradle.kts`, `-Pyorin.android=true|false`). From the repository root:

```
./gradlew :engine:test :android-addon:testDebugUnitTest :android-addon:example-extension:testDebugUnitTest
./gradlew :android-addon:assembleRelease                           # app.yorin.cloudstream
./gradlew :android-addon:assembleRelease -Pyorin.nightly=true      # Nightly flavour of the id
```

Release signing reads `YORIN_SIGNING_STORE_FILE`, `YORIN_SIGNING_STORE_PASSWORD`, `YORIN_SIGNING_KEY_ALIAS` and
`YORIN_SIGNING_KEY_PASSWORD` from the environment only; without them the release APK is unsigned.
Debug builds use the debug key and relax the handshake permission (`src/debug`), so
`adb shell content query --uri content://app.yorin.cloudstream.bridge/handshake` works. Release builds don't.

`.github/workflows/release-android-addon.yml` builds and signs the APK (`YorinCloudStream.apk`, or
`YorinCloudStream-Nightly.apk`); it only runs when started by hand.

## Example extension and a manual check

`android-addon/example-extension/` is a CloudStream extension in the shape of the plugin template, for a fictional site whose
pages are in `example-extension/site/`. Its tests serve those pages locally. To try the whole path on a device or
emulator:

```
./gradlew :android-addon:example-extension:exampleRepo    # build/example-repo/{repo.json,plugins.json,ExampleProvider.cs3}
(cd android-addon/example-extension/build/example-repo && python3 -m http.server 8098 --bind 127.0.0.1) &
(cd android-addon/example-extension/site && python3 -m http.server 8099 --bind 127.0.0.1) &
adb reverse tcp:8098 tcp:8098; adb reverse tcp:8099 tcp:8099
adb install android-addon/build/outputs/apk/debug/android-addon-debug.apk
adb shell content query --uri content://app.yorin.cloudstream.bridge/handshake
adb forward tcp:18080 tcp:<port>
curl -X POST -d '{"url":"http://127.0.0.1:8098/repo.json"}' http://127.0.0.1:18080/<token>/repos
curl -X POST -d '{"repoUrl":"http://127.0.0.1:8098/repo.json","internalName":"ExampleProvider"}' \
  http://127.0.0.1:18080/<token>/extensions/install
```

## Limits

- Extensions that need CloudStream's app UI beyond a settings dialog (its fragments, layouts, `R` ids, view
  bindings) fail to load or to open their settings: the app's UI classes are not here.
- `VideoClickAction` (play-in-external-app actions) and anything that needs CloudStream's player, downloads,
  sync accounts or backup is absent; extensions that call `registerVideoClickAction` fail to load.
- Subtitle headers and `audioTracks` of a link are not passed on; DRM links are dropped.
- Anime episodes with both Sub and Dub appear twice, the dub marked "(Dub)".
- An extension with several providers is served as one add-on: catalogs are prefixed by provider, and a stream
  for an episode's `data` tries the provider whose `mainUrl` prefixes it, then the others.
- Short codes for repositories (not URLs) are not resolved.
