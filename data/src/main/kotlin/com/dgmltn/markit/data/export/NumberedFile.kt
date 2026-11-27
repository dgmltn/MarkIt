package com.dgmltn.markit.data.export

import java.io.File
import java.io.IOException

/**
 * Creates the first free file of `<stem>.<extension>`, `<stem>_2.<extension>`, … in [directory].
 *
 * @throws IOException when it cannot be created.
 */
internal fun createNumberedFile(directory: File, stem: String, extension: String): File =
    generateSequence(1) { it + 1 }
        .map { n -> File(directory, if (n == 1) "$stem.$extension" else "${stem}_$n.$extension") }
        .first { it.createNewFile() }
