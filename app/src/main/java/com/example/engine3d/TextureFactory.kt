package com.example.engine3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import com.example.data.BoardTheme
import kotlin.math.cos
import kotlin.math.sin

object TextureFactory {

    fun uploadBitmap(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val texId = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        bitmap.recycle()
        return texId
    }

    fun createSoftShadowTexture(): Int {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f, size * 0.5f, size * 0.5f,
                intArrayOf(0xB8000000.toInt(), 0x55000000, 0x00000000),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.5f, paint)
        return uploadBitmap(bmp)
    }

    fun createGlowParticleTexture(): Int {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                size * 0.5f, size * 0.5f, size * 0.5f,
                intArrayOf(0xFFFFFFFF.toInt(), 0xCCFFFFFF.toInt(), 0x00FFFFFF),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(size * 0.5f, size * 0.5f, size * 0.5f, paint)
        return uploadBitmap(bmp)
    }

    fun createDiceFaceTexture(pipCount: Int, bgArgb: Int = 0xFFF8FAFC.toInt(), pipArgb: Int = 0xFF111827.toInt()): Int {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bgArgb)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f
            color = 0x33000000
        }
        c.drawRoundRect(RectF(8f, 8f, size - 8f, size - 8f), 32f, 32f, borderPaint)

        val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (pipCount == 1) 0xFFDC2626.toInt() else pipArgb
        }
        val r = if (pipCount == 1) 34f else 22f
        val lo = size * 0.26f
        val mid = size * 0.50f
        val hi = size * 0.74f

        val pts = when (pipCount) {
            1 -> listOf(mid to mid)
            2 -> listOf(lo to lo, hi to hi)
            3 -> listOf(lo to lo, mid to mid, hi to hi)
            4 -> listOf(lo to lo, hi to lo, lo to hi, hi to hi)
            5 -> listOf(lo to lo, hi to lo, mid to mid, lo to hi, hi to hi)
            else -> listOf(lo to lo, hi to lo, lo to mid, hi to mid, lo to hi, hi to hi)
        }
        pts.forEach { (px, py) -> c.drawCircle(px, py, r, pipPaint) }
        return uploadBitmap(bmp)
    }

    /** 3x2 texture atlas encoding faces 1..6 for a true 6-sided 3D Ludo die. */
    fun createDiceAtlasTexture(bgArgb: Int = 0xFFFCFDFD.toInt(), pipArgb: Int = 0xFF0F172A.toInt()): Int {
        val cell = 256
        val bmp = Bitmap.createBitmap(cell * 3, cell * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(bgArgb)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
            color = 0x24000000
        }
        val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        for (face in 1..6) {
            val col = (face - 1) % 3
            val row = (face - 1) / 3
            val ox = col * cell.toFloat()
            val oy = row * cell.toFloat()
            c.drawRoundRect(
                RectF(ox + 12f, oy + 12f, ox + cell - 12f, oy + cell - 12f),
                30f, 30f, borderPaint
            )
            pipPaint.color = if (face == 1) 0xFFDC2626.toInt() else pipArgb
            val r = if (face == 1) 34f else 22f
            val lo = cell * 0.27f
            val mid = cell * 0.50f
            val hi = cell * 0.73f
            val pts = when (face) {
                1 -> listOf(mid to mid)
                2 -> listOf(lo to lo, hi to hi)
                3 -> listOf(lo to lo, mid to mid, hi to hi)
                4 -> listOf(lo to lo, hi to lo, lo to hi, hi to hi)
                5 -> listOf(lo to lo, hi to lo, mid to mid, lo to hi, hi to hi)
                else -> listOf(lo to lo, hi to lo, lo to mid, hi to mid, lo to hi, hi to hi)
            }
            pts.forEach { (px, py) -> c.drawCircle(ox + px, oy + py, r, pipPaint) }
        }
        return uploadBitmap(bmp)
    }

    fun create2048TileTexture(value: Int): Int {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val (bgTop, bgBot, textCol) = when (value) {
            2 -> Triple(0xFF334155.toInt(), 0xFF1E293B.toInt(), 0xFFF8FAFC.toInt())
            4 -> Triple(0xFF475569.toInt(), 0xFF334155.toInt(), 0xFFF1F5F9.toInt())
            8 -> Triple(0xFFFB923C.toInt(), 0xFFEA580C.toInt(), 0xFFFFFFFF.toInt())
            16 -> Triple(0xFFF97316.toInt(), 0xFFC2410C.toInt(), 0xFFFFFFFF.toInt())
            32 -> Triple(0xFFFB7185.toInt(), 0xFFE11D48.toInt(), 0xFFFFFFFF.toInt())
            64 -> Triple(0xFFF43F5E.toInt(), 0xFFBE123C.toInt(), 0xFFFFFFFF.toInt())
            128 -> Triple(0xFFFACC15.toInt(), 0xFFCA8A04.toInt(), 0xFF1C1917.toInt())
            256 -> Triple(0xFFFBBF24.toInt(), 0xFFD97706.toInt(), 0xFF1C1917.toInt())
            512 -> Triple(0xFF34D399.toInt(), 0xFF059669.toInt(), 0xFFFFFFFF.toInt())
            1024 -> Triple(0xFF38BDF8.toInt(), 0xFF0284C7.toInt(), 0xFFFFFFFF.toInt())
            2048 -> Triple(0xFFFDE047.toInt(), 0xFFF59E0B.toInt(), 0xFF1F1400.toInt())
            else -> Triple(0xFFC084FC.toInt(), 0xFF7E22CE.toInt(), 0xFFFFFFFF.toInt())
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, size.toFloat(), bgTop, bgBot, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8f
            color = 0x55FFFFFF
        }
        c.drawRoundRect(RectF(8f, 8f, size - 8f, size - 8f), 28f, 28f, border)

        val label = value.toString()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textCol
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = when (label.length) {
                1 -> 118f
                2 -> 104f
                3 -> 84f
                4 -> 66f
                else -> 54f
            }
        }
        val fm = textPaint.fontMetrics
        val baseline = size * 0.5f - (fm.ascent + fm.descent) * 0.5f
        c.drawText(label, size * 0.5f, baseline, textPaint)
        return uploadBitmap(bmp)
    }

    fun createLudoBoardTexture(theme: BoardTheme): Int {
        val size = 1024
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val cell = size / 15f

        val boardBg = when (theme) {
            BoardTheme.OBSIDIAN -> 0xFF1F273B.toInt()
            BoardTheme.EMERALD -> 0xFFE8F5EF.toInt()
            BoardTheme.MARBLE -> 0xFFFAF8F3.toInt()
            BoardTheme.MAHOGANY -> 0xFFFBF6EE.toInt()
        }
        val gridLineColor = if (theme == BoardTheme.OBSIDIAN) 0xFF3A496B.toInt() else 0xFFD6CEC0.toInt()

        c.drawColor(boardBg)

        val red = 0xFFEF4444.toInt()
        val green = 0xFF10B981.toInt()
        val yellow = 0xFFF59E0B.toInt()
        val blue = 0xFF3B82F6.toInt()

        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = gridLineColor
        }

        // 15x15 Grid lines
        for (i in 0..15) {
            val pos = i * cell
            c.drawLine(pos, 0f, pos, size.toFloat(), stroke)
            c.drawLine(0f, pos, size.toFloat(), pos, stroke)
        }

        // Home stretches + start squares
        fun colorCell(r: Int, col: Int, colInt: Int, alpha: Int = 255) {
            fill.color = Color.argb(alpha, Color.red(colInt), Color.green(colInt), Color.blue(colInt))
            c.drawRect(col * cell + 2f, r * cell + 2f, (col + 1) * cell - 2f, (r + 1) * cell - 2f, fill)
        }

        // Red (bottom-left)
        colorCell(13, 6, red)
        for (r in 9..13) colorCell(r, 7, red, 215)
        // Green (top-left)
        colorCell(6, 1, green)
        for (col in 1..5) colorCell(7, col, green, 215)
        // Yellow (top-right)
        colorCell(1, 8, yellow)
        for (r in 1..5) colorCell(r, 7, yellow, 215)
        // Blue (bottom-right)
        colorCell(8, 13, blue)
        for (col in 9..13) colorCell(7, col, blue, 215)

        // 4 Corner Yards
        fun drawYard(startR: Int, startC: Int, colInt: Int, spots: List<Pair<Float, Float>>) {
            fill.color = colInt
            val yardRect = RectF(startC * cell, startR * cell, (startC + 6) * cell, (startR + 6) * cell)
            c.drawRect(yardRect, fill)

            fill.color = boardBg
            val inner = RectF((startC + 0.85f) * cell, (startR + 0.85f) * cell, (startC + 5.15f) * cell, (startR + 5.15f) * cell)
            c.drawRoundRect(inner, 28f, 28f, fill)

            val ringStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 6f
                color = colInt
            }
            spots.forEach { (sr, sc) ->
                val cx = (sc + 0.5f) * cell
                val cy = (sr + 0.5f) * cell
                fill.color = Color.argb(46, Color.red(colInt), Color.green(colInt), Color.blue(colInt))
                c.drawCircle(cx, cy, cell * 0.58f, fill)
                c.drawCircle(cx, cy, cell * 0.58f, ringStroke)
            }
        }

        drawYard(0, 0, green, listOf(1.5f to 1.5f, 1.5f to 3.5f, 3.5f to 1.5f, 3.5f to 3.5f))
        drawYard(0, 9, yellow, listOf(1.5f to 10.5f, 1.5f to 12.5f, 3.5f to 10.5f, 3.5f to 12.5f))
        drawYard(9, 0, red, listOf(10.5f to 1.5f, 10.5f to 3.5f, 12.5f to 1.5f, 12.5f to 3.5f))
        drawYard(9, 9, blue, listOf(10.5f to 10.5f, 10.5f to 12.5f, 12.5f to 10.5f, 12.5f to 12.5f))

        // Safe star cells
        val stars = listOf(
            13 to 6, 8 to 2, 6 to 1, 2 to 6,
            1 to 8, 6 to 12, 8 to 13, 12 to 8
        )
        val starPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        stars.forEachIndexed { idx, (r, col) ->
            val cx = (col + 0.5f) * cell
            val cy = (r + 0.5f) * cell
            starPaint.color = if (idx % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF64748B.toInt()
            val path = Path()
            val outer = cell * 0.34f
            val inner = cell * 0.14f
            for (k in 0 until 10) {
                val rad = if (k % 2 == 0) outer else inner
                val ang = Math.toRadians((k * 36 - 90).toDouble())
                val px = cx + (rad * cos(ang)).toFloat()
                val py = cy + (rad * sin(ang)).toFloat()
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            c.drawPath(path, starPaint)
        }

        // Center 4-Triangle Royal Crown
        val cx = 7.5f * cell
        val cy = 7.5f * cell
        val left = 6f * cell
        val right = 9f * cell
        val top = 6f * cell
        val bottom = 9f * cell

        fun tri(x1: Float, y1: Float, x2: Float, y2: Float, colInt: Int) {
            fill.color = colInt
            val p = Path().apply {
                moveTo(cx, cy); lineTo(x1, y1); lineTo(x2, y2); close()
            }
            c.drawPath(p, fill)
        }
        tri(left, top, left, bottom, green)
        tri(left, top, right, top, yellow)
        tri(right, top, right, bottom, blue)
        tri(left, bottom, right, bottom, red)

        fill.color = 0xFFF5B841.toInt()
        c.drawCircle(cx, cy, cell * 0.34f, fill)

        return uploadBitmap(bmp)
    }

    fun createCarromBoardTexture(theme: BoardTheme): Int {
        val size = 1024
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val (bgA, bgB, lineCol, accentCol) = when (theme) {
            BoardTheme.OBSIDIAN -> QuadColors(0xFF1F273B.toInt(), 0xFF171E2E.toInt(), 0xFF475569.toInt(), 0xFF38BDF8.toInt())
            BoardTheme.EMERALD -> QuadColors(0xFF134E3A.toInt(), 0xFF0D3A2B.toInt(), 0xFF34D399.toInt(), 0xFFF5B841.toInt())
            BoardTheme.MARBLE -> QuadColors(0xFFFDFBF7.toInt(), 0xFFF0EBE1.toInt(), 0xFF6B5B45.toInt(), 0xFFC8820B.toInt())
            BoardTheme.MAHOGANY -> QuadColors(0xFFF4DFC0.toInt(), 0xFFE8CCA4.toInt(), 0xFF5A331C.toInt(), 0xFFD92652.toInt())
        }

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(size * 0.5f, size * 0.5f, size * 0.7f, bgA, bgB, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        // Subtle wood / marble grain lines
        val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x10000000
            strokeWidth = 3f
        }
        for (i in 0 until 44) {
            val y = (i / 44f) * size
            c.drawLine(0f, y, size.toFloat(), y + ((i % 3) - 1) * 8f, grainPaint)
        }

        // Convert board coord (64..936 mapped onto 0..1024)
        val wallMin = 64f
        val wallSpan = 936f - 64f
        fun toPx(v: Float): Float = ((v - wallMin) / wallSpan) * size

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = lineCol
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5.5f
            color = accentCol
        }
        val accentFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentCol
        }

        // Center rosette & outer circle
        val cx = toPx(500f)
        val cy = toPx(500f)
        c.drawCircle(cx, cy, toPx(500f + 98f) - cx, accentPaint)
        c.drawCircle(cx, cy, toPx(500f + 22f) - cx, accentFill)

        // Decorative 8-point compass star
        val starPath = Path()
        val rOut = toPx(500f + 92f) - cx
        val rIn = toPx(500f + 36f) - cx
        for (k in 0 until 16) {
            val rad = if (k % 2 == 0) rOut else rIn
            val ang = Math.toRadians(k * 22.5)
            val px = cx + (rad * cos(ang)).toFloat()
            val py = cy + (rad * sin(ang)).toFloat()
            if (k == 0) starPath.moveTo(px, py) else starPath.lineTo(px, py)
        }
        starPath.close()
        c.drawPath(starPath, linePaint)

        // Baselines (Top, Bottom, Left, Right)
        fun drawBaseline(x0: Float, y0: Float, x1: Float, y1: Float, endRadius: Float = 20f) {
            val px0 = toPx(x0); val py0 = toPx(y0)
            val px1 = toPx(x1); val py1 = toPx(y1)
            c.drawLine(px0, py0, px1, py1, linePaint)
            val er = toPx(500f + endRadius) - cx
            c.drawCircle(px0, py0, er, accentFill)
            c.drawCircle(px1, py1, er, accentFill)
            c.drawCircle(px0, py0, er + 4f, linePaint)
            c.drawCircle(px1, py1, er + 4f, linePaint)
        }

        drawBaseline(210f, 824f, 790f, 824f)
        drawBaseline(210f, 176f, 790f, 176f)
        drawBaseline(176f, 210f, 176f, 790f)
        drawBaseline(824f, 210f, 824f, 790f)

        // Diagonal foul arrows toward 4 pockets
        val pockets = listOf(94f to 94f, 906f to 94f, 94f to 906f, 906f to 906f)
        for ((pkX, pkY) in pockets) {
            val dirX = if (pkX < 500f) -1f else 1f
            val dirY = if (pkY < 500f) -1f else 1f
            val ax0 = toPx(500f + dirX * 145f)
            val ay0 = toPx(500f + dirY * 145f)
            val ax1 = toPx(pkX - dirX * 68f)
            val ay1 = toPx(pkY - dirY * 68f)
            c.drawLine(ax0, ay0, ax1, ay1, linePaint)
        }

        // 4 dark corner pocket wells
        val pocketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0E0A08.toInt() }
        val pocketRim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = accentCol
        }
        val pRad = toPx(500f + 41f) - cx
        for ((pkX, pkY) in pockets) {
            c.drawCircle(toPx(pkX), toPx(pkY), pRad, pocketPaint)
            c.drawCircle(toPx(pkX), toPx(pkY), pRad, pocketRim)
        }

        return uploadBitmap(bmp)
    }

    private data class QuadColors(val a: Int, val b: Int, val c: Int, val d: Int)
}
