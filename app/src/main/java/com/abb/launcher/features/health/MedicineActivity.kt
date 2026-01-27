package com.abb.launcher.features.health

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.abb.launcher.R
import com.google.android.material.floatingactionbutton.FloatingActionButton

class MedicineActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var fabAdd: FloatingActionButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_medicine)

        recyclerView = findViewById(R.id.recyclerMedicines)
        fabAdd = findViewById(R.id.fabAddMedicine)

        recyclerView.layoutManager = LinearLayoutManager(this)

        fabAdd.setOnClickListener {
            startActivity(Intent(this, MedicineAddActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        loadMedicines()
    }

    private fun loadMedicines() {
        val list = MedicineRepository.getMedicines(this)
        recyclerView.adapter = MedicineAdapter(list)
    }
}
