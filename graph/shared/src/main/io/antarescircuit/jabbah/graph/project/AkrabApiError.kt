package io.antarescircuit.jabbah.graph.project

import kotlinx.serialization.Serializable
import io.antarescircuit.jabbah.base.JsExportable

@Serializable
@JsExportable
data class AkrabApiError(
	val type: String,
	val msg: String? = null
) {
	companion object {
		const val TYPE_QUOTA = "quota"
		const val TYPE_ERROR = "error"

		fun error(msg: String): AkrabApiError = AkrabApiError(TYPE_ERROR, msg)
		fun quota(msg: String): AkrabApiError = AkrabApiError(TYPE_QUOTA, msg)
	}
}

@JsExportable
class AkrabApiException(val error: AkrabApiError) : Exception()