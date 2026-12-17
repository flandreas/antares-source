package io.antarescircuit.jabbah.base

/**
 * Marks a declaration for JS export on Kotlin/JS.
 * On Kotlin/Wasm (`wasmJs`), `kotlin.js.JsExport` only supports top-level functions, so this is a no-op there and on JVM.
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.PROPERTY, AnnotationTarget.FUNCTION, AnnotationTarget.FILE)
@Retention(AnnotationRetention.BINARY)
expect annotation class JsExportable()
