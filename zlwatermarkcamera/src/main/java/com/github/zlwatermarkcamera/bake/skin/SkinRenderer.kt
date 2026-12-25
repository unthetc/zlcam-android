package com.github.zlwatermarkcamera.bake.skin

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.github.zlwatermarkcamera.model.WatermarkMeta
import com.github.zlwatermarkcamera.model.WatermarkSkinId
import kotlin.math.max
import kotlin.math.min

/** Draw one watermark skin. */
internal interface SkinRenderer {
    /** Paint watermark. */
    fun draw(canvas: Canvas, meta: WatermarkMeta, width: Float, height: Float)
}

/** Resolve built-in renderer. */
internal fun skinRenderer(id: WatermarkSkinId): SkinRenderer = when (id) {
    WatermarkSkinId.CLASSIC -> ClassicSkinRenderer
    WatermarkSkinId.FILM_SUBTITLE -> FilmSubtitleSkinRenderer
    WatermarkSkinId.STAMP -> StampSkinRenderer
    WatermarkSkinId.DUAL_BADGE -> DualBadgeSkinRenderer
}

/** Skin layout helpers. */
internal object SkinDrawHelpers {

    const val MAX_BAR_WIDTH_RATIO = 0.80f

    /** Wrap text to width. */
    fun wrapLines(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isEmpty()) return emptyList()
        if (paint.measureText(text) <= maxWidth) return listOf(text)
        val out = ArrayList<String>()
        var start = 0
        while (start < text.length) {
            var end = start + 1
            while (end <= text.length && paint.measureText(text, start, end) <= maxWidth) {
                end++
            }
            val cut = (end - 1).coerceAtLeast(start + 1)
            out.add(text.substring(start, cut))
            start = cut
        }
        return out
    }

    /** Wrap meta text lines. */
    fun wrappedText(meta: WatermarkMeta, paint: Paint, maxContentW: Float): List<String> =
        meta.textLines().flatMap { wrapLines(it, paint, maxContentW) }

    /** Compute bar origin. */
    fun anchorOrigin(
        w: Float,
        h: Float,
        barW: Float,
        barH: Float,
        ax: Float,
        ay: Float,
        pad: Float,
    ): Pair<Float, Float> {
        val left = pad + (w - 2f * pad - barW) * ax.coerceIn(0f, 1f)
        val top = pad + (h - 2f * pad - barH) * ay.coerceIn(0f, 1f)
        return left to top
    }

    /** Place rounded bar using anchors. */
    fun placeBar(
        canvas: Canvas,
        barPaint: Paint,
        w: Float,
        h: Float,
        barW: Float,
        barH: Float,
        ax: Float,
        ay: Float,
        pad: Float,
        radius: Float,
    ): Pair<Float, Float> {
        val (left, top) = anchorOrigin(w, h, barW, barH, ax, ay, pad)
        canvas.drawRoundRect(RectF(left, top, left + barW, top + barH), radius, radius, barPaint)
        return left to top
    }

    /** Draw optional logo. */
    fun drawLogo(canvas: Canvas, left: Float, top: Float, size: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xE6FFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = size * 0.08f
        }
        val cx = left + size * 0.55f
        val cy = top + size * 0.55f
        canvas.drawCircle(cx, cy, size * 0.32f, paint)
        canvas.drawCircle(cx, cy, size * 0.12f, paint)
    }

    fun baseTextPaint(textSize: Float, bold: Boolean = true, color: Int = 0xFFFFFFFF.toInt()): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            typeface = Typeface.create(
                Typeface.DEFAULT,
                if (bold) Typeface.BOLD else Typeface.NORMAL,
            )
        }

    fun barPaint(argb: Int = 0x99000000.toInt()): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb }

    fun edgeMetrics(w: Float, h: Float): EdgeMetrics {
        val edge = max(w, h)
        return EdgeMetrics(
            textSize = max(26f, edge * 0.032f),
            lineGap = edge * 0.011f,
            pad = edge * 0.04f,
            barPadH = edge * 0.018f,
            barPadV = edge * 0.012f,
        )
    }

    data class EdgeMetrics(
        val textSize: Float,
        val lineGap: Float,
        val pad: Float,
        val barPadH: Float,
        val barPadV: Float,
    )
}

