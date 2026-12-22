package com.abb.launcher.features.health

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.R
import com.bumptech.glide.Glide
import java.util.Locale

class MedicineAdapter(
    private val medicines: List<Medicine>,
    private val onDeleteClick: (Medicine) -> Unit
) : RecyclerView.Adapter<MedicineAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.textName)
        val dosage: TextView = view.findViewById(R.id.textDosage)
        val time: TextView = view.findViewById(R.id.textTime)
        val image: ImageView = view.findViewById(R.id.imgMedicine)
        val deleteButton: ImageButton = view.findViewById(R.id.btnDeleteMedicine)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_medicine, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val med = medicines[position]
        holder.name.text = med.name
        holder.dosage.text = med.dosage
        holder.time.text = String.format(Locale.getDefault(), "%02d:%02d", med.timeHour, med.timeMinute)

        if (!med.photoPath.isNullOrEmpty()) {
            Glide.with(holder.itemView.context)
                .load(med.photoPath)
                .placeholder(R.drawable.ic_pill)
                .error(R.drawable.ic_pill)
                .centerCrop()
                .into(holder.image)
        } else {
            Glide.with(holder.itemView.context).clear(holder.image)
            holder.image.setImageResource(R.drawable.ic_pill)
        }

        holder.deleteButton.setOnClickListener { onDeleteClick(med) }
    }

    override fun getItemCount() = medicines.size
}
