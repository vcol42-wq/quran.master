package com.sabah.bikhushue

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.style.ReplacementSpan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * يرسم زخرفة نهاية الآية (الوردة الإسلامية الثمانية) ومعها رقم الآية بالأرقام العربية
 * متمركزاً بدقة رياضية تامة داخل الزخرفة.
 *
 * يحل هذا العنصر مشكلة ظهور أرقام الآيات خارج رمز (۝ U+06DD) على أجهزة Android TV
 * والإصدارات التي لا تدعم تشكيل علامات الإحاطة في محرك HarfBuzz/Minikin بشكل كامل.
 */
class AyahOrnamentSpan(
    rawDigits: String,
    private val ornamentColor: Int,
    private val isDarkMode: Boolean,
    private val digitTypeface: Typeface? = null
) : ReplacementSpan() {

    private val arabicDigits: String = toArabicIndicDigits(rawDigits)
    private val ornamentPath = Path()
    private val innerOval = RectF()
    private val textBounds = Rect()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val innerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val digitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        isSubpixelText = true
        isFakeBoldText = true
    }

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?
    ): Int {
        val baseSize = paint.textSize
        val diameter = baseSize * 1.10f
        val widthFactor = when {
            arabicDigits.length >= 3 -> 1.26f
            arabicDigits.length == 2 -> 1.08f
            else -> 1.00f
        }
        val ornamentWidth = diameter * widthFactor
        val horizontalMargin = baseSize * 0.24f
        return (ornamentWidth + horizontalMargin).roundToInt()
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint
    ) {
        val baseSize = paint.textSize
        val diameter = baseSize * 1.10f
        val widthFactor = when {
            arabicDigits.length >= 3 -> 1.26f
            arabicDigits.length == 2 -> 1.08f
            else -> 1.00f
        }
        val ornamentW = diameter * widthFactor
        val ornamentH = diameter
        val totalWidth = ornamentW + baseSize * 0.24f

        val centerX = x + totalWidth / 2f
        // محاذاة مركز الزخرفة بصرياً مع منتصف الحروف العربية في خط amiri_quran
        val centerY = y - baseSize * 0.28f

        val rx = ornamentW / 2f
        val ry = ornamentH / 2f

        // بناء مسار الوردة الإسلامية الثمانية (8 بتلات متناسقة)
        ornamentPath.reset()
        val petals = 8
        val innerScale = 0.84f
        val totalPoints = petals * 2
        var prevX = 0f
        var prevY = 0f

        for (i in 0..totalPoints) {
            val idx = i % totalPoints
            val angle = (idx * PI / petals) - PI / 2.0
            val isOuter = (idx % 2 == 0)
            val radX = if (isOuter) rx else rx * innerScale
            val radY = if (isOuter) ry else ry * innerScale
            val px = centerX + (cos(angle) * radX).toFloat()
            val py = centerY + (sin(angle) * radY).toFloat()

            if (i == 0) {
                ornamentPath.moveTo(px, py)
            } else {
                val midX = (prevX + px) / 2f
                val midY = (prevY + py) / 2f
                ornamentPath.quadTo(prevX, prevY, midX, midY)
            }
            prevX = px
            prevY = py
        }
        ornamentPath.close()

        // 1. تعبئة داخلية ناعمة شفافة
        val fillAlpha = if (isDarkMode) 36 else 22
        fillPaint.color = Color.argb(
            fillAlpha,
            Color.red(ornamentColor),
            Color.green(ornamentColor),
            Color.blue(ornamentColor)
        )
        canvas.drawPath(ornamentPath, fillPaint)

        // 2. الإطار الخارجي المزخرف
        strokePaint.color = ornamentColor
        strokePaint.strokeWidth = max(1.4f, baseSize * 0.045f)
        canvas.drawPath(ornamentPath, strokePaint)

        // 3. الحلقة الداخلية الدقيقة لاحتواء الرقم بوضوح
        innerStrokePaint.color = Color.argb(
            if (isDarkMode) 170 else 145,
            Color.red(ornamentColor),
            Color.green(ornamentColor),
            Color.blue(ornamentColor)
        )
        innerStrokePaint.strokeWidth = max(0.9f, baseSize * 0.025f)
        val innerRx = rx * 0.72f
        val innerRy = ry * 0.72f
        innerOval.set(centerX - innerRx, centerY - innerRy, centerX + innerRx, centerY + innerRy)
        canvas.drawOval(innerOval, innerStrokePaint)

        // 4. رسم رقم الآية بالأرقام العربية متمركزاً تماماً داخل الحلقة
        val digitScale = when {
            arabicDigits.length >= 3 -> 0.34f
            arabicDigits.length == 2 -> 0.41f
            else -> 0.48f
        }
        digitPaint.color = ornamentColor
        digitPaint.typeface = digitTypeface ?: paint.typeface ?: Typeface.DEFAULT_BOLD
        digitPaint.textSize = baseSize * digitScale

        // ضمان ألا يتجاوز عرض الرقم مساحة الحلقة الداخلية بأي حال
        val maxInnerWidth = innerRx * 1.65f
        val measuredW = digitPaint.measureText(arabicDigits)
        if (measuredW > maxInnerWidth && measuredW > 0f) {
            digitPaint.textSize = digitPaint.textSize * (maxInnerWidth / measuredW)
        }

        digitPaint.getTextBounds(arabicDigits, 0, arabicDigits.length, textBounds)
        val drawX = centerX - textBounds.exactCenterX()
        val drawY = centerY - textBounds.exactCenterY()
        canvas.drawText(arabicDigits, drawX, drawY, digitPaint)
    }

    companion object {
        fun toArabicIndicDigits(input: String): String {
            if (input.isEmpty()) return ""
            val sb = StringBuilder(input.length)
            for (ch in input) {
                when (ch) {
                    in '0'..'9' -> sb.append('\u0660' + (ch - '0'))
                    in '\u06F0'..'\u06F9' -> sb.append('\u0660' + (ch - '\u06F0'))
                    in '\u0660'..'\u0669' -> sb.append(ch)
                }
            }
            return sb.toString()
        }
    }
}
