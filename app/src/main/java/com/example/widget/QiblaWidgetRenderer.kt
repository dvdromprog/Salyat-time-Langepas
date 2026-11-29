package com.example.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.cos
import kotlin.math.sin

object QiblaWidgetRenderer {

    fun renderDialBitmap(
        qiblaBearingDeg: Float,
        phoneAzimuthDeg: Float? = null,
        sizePx: Int = 340
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outerR = sizePx * 0.45f
        val rotationOffset = -(phoneAzimuthDeg ?: 0f)

        // Outer metallic gold-emerald bezel
        val bezelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, sizePx.toFloat(), sizePx.toFloat(),
                intArrayOf(0xFFD4AF37.toInt(), 0xFF196E64.toInt(), 0xFFD4AF37.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, outerR, bezelPaint)

        // Inner dark emerald dial surface
        val dialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF092A28.toInt()
        }
        canvas.drawCircle(cx, cy, outerR * 0.90f, dialPaint)

        // Inner decorative ring
        val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = 0x44D4AF37
        }
        canvas.drawCircle(cx, cy, outerR * 0.56f, innerRingPaint)

        // Ticks & Cardinal letters rotated by -phoneAzimuthDeg
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
        }
        val cardinalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = sizePx * 0.068f
        }

        canvas.save()
        canvas.rotate(rotationOffset, cx, cy)

        for (deg in 0 until 360 step 15) {
            val isMajor = deg % 90 == 0
            val isMid = deg % 45 == 0
            val r1 = outerR * 0.86f
            val r2 = r1 - when {
                isMajor -> outerR * 0.11f
                isMid -> outerR * 0.07f
                else -> outerR * 0.04f
            }
            val rad = Math.toRadians(deg.toDouble() - 90.0)
            tickPaint.strokeWidth = if (isMajor) 4f else 2f
            tickPaint.color = when {
                deg == 0 -> 0xFFE65A47.toInt()
                isMajor -> 0xFFD4AF37.toInt()
                else -> 0x55FFFFFF
            }
            canvas.drawLine(
                cx + (r1 * cos(rad)).toFloat(),
                cy + (r1 * sin(rad)).toFloat(),
                cx + (r2 * cos(rad)).toFloat(),
                cy + (r2 * sin(rad)).toFloat(),
                tickPaint
            )
        }

        val cardinals = listOf(0 to "С", 90 to "В", 180 to "Ю", 270 to "З")
        val labelRadius = outerR * 0.68f
        cardinals.forEach { (deg, label) ->
            val rad = Math.toRadians(deg.toDouble() - 90.0)
            cardinalPaint.color = if (deg == 0) 0xFFFF7A6B.toInt() else 0xFFE6F4F1.toInt()
            val tx = cx + (labelRadius * cos(rad)).toFloat()
            val ty = cy + (labelRadius * sin(rad)).toFloat() - (cardinalPaint.descent() + cardinalPaint.ascent()) / 2f
            canvas.drawText(label, tx, ty, cardinalPaint)
        }
        canvas.restore()

        // Qibla faceted needle
        canvas.save()
        canvas.rotate(qiblaBearingDeg + rotationOffset, cx, cy)
        val tipY = cy - outerR * 0.74f
        val tailY = cy + outerR * 0.44f
        val halfW = outerR * 0.11f

        val leftPath = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx - halfW, cy)
            lineTo(cx, cy)
            close()
        }
        val rightPath = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx + halfW, cy)
            lineTo(cx, cy)
            close()
        }
        val tailPath = Path().apply {
            moveTo(cx, tailY)
            lineTo(cx - halfW, cy)
            lineTo(cx + halfW, cy)
            close()
        }

        canvas.drawPath(leftPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3D478.toInt() })
        canvas.drawPath(rightPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB8891E.toInt() })
        canvas.drawPath(tailPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF })

        // Small Kaaba marker near the tip
        val kaabaSize = outerR * 0.09f
        val kaabaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val kaabaGold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0xFFD4AF37.toInt()
        }
        val ky = tipY - kaabaSize * 0.15f
        canvas.drawRect(cx - kaabaSize / 2, ky, cx + kaabaSize / 2, ky + kaabaSize, kaabaPaint)
        canvas.drawRect(cx - kaabaSize / 2, ky, cx + kaabaSize / 2, ky + kaabaSize, kaabaGold)

        canvas.restore()

        // Center pivot
        canvas.drawCircle(cx, cy, outerR * 0.065f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD4AF37.toInt() })
        canvas.drawCircle(cx, cy, outerR * 0.03f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF092A28.toInt() })

        return bitmap
    }

    /**
     * Compact 1x1 Qibla arrow-only dial with no text labels.
     */
    fun renderMiniArrowBitmap(
        qiblaBearingDeg: Float,
        phoneAzimuthDeg: Float? = null,
        sizePx: Int = 220
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val cx = sizePx / 2f
        val cy = sizePx / 2f
        val outerR = sizePx * 0.45f
        val rotationOffset = -(phoneAzimuthDeg ?: 0f)

        // Subtle emerald circular disc + thin gold ring
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xEB092A28.toInt()
        }
        canvas.drawCircle(cx, cy, outerR, bgPaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (sizePx * 0.025f).coerceAtLeast(3f)
            color = 0xAAD4AF37.toInt()
        }
        canvas.drawCircle(cx, cy, outerR * 0.94f, ringPaint)

        // Minimal 4-point subtle direction ticks
        val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = (sizePx * 0.018f).coerceAtLeast(2f)
            strokeCap = Paint.Cap.ROUND
            color = 0x55FFFFFF
        }
        canvas.save()
        canvas.rotate(rotationOffset, cx, cy)
        for (deg in listOf(0, 90, 180, 270)) {
            val rad = Math.toRadians(deg.toDouble() - 90.0)
            val r1 = outerR * 0.87f
            val r2 = outerR * 0.77f
            tickPaint.color = if (deg == 0) 0xFFE65A47.toInt() else 0x55D4AF37
            canvas.drawLine(
                cx + (r1 * cos(rad)).toFloat(),
                cy + (r1 * sin(rad)).toFloat(),
                cx + (r2 * cos(rad)).toFloat(),
                cy + (r2 * sin(rad)).toFloat(),
                tickPaint
            )
        }
        canvas.restore()

        // Bold faceted golden arrow pointing strictly toward Qibla
        canvas.save()
        canvas.rotate(qiblaBearingDeg + rotationOffset, cx, cy)
        val tipY = cy - outerR * 0.78f
        val tailY = cy + outerR * 0.46f
        val halfW = outerR * 0.17f

        val leftPath = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx - halfW, cy + outerR * 0.06f)
            lineTo(cx, cy - outerR * 0.02f)
            close()
        }
        val rightPath = Path().apply {
            moveTo(cx, tipY)
            lineTo(cx + halfW, cy + outerR * 0.06f)
            lineTo(cx, cy - outerR * 0.02f)
            close()
        }
        val tailPath = Path().apply {
            moveTo(cx, tailY)
            lineTo(cx - halfW * 0.72f, cy + outerR * 0.05f)
            lineTo(cx, cy - outerR * 0.02f)
            lineTo(cx + halfW * 0.72f, cy + outerR * 0.05f)
            close()
        }

        canvas.drawPath(leftPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF5D87B.toInt() })
        canvas.drawPath(rightPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB8891E.toInt() })
        canvas.drawPath(tailPath, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x4DFFFFFF })

        // Minimal Kaaba cube at arrow base/tip accent
        val kaabaSize = outerR * 0.13f
        val ky = tipY - kaabaSize * 0.05f
        canvas.drawRect(
            cx - kaabaSize / 2,
            ky,
            cx + kaabaSize / 2,
            ky + kaabaSize,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        )
        canvas.drawRect(
            cx - kaabaSize / 2,
            ky,
            cx + kaabaSize / 2,
            ky + kaabaSize,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (sizePx * 0.012f).coerceAtLeast(1.8f)
                color = 0xFFD4AF37.toInt()
            }
        )
        canvas.restore()

        // Center pivot
        canvas.drawCircle(cx, cy, outerR * 0.085f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD4AF37.toInt() })
        canvas.drawCircle(cx, cy, outerR * 0.04f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF092A28.toInt() })

        return bitmap
    }
}
