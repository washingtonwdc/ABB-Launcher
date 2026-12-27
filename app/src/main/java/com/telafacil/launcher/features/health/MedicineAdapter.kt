package com.telafacil.launcher.features.health

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.R
import com.telafacil.launcher.utils.TouchGuard
import com.bumptech.glide.Glide
import java.util.Locale

class MedicineAdapter(
    private val medicines: List<Medicine>,
    private val todayDateKey: String,
    private val onToggleTakenClick: (Medicine, Boolean) -> Unit,
    private val onDeleteClick: (Medicine) -> Unit
) : RecyclerView.Adapter<MedicineAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.textName)
        val dosage: TextView = view.findViewById(R.id.textDosage)
        val time: TextView = view.findViewById(R.id.textTime)
        val image: ImageView = view.findViewById(R.id.imgMedicine)
        val deleteButton: ImageButton = view.findViewById(R.id.btnDeleteMedicine)
        val takenButton: AppCompatButton = view.findViewById(R.id.btnTakenToday)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_medicine, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val med = medicines[position]
        val context = holder.itemView.context
        val takenToday = MedicineScheduleHelper.isTakenToday(med, todayDateKey)

        holder.name.text = med.name
        holder.dosage.text = med.dosage
        holder.time.text = String.format(Locale.getDefault(), "Diário às %02d:%02d", med.timeHour, med.timeMinute)

        if (!med.photoPath.isNullOrEmpty()) {
            Glide.with(context)
                .load(med.photoPath)
                .placeholder(R.drawable.ic_pill)
                .error(R.drawable.ic_pill)
                .centerCrop()
                .into(holder.image)
        } else {
            Glide.with(context).clear(holder.image)
            holder.image.setImageResource(R.drawable.ic_pill)
        }

        if (takenToday) {
            holder.takenButton.text = context.getString(R.string.medicine_taken_today_badge)
            holder.takenButton.backgroundTintList = ContextCompat.getColorStateList(context, R.color.success_green_dark)
        } else {
            holder.takenButton.text = context.getString(R.string.medicine_take_now_cta)
            holder.takenButton.backgroundTintList = ContextCompat.getColorStateList(context, R.color.primary_blue_dark)
        }

        TouchGuard.attachSafeClick(holder.takenButton, context, "med_taken_${med.id}") {
            onToggleTakenClick(med, takenToday)
        }

        TouchGuard.attachSafeClick(holder.deleteButton, context, "med_del_${med.id}") {
            onDeleteClick(med)
        }
    }

    override fun getItemCount() = medicines.size
}
