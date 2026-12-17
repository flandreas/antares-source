package io.antarescircuit.antares.web

import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.Promise

internal actual fun webStringPromise(run: (resolve: (String) -> Unit, reject: (String) -> Unit) -> Unit): Promise<JsString> =
	Promise { resolve, reject -> run({ resolve(it) }, { reject(Error(it)) }) }

internal actual fun webUnitPromise(run: (resolve: () -> Unit, reject: (String) -> Unit) -> Unit): Promise<JsAny?> =
	Promise { resolve, reject -> run({ resolve(null) }, { reject(Error(it)) }) }
