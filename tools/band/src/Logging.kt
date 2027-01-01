// What midis2jam2 asks of the rest of its own program, in a short form.
package org.wysko.midis2jam2.util

fun <T : Any> T.logger(): JwLogger = StderrLogger

private object StderrLogger : JwLogger {
    override fun debug(message: String) = Unit
    override fun warn(message: String) = System.err.println("band: $message")
    override fun error(message: String, throwable: Throwable?) { System.err.println("band: $message"); throwable?.printStackTrace() }
}

fun copyToClipboard(text: String) = Unit
