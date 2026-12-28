package org.commcare.connect.core.views

import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.util.AttributeSet
import android.util.TypedValue
import android.view.LayoutInflater
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.view.isGone
import androidx.core.view.updateLayoutParams
import com.google.android.material.color.MaterialColors
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ViewSemiCircleProgressBarBinding
import org.commcare.utils.ProgressUtils
import org.commcare.views.extensions.bindOptional
import kotlin.math.hypot

/**
 * Reusable semi-circle (180°) progress indicator.
 *
 * A [SemiCircleArcView] draws the track and progress arcs while two centred text lines sit inside
 * the dome: a large value line formatted as "[current] of [max]" and a smaller description line
 * beneath it. When the text would reach the arc, as with large numbers or a large font size, it
 * moves below the arc instead, where it can use the view's full width. The `app:arcInset` attribute
 * narrows only the arc, so text below it keeps that full width.
 *
 * The four colours used by the component ([progressColor], [trackColor], [valueTextColor] and
 * [descriptionTextColor]) are supplied through the [R.style.Widget_CommCare_SemiCircleProgressBar]
 * style so they can be themed in one place, while [current], [max] and [descriptionText] are the
 * per-instance customisable content.
 */
class SemiCircleProgressBar
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : ConstraintLayout(context, attrs, defStyleAttr) {
        private val binding =
            ViewSemiCircleProgressBarBinding.inflate(LayoutInflater.from(context), this, true)

        private val textInsideArcParams = LayoutParams(binding.semiCircleTextContainer.layoutParams as LayoutParams)
        private var textBelowArc = false

        var progressColor: Int
            get() = binding.semiCircleArc.progressColor
            set(value) {
                binding.semiCircleArc.progressColor = value
            }

        var trackColor: Int
            get() = binding.semiCircleArc.trackColor
            set(value) {
                binding.semiCircleArc.trackColor = value
            }

        var valueTextColor: Int = 0
            set(value) {
                field = value
                binding.semiCircleValueText.setTextColor(value)
            }

        var descriptionTextColor: Int = 0
            set(value) {
                field = value
                binding.semiCircleDescriptionText.setTextColor(value)
            }

        var current: Int = 0
            set(value) {
                field = value.coerceIn(0, max)
                onValueChanged()
            }

        var max: Int = 100
            set(value) {
                field = value.coerceAtLeast(0)
                current = current.coerceIn(0, field)
                onValueChanged()
            }

        var descriptionText: CharSequence?
            get() = binding.semiCircleDescriptionText.text
            set(value) {
                binding.semiCircleDescriptionText.bindOptional(value)
                updateContentDescription()
            }

        init {
            context
                .obtainStyledAttributes(
                    attrs,
                    R.styleable.SemiCircleProgressBar,
                    defStyleAttr,
                    R.style.Widget_CommCare_SemiCircleProgressBar,
                ).apply {
                    getDimension(R.styleable.SemiCircleProgressBar_strokeWidth, -1f).let {
                        if (it >= 0) binding.semiCircleArc.strokeWidth = it
                    }
                    progressColor =
                        getColor(
                            R.styleable.SemiCircleProgressBar_progressColor,
                            MaterialColors.getColor(this@SemiCircleProgressBar, com.google.android.material.R.attr.colorPrimary),
                        )
                    trackColor =
                        getColor(
                            R.styleable.SemiCircleProgressBar_trackColor,
                            MaterialColors.getColor(this@SemiCircleProgressBar, R.attr.connectOutlineVariant),
                        )
                    valueTextColor =
                        getColor(
                            R.styleable.SemiCircleProgressBar_valueTextColor,
                            MaterialColors.getColor(this@SemiCircleProgressBar, com.google.android.material.R.attr.colorPrimary),
                        )
                    descriptionTextColor =
                        getColor(
                            R.styleable.SemiCircleProgressBar_descriptionTextColor,
                            MaterialColors.getColor(this@SemiCircleProgressBar, com.google.android.material.R.attr.colorOnSurface),
                        )
                    if (hasValue(R.styleable.SemiCircleProgressBar_arcInset)) {
                        val inset = getDimensionPixelSize(R.styleable.SemiCircleProgressBar_arcInset, 0)
                        binding.semiCircleArc.updateLayoutParams<LayoutParams> {
                            marginStart = inset
                            marginEnd = inset
                        }
                    }
                    getDimension(R.styleable.SemiCircleProgressBar_valueTextSize, -1f).let {
                        if (it >= 0) binding.semiCircleValueText.setTextSize(TypedValue.COMPLEX_UNIT_PX, it)
                    }
                    getDimension(R.styleable.SemiCircleProgressBar_descriptionTextSize, -1f).let {
                        if (it >= 0) binding.semiCircleDescriptionText.setTextSize(TypedValue.COMPLEX_UNIT_PX, it)
                    }
                    max = getInt(R.styleable.SemiCircleProgressBar_maxValue, max)
                    current = getInt(R.styleable.SemiCircleProgressBar_currentValue, current)
                    descriptionText = getString(R.styleable.SemiCircleProgressBar_descriptionText)
                    recycle()
                }
        }

        override fun onMeasure(
            widthMeasureSpec: Int,
            heightMeasureSpec: Int,
        ) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            val belowArc = textReachesArc()
            if (belowArc != textBelowArc) {
                textBelowArc = belowArc
                placeText(belowArc)
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
        }

        /**
         * Whether any line's ink, not its line box, would reach the arc's inner edge when laid out
         * at the width it has inside the arc. That width is used wherever the text sits now, so the
         * answer doesn't change once the text has moved below the arc.
         */
        private fun textReachesArc(): Boolean {
            val arc = binding.semiCircleArc
            val textWidth = arc.measuredWidth - textInsideArcParams.marginStart - textInsideArcParams.marginEnd
            if (textWidth <= 0) return true
            val textBlocks =
                listOf(binding.semiCircleValueText, binding.semiCircleDescriptionText)
                    .filterNot { it.isGone }
                    .map { it.layOutAt(textWidth) }
            val clearance = resources.getDimension(R.dimen.semi_circle_progress_text_clearance)
            val maxGlyphRadius = arc.innerRadius - clearance
            val blockTops = textBlocks.runningFold(0) { top, textBlock -> top + textBlock.height }
            val arcCenterInBlock = blockTops.last() - arc.centerAboveBottom
            return textBlocks.zip(blockTops).any { (textBlock, blockTop) ->
                (0 until textBlock.lineCount).any { line ->
                    !textBlock
                        .glyphBoundsOf(line)
                        .apply { offset(-textWidth / 2f, blockTop - arcCenterInBlock) }
                        .staysWithin(maxGlyphRadius)
                }
            }
        }

        private fun RectF.staysWithin(radius: Float): Boolean {
            val farthestX = maxOf(-left, right)
            val heightAboveCenter = (-top).coerceAtLeast(0f)
            return hypot(farthestX, heightAboveCenter) <= radius
        }

        /**
         * Lays the text out as this view would at [width]. The settings here must stay in sync with
         * the text views in `view_semi_circle_progress_bar.xml`, or the check measures text that
         * isn't what's drawn.
         */
        private fun TextView.layOutAt(width: Int): StaticLayout =
            StaticLayout.Builder
                .obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(includeFontPadding)
                .setLineSpacing(lineSpacingExtra, lineSpacingMultiplier)
                .setBreakStrategy(breakStrategy)
                .setHyphenationFrequency(hyphenationFrequency)
                .setMaxLines(maxLines)
                .setEllipsize(ellipsize)
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        setUseLineSpacingFromFallbacks(isFallbackLineSpacing)
                    }
                }.build()

        private fun StaticLayout.glyphBoundsOf(line: Int): RectF {
            val glyphs = Rect()
            paint.getTextBounds(text.toString(), getLineStart(line), getLineVisibleEnd(line), glyphs)
            val lineLeft = getLineLeft(line)
            val baseline = getLineBaseline(line)
            return RectF(
                lineLeft + glyphs.left,
                baseline + glyphs.top.toFloat(),
                lineLeft + glyphs.right,
                baseline + glyphs.bottom.toFloat(),
            )
        }

        private fun placeText(belowArc: Boolean) {
            binding.semiCircleTextContainer.layoutParams =
                if (belowArc) textBelowArcParams() else LayoutParams(textInsideArcParams)
        }

        private fun textBelowArcParams() =
            LayoutParams(textInsideArcParams).apply {
                startToStart = LayoutParams.PARENT_ID
                endToEnd = LayoutParams.PARENT_ID
                marginStart = 0
                marginEnd = 0
                bottomToBottom = LayoutParams.UNSET
                topToBottom = R.id.semi_circle_arc
                topMargin = resources.getDimensionPixelSize(R.dimen.semi_circle_progress_text_gap_below_arc)
            }

        private fun onValueChanged() {
            binding.semiCircleValueText.text = valueLabel()
            binding.semiCircleArc.progress = ProgressUtils.calculateProgress(current, max)
            updateContentDescription()
        }

        private fun valueLabel() = resources.getString(R.string.semi_circle_progress_value_format, current, max)

        private fun updateContentDescription() {
            contentDescription =
                listOfNotNull(valueLabel(), descriptionText?.toString()).joinToString(" ")
        }
    }
