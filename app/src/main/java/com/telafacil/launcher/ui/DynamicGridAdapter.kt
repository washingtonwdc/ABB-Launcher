package com.telafacil.launcher.ui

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
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.R
import com.telafacil.launcher.model.GridItem
import com.telafacil.launcher.model.ItemType
import com.telafacil.launcher.utils.ColorContrastUtils
import com.telafacil.launcher.utils.SeniorTheme
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import com.bumptech.glide.Glide
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DynamicGridAdapter(
    private val context: Context,
    initialItems: List<GridItem>,
    private val fontScale: Float = 1.0f,
    private val palette: SeniorThemePalette = SeniorThemePalette.forTheme(SeniorTheme.LIGHT_HIGH_CONTRAST),
    private val tremorGuard: Boolean = true,
    private val spanCount: Int = 2,
    private val gridRows: Int = 3,
    private val dragEditMode: Boolean = false,
    private val adaptToAvailableHeight: Boolean = true,
    private val referenceAvailableHeightPx: Int = 0,
    private val onDeleteShortcut: ((GridItem) -> Unit)? = null,
    private val onDeleteShortHold: (() -> Unit)? = null,
    private val onTenSecondEditHold: (() -> Unit)? = null,
    private val onEditTileTap: ((GridItem) -> Unit)? = null,
    private val onItemClick: (GridItem) -> Unit
) : RecyclerView.Adapter<DynamicGridAdapter.ViewHolder>() {

    private var items: MutableList<GridItem> = initialItems.toMutableList()

    companion object {
        const val ACTION_ADD_SHORTCUT = "ADD_CUSTOM_SHORTCUT"
        const val CUSTOM_ID_PREFIX = "custom_"
        private const val DELETE_HOLD_DURATION_MS = 5200L
    }

    private val iconCache = mutableMapOf<String, Drawable>()
    private val resourceCache = mutableMapOf<String, Int>()
    private val adapterScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var parentRecyclerView: RecyclerView? = null

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: MaterialCardView = view.findViewById(R.id.cardContainer)
        val content: LinearLayout = view.findViewById(R.id.tileContent)
        val icon: ImageView = view.findViewById(R.id.itemIcon)
        val label: TextView = view.findViewById(R.id.itemLabel)
        val deleteBtn: TextView = view.findViewById(R.id.btnDeleteShortcut)
        val holdProgress: ProgressBar = view.findViewById(R.id.tileHoldProgress)
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        parentRecyclerView = recyclerView
        recyclerView.post { notifyDataSetChanged() }
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        parentRecyclerView = null
        adapterScope.cancel()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_dynamic_grid, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val density = context.resources.displayMetrics.density

        holder.label.text = item.label
        holder.card.contentDescription = item.label

        val marginDp = if (tremorGuard) 8 else 6
        val marginPx = (marginDp * density).toInt()
        val lp = holder.card.layoutParams as? ViewGroup.MarginLayoutParams
        if (lp != null) {
            lp.setMargins(marginPx, marginPx, marginPx, marginPx)
            holder.card.layoutParams = lp
        }

        // Grade fixa: a célula tem tamanho fixo em dp, independente da altura
        // do RecyclerView e da quantidade/tamanho dos outros atalhos. Inserir
        // um atalho menor (1x1) nunca redimensiona os blocos já existentes;
        // um atalho maior ocupa apenas múltiplos inteiros da mesma célula.
        val isLandscape = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        val totalRows = if (isLandscape) 2 else gridRows.coerceIn(2, 3)
        val rowSpan = item.rowSpan.coerceIn(1, totalRows)
        val singleCellDp = when {
            isLandscape -> 132
            spanCount >= 3 -> 112
            gridRows <= 2 -> 178
            else -> 144
        }
        val rv = parentRecyclerView
        val measuredAvailableH = if (adaptToAvailableHeight) {
            when {
                referenceAvailableHeightPx > 0 -> referenceAvailableHeightPx
                rv != null && rv.height > 0 -> rv.height - rv.paddingTop - rv.paddingBottom
                else -> 0
            }
        } else 0
        val targetHeightPxInt = if (measuredAvailableH > 0) {
            val baseCellPx = ((measuredAvailableH - (marginPx * 2 * totalRows)) / totalRows)
                .coerceIn((88 * density).toInt(), (240 * density).toInt())
            (baseCellPx * rowSpan) + ((marginPx * 2) * (rowSpan - 1))
        } else {
            (((singleCellDp * rowSpan) + ((marginDp * 2) * (rowSpan - 1))) * density).toInt()
        }
        val singleCellMeasuredDp = targetHeightPxInt / (rowSpan * density)
        holder.content.minimumHeight = targetHeightPxInt
        val contentLp = holder.content.layoutParams
        if (contentLp != null) {
            contentLp.height = targetHeightPxInt
            holder.content.layoutParams = contentLp
        }
        val hasContactPhoto = !item.photoUri.isNullOrBlank()
        val padDp = when {
            hasContactPhoto -> 6
            singleCellMeasuredDp < 105f -> 6
            singleCellMeasuredDp < 126f -> 8
            spanCount >= 3 -> 10
            else -> 14
        }
        val padPx = (padDp * density).toInt()
        holder.content.setPadding(padPx, padPx, padPx, padPx)

        val iconDp = when {
            singleCellMeasuredDp < 102f -> 30
            singleCellMeasuredDp < 118f -> 38
            singleCellMeasuredDp < 134f -> 44
            rowSpan >= 3 -> 76
            rowSpan == 2 -> 60
            spanCount >= 3 -> 42
            gridRows <= 2 -> 62
            else -> 52
        }
        val effectiveScale = com.telafacil.launcher.utils.FontScaleHelper.relativeScale(context)
        val baseSp = when {
            singleCellMeasuredDp < 102f -> 13f
            singleCellMeasuredDp < 118f -> 14.5f
            singleCellMeasuredDp < 134f -> 16f
            rowSpan >= 3 -> 25f
            rowSpan == 2 -> 22f
            spanCount >= 3 -> 15.5f
            gridRows <= 2 -> 21f
            else -> 18.5f
        }
        var finalSp = baseSp * effectiveScale
        holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, finalSp)
        val longestWord = item.label.trim().split(Regex("\\s+")).maxByOrNull { it.length }.orEmpty()
        if (longestWord.isNotEmpty()) {
            val colSpan = item.colSpan.coerceIn(1, spanCount.coerceAtLeast(1))
            val estTileTextWidthPx = (((context.resources.displayMetrics.widthPixels - (32f * density)) / spanCount.coerceAtLeast(1)) * colSpan) -
                (marginPx * 2f) - (padPx * 2f) - (4f * density)
            val wordWidthPx = holder.label.paint.measureText(longestWord)
            if (estTileTextWidthPx > 0f && wordWidthPx > estTileTextWidthPx) {
                finalSp = (finalSp * (estTileTextWidthPx / wordWidthPx) * 0.96f).coerceAtLeast(11.5f)
                holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, finalSp)
            }
        }

        val labelTopMarginPx = ((if (hasContactPhoto || singleCellMeasuredDp < 120f) 4 else 10) * density).toInt()
        val labelLp = holder.label.layoutParams as? ViewGroup.MarginLayoutParams
        if (labelLp != null) {
            labelLp.topMargin = labelTopMarginPx
            holder.label.layoutParams = labelLp
        }
        holder.label.visibility = View.VISIBLE

        val iconLp = holder.icon.layoutParams
        if (hasContactPhoto) {
            val colSpan = item.colSpan.coerceIn(1, spanCount.coerceAtLeast(1))
            val estTileW = (((context.resources.displayMetrics.widthPixels - (32f * density)) / spanCount.coerceAtLeast(1)) * colSpan - (marginPx * 2f) - (padPx * 2f)).toInt()
            val fm = holder.label.paint.fontMetricsInt
            val twoLineHeightPx = ((fm.descent - fm.ascent) * 2 + (4 * density).toInt())
            val labelReservePx = twoLineHeightPx + labelTopMarginPx
            val minPhotoPx = (48 * density).toInt()
            val photoH = (targetHeightPxInt - (padPx * 2) - labelReservePx).coerceAtLeast(minPhotoPx)
            iconLp.width = estTileW.coerceAtLeast(minPhotoPx)
            iconLp.height = photoH
        } else {
            iconLp.width = (iconDp * density).toInt()
            iconLp.height = (iconDp * density).toInt()
        }
        holder.icon.layoutParams = iconLp

        val availableLabelHeightPx = (targetHeightPxInt - (padPx * 2) - iconLp.height - labelTopMarginPx)
            .coerceAtLeast((24 * density).toInt())
        val fm = holder.label.paint.fontMetricsInt
        val currentTwoLinePx = (fm.descent - fm.ascent) * 2f
        if (currentTwoLinePx > availableLabelHeightPx && currentTwoLinePx > 0f) {
            finalSp = (finalSp * (availableLabelHeightPx / currentTwoLinePx)).coerceAtLeast(11.5f)
            holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, finalSp)
        }

        val colorHex = item.backgroundColor ?: "#1E293B"
        val parsedBgColor = try {
            Color.parseColor(colorHex)
        } catch (_: Exception) {
            ContextCompat.getColor(context, R.color.slate_800)
        }

        val isSos = item.action.equals("SOS", ignoreCase = true)
        val isAddTile = item.action == ACTION_ADD_SHORTCUT
        val isShortcut = item.type == ItemType.SHORTCUT

        fun cardBg(color: Int, @Suppress("UNUSED_PARAMETER") opaque: Boolean = false): Int {
            return color
        }

        when {
            isAddTile -> {
                holder.card.setCardBackgroundColor(cardBg(palette.surfaceColor))
                holder.card.strokeWidth = (3 * density).toInt()
                holder.card.strokeColor = palette.accentButtonBg
                holder.label.setTextColor(palette.accentButtonBg)
                holder.icon.imageTintList = ColorStateList.valueOf(palette.accentButtonBg)
            }
            palette.forceHighContrastCards && isSos -> {
                holder.card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.sos_red))
                holder.card.strokeWidth = 6
                holder.card.strokeColor = palette.highContrastCardStroke
                holder.label.setTextColor(Color.WHITE)
                holder.icon.imageTintList = ColorStateList.valueOf(Color.WHITE)
            }
            palette.forceHighContrastCards -> {
                holder.card.setCardBackgroundColor(cardBg(palette.highContrastCardBg))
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
                holder.card.setCardBackgroundColor(cardBg(parsedBgColor, opaque = isSos))
                holder.card.strokeWidth = if (palette.theme == SeniorTheme.DARK_OLED) 3 else 0
                holder.card.strokeColor = palette.borderColor
                holder.label.setTextColor(foregroundColor)
                holder.icon.imageTintList = ColorStateList.valueOf(foregroundColor)
            }
            else -> {
                holder.card.setCardBackgroundColor(cardBg(palette.surfaceColor))
                holder.card.strokeWidth = 4
                holder.card.strokeColor = palette.borderColor
                holder.label.setTextColor(palette.primaryTextColor)
                holder.icon.imageTintList = null
            }
        }

        val iconFallbackTint = if (palette.forceHighContrastCards) palette.highContrastCardFg else parsedBgColor
        loadIcon(holder, item, iconFallbackTint)

        // Configurable tap-hold (0s immediate, 1s or 2s with progress bar + vibration)
        holder.holdProgress.progressTintList = ColorStateList.valueOf(Color.parseColor("#FDE047"))
        if (dragEditMode && !isAddTile) {
            holder.holdProgress.visibility = View.INVISIBLE
            holder.card.isLongClickable = true
            TouchGuard.attachSafeClick(holder.card, context, "edit_tap_${item.id}") {
                onEditTileTap?.invoke(item)
            }
            holder.card.strokeWidth = (3 * density).toInt()
            holder.card.strokeColor = palette.accentButtonBg
        } else if (isAddTile) {
            holder.holdProgress.visibility = View.INVISIBLE
            TouchGuard.attachSafeClick(holder.card, context, "grid_${item.id}") {
                onItemClick(item)
            }
        } else {
            holder.card.isClickable = true
            TouchGuard.attachConfigurableHoldClick(
                view = holder.card,
                progressBar = holder.holdProgress,
                context = context,
                key = "grid_${item.id}",
                onLongEditHold = onTenSecondEditHold
            ) {
                onItemClick(item)
            }
        }

        // Page 3 custom shortcut delete requires >5s hold + Family PIN (or drag badge in edit mode)
        val isCustomShortcut = item.id.startsWith(CUSTOM_ID_PREFIX) && onDeleteShortcut != null
        if (dragEditMode && !isAddTile) {
            holder.deleteBtn.visibility = View.VISIBLE
            holder.deleteBtn.text = "✥"
            holder.deleteBtn.backgroundTintList = ColorStateList.valueOf(palette.accentButtonBg)
            holder.deleteBtn.setTextColor(palette.accentButtonText)
            holder.deleteBtn.setOnTouchListener(null)
        } else if (isCustomShortcut) {
            holder.deleteBtn.visibility = View.VISIBLE
            holder.deleteBtn.text = "✕"
            holder.deleteBtn.backgroundTintList = ColorStateList.valueOf(palette.borderColor)
            holder.deleteBtn.setTextColor(palette.primaryTextColor)
            TouchGuard.attachHoldAction(
                view = holder.deleteBtn,
                progressBar = holder.holdProgress,
                context = context,
                durationMs = DELETE_HOLD_DURATION_MS,
                onStart = {
                    holder.holdProgress.progressTintList = ColorStateList.valueOf(Color.parseColor("#EF4444"))
                },
                onCancel = {
                    holder.holdProgress.progressTintList = ColorStateList.valueOf(Color.parseColor("#FDE047"))
                    onDeleteShortHold?.invoke()
                },
                onConfirmed = {
                    holder.holdProgress.progressTintList = ColorStateList.valueOf(Color.parseColor("#FDE047"))
                    onDeleteShortcut?.invoke(item)
                }
            )
        } else {
            holder.deleteBtn.visibility = View.GONE
            holder.deleteBtn.setOnTouchListener(null)
        }
    }

    @android.annotation.SuppressLint("DiscouragedApi")
    private fun loadIcon(holder: ViewHolder, item: GridItem, accentColor: Int) {
        holder.icon.tag = null

        // Atalho de contato: foto grande preenchendo quase todo o botão
        if (!item.photoUri.isNullOrBlank()) {
            val radiusPx = (14 * context.resources.displayMetrics.density).toInt()
            holder.icon.imageTintList = null
            holder.icon.scaleType = ImageView.ScaleType.CENTER_CROP
            Glide.with(holder.itemView)
                .load(item.photoUri)
                .transform(
                    com.bumptech.glide.load.resource.bitmap.CenterCrop(),
                    com.bumptech.glide.load.resource.bitmap.RoundedCorners(radiusPx)
                )
                .placeholder(R.drawable.ic_person)
                .error(R.drawable.ic_person)
                .into(holder.icon)
            return
        }
        Glide.with(holder.itemView).clear(holder.icon)
        holder.icon.scaleType = ImageView.ScaleType.FIT_CENTER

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

    fun isDraggablePosition(position: Int): Boolean {
        val item = items.getOrNull(position) ?: return false
        return item.action != ACTION_ADD_SHORTCUT
    }

    fun moveItem(fromPosition: Int, toPosition: Int): Boolean {
        if (fromPosition == toPosition) return false
        if (!isDraggablePosition(fromPosition) || !isDraggablePosition(toPosition)) return false
        if (fromPosition < toPosition) {
            for (i in fromPosition until toPosition) {
                java.util.Collections.swap(items, i, i + 1)
            }
        } else {
            for (i in fromPosition downTo toPosition + 1) {
                java.util.Collections.swap(items, i, i - 1)
            }
        }
        notifyItemMoved(fromPosition, toPosition)
        return true
    }

    fun currentItems(): List<GridItem> = items.toList()

    fun updateItems(newItems: List<GridItem>) {
        items = newItems.toMutableList()
        notifyDataSetChanged()
    }
}
