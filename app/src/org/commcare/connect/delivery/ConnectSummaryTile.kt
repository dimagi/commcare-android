package org.commcare.connect.delivery

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import androidx.cardview.widget.CardView
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ViewConnectSummaryTileBinding
import org.commcare.views.extensions.tint

/**
 * Flat Connect tile showing an icon beside a small title over a [valueText], all drawn in the
 * tile's content color on its tile color.
 */
class ConnectSummaryTile
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
    ) : CardView(context, attrs, defStyleAttr) {
        private val binding =
            ViewConnectSummaryTileBinding.inflate(LayoutInflater.from(context), this, true)

        var valueText: CharSequence?
            get() = binding.tvSummaryTileValue.text
            set(value) {
                binding.tvSummaryTileValue.text = value
            }

        init {
            radius = resources.getDimension(R.dimen.connect_radius_card)
            cardElevation = resources.getDimension(R.dimen.connect_card_elevation_none)
            useCompatPadding = false

            context.obtainStyledAttributes(attrs, R.styleable.ConnectSummaryTile).apply {
                valueText = getString(R.styleable.ConnectSummaryTile_valueText)
                binding.tvSummaryTileTitle.text = getString(R.styleable.ConnectSummaryTile_titleText)
                binding.imgSummaryTileIcon.setImageDrawable(getDrawable(R.styleable.ConnectSummaryTile_icon))
                setCardBackgroundColor(getColor(R.styleable.ConnectSummaryTile_tileColor, 0))
                applyContentColor(getColor(R.styleable.ConnectSummaryTile_tileContentColor, 0))
                recycle()
            }
        }

        private fun applyContentColor(contentColor: Int) {
            binding.imgSummaryTileIcon.tint(contentColor)
            binding.tvSummaryTileTitle.setTextColor(contentColor)
            binding.tvSummaryTileValue.setTextColor(contentColor)
        }
    }
