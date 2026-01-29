package com.abb.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.R
import com.abb.launcher.model.GridItem
import kotlinx.coroutines.*

class DynamicGridAdapter(
    private val context: Context,
    private var items: List<GridItem>,
    private val onItemClick: (GridItem) -> Unit
) : RecyclerView.Adapter<DynamicGridAdapter.ViewHolder>() {

    private val iconCache = mutableMapOf<String, Drawable>()
    private val resourceCache = mutableMapOf<String, Int>()
    private val adapterScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: CardView = view.findViewById(R.id.cardContainer)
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
        
        // Cores
        if (item.backgroundColor != null) {
            try {
                holder.card.setCardBackgroundColor(Color.parseColor(item.backgroundColor))
            } catch (e: Exception) {
                holder.card.setCardBackgroundColor(Color.DKGRAY)
            }
        } else {
            holder.card.setCardBackgroundColor(Color.DKGRAY)
        }

        loadIcon(holder, item)

        holder.itemView.setOnClickListener { onItemClick(item) }
    }

    private fun loadIcon(holder: ViewHolder, item: GridItem) {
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
                        // Ignora erro de pacote não encontrado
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
