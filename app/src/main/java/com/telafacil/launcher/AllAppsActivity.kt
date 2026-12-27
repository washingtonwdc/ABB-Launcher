package com.telafacil.launcher

import android.content.Intent
import android.content.pm.ResolveInfo
import android.content.res.ColorStateList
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
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.cardview.widget.CardView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.utils.ConfigLoader
import com.telafacil.launcher.utils.SeniorOptionDialog
import com.telafacil.launcher.utils.SeniorPrefs
import com.telafacil.launcher.utils.SeniorThemePalette
import com.telafacil.launcher.utils.TouchGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class AllAppsActivity : AppCompatActivity() {

    private lateinit var allAppsRoot: LinearLayout
    private lateinit var allAppsHeader: LinearLayout
    private lateinit var allAppsTitle: TextView
    private lateinit var backButton: AppCompatButton
    private lateinit var recyclerView: RecyclerView
    private lateinit var searchBox: EditText
    private lateinit var searchIcon: ImageView
    private lateinit var loadingIndicator: ProgressBar
    private lateinit var adapter: AppsAdapter
    private var effectiveFontScale: Float = 1.0f
    private var allApps: List<AppInfo> = emptyList()
    private var currentPalette: SeniorThemePalette? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_all_apps)

        val config = ConfigLoader.loadConfig(this)
        val rawScale = config?.visualSettings?.fontScale ?: 1.0f
        val systemScale = resources.configuration.fontScale.coerceAtLeast(1.0f)
        effectiveFontScale = (rawScale / systemScale).coerceIn(1.0f, 1.35f)

        initViews()
        applyTheme()
        loadApps()
        setupSearch()
    }

    override fun onResume() {
        super.onResume()
        applyTheme()
    }

    private fun initViews() {
        allAppsRoot = findViewById(R.id.allAppsRoot)
        allAppsHeader = findViewById(R.id.allAppsHeader)
        allAppsTitle = findViewById(R.id.allAppsTitle)
        backButton = findViewById(R.id.backButton)
        recyclerView = findViewById(R.id.recyclerView)
        searchBox = findViewById(R.id.searchBox)
        searchIcon = findViewById(R.id.searchIcon)
        loadingIndicator = findViewById(R.id.loadingIndicator)

        TouchGuard.attachSafeClick(backButton, this, "apps_back") { finish() }

        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = AppsAdapter { appInfo ->
            launchApp(appInfo.packageName)
        }
        recyclerView.adapter = adapter

        searchBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * effectiveFontScale)
    }

    private fun applyTheme() {
        val palette = SeniorPrefs.getPalette(this)
        currentPalette = palette
        SeniorThemePalette.applySystemBars(this, palette)
        allAppsRoot.setBackgroundColor(palette.backgroundColor)
        allAppsHeader.setBackgroundColor(palette.surfaceColor)
        allAppsTitle.setTextColor(palette.primaryTextColor)
        SeniorOptionDialog.styleSecondaryButton(backButton, palette)

        searchBox.background = SeniorOptionDialog.roundedBoxDrawable(
            context = this,
            fillColor = palette.backgroundColor,
            strokeColor = palette.borderColor,
            cornerDp = 18,
            strokeDp = 2
        )
        searchBox.setTextColor(palette.primaryTextColor)
        searchBox.setHintTextColor(palette.secondaryTextColor)
        searchIcon.imageTintList = ColorStateList.valueOf(palette.secondaryTextColor)
        adapter.updatePalette(palette)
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

    inner class AppsAdapter(
        private val onClick: (AppInfo) -> Unit
    ) : ListAdapter<AppInfo, AppsAdapter.ViewHolder>(DiffCallback()) {

        private var palette: SeniorThemePalette = SeniorPrefs.getPalette(this@AllAppsActivity)

        fun updatePalette(newPalette: SeniorThemePalette) {
            palette = newPalette
            notifyDataSetChanged()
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
            holder.itemView.background = SeniorOptionDialog.roundedBoxDrawable(
                context = holder.itemView.context,
                fillColor = palette.surfaceColor,
                strokeColor = palette.borderColor,
                cornerDp = 18,
                strokeDp = 2
            )
            holder.icon.setImageDrawable(app.icon)
            holder.name.text = app.name
            holder.name.setTextColor(palette.primaryTextColor)
            holder.name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * effectiveFontScale)
            holder.iconContainer.setCardBackgroundColor(palette.backgroundColor)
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
