package com.dgmltn.markit.data.render

import android.util.LruCache
import co.touchlab.kermit.Logger
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private val log = Logger.withTag("StickerBitmapFactory")

private const val MAX_CONTENT_PX = 2048
/** About three of the largest stickers, at up to six bytes a pixel for their layers. */
private const val CACHE_BYTES = 96 * 1024 * 1024
private const val KNOWN_SIZES = 32

/** The design's 4dp offset and 8dp blur, against the 96dp a sticker is placed at. */
private const val SHADOW_OFFSET_SHARE = 4f / 96f
private const val SHADOW_SIGMA_SHARE = 4f / 96f
private const val SHADOW_REACH_SIGMAS = 3f

private const val PX_STEPS = 4f

/**
 * How a sticker's bitmap is laid out: a [contentPx] square for the glyph, with [padPx] around it
 * for the outline and shadow. Outline and shadow sizes are in image space, so they do not grow with
 * the mark's scale. Every value is quantised, so two marks with equal layouts get identical pixels.
 */
internal data class StickerLayout(
    val contentPx: Int,
    val padPx: Int,
    val outlineRadiusPx: Int,
    val shadowOffsetPx: Float,
    val shadowSigmaPx: Float,
) {
    val sidePx: Int
        get() = contentPx + 2 * padPx
}

internal fun stickerLayout(mark: StickerMark, pixelScale: Float): StickerLayout {
    val markScale = max(abs(mark.transform.scaleX), abs(mark.transform.scaleY))
    val contentPx = (mark.size * markScale * pixelScale).roundToInt().coerceIn(1, MAX_CONTENT_PX)
    val pxPerImage = if (markScale > 0f) pxPerLocal(mark, contentPx) / markScale else 1f
    val outlineRadiusPx =
        if (mark.outline.enabled) (mark.outline.width * pxPerImage).roundToInt() else 0
    val shadowOffsetPx = quantised(mark.size * SHADOW_OFFSET_SHARE * pxPerImage)
    val shadowSigmaPx = quantised(mark.size * SHADOW_SIGMA_SHARE * pxPerImage)
    val padPx =
        ceil(outlineRadiusPx + shadowOffsetPx + SHADOW_REACH_SIGMAS * shadowSigmaPx).toInt() + 1
    return StickerLayout(contentPx, padPx, outlineRadiusPx, shadowOffsetPx, shadowSigmaPx)
}

/** Bitmap pixels per local unit, for a bitmap whose glyph square is [contentPx] wide. */
internal fun pxPerLocal(mark: StickerMark, contentPx: Int): Float =
    if (mark.size > 0f) contentPx / mark.size else 1f

private fun quantised(px: Float): Float = (px * PX_STEPS).roundToInt() / PX_STEPS

/**
 * Renders stickers as die-cut layers: the glyph, a dilated outline silhouette to be drawn in the
 * outline colour behind it, and a soft shadow beneath both. Layers are cached by what changes them.
 *
 * On screen, a sticker whose exact layers are not cached is drawn from a cached stand-in while the
 * exact ones render on [background]; [ready] ticks when it is cached. Only the newest request is
 * kept, so at most one render is in flight and one waits behind it.
 */