/** Classic floating card. */
internal object ClassicSkinRenderer : SkinRenderer {
    override fun draw(canvas: Canvas, meta: WatermarkMeta, width: Float, height: Float) {
        val m = SkinDrawHelpers.edgeMetrics(width, height)
        val textPaint = SkinDrawHelpers.baseTextPaint(m.textSize)
        val maxContentW = width * SkinDrawHelpers.MAX_BAR_WIDTH_RATIO - m.barPadH * 2
        val lines = SkinDrawHelpers.wrappedText(meta, textPaint, maxContentW)
        if (lines.isEmpty() && !meta.logoEnabled) return
        var maxLineW = 0f
        lines.forEach { maxLineW = max(maxLineW, textPaint.measureText(it)) }
        val logoSlot = if (meta.logoEnabled) m.textSize * 1.6f else 0f
        val blockH = if (lines.isEmpty()) {
            logoSlot.coerceAtLeast(m.textSize)
        } else {
            lines.size * m.textSize + (lines.size - 1).coerceAtLeast(0) * m.lineGap
        }
        val barW = min(
            max(maxLineW, if (meta.logoEnabled) logoSlot * 0.8f else 0f) + m.barPadH * 2 + logoSlot,
            width * SkinDrawHelpers.MAX_BAR_WIDTH_RATIO,
        )
        val barH = blockH + m.barPadV * 2
        val (left, top) = SkinDrawHelpers.placeBar(
            canvas, SkinDrawHelpers.barPaint(), width, height, barW, barH,
            meta.anchorX, meta.anchorY, m.pad, m.barPadV * 1.2f,
        )
        if (meta.logoEnabled) {
            SkinDrawHelpers.drawLogo(canvas, left + m.barPadH * 0.3f, top + m.barPadV * 0.2f, logoSlot)
        }
        var y = top + m.barPadV + m.textSize
        val x = left + m.barPadH + logoSlot
        lines.forEach { line ->
            canvas.drawText(line, x, y, textPaint)
            y += m.textSize + m.lineGap
        }
    }
}

/** Cinema subtitle bar. */
internal object FilmSubtitleSkinRenderer : SkinRenderer {
    override fun draw(canvas: Canvas, meta: WatermarkMeta, width: Float, height: Float) {
        val m = SkinDrawHelpers.edgeMetrics(width, height)
        val timePaint = SkinDrawHelpers.baseTextPaint(m.textSize * 1.05f)
        val bodyPaint = SkinDrawHelpers.baseTextPaint(m.textSize * 0.92f, bold = false)
        val metaPaint = SkinDrawHelpers.baseTextPaint(m.textSize * 0.82f, bold = false)
        metaPaint.color = 0xCCFFFFFF.toInt()

        val barW = min(width * 0.94f, width - m.pad * 2f)
        val contentW = barW - m.barPadH * 2.4f
        val locLines = meta.locationLine?.let {
            SkinDrawHelpers.wrapLines(it, bodyPaint, contentW)
        }.orEmpty()
        val capLines = meta.customLine?.let {
            SkinDrawHelpers.wrapLines(it, bodyPaint, contentW)
        }.orEmpty()

        val row1 = m.textSize * 1.15f
        val locBlock = if (locLines.isEmpty()) 0f else {
            locLines.size * bodyPaint.textSize + (locLines.size - 1) * m.lineGap * 0.6f
        }
        val capBlock = if (capLines.isEmpty()) 0f else {
            m.lineGap + capLines.size * bodyPaint.textSize
        }
        val barH = m.barPadV * 2.2f + row1 +
            (if (locBlock > 0f) m.lineGap * 0.8f + locBlock else 0f) +
            capBlock

        val (left, top) = SkinDrawHelpers.placeBar(
            canvas,
            SkinDrawHelpers.barPaint(0xCC000000.toInt()),
            width,
            height,
            barW,
            barH,
            meta.anchorX,
            meta.anchorY,
            m.pad,
            m.barPadV * 0.6f,
        )
        // Cinema hairline
        val hair = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x66FFFFFF.toInt()
            strokeWidth = max(1.5f, m.textSize * 0.04f)
        }
        canvas.drawLine(
            left + m.barPadH,
            top + hair.strokeWidth,
            left + barW - m.barPadH,
            top + hair.strokeWidth,
            hair,
        )

        val x0 = left + m.barPadH * 1.2f
        var y = top + m.barPadV * 1.15f + timePaint.textSize
        canvas.drawText(meta.timeLine, x0, y, timePaint)
        meta.weatherLine?.let { w ->
            val ww = metaPaint.measureText(w)
            canvas.drawText(w, left + barW - m.barPadH * 1.2f - ww, y, metaPaint)
        }
        if (meta.logoEnabled) {
            SkinDrawHelpers.drawLogo(
                canvas,
                left + barW - m.barPadH * 1.2f - m.textSize * 1.4f,
                top + m.barPadV * 0.35f,
                m.textSize * 1.2f,
            )
        }
        locLines.forEach { line ->
            y += m.lineGap * 0.85f + bodyPaint.textSize
            canvas.drawText(line, x0, y, bodyPaint)
        }
        capLines.forEach { line ->
            y += m.lineGap * 0.7f + bodyPaint.textSize
            canvas.drawText(line, x0, y, bodyPaint)
        }
    }
}

