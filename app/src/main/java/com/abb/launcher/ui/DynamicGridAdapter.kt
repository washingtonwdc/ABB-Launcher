package com.abb.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.R
import com.abb.launcher.model.GridItem
import com.abb.launcher.model.ItemType
import com.abb.launcher.utils.ColorContrastUtils
import com.abb.launcher.utils.SeniorTheme
import com.abb.launcher.utils.SeniorThemePalette
import com.abb.launcher.utils.TouchGuard
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DynamicGridAdapter(
    private val context: Context,
    private var items: List<GridItem>,
    private val fontScale: Float = 1.0f,
    private val palette: SeniorThemePalette = SeniorThemePalette.forTheme(SeniorTheme.LIGHT_HIGH_CONTRAST),
    private val tremorGuard: Boolean = true,
    private val onItemClick: (GridItem) -> Unit
) : RecyclerView.Adapter<DynamicGridAdapter.ViewHolder>() {

    private val iconCache = mutableMapOf<String, Drawable>()
    private val resourceCache = mutableMapOf<String, Int>()
    private val adapterScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardContainer)
        val icon: ImageView = view.findViewById(R.id.itemIcon)
        val label: TextView = view.findViewById(R.id.itemLabel)
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        adapterScope.cancel()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_dynamic_grid, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]

        holder.label.text = item.label
        holder.card.contentDescription = item.label

        // Extra spacing between tiles when Tremor Guard is active to reduce accidental neighbor taps
        val lp = holder.card.layoutParams as? ViewGroup.MarginLayoutParams
        if (lp != null) {
            val marginDp = if (tremorGuard) 12 else 8
            val marginPx = (marginDp * context.resources.displayMetrics.density).toInt()
            lp.setMargins(marginPx, marginPx, marginPx, marginPx)
            holder.card.layoutParams = lp
        }

        val systemScale = context.resources.configuration.fontScale.coerceAtLeast(1.0f)
        val effectiveScale = (fontScale / systemScale).coerceIn(1.0f, 1.40f)
        holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f * effectiveScale)

        val colorHex = item.backgroundColor ?: "#1E293B"
        val parsedBgColor = try {
            Color.parseColor(colorHex)
        } catch (_: Exception) {
            ContextCompat.getColor(context, R.color.slate_800)
        }

        val isSos = item.action.equals("SOS", ignoreCase = true)
        val isShortcut = item.type == ItemType.SHORTCUT

        when {
            palette.forceHighContrastCards && isSos -> {
                // Keep Emergency unmistakably red with thick high-contrast yellow border
                holder.card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.sos_red))
                holder.card.strokeWidth = 6
                holder.card.strokeColor = palette.highContrastCardStroke
                holder.label.setTextColor(Color.WHITE)
                holder.icon.imageTintList = ColorStateList.valueOf(Color.WHITE)
            }
            palette.forceHighContrastCards -> {
                holder.card.setCardBackgroundColor(palette.highContrastCardBg)
                holder.card.strokeWidth = 6
                holder.card.strokeColor = palette.highContrastCardStroke
                holder.label.setTextColor(palette.highContrastCardFg)
                holder.icon.imageTintList = if (isShortcut) {
                    ColorStateList.valueOf(palette.highContrastCardFg)
                } else {
                    null
                }
            }
            isShortcut -> {
                val foregroundColor = ColorContrastUtils.bestTextColorForBackground(parsedBgColor)
                holder.card.setCardBackgroundColor(parsedBgColor)
                holder.card.strokeWidth = if (palette.theme == SeniorTheme.DARK_OLED) 3 else 0
                holder.card.strokeColor = palette.borderColor
                holder.label.setTextColor(foregroundColor)
                holder.icon.imageTintList = ColorStateList.valueOf(foregroundColor)
            }
            else -> {
                holder.card.setCardBackgroundColor(palette.surfaceColor)
                holder.card.strokeWidth = 4
                holder.card.strokeColor = palette.borderColor
                holder.label.setTextColor(palette.primaryTextColor)
                holder.icon.imageTintList = null
            }
        }

        val iconFallbackTint = if (palette.forceHighContrastCards) palette.highContrastCardFg else parsedBgColor
        loadIcon(holder, item, iconFallbackTint)

        TouchGuard.attachSafeClick(holder.card, context, "grid_${item.id}") {
            onItemClick(item)
        }
    }

    @android.annotation.SuppressLint("DiscouragedApi")
    private fun loadIcon(holder: ViewHolder, item: GridItem, accentColor: Int) {
        holder.icon.tag = null

        if (item.iconName != null) {
            val resId = resourceCache.getOrPut(item.iconName) {
                context.resources.getIdentifier(item.iconName, "drawable", context.packageName)
            }
            if (resId != 0) {
                holder.icon.setImageResource(resId)
                return
            }
        }

        val pkg = item.packageName
        if (pkg != null) {
            holder.icon.tag = pkg

            val cached = iconCache[pkg]
            if (cached != null) {
                holder.icon.setImageDrawable(cached)
                return
            }

            holder.icon.setImageDrawable(ColorDrawable(Color.TRANSPARENT))
            adapterScope.launch(Dispatchers.IO) {
                try {
                    val icon = context.packageManager.getApplicationIcon(pkg)
                    withContext(Dispatchers.Main) {
                        iconCache[pkg] = icon
                        if (holder.icon.tag == pkg) {
                            holder.icon.setImageDrawable(icon)
                        }
                    }
                } catch (_: Exception) {
                    withContext(Dispatchers.Main) {
                        if (holder.icon.tag == pkg) {
                            val fallbackRes = if (pkg.contains("whatsapp", ignoreCase = true)) {
                                R.drawable.ic_chat
                            } else {
                                R.drawable.ic_apps
                            }
                            holder.icon.setImageResource(fallbackRes)
                            holder.icon.imageTintList = ColorStateList.valueOf(accentColor)
                        }
                    }
                }
            }
        } else {
            holder.icon.setImageDrawable(ColorDrawable(Color.TRANSPARENT))
        }
    }

    override fun getItemCount() = items.size

    fun updateItems(newItems: List<GridItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
