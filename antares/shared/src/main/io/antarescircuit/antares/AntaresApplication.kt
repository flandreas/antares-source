package io.antarescircuit.antares

import io.antarescircuit.jabbah.app.Application
import io.antarescircuit.jabbah.base.UUID

interface AntaresApplication : Application {

	companion object {
		const val SYSTEM_NAME = "Antares"
		const val DISPLAY_NAME = "Antares"
		const val DEFAULT_LIB_DIRECTORY = "libraries"
		const val DEFAULT_PROJECT_DIRECTORY = "projects"
		const val DEFAULT_NON_VOLATILE_DIRECTORY = "nonVolatile"
		const val DEFAULT_LIB_FILENAME = "library.xml"
		const val FILE_EXTENSION_NAME = "cir"
		const val DOC_URL_PROD = "https://www.antarescircuit.io/user-manual/english"
		const val DOC_URL_DEV = "http://127.0.0.1:4000/user-manual/english"
		const val ISSUES_URL_PROD = "https://www.antarescircuit.io/docs/issues"
		const val ISSUES_URL_DEV = "http://127.0.0.1:4000/docs/issues"
		const val YOUTUBE_CHANNEL_URL = "https://www.youtube.com/channel/UCFs7EUOuFBXcnFLSlRd8Q0w"
		val DEF_LIBRARY_UUID = UUID("6707f981-110d-4629-a0bf-c35a4688025c")
        val SR_FLIP_FLOP_UUID = UUID("50285a47-f299-4c92-bc2b-c52441dbcce8")
        val D_FLIP_FLOP_UUID = UUID("d6ab312a-a94b-403a-9291-642295ff29c5")
        val JK_FLIP_FLOP_UUID = UUID("204aeecf-cdca-4678-8c36-f8a834922966")
        val T_FLIP_FLOP_UUID = UUID("e0786c72-2fa2-4ec4-a1de-0a84b7281bec")
		const val FREQUENTLY_USED_FOLDER_NAME_EN = "Frequently used"

		const val AKRAB_DEV_URL = "http://api.antares.local:9000/api"
		const val AKRAB_PROD_URL = "https://api.antarescircuit.io/api"

		const val VIEWER_JS_DEV_URL = "http://viewer.antares.local:9001"
		const val VIEWER_JS_PROD_URL = "https://viewer.antarescircuit.io"

		val DIGITAL_LIBRARY_IDS = listOf(
			"cb21300b-8f5d-4c64-8f37-5d9a49807e8c",
			"6707f981-110d-4629-a0bf-c35a4688025c")

		val ANALOG_LIBRARY_IDS = listOf(
			"b3a5e306-f0c8-11ed-a05b-0242ac120003")
	}

	override val displayName: String get() = DISPLAY_NAME

	override val systemName: String get() = SYSTEM_NAME

}