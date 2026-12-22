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
    private val highContrast: Boolean = true,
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

        // Avoid double-scaling when system font scale is already enlarged
        val systemScale = context.resources.configuration.fontScale.coerceAtLeast(1.0f)
        val effectiveScale = (fontScale / systemScale).coerceIn(1.0f, 1.35f)
        holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * effectiveScale)

        val colorHex = item.backgroundColor ?: "#1E293B"
        val bgColor = try {
            Color.parseColor(colorHex)
        } catch (_: Exception) {
            ContextCompat.getColor(context, R.color.slate_800)
        }

        val isShortcut = item.type == ItemType.SHORTCUT
        if (isShortcut) {
            // Pick highest-contrast foreground (white or dark slate) per WCAG 2.1
            val foregroundColor = ColorContrastUtils.bestTextColorForBackground(bgColor)
            holder.card.setCardBackgroundColor(bgColor)
            holder.card.strokeWidth = 0
            holder.label.setTextColor(foregroundColor)
            holder.icon.imageTintList = ColorStateList.valueOf(foregroundColor)
        } else {
            holder.card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.white))
            holder.card.strokeWidth = if (highContrast) 4 else 2
            holder.card.strokeColor = ContextCompat.getColor(context, R.color.slate_300)

            val textColor = ContextCompat.getColor(
                context,
                if (highContrast) R.color.slate_900 else R.color.text_primary
            )
            holder.label.setTextColor(textColor)
            holder.icon.imageTintList = null
        }

        loadIcon(holder, item, bgColor)
        holder.card.setOnClickListener { onItemClick(item) }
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
