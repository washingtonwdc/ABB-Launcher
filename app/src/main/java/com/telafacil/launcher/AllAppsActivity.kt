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
    private lateinit var btnAllAppsAdd: AppCompatButton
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
        loadApps()
    }

    private fun initViews() {
        allAppsRoot = findViewById(R.id.allAppsRoot)
        allAppsHeader = findViewById(R.id.allAppsHeader)
        allAppsTitle = findViewById(R.id.allAppsTitle)
        backButton = findViewById(R.id.backButton)
        btnAllAppsAdd = findViewById(R.id.btnAllAppsAdd)
        recyclerView = findViewById(R.id.recyclerView)
        searchBox = findViewById(R.id.searchBox)
        searchIcon = findViewById(R.id.searchIcon)
        loadingIndicator = findViewById(R.id.loadingIndicator)

        TouchGuard.attachSafeClick(backButton, this, "apps_back") { finish() }
        TouchGuard.attachSafeClick(btnAllAppsAdd, this, "apps_add") {
            com.telafacil.launcher.utils.CaregiverLockDialog.runWithCaregiverGuard(this) {
                showListModeAddMenu()
            }
        }

        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = AppsAdapter { appInfo ->
            when {
                appInfo.favoritePhone != null -> dialFavorite(appInfo.name, appInfo.favoritePhone)
                appInfo.packageName.isNotEmpty() -> launchApp(appInfo.packageName)
            }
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
        SeniorOptionDialog.stylePrimaryButton(btnAllAppsAdd, palette)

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
            val combined = mutableListOf<AppInfo>()

            // 1. Contatos Favoritos no topo da lista (com foto ou ícone de contato)
            val fallbackContactIcon = androidx.core.content.ContextCompat.getDrawable(
                this@AllAppsActivity,
                R.drawable.ic_contacts
            )
            com.telafacil.launcher.utils.FavoriteContactsRepository.getFavorites(this@AllAppsActivity)
                .forEach { fav ->
                    val photoDrawable = fav.photoUri?.let { uriStr ->
                        runCatching {
                            contentResolver.openInputStream(android.net.Uri.parse(uriStr))?.use { stream ->
                                Drawable.createFromStream(stream, uriStr)
                            }
                        }.getOrNull()
                    }
                    val icon = photoDrawable ?: fallbackContactIcon
                    if (icon != null) {
                        combined.add(
                            AppInfo(
                                name = "★ ${fav.name}",
                                packageName = "",
                                activityName = "fav_${fav.phone}",
                                icon = icon,
                                favoritePhone = fav.phone
                            )
                        )
                    }
                }

            // 2. Aplicativos instalados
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

            combined.addAll(appsList)

            withContext(Dispatchers.Main) {
                allApps = combined
                filterApps(searchBox.text?.toString().orEmpty())
                loadingIndicator.visibility = View.GONE
                recyclerView.visibility = View.VISIBLE
            }
        }
    }

    private fun showListModeAddMenu() {
        SeniorOptionDialog.show(
            context = this,
            title = "+ Adicionar ou Remover",
            options = listOf(
                SeniorOptionDialog.Option(
                    title = getString(R.string.shortcut_type_contact),
                    subtitle = getString(R.string.shortcut_type_contact_desc),
                    iconRes = R.drawable.ic_contacts
                ) {
                    showAddContactShortcutFromListPicker()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.shortcut_type_app),
                    subtitle = getString(R.string.shortcut_type_app_desc),
                    iconRes = R.drawable.ic_apps
                ) {
                    showAddAppToHomePicker()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.settings_title),
                    subtitle = "Adicionar atalho para Configurações na Tela Inicial",
                    iconRes = R.drawable.ic_settings
                ) {
                    val added = com.telafacil.launcher.utils.CustomShortcutsRepository.addShortcut(
                        this,
                        com.telafacil.launcher.utils.CustomShortcut(
                            id = java.util.UUID.randomUUID().toString(),
                            type = com.telafacil.launcher.utils.CustomShortcutType.APP,
                            label = getString(R.string.settings_title),
                            packageName = "$packageName/.SettingsActivity"
                        )
                    )
                    android.widget.Toast.makeText(
                        this,
                        getString(if (added) R.string.organize_updated else R.string.shortcut_page_full),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                SeniorOptionDialog.Option(
                    title = getString(R.string.organize_remove_shortcut),
                    subtitle = "Remover um atalho ou ocultar botão da Tela Inicial",
                    iconRes = android.R.drawable.ic_delete
                ) {
                    showRemoveIconFromListDialog()
                }
            )
        )
    }

    private fun showAddContactShortcutFromListPicker() {
        val loading = SeniorOptionDialog.showLoading(
            context = this,
            title = getString(R.string.shortcut_type_contact),
            message = getString(R.string.shortcut_loading_apps)
        )
        lifecycleScope.launch {
            val contacts = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.telafacil.launcher.utils.FavoriteContactsRepository.getAllContactsIncludingFavorites(this@AllAppsActivity)
            }
            if (isFinishing || isDestroyed) return@launch
            if (loading.isShowing) loading.dismiss()
            if (contacts.isEmpty()) {
                startActivity(Intent(this@AllAppsActivity, ContactsActivity::class.java))
                return@launch
            }
            SeniorOptionDialog.showSearchableOptions(
                context = this@AllAppsActivity,
                title = getString(R.string.shortcut_type_contact),
                subtitle = getString(R.string.shortcut_pick_contact_subtitle),
                searchHint = getString(R.string.call_filter_search_contact_hint),
                options = contacts.map { contact ->
                    SeniorOptionDialog.Option(
                        title = contact.name,
                        subtitle = contact.phone,
                        iconRes = R.drawable.ic_contacts
                    ) {
                        val added = com.telafacil.launcher.utils.CustomShortcutsRepository.addShortcut(
                            this@AllAppsActivity,
                            com.telafacil.launcher.utils.CustomShortcut(
                                id = java.util.UUID.randomUUID().toString(),
                                type = com.telafacil.launcher.utils.CustomShortcutType.CONTACT,
                                label = contact.name,
                                phone = contact.phone,
                                photoUri = contact.photoUri,
                                colSpan = 1,
                                rowSpan = 1,
                                backgroundColorHex = "#7A3E00"
                            )
                        )
                        android.widget.Toast.makeText(
                            this@AllAppsActivity,
                            getString(if (added) R.string.organize_updated else R.string.shortcut_page_full),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                        if (added) loadApps()
                    }
                }
            )
        }
    }

    private fun showRemoveIconFromListDialog() {
        val customShortcuts = com.telafacil.launcher.utils.CustomShortcutsRepository.getShortcuts(this)
        val config = ConfigLoader.loadConfig(this)
        val homeItems = config?.gridLayout?.pages?.firstOrNull()?.items
            ?.filterNot {
                it.id in SeniorPrefs.PROTECTED_SHORTCUT_IDS ||
                    it.id == "item_family" ||
                    it.action.equals("SOS", ignoreCase = true)
            }
            ?: emptyList()
        val hidden = SeniorPrefs.getHiddenShortcuts(this).toMutableSet()

        val options = customShortcuts.map { shortcut ->
            SeniorOptionDialog.Option(
                title = shortcut.label,
                subtitle = "Atalho da Página 3 — tocar para remover",
                iconRes = android.R.drawable.ic_delete
            ) {
                com.telafacil.launcher.utils.CaregiverLockDialog.runAlwaysGuarded(this) {
                    com.telafacil.launcher.utils.CustomShortcutsRepository.removeById(this, shortcut.id)
                    android.widget.Toast.makeText(this, getString(R.string.shortcut_deleted), android.widget.Toast.LENGTH_SHORT).show()
                    loadApps()
                }
            }
        } + homeItems.filter { it.id !in hidden }.map { item ->
            SeniorOptionDialog.Option(
                title = item.label,
                subtitle = "Botão da Tela Inicial — tocar para ocultar",
                iconRes = android.R.drawable.ic_delete
            ) {
                com.telafacil.launcher.utils.CaregiverLockDialog.runAlwaysGuarded(this) {
                    hidden.add(item.id)
                    SeniorPrefs.setHiddenShortcuts(this, hidden)
                    android.widget.Toast.makeText(this, getString(R.string.organize_updated), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }

        if (options.isEmpty()) {
            android.widget.Toast.makeText(this, getString(R.string.organize_page3_empty), android.widget.Toast.LENGTH_SHORT).show()
            return
        }

        SeniorOptionDialog.show(
            context = this,
            title = getString(R.string.organize_remove_shortcut),
            subtitle = getString(R.string.organize_pick_item_subtitle),
            options = options
        )
    }

    private fun showAddAppToHomePicker() {
        val installed = allApps.filter { it.packageName.isNotEmpty() }
        SeniorOptionDialog.showSearchableOptions(
            context = this,
            title = getString(R.string.shortcut_type_app),
            subtitle = getString(R.string.shortcut_pick_app_subtitle),
            searchHint = getString(R.string.shortcut_search_app_hint),
            options = installed.map { app ->
                SeniorOptionDialog.Option(
                    title = app.name,
                    subtitle = app.packageName,
                    iconDrawable = app.icon
                ) {
                    val added = com.telafacil.launcher.utils.CustomShortcutsRepository.addShortcut(
                        this,
                        com.telafacil.launcher.utils.CustomShortcut(
                            id = java.util.UUID.randomUUID().toString(),
                            type = com.telafacil.launcher.utils.CustomShortcutType.APP,
                            label = app.name,
                            packageName = app.packageName
                        )
                    )
                    android.widget.Toast.makeText(
                        this,
                        getString(if (added) R.string.organize_updated else R.string.shortcut_page_full),
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }

    private fun dialFavorite(name: String, phone: String) {
        val cleanName = name.removePrefix("★ ")
        val dialIntent = Intent(Intent.ACTION_DIAL, com.telafacil.launcher.utils.PhoneUtils.buildTelUri(phone))
        if (SeniorPrefs.isConfirmBeforeCall(this)) {
            SeniorOptionDialog.showConfirm(
                context = this,
                title = getString(R.string.confirm_call_title),
                message = getString(R.string.confirm_call_number_message, "$cleanName ($phone)"),
                positiveLabel = getString(R.string.confirm_call_yes),
                negativeLabel = getString(R.string.confirm_call_no),
                onPositive = { startActivity(dialIntent) }
            )
        } else {
            startActivity(dialIntent)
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
        val icon: Drawable,
        val favoritePhone: String? = null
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
            TouchGuard.attachSafeClick(holder.itemView, holder.itemView.context, "all_apps_${app.packageName}") {
                onClick(app)
            }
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
