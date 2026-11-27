package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.model.EditorDocument

/** A rendered export on disk: [path] is an absolute file path, [width] and [height] in pixels. */
data class ExportedImage(val path: String, val mimeType: String, val width: Int, val height: Int)

class ExportFailedException(cause: Throwable?) : Exception(cause)

interface ImageExporter {
    /**
     * Renders [doc] into a fresh file that carries no metadata from the source. That is at full
     * resolution unless memory runs out, when it may be at 1/2, 1/4 or 1/8 scale; the result's
     * width and height are always those of the file written.
     *
     * @throws ImageUnreadableException when the source can no longer be opened or decoded.
     * @throws ExportFailedException when the export cannot be rendered or written.
     */
    suspend fun render(doc: EditorDocument): ExportedImage
}
