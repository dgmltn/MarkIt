package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.ImageRef

/** Decoded pixels owned by the platform layer. */
interface PixelHandle

/** The format an export is written in: [Png] for PNG sources, [Jpeg] otherwise. */
enum class ImageFormat {
    Jpeg,
    Png,
}

/**
 * [fullSize] is the full-resolution size with the camera orientation applied; [preview] is a
 * downsampled, upright copy for the screen.
 */
data class DecodedImage(
    val ref: ImageRef,
    val fullSize: Size,
    val format: ImageFormat,
    val preview: PixelHandle,
)

/**
 * [permanent] when the photo is gone or access to it has ended, so trying again cannot help; a
 * failure that may pass, such as a provider that is offline, is not.
 */
class ImageUnreadableException(cause: Throwable?, val permanent: Boolean = false) : Exception(cause)

interface ImageSource {
    /** @throws ImageUnreadableException when [ref] cannot be opened or decoded. */
    suspend fun load(ref: ImageRef): DecodedImage
}
