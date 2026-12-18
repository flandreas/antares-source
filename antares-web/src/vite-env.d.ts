/// <reference types="vite/client" />

/** The application version from package.json, defined by Vite. */
declare const __APP_VERSION__: string

/** Where the Kotlin/Wasm engine is served, relative to the base URL (`wasm/<hash>/`), defined by Vite. */
declare const __WASM_DIR__: string
