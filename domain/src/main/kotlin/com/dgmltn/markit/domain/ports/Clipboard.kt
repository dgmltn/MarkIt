package com.dgmltn.markit.domain.ports

interface Clipboard {
    /** Puts [img] on the system clipboard. */
    fun copy(img: ExportedImage)
}
