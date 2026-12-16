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
import com.abb.launcher.utils.ConfigLoader
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.*

class AllAppsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var searchBox: EditText
    // private lateinit var backButton: android.widget.Button // Removed
    private lateinit var loadingIndicator: ProgressBar
    private var adapter: AppsAdapter? = null
    private var currentFontScale: Float = 1.0f
    private var allApps: List<AppInfo> = emptyList()
    
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_all_apps)

        val config = ConfigLoader.loadConfig(this)
        val fontScale = config?.visualSettings?.fontScale ?: 1.0f
        currentFontScale = fontScale.coerceIn(1.0f, 1.6f)

        initViews(fontScale)
        loadApps()
        setupSearch(fontScale)
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun initViews(fontScale: Float) {
        recyclerView = findViewById(R.id.recyclerView)
        searchBox = findViewById(R.id.searchBox)
        
        findViewById<View>(R.id.navButtonHome).setOnClickListener {
            finish() // Volta para Home
        }

        findViewById<View>(R.id.navButtonApps).setOnClickListener {
            // Já estamos na tela de Apps, talvez rolar para o topo?
            recyclerView.smoothScrollToPosition(0)
        }

        findViewById<View>(R.id.navButtonContacts).setOnClickListener {
            // Abre a tela de Contatos Favoritos
            val intent = Intent(this, ContactsActivity::class.java)
            startActivity(intent)
            finish()
        }
        
        // Setup simple loading indicator
        val root = findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        loadingIndicator = ProgressBar(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            visibility = View.GONE
        }
        
        try {
            (root as? ViewGroup)?.addView(loadingIndicator)
            loadingIndicator.x = (resources.displayMetrics.widthPixels / 2).toFloat() - 50
            loadingIndicator.y = (resources.displayMetrics.heightPixels / 2).toFloat()
        } catch (e: Exception) {}

        recyclerView.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(this)

        // Ajusta tamanho da fonte da barra de busca
        val safeScale = fontScale.coerceIn(1.0f, 1.6f)
        searchBox.textSize = 24f * safeScale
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

    private fun setupSearch(fontScale: Float) {
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterApps(s.toString(), fontScale)
            }
        })
    }

    private fun filterApps(query: String, fontScale: Float) {
        val filtered = if (query.isEmpty()) {
            allApps
        } else {
            allApps.filter { it.name.lowercase().contains(query.lowercase()) }
        }
        adapter?.updateList(filtered, fontScale)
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

    companion object {
        private val COLOR_ORANGE = android.graphics.Color.parseColor("#F97316")
        private val COLOR_SLATE = android.graphics.Color.parseColor("#475569")
        private val COLOR_RED = android.graphics.Color.parseColor("#F87171")
        private val COLOR_PURPLE = android.graphics.Color.parseColor("#A855F7")
        private val COLOR_BLUE = android.graphics.Color.parseColor("#3B82F6")
        private val COLOR_ROSE = android.graphics.Color.parseColor("#F43F5E")
        private val COLOR_INDIGO = android.graphics.Color.parseColor("#6366F1")
        private val COLOR_EMERALD = android.graphics.Color.parseColor("#10B981")
        private val COLOR_YELLOW = android.graphics.Color.parseColor("#EAB308")

        private val COLORS_LIST = intArrayOf(
            COLOR_ORANGE, COLOR_SLATE, COLOR_RED, COLOR_PURPLE, 
            COLOR_BLUE, COLOR_ROSE, COLOR_INDIGO, COLOR_EMERALD, COLOR_YELLOW
        )
    }

    private fun getAppColor(name: String): Int {
        return when {
            name.contains("Relógio", true) || name.contains("Clock", true) -> COLOR_ORANGE
            name.contains("Config", true) || name.contains("Setting", true) -> COLOR_SLATE
            name.contains("Calen", true) -> COLOR_RED
            name.contains("Galeria", true) || name.contains("Gallery", true) || name.contains("Photos", true) -> COLOR_PURPLE
            name.contains("Contato", true) || name.contains("Contact", true) -> COLOR_BLUE
            name.contains("Câmera", true) || name.contains("Camera", true) -> COLOR_ROSE
            name.contains("Mensagem", true) || name.contains("Message", true) || name.contains("SMS", true) -> COLOR_INDIGO
            else -> COLORS_LIST[(name.hashCode() and 0x7fffffff) % COLORS_LIST.size]
        }
    }

    inner class AppsAdapter(
        private var apps: List<AppInfo>,
        private val onClick: (AppInfo) -> Unit
    ) : androidx.recyclerview.widget.ListAdapter<AppInfo, AppsAdapter.ViewHolder>(DiffCallback()) {

        init {
            submitList(apps)
        }

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val icon: ImageView = view.findViewById(R.id.appIcon)
            val name: TextView = view.findViewById(R.id.appName)
            val iconContainer: CardView = view.findViewById(R.id.iconContainer)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_app, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val app = getItem(position)
            holder.icon.setImageDrawable(app.icon)
            holder.name.text = app.name
            // Ajuste de fonte por acessibilidade
            holder.name.textSize = 28f * currentFontScale
            holder.iconContainer.setCardBackgroundColor(getAppColor(app.name))
            
            holder.itemView.setOnClickListener { onClick(app) }
        }

        fun updateList(newApps: List<AppInfo>, fontScale: Float) {
            val safeScale = fontScale.coerceIn(1.0f, 1.6f)
            submitList(newApps)
            // Atualiza tamanho da fonte de todos os itens visíveis
            recyclerView.post {
                for (i in 0 until recyclerView.childCount) {
                    val holder = recyclerView.findViewHolderForAdapterPosition(i) as? ViewHolder
                    holder?.name?.textSize = 28f * safeScale
                }
            }
        }
    }

    private class DiffCallback : androidx.recyclerview.widget.DiffUtil.ItemCallback<AppInfo>() {
        override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem.packageName == newItem.packageName
        }

        override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem.name == newItem.name
        }
    }
}
