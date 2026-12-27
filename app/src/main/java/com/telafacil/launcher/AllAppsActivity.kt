package com.telafacil.launcher

import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.utils.ConfigLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class AllAppsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var searchBox: EditText
    private lateinit var loadingIndicator: ProgressBar
    private lateinit var adapter: AppsAdapter
    private var effectiveFontScale: Float = 1.0f
    private var allApps: List<AppInfo> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_all_apps)

        val config = ConfigLoader.loadConfig(this)
        val rawScale = config?.visualSettings?.fontScale ?: 1.0f
        val systemScale = resources.configuration.fontScale.coerceAtLeast(1.0f)
        effectiveFontScale = (rawScale / systemScale).coerceIn(1.0f, 1.35f)

        initViews()
        loadApps()
        setupSearch()
    }

    private fun initViews() {
        recyclerView = findViewById(R.id.recyclerView)
        searchBox = findViewById(R.id.searchBox)
        loadingIndicator = findViewById(R.id.loadingIndicator)

        com.telafacil.launcher.utils.TouchGuard.attachSafeClick(
            findViewById(R.id.backButton),
            this,
            "apps_back"
        ) { finish() }

        findViewById<View>(R.id.navButtonHome).setOnClickListener {
            finish()
        }

        findViewById<View>(R.id.navButtonApps).setOnClickListener {
            recyclerView.smoothScrollToPosition(0)
        }

        findViewById<View>(R.id.navButtonContacts).setOnClickListener {
            startActivity(Intent(this, ContactsActivity::class.java))
            finish()
        }

        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = AppsAdapter { appInfo ->
            launchApp(appInfo.packageName)
        }
        recyclerView.adapter = adapter

        searchBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * effectiveFontScale)
    }

    private fun loadApps() {
        loadingIndicator.visibility = View.VISIBLE
        recyclerView.visibility = View.GONE

        lifecycleScope.launch(Dispatchers.IO) {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }

            val resolveInfoList: List<ResolveInfo> = pm.queryIntentActivities(intent, 0)

            val appsList = resolveInfoList.mapNotNull { resolveInfo ->
                try {
                    val pkg = resolveInfo.activityInfo.packageName
                    if (pkg == packageName) return@mapNotNull null

                    AppInfo(
                        name = resolveInfo.loadLabel(pm).toString(),
                        packageName = pkg,
                        activityName = resolveInfo.activityInfo.name,
                        icon = resolveInfo.loadIcon(pm)
                    )
                } catch (_: Exception) {
                    null
                }
            }.sortedBy { it.name.lowercase(Locale.getDefault()) }

            withContext(Dispatchers.Main) {
                allApps = appsList
                adapter.submitList(allApps)
                loadingIndicator.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
            }
        }
    }

    private fun setupSearch() {
        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filterApps(s?.toString().orEmpty())
            }
        })
    }

    private fun filterApps(query: String) {
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            allApps
        } else {
            val lowerQuery = trimmed.lowercase(Locale.getDefault())
            allApps.filter { it.name.lowercase(Locale.getDefault()).contains(lowerQuery) }
        }
        adapter.submitList(filtered)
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
        val activityName: String,
        val icon: Drawable
    )

    companion object {
        private val COLOR_ORANGE = Color.parseColor("#EA580C")
        private val COLOR_SLATE = Color.parseColor("#475569")
        private val COLOR_RED = Color.parseColor("#DC2626")
        private val COLOR_PURPLE = Color.parseColor("#7C3AED")
        private val COLOR_BLUE = Color.parseColor("#2563EB")
        private val COLOR_ROSE = Color.parseColor("#E11D48")
        private val COLOR_INDIGO = Color.parseColor("#4F46E5")
        private val COLOR_EMERALD = Color.parseColor("#059669")
        private val COLOR_AMBER = Color.parseColor("#D97706")

        private val COLORS_LIST = intArrayOf(
            COLOR_ORANGE, COLOR_SLATE, COLOR_RED, COLOR_PURPLE,
            COLOR_BLUE, COLOR_ROSE, COLOR_INDIGO, COLOR_EMERALD, COLOR_AMBER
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
        private val onClick: (AppInfo) -> Unit
    ) : ListAdapter<AppInfo, AppsAdapter.ViewHolder>(DiffCallback()) {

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
            holder.name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * effectiveFontScale)
            holder.iconContainer.setCardBackgroundColor(getAppColor(app.name))
            holder.itemView.contentDescription = app.name
            holder.itemView.setOnClickListener { onClick(app) }
        }
    }

    private class DiffCallback : DiffUtil.ItemCallback<AppInfo>() {
        override fun areItemsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem.packageName == newItem.packageName &&
                oldItem.activityName == newItem.activityName
        }

        override fun areContentsTheSame(oldItem: AppInfo, newItem: AppInfo): Boolean {
            return oldItem.name == newItem.name
        }
    }
}
