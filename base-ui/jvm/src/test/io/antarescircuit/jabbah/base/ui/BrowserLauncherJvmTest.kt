package io.antarescircuit.jabbah.base.ui

import org.apache.log4j.AppenderSkeleton
import org.apache.log4j.Logger
import org.apache.log4j.spi.LoggingEvent
import java.io.IOException
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.test.fail

class BrowserLauncherJvmTest {

	private val url = "https://example.com/help/library?name=Logic%20gates#inputs"
	private val actionName = "Help"

	@Test
	fun shouldLaunchTheRequestedUrlWithoutShowingAnError() {
		val launched = mutableListOf<URI>()
		val browser = BrowserLauncherJvm(
			isBrowseSupported = { true },
			launch = { launched.add(it) },
			showError = { _, _ -> fail("Successful launch must not show an error") },
		)

		browser.browse(url, actionName)

		assertEquals(listOf(URI(url)), launched)
	}

	@Test
	fun shouldOfferTheUrlAndLogTheFullCauseWhenBrowserLaunchFails() {
		val cause = IOException("CreateProcess error=14001")
		val failure = IOException("Error launching Browser: ", cause)
		val errors = mutableListOf<Pair<String, String>>()
		val events = mutableListOf<LoggingEvent>()
		val appender = object : AppenderSkeleton() {
			override fun append(event: LoggingEvent) { events.add(event) }
			override fun close() {}
			override fun requiresLayout(): Boolean = false
		}
		val log = Logger.getLogger(BrowserLauncherJvm::class.java.name)
		log.addAppender(appender)
		try {
			val browser = BrowserLauncherJvm(
				isBrowseSupported = { true },
				launch = { throw failure },
				showError = { failedUrl, title -> errors.add(failedUrl to title) },
			)

			browser.browse(url, actionName)

			assertEquals(listOf(url to actionName), errors)
			val event = events.single()
			assertTrue(event.renderedMessage.contains(url))
			assertSame(failure, event.throwableInformation.throwable)
			assertSame(cause, event.throwableInformation.throwable.cause)
		} finally {
			log.removeAppender(appender)
		}
	}

	@Test
	fun shouldOfferTheUrlWithoutLaunchingWhenBrowsingIsUnsupported() {
		val errors = mutableListOf<Pair<String, String>>()
		val browser = BrowserLauncherJvm(
			isBrowseSupported = { false },
			launch = { fail("Unsupported browsing must not attempt a launch") },
			showError = { failedUrl, title -> errors.add(failedUrl to title) },
		)

		browser.browse(url, actionName)

		assertEquals(listOf(url to actionName), errors)
	}

	@Test
	fun shouldPropagateUnexpectedProgrammingErrors() {
		val failure = IllegalStateException("Unexpected failure")
		val browser = BrowserLauncherJvm(
			isBrowseSupported = { true },
			launch = { throw failure },
			showError = { _, _ -> fail("Unexpected errors must reach the global error handler") },
		)

		assertSame(failure, assertFailsWith<IllegalStateException> { browser.browse(url, actionName) })
	}
}
