package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.model.ImageRef

/** Photos that stay readable past the process that was handed them. */
interface PhotoAccess {
    /**
     * Keeps [ref] readable, even once its original is gone or no longer allowed, until it is
     * [release]d or another photo is kept. The photo kept [besides] it stays kept. A photo that
     * cannot be kept is left as it is.
     */
    suspend fun keep(ref: ImageRef, besides: ImageRef? = null)

    /** Deletes what is kept of every photo but [ref]'s, such as one whose opening was cut short. */
    fun keepOnly(ref: ImageRef?)

    /** Gives up whatever is kept of [ref]; a photo with nothing kept is left as it is. */
    fun release(ref: ImageRef)
}
