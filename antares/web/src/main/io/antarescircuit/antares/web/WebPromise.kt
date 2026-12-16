package io.antarescircuit.antares.web

import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.Promise

internal expect fun webStringPromise(run: (resolve: (String) -> Unit, reject: (String) -> Unit) -> Unit): Promise<JsString>

internal expect fun webUnitPromise(run: (resolve: () -> Unit, reject: (String) -> Unit) -> Unit): Promise<JsAny?>
