package com.dgmltn.markit.domain.ports

/** A platform URI string for a saved photo. */
@JvmInline value class SavedUri(val value: String)

interface ImageSaver {
    /** Copies [img] into the photo library. @throws java.io.IOException when it cannot be saved. */
    suspend fun saveToGallery(img: ExportedImage): SavedUri
}
