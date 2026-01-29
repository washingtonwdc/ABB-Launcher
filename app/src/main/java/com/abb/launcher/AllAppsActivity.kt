package com.abb.launcher

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.*

class AllAppsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var searchInput: EditText
    private lateinit var backButton: CardView
    private lateinit var loadingIndicator: ProgressBar
    private lateinit var adapter: AppsAdapter
    private var allApps: List<AppInfo> = emptyList()
    
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_all_apps)

        initViews()
        loadApps()
        setupSearch()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.appsRecyclerView)
        searchInput = findViewById(R.id.searchInput)
        backButton = findViewById(R.id.backButton)
        // Adicione um ProgressBar no XML se não existir, ou crie programaticamente.
        // Como não posso editar XML facilmente sem ver, vou assumir que vou adicionar via código ou falhar silenciosamente se não achar.
        // Melhor: Vou tentar achar por ID padrão, se não, ignoro (mas o ideal seria editar o layout).
        // Vou injetar o ProgressBar no layout programaticamente para garantir.
        
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        loadingIndicator = ProgressBar(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            visibility = View.GONE
            // Centralizar seria ideal, mas adicionando ao root serve por enquanto
        }
        // Hack simples para adicionar na view
        try {
            (root as? ViewGroup)?.addView(loadingIndicator)
            // Tenta centralizar
            loadingIndicator.x = (resources.displayMetrics.widthPixels / 2).toFloat() - 50
            loadingIndicator.y = (resources.displayMetrics.heightPixels / 2).toFloat()
        } catch (e: Exception) {}

        // Use LinearLayoutManager for a simplified list view (better for seniors)
        recyclerView.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)
        
        backButton.setOnClickListener {
            finish()
        }
    }

    private fun loadApps() {
        loadingIndicator.visibility = View.VISIBLE
        recyclerView.visibility = View.GONE
        
        scope.launch(Dispatchers.IO) {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }

            val resolveInfoList: List<ResolveInfo> = pm.queryIntentActivities(intent, 0)
            
            val appsList = resolveInfoList.mapNotNull { resolveInfo ->
                try {
                    // Ignora o próprio launcher
                    if (resolveInfo.activityInfo.packageName == packageName) return@mapNotNull null

                    AppInfo(
                        name = resolveInfo.loadLabel(pm).toString(),
                        packageName = resolveInfo.activityInfo.packageName,
                        icon = resolveInfo.loadIcon(pm)
                    )
                } catch (e: Exception) {
                    null
                }
            }.sortedBy { it.name.lowercase() }

            withContext(Dispatchers.Main) {
                allApps = appsList
                adapter = AppsAdapter(allApps) { appInfo ->
                    launchApp(appInfo.packageName)
                }
                recyclerView.adapter = adapter
                loadingIndicator.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
            }
        }
    }

    private fun setupSearch() {
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterApps(s.toString())
            }
        })
    }

    private fun filterApps(query: String) {
        val filtered = if (query.isEmpty()) {
            allApps
        } else {
            allApps.filter { it.name.lowercase().contains(query.lowercase()) }
        }
        adapter.updateList(filtered)
    }

    private fun launchApp(packageName: String) {
        try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                startActivity(intent)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    data class AppInfo(
        val name: String,
        val packageName: String,
        val icon: android.graphics.drawable.Drawable
    )

    inner class AppsAdapter(
        private var apps: List<AppInfo>,
        private val onClick: (AppInfo) -> Unit
    ) : RecyclerView.Adapter<AppsAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val card: CardView = view.findViewById(R.id.appCard)
            val icon: ImageView = view.findViewById(R.id.appIcon)
            val name: TextView = view.findViewById(R.id.appName)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_app, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val app = apps[position]
            holder.icon.setImageDrawable(app.icon)
            holder.name.text = app.name
            holder.card.setOnClickListener { onClick(app) }
        }

        override fun getItemCount() = apps.size

        fun updateList(newApps: List<AppInfo>) {
            apps = newApps
            notifyDataSetChanged()
        }
    }
}
