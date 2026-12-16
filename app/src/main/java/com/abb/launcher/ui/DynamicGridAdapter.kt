package com.abb.launcher.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.util.TypedValue
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.R
import com.abb.launcher.model.GridItem
import com.abb.launcher.model.ItemType
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.*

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
        // Ajuste dinâmico de tamanho de fonte baseado no perfil
        val baseSizeSp = 22f
        val safeScale = fontScale.coerceIn(1.0f, 1.6f)
        holder.label.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSizeSp * safeScale)
        
        // Cores e Estilo "Modern Senior"
        val colorHex = item.backgroundColor ?: "#000000"
        val color = try {
            Color.parseColor(colorHex)
        } catch (e: Exception) {
            Color.BLACK
        }

        // Logic: Shortcuts (System Actions) are Solid Color. Apps are White Cards with Original Icons.
        val isShortcut = item.type == ItemType.SHORTCUT

        if (isShortcut) {
            // Estilo Sólido (Fundo colorido, Texto Branco)
            holder.card.setCardBackgroundColor(color)
            holder.card.strokeWidth = 0
            holder.label.setTextColor(Color.WHITE)
            holder.icon.imageTintList = ColorStateList.valueOf(Color.WHITE)
        } else {
            // Estilo App (Fundo Branco, Icone Original)
            holder.card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.white))
            holder.card.strokeWidth = 0
            
            val textColor = if (highContrast) {
                ContextCompat.getColor(context, R.color.slate_900)
            } else {
                ContextCompat.getColor(context, R.color.text_primary)
            }
            holder.label.setTextColor(textColor)
            holder.icon.imageTintList = null // Mantém cores originais do ícone
        }

        loadIcon(holder, item, color)

        holder.itemView.setOnClickListener { onItemClick(item) }
    }

    @android.annotation.SuppressLint("DiscouragedApi")
    private fun loadIcon(holder: ViewHolder, item: GridItem, color: Int) {
        // Reset tag to avoid wrong icon
        holder.icon.tag = null

        // 1. Tenta carregar por resource name (Rápido)
        if (item.iconName != null) {
             val resId = resourceCache.getOrPut(item.iconName) {
                 context.resources.getIdentifier(item.iconName, "drawable", context.packageName)
             }
             if (resId != 0) {
                 holder.icon.setImageResource(resId)
                 return
             }
        }

        // 2. Se for pacote, usa cache ou carrega async
        val pkg = item.packageName
        if (pkg != null) {
            holder.icon.tag = pkg // Mark view holder with current package
            
            if (iconCache.containsKey(pkg)) {
                holder.icon.setImageDrawable(iconCache[pkg])
            } else {
                // Placeholder enquanto carrega
                holder.icon.setImageDrawable(ColorDrawable(Color.TRANSPARENT))
                
                adapterScope.launch(Dispatchers.IO) {
                    try {
                        val icon = context.packageManager.getApplicationIcon(pkg)
                        withContext(Dispatchers.Main) {
                            iconCache[pkg] = icon
                            // Verify tag to ensure holder is still bound to this package
                            if (holder.icon.tag == pkg) {
                                holder.icon.setImageDrawable(icon)
                            }
                        }
                    } catch (e: Exception) {
                        // Fallback icon quando o app (ex.: WhatsApp) não está instalado no aparelho/emulador
                        withContext(Dispatchers.Main) {
                            if (holder.icon.tag == pkg) {
                                val fallbackRes = if (pkg.contains("whatsapp", ignoreCase = true)) {
                                    R.drawable.ic_chat
                                } else {
                                    R.drawable.ic_apps
                                }
                                holder.icon.setImageResource(fallbackRes)
                                holder.icon.imageTintList = ColorStateList.valueOf(color)
                            }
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