class StickerBitmapFactory
internal constructor(
    private val background: Executor,
    cacheBytes: Int = CACHE_BYTES,
    private val estimate: (StickerLayout) -> Int = ::estimatedByteCount,
    private val renderLayers: (StickerMark, StickerLayout) -> StickerLayers = ::renderStickerLayers,
) {
    constructor() : this(stickerRenderThread())

    /**
     * What a sticker's layers look like at any size. The outline colour and the mirror are applied
     * when they are drawn.
     */
    internal data class Look(val content: StickerContent, val outlineWidth: Float?)

    internal data class Key(val look: Look, val layout: StickerLayout)

    /**
     * A render of [key] for [mark], with the [room] the cache had for it beside the other stickers
     * on screen when it was asked for.
     */
    internal class Request(val mark: StickerMark, val key: Key, val room: Int = 0)

    /** One sticker in a [Frame]: the layers it was [drawn] from, and its [request] if not exact. */
    internal class Use(val drawn: Key, val request: Request?)

    /**
     * The stickers one screen draw took from the cache. A render is asked for at the end of the
     * frame, and only if it fits in the cache beside every other sticker the frame drew.
     */
    internal class Frame(val mode: DrawMode) {
        val uses = mutableListOf<Use>()
    }

    /**
     * Never recycles an evicted bitmap: the screen may still be drawing it, so it is left to the
     * garbage collector.
     */
    private val cache =
        object : LruCache<Key, StickerLayers>(cacheBytes) {
            override fun sizeOf(key: Key, value: StickerLayers): Int = value.byteCount
        }

    /** The real sizes of layers that were rendered but did not fit, so they are not tried again. */
    private val knownSizes = LruCache<Key, Int>(KNOWN_SIZES)

    private val pending = AtomicReference<Request?>()
    private val readyTicks = MutableStateFlow(0)

    /** Ticks each time a background render is cached, so the screen knows to draw again. */
    internal val ready: StateFlow<Int> = readyTicks.asStateFlow()

    /**
     * The sticker's layers at `mark.size * |scale| * pixelScale` device pixels, plus padding for
     * the outline and shadow; [pixelScale] is canvas pixels per image pixel. Drawn as a one-sticker
     * [Frame] unless [mode] is [DrawMode.Exact].
     */
    internal fun sticker(mark: StickerMark, pixelScale: Float, mode: DrawMode): StickerLayers {
        val frame = if (mode == DrawMode.Exact) null else Frame(mode)
        return sticker(mark, pixelScale, frame).also { frame?.let(::finish) }
    }

    /**
     * The sticker's layers for [frame], or exact when [frame] is null. In a frame, layers not
     * cached yet are drawn from a cached stand-in: the same look at the nearest size, else the same
     * glyph with another outline, and [finish] may ask for them to be rendered in the background.
     * Only a sticker with no stand-in at all is rendered on the calling thread. The bitmaps belong
     * to the cache, so callers must not recycle them.
     */
    internal fun sticker(mark: StickerMark, pixelScale: Float, frame: Frame?): StickerLayers {
        val key = Key(mark.look(), stickerLayout(mark, pixelScale))
        val cached = cache.get(key)
        val standIn = if (cached != null || frame == null) null else standIn(key)
        val layers =
            when {
                cached != null -> cached
                standIn == null -> render(mark, key).also { cache.put(key, it) }
                else -> cache.get(standIn.key) ?: standIn.value
            }
        if (frame != null) {
            val wanted =
                standIn != null && (frame.mode == DrawMode.Screen || standIn.key.look != key.look)
            frame.uses += Use(standIn?.key ?: key, Request(mark, key).takeIf { wanted })
        }
        return layers
    }

    /**
     * Drops every cached sticker, without recycling, as the screen may still be drawing one. They
     * are rendered again as they are next drawn.
     */
    internal fun releaseAll() {
        cache.evictAll()
    }

    /**
     * Asks for the newest of [frame]'s missing stickers whose layers fit beside the others it drew.
     * Stickers that cannot all be cached together keep their stand-ins rather than evicting each
     * other in turn.
     */
    internal fun finish(frame: Frame) {
        if (frame.uses.none { it.request != null }) return
        val cached = cache.snapshot()
        val request =
            frame.uses.indices.reversed().firstNotNullOfOrNull { index ->
                frame.uses[index].request?.let { wanted ->
                    val room = cache.maxSize() - bytesInUse(frame, index, cached)
                    val needed = knownSizes.get(wanted.key) ?: estimate(wanted.key.layout)
                    Request(wanted.mark, wanted.key, room).takeIf { needed <= room }
                }
            }
        request?.let(::requestRender)
    }

    /** The bytes of the distinct layers [frame] drew for every sticker but the one at [except]. */
    private fun bytesInUse(frame: Frame, except: Int, cached: Map<Key, StickerLayers>): Int =
        frame.uses
            .filterIndexed { index, _ -> index != except }
            .map { it.drawn }
            .distinct()
            .sumOf { cached[it]?.byteCount ?: 0 }

    private fun standIn(key: Key): Map.Entry<Key, StickerLayers>? =
        cache
            .snapshot()
            .entries
            .filter { it.key.look.content == key.look.content }
            .minWithOrNull(
                compareBy<Map.Entry<Key, StickerLayers>> { it.key.look != key.look }
                    .thenBy {
                        (it.key.look.outlineWidth == null) != (key.look.outlineWidth == null)
                    }
                    .thenBy { it.key.layout.distanceTo(key.layout) },
            )

    private fun requestRender(request: Request) {
        if (pending.getAndSet(request) == null) background.execute(::renderPending)
    }

    /**
     * Renders pending requests until none is left. Layers bigger than the room their request was
     * given are dropped rather than cached, so they cannot evict a sticker still on screen, and
     * their real size is kept so they are not asked for again until that much room is free. Layers
     * that run out of memory are dropped and taken as too big ever to fit, so the stand-in stays.
     */
    private fun renderPending() {
        while (true) {
            val request = pending.getAndSet(null) ?: return
            if (cache.get(request.key) != null) continue
            val layers =
                try {
                    render(request.mark, request.key)
                } catch (e: OutOfMemoryError) {
                    log.w(e) { "Out of memory rendering a ${request.key.layout.sidePx} px sticker" }
                    null
                }
            when {
                layers == null -> knownSizes.put(request.key, Int.MAX_VALUE)
                layers.byteCount > request.room -> {
                    knownSizes.put(request.key, layers.byteCount)
                    layers.recycle()
                }
                else -> {
                    cache.put(request.key, layers)
                    readyTicks.update { it + 1 }
                }
            }
        }
    }

    private fun render(mark: StickerMark, key: Key): StickerLayers = renderLayers(mark, key.layout)

    private fun StickerMark.look(): Look = Look(content, outline.width.takeIf { outline.enabled })
}

private fun StickerLayout.distanceTo(other: StickerLayout): Int =
    abs(contentPx - other.contentPx) + abs(outlineRadiusPx - other.outlineRadiusPx)

private fun stickerRenderThread(): Executor = Executors.newSingleThreadExecutor {
    Thread(it, "sticker-render").apply { isDaemon = true }
}
