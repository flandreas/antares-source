# Antares web editor

A full circuit editor and simulator in the browser, built on the same Kotlin core as Antares Desktop.

## Running

Requires JDK 25 (for the Kotlin/JS build), Node 20+ and pnpm.

```sh
pnpm install
pnpm kotlin        # builds the Kotlin/JS library (../build/antares/dist/js/productionLibrary)
pnpm dev           # copies libraries/samples/translations to public/data and starts Vite on :5317
```

`pnpm build` creates a static site in `dist/` that can be hosted anywhere; it needs no server.

## Hosting

`dist/` is a static site, but how it is served matters a lot for the first load (about 2 MB with Brotli, 6 MB
uncompressed):

- **Compression:** the build writes a Brotli (`.br`) and a gzip (`.gz`) copy next to every compressible file. Serve
  them when the browser accepts them, e.g. nginx `brotli_static on; gzip_static on;`, Caddy `file_server
  { precompressed br gzip }`, or Netlify/Cloudflare Pages (which compress on their own). Make sure the Wasm engine
  (`application/wasm`) is compressed too: many servers skip that type, and Brotli makes it 4.8 → 1.0 MB.
  `vite preview` doesn't serve the precompressed files and sends the Wasm uncompressed; use it for testing only.
- **Content types:** `.wasm` must be served as `application/wasm` and `.mjs` as `text/javascript`.
- **Caching:** files in `assets/` and `wasm/<hash>/` have content hashes in their paths and can be cached for good
  (`Cache-Control: public, max-age=31536000, immutable`). Serve `index.html`, `sw.js` and `data/` with
  `Cache-Control: no-cache`.
- **Offline:** the service worker (`sw.js`) stores one consistent version of the app when it is first loaded and
  starts from it afterwards, also offline. A new deployment is downloaded in the background and used once all tabs of
  the old version are closed. Examples are stored once opened.

To debug Kotlin code with readable stack traces, build the development library and start Vite with it:

```sh
(cd .. && ./gradlew :antares:jsBrowserDevelopmentLibraryDistribution)
ANTARES_KOTLIN_DEV=1 pnpm dev
```

## Architecture

- `antares/js/src/kotlin/main/io/antarescircuit/antares/web/` – the Kotlin side. `AntaresWebEditor` builds the
  same shared controllers as the desktop app (`GraphDataViewController`, `GraphFrameController`, …) with browser
  views and exposes a small JSON-based API. `WebLibrary` provides the component palette and project/circuit
  management, `WebProperties`/`WebPropertyRegistry` replace the desktop's JVM-only BeanInfo property sheets, and
  `WebLibraryPersistenceService` stores libraries in a `WebFileStore`.
- `src/core/` – the TypeScript side of the bridge: `engine.ts` wraps the Kotlin API, `fileStore.ts` keeps all files
  in memory and persists user projects to IndexedDB, `projectFile.ts` reads and writes desktop-compatible `.acp`
  project files.
- `src/ui/` – the React UI (top bar, palette, circuit list, canvas, inspector, dialogs). The first screen needs
  only the page shell (`App.tsx`: projects screen, dialogs, menus, toasts; styles in `src/styles/app.css`); the
  editor (`Editor.tsx` with all features under `src/ui/features/`; styles in `src/styles/editor.css`) is a separate
  chunk, loaded while the browser is idle once the projects screen shows, or at once when the last project is
  reopened. Keep imports from the shell to the editor dynamic, and load rarely used dialogs on demand.

The editor renders circuits on a `<canvas>` through the Kotlin `CanvasJs`; editing interactions (selection, wiring,
moving, simulation input) are handled by the shared Kotlin code, exactly as on the desktop.

## Data

System libraries, sample projects and translations are copied from the Kotlin modules by `scripts/prepare-data.mjs`,
which bundles them into a few JSON files (`system.json`, one `samples/<uuid>.json` per sample,
`translations-<lang>.json`), so that starting and opening an example take few requests.
User projects live in the browser's IndexedDB; export them as `.acp` files to back them up or to open them in
Antares Desktop.

## Languages

The editor is available in English and German (Preferences → Language; by default the browser's language). The
React UI's texts are in message catalogs: `src/i18n/en/<area>.ts` (English, bundled with the code that uses it) and
`src/i18n/de/<area>.ts` (German, loaded only for German: the shell's catalogs before the first render, the editor's
with its code), typed so that `tsc` reports missing
translations; see `src/i18n/index.ts`. The Kotlin core uses the desktop's `*_<lang>.properties` bundles, which
`prepare-data.mjs` packs into `data/translations-<lang>.json`. Changing the language or a circuit display preference
reloads the editor, which reopens the open project.

## Kotlin/JS workaround

Kotlin/JS (2.3.20) creates a property reference on every read of a delegated property and discards it, even when the inline `getValue` (e.g. of `lazy`) ignores it:

```js
var tmp0 = $this.q2h_1;
var tmp = KProperty1;
// Inline function 'kotlin.getValue' call
getPropertyCallableRef('LOG', 1, tmp, AnimationJob$Companion$_get_LOG_$ref_gumibr(), null);
return tmp0.r1();
```

Each reference copies the `KProperty` prototype, which cost about 20 % of simulation time. `vite.config.ts` strips these statements and fails the build if none are found, which means the compiler output changed. Remove the workaround once the compiler no longer emits them.