/** Red seal stamp. */
internal object StampSkinRenderer : SkinRenderer {
    private val seal = 0xFFC62828.toInt()

    override fun draw(canvas: Canvas, meta: WatermarkMeta, width: Float, height: Float) {
        val m = SkinDrawHelpers.edgeMetrics(width, height)
        val sealSize = min(width, height) * 0.22f
        val clock = meta.clockPart()
        val date = meta.datePart()
        val coords = meta.coordLine()
        val weather = meta.weatherLine?.trim()?.takeIf { it.isNotEmpty() }
        val caption = meta.customLine?.trim()?.takeIf { it.isNotEmpty() }
        val location = meta.locationLine?.trim()?.takeIf { it.isNotEmpty() }
        val clockPaint = SkinDrawHelpers.baseTextPaint(sealSize * 0.22f, color = seal)
        val datePaint = SkinDrawHelpers.baseTextPaint(sealSize * 0.11f, bold = false, color = seal)
        val coordPaint = SkinDrawHelpers.baseTextPaint(m.textSize * 0.72f, bold = false)
        val locPaint = SkinDrawHelpers.baseTextPaint(m.textSize * 0.78f, bold = false)
        locPaint.color = 0xEEFFFFFF.toInt()
        coordPaint.color = 0xDDFFFFFF.toInt()
        coordPaint.typeface = Typeface.MONOSPACE

        val maxBlock = min(width * SkinDrawHelpers.MAX_BAR_WIDTH_RATIO, width - m.pad * 2f)
        var preferred = sealSize
        coords?.let { preferred = max(preferred, coordPaint.measureText(it)) }
        weather?.let { preferred = max(preferred, locPaint.measureText(it)) }
        caption?.let { preferred = max(preferred, locPaint.measureText(it)) }
        location?.let { preferred = max(preferred, locPaint.measureText(it)) }
        val blockW = min(preferred, maxBlock)
        val locLines = location?.let {
            SkinDrawHelpers.wrapLines(it, locPaint, blockW)
        }.orEmpty().take(3)

        var belowH = 0f
        if (coords != null) belowH += coordPaint.textSize + m.lineGap
        if (locLines.isNotEmpty()) {
            belowH += locLines.size * locPaint.textSize +
                (locLines.size - 1).coerceAtLeast(0) * m.lineGap * 0.45f
        }
        if (weather != null) belowH += (if (belowH > 0f) m.lineGap * 0.45f else 0f) + locPaint.textSize
        if (caption != null) belowH += m.lineGap * 0.45f + locPaint.textSize

        val blockH = sealSize + m.lineGap + belowH
        val (left, top) = SkinDrawHelpers.anchorOrigin(
            width, height, blockW, blockH, meta.anchorX, meta.anchorY, m.pad,
        )
        val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66000000 }
        canvas.drawRoundRect(
            RectF(
                left - m.barPadH * 0.4f,
                top - m.barPadV * 0.3f,
                left + blockW + m.barPadH * 0.4f,
                top + blockH + m.barPadV * 0.2f,
            ),
            m.barPadV,
            m.barPadV,
            plate,
        )

        val cx = left + blockW / 2f
        val cy = top + sealSize / 2f
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = seal
            style = Paint.Style.STROKE
            strokeWidth = sealSize * 0.045f
        }
        canvas.drawCircle(cx, cy, sealSize * 0.42f, ring)
        canvas.drawCircle(cx, cy, sealSize * 0.36f, ring)

        val clockW = clockPaint.measureText(clock)
        canvas.drawText(clock, cx - clockW / 2f, cy + clockPaint.textSize * 0.35f, clockPaint)
        if (date != null) {
            val dw = datePaint.measureText(date)
            canvas.drawText(date, cx - dw / 2f, cy - sealSize * 0.12f, datePaint)
        }

        var y = top + sealSize + m.lineGap * 1.2f
        coords?.let {
            val cw = coordPaint.measureText(it)
            canvas.drawText(it, left + (blockW - cw) / 2f, y + coordPaint.textSize, coordPaint)
            y += coordPaint.textSize + m.lineGap
        }
        locLines.forEachIndexed { index, line ->
            if (index > 0) y += m.lineGap * 0.45f
            y += locPaint.textSize
            val lw = locPaint.measureText(line)
            canvas.drawText(line, left + (blockW - lw) / 2f, y, locPaint)
        }
        weather?.let {
            y += m.lineGap * 0.45f + locPaint.textSize
            val ww = locPaint.measureText(it)
            canvas.drawText(it, left + (blockW - ww) / 2f, y, locPaint)
        }
        caption?.let {
            y += m.lineGap * 0.45f + locPaint.textSize
            val cw = locPaint.measureText(it)
            canvas.drawText(it, left + (blockW - cw) / 2f, y, locPaint)
        }
        if (meta.logoEnabled) {
            SkinDrawHelpers.drawLogo(canvas, left + blockW - m.textSize * 1.3f, top, m.textSize * 1.2f)
        }
    }
}

