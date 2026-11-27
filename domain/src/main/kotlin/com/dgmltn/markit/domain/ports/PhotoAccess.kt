package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.model.ImageRef

/** Read access to photos that the app keeps past the process that was handed them. */
interface PhotoAccess {
    /** Gives up any kept access to [ref]; a photo with none is left as it is. */
    fun release(ref: ImageRef)
}
