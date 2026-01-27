package com.abb.launcher.features.health

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.R

class MedicineAdapter(private val medicines: List<Medicine>) : RecyclerView.Adapter<MedicineAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.textName)
        val dosage: TextView = view.findViewById(R.id.textDosage)
        val time: TextView = view.findViewById(R.id.textTime)
        val image: ImageView = view.findViewById(R.id.imgMedicine)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_medicine, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val med = medicines[position]
        holder.name.text = med.name
        holder.dosage.text = med.dosage
        holder.time.text = String.format("%02d:%02d", med.timeHour, med.timeMinute)
        
        if (!med.photoPath.isNullOrEmpty()) {
            com.bumptech.glide.Glide.with(holder.itemView.context)
                .load(med.photoPath)
                .centerCrop()
                .into(holder.image)
        } else {
            holder.image.setImageResource(R.drawable.ic_launcher_foreground)
        }
    }

    override fun getItemCount() = medicines.size
}
