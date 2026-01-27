package com.abb.launcher.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.R
import com.abb.launcher.model.GridItem

class DynamicGridAdapter(
    private val context: Context,
    private var items: List<GridItem>,
    private val onItemClick: (GridItem) -> Unit
) : RecyclerView.Adapter<DynamicGridAdapter.ViewHolder>() {

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val card: CardView = view.findViewById(R.id.cardContainer)
        val icon: ImageView = view.findViewById(R.id.itemIcon)
        val label: TextView = view.findViewById(R.id.itemLabel)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_dynamic_grid, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]

        holder.label.text = item.label
        holder.icon.contentDescription = item.label
        
        // Cores
        val fallbackColor = ContextCompat.getColor(context, R.color.card_background)
        if (item.backgroundColor != null) {
            try {
                holder.card.setCardBackgroundColor(Color.parseColor(item.backgroundColor))
            } catch (e: Exception) {
                holder.card.setCardBackgroundColor(fallbackColor)
            }
        } else {
            holder.card.setCardBackgroundColor(fallbackColor)
        }

        // Ícone (Simplificado - tenta resource local, depois pacote, depois cor)
        // Em produção, precisaria de um IconLoader robusto/Cache
        if (item.iconName != null) {
             val resId = context.resources.getIdentifier(item.iconName, "drawable", context.packageName)
             if (resId != 0) {
                 holder.icon.setImageResource(resId)
             } else {
                 if (item.packageName != null) {
                     try {
                         val icon = context.packageManager.getApplicationIcon(item.packageName)
                         holder.icon.setImageDrawable(icon)
                     } catch (e: Exception) {
                         holder.icon.setImageDrawable(ColorDrawable(Color.TRANSPARENT))
                     }
                 }
             }
        } else if (item.packageName != null) {
            try {
                val icon = context.packageManager.getApplicationIcon(item.packageName)
                holder.icon.setImageDrawable(icon)
            } catch (e: Exception) {
                holder.icon.setImageDrawable(ColorDrawable(Color.TRANSPARENT))
            }
        }

        holder.itemView.contentDescription = item.label
        holder.itemView.setOnClickListener { onItemClick(item) }
    }

    override fun getItemCount() = items.size
    
    fun updateItems(newItems: List<GridItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
