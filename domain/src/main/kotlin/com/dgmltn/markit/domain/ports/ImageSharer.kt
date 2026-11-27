package com.dgmltn.markit.domain.ports

import kotlinx.coroutines.flow.Flow

interface ImageSharer {
    /** Opens the system share sheet for [img]. */
    fun share(img: ExportedImage)

    /** Emits each time the person picks a target in a share sheet that [share] opened. */
    val targetsChosen: Flow<Unit>
}
