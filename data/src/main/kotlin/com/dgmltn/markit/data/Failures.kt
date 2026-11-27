package com.dgmltn.markit.data

private const val MAX_CAUSES = 8

/**
 * Runs [block], running [undo] before the failure goes on if [block] throws anything at all. An
 * [undo] that fails too is kept, redacted, as suppressed by the failure of [block].
 */
internal inline fun <T> undoneOnFailure(undo: () -> Unit, block: () -> T): T {
    val result = runCatching(block)
    result.exceptionOrNull()?.let { failure ->
        runCatching(undo).exceptionOrNull()?.let { failure.addSuppressed(redacted(it)) }
    }
    return result.getOrThrow()
}

/**
 * [failure] and its causes with their class names and stack traces but not their messages, which
 * for a platform exception often carry the photo's URI or a file path. It is what the app keeps as
 * a cause and what reaches the log.
 */
internal fun redacted(failure: Throwable): Throwable = RedactedException(failure, MAX_CAUSES)

private class RedactedException(original: Throwable, causesLeft: Int) :
    Exception(
        original::class.java.name,
        original.cause?.takeIf { causesLeft > 0 }?.let { RedactedException(it, causesLeft - 1) },
    ) {
    init {
        stackTrace = original.stackTrace
    }
}
