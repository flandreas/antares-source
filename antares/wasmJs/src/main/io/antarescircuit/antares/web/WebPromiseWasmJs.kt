package io.antarescircuit.antares.web

import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toJsString

private fun jsNewStringPromise(executor: ((JsString) -> Unit, (JsString) -> Unit) -> Unit): Promise<JsString> =
	js("new Promise(function(resolve, reject) { executor(resolve, function(m) { reject(new Error(m)); }); })")

private fun jsNewUnitPromise(executor: (() -> Unit, (JsString) -> Unit) -> Unit): Promise<JsAny?> =
	js("new Promise(function(resolve, reject) { executor(function() { resolve(null); }, function(m) { reject(new Error(m)); }); })")

internal actual fun webStringPromise(run: (resolve: (String) -> Unit, reject: (String) -> Unit) -> Unit): Promise<JsString> =
	jsNewStringPromise { res, rej -> run({ res(it.toJsString()) }, { rej(it.toJsString()) }) }

internal actual fun webUnitPromise(run: (resolve: () -> Unit, reject: (String) -> Unit) -> Unit): Promise<JsAny?> =
	jsNewUnitPromise { res, rej -> run(res, { rej(it.toJsString()) }) }
