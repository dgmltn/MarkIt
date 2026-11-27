package com.dgmltn.markit.data

/** Fails unless no message in [failure]'s trace, causes included, holds a URI or absolute path. */
fun assertCarriesNoPathOrUri(failure: Throwable) {
    val trace = failure.stackTraceToString()
    for (marker in listOf("content://", "file://")) {
        if (marker in trace) throw AssertionError("$marker in\n$trace")
    }
    ABSOLUTE_PATH.find(trace)?.let { throw AssertionError("path ${it.value} in\n$trace") }
}

/** A slash starting a word, as an absolute path does; stack frames hold no slashes. */
private val ABSOLUTE_PATH = Regex("""(^|[\s:'"(=])/\w""")
