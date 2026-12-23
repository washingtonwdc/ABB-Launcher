package com.abb.launcher.features.health

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.R
import com.google.android.material.floatingactionbutton.FloatingActionButton

class MedicineActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var fabAdd: FloatingActionButton
    private lateinit var backButton: View
    private lateinit var emptyView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_medicine)

        recyclerView = findViewById(R.id.recyclerMedicines)
        fabAdd = findViewById(R.id.fabAddMedicine)
        backButton = findViewById(R.id.backButton)
        emptyView = findViewById(R.id.emptyMedicinesText)

        recyclerView.layoutManager = LinearLayoutManager(this)

        fabAdd.setOnClickListener {
            startActivity(Intent(this, MedicineAddActivity::class.java))
        }

        backButton.setOnClickListener {
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        loadMedicines()
    }

    private fun loadMedicines() {
        val list = MedicineRepository.getMedicines(this)
        if (list.isEmpty()) {
            emptyView.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
        } else {
            emptyView.visibility = View.GONE
            recyclerView.visibility = View.VISIBLE
            recyclerView.adapter = MedicineAdapter(list) { medicine ->
                confirmDeleteMedicine(medicine)
            }
        }
    }

    private fun confirmDeleteMedicine(medicine: Medicine) {
        AlertDialog.Builder(this)
            .setTitle(R.string.medicine_delete_title)
            .setMessage(getString(R.string.medicine_delete_confirm, medicine.name))
            .setPositiveButton(R.string.delete_button) { _, _ ->
                MedicineScheduler.cancel(this, medicine.id)
                MedicineRepository.deleteMedicine(this, medicine.id)
                Toast.makeText(this, getString(R.string.medicine_deleted), Toast.LENGTH_SHORT).show()
                loadMedicines()
            }
            .setNegativeButton(R.string.sos_cancel, null)
            .show()
    }
}