/** Two-column badge. */
internal object DualBadgeSkinRenderer : SkinRenderer {
    override fun draw(canvas: Canvas, meta: WatermarkMeta, width: Float, height: Float) {
        val m = SkinDrawHelpers.edgeMetrics(width, height)
        val clock = meta.clockPart()
        val date = meta.datePart()
        val clockPaint = SkinDrawHelpers.baseTextPaint(m.textSize * 1.85f)
        val datePaint = SkinDrawHelpers.baseTextPaint(m.textSize * 0.78f, bold = false)
        datePaint.color = 0xCCFFFFFF.toInt()
        val bodyPaint = SkinDrawHelpers.baseTextPaint(m.textSize * 0.88f, bold = false)
        val metaPaint = SkinDrawHelpers.baseTextPaint(m.textSize * 0.8f, bold = false)
        metaPaint.color = 0xBBFFFFFF.toInt()

        val leftColW = max(clockPaint.measureText(clock), date?.let { datePaint.measureText(it) } ?: 0f) +
            m.barPadH * 1.6f
        val rightMax = width * SkinDrawHelpers.MAX_BAR_WIDTH_RATIO - leftColW - m.barPadH * 3f - m.textSize * 0.2f
        val rightContentW = rightMax.coerceAtLeast(m.textSize * 6f)

        val locLines = meta.locationLine?.let {
            SkinDrawHelpers.wrapLines(it, bodyPaint, rightContentW)
        }.orEmpty().take(4)
        val capLines = meta.customLine?.let {
            SkinDrawHelpers.wrapLines(it, bodyPaint, rightContentW)
        }.orEmpty().take(2)

        val leftH = (date?.let { datePaint.textSize + m.lineGap } ?: 0f) +
            clockPaint.textSize +
            (meta.weatherLine?.let { metaPaint.textSize + m.lineGap } ?: 0f)
        // Weather stays on the left column.
        val rightH = locLines.size * (bodyPaint.textSize + m.lineGap * 0.55f) +
            capLines.size * (bodyPaint.textSize + m.lineGap * 0.5f)

        val barH = max(leftH, rightH) + m.barPadV * 2.4f
        val barW = min(
            leftColW + m.textSize * 0.35f + rightContentW + m.barPadH * 2.2f,
            width * SkinDrawHelpers.MAX_BAR_WIDTH_RATIO,
        )
        val (left, top) = SkinDrawHelpers.placeBar(
            canvas,
            SkinDrawHelpers.barPaint(0xB8000000.toInt()),
            width,
            height,
            barW,
            barH,
            meta.anchorX,
            meta.anchorY,
            m.pad,
            m.barPadV * 1.6f,
        )

        val dividerX = left + leftColW + m.barPadH * 0.3f
        val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x44FFFFFF.toInt()
            strokeWidth = max(1.5f, m.textSize * 0.05f)
        }
        canvas.drawLine(
            dividerX,
            top + m.barPadV * 0.9f,
            dividerX,
            top + barH - m.barPadV * 0.9f,
            divPaint,
        )

        var yL = top + m.barPadV * 1.1f
        val xL = left + m.barPadH * 1.1f
        if (date != null) {
            yL += datePaint.textSize
            canvas.drawText(date, xL, yL, datePaint)
            yL += m.lineGap * 0.4f
        }
        yL += clockPaint.textSize
        canvas.drawText(clock, xL, yL, clockPaint)
        meta.weatherLine?.let { w ->
            yL += m.lineGap * 0.7f + metaPaint.textSize
            canvas.drawText(w, xL, yL, metaPaint)
        }

        var yR = top + m.barPadV * 1.15f
        val xR = dividerX + m.barPadH * 1.1f
        if (meta.logoEnabled) {
            SkinDrawHelpers.drawLogo(canvas, left + barW - m.textSize * 1.5f, top + m.barPadV * 0.3f, m.textSize * 1.2f)
        }
        locLines.forEach { line ->
            yR += bodyPaint.textSize
            canvas.drawText(line, xR, yR, bodyPaint)
            yR += m.lineGap * 0.5f
        }
        capLines.forEach { line ->
            yR += bodyPaint.textSize
            canvas.drawText(line, xR, yR, bodyPaint)
            yR += m.lineGap * 0.45f
        }
    }
}
