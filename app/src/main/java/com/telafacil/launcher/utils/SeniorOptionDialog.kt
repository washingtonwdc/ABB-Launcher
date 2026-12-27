package com.telafacil.launcher.utils

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.telafacil.launcher.R
import java.text.Normalizer
import java.util.Locale

/**
 * Sistema único de popups padronizados do Tela Fácil (identidade Papel Quente +
 * suporte completo a DARK_OLED e YELLOW_ON_BLACK).
 * - Card arredondado de 24dp com borda de 2dp.
 * - Opções e botões padronizados com cantos de 18dp e altura mínima >= 64dp.
 * - Sem uso de caixas brancas nativas do Android e sem ALL-CAPS agressivo.
 */
object SeniorOptionDialog {

    data class Option(
        val title: String,
        val subtitle: String? = null,
        @DrawableRes val iconRes: Int? = null,
        val iconDrawable: android.graphics.drawable.Drawable? = null,
        val selected: Boolean = false,
        val onClick: () -> Unit
    )

    data class ActionButton(
        val label: String,
        val isPrimary: Boolean = false,
        val isDestructive: Boolean = false,
        val dismissOnClick: Boolean = true,
        val onClick: () -> Unit = {}
    )

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    fun roundedBoxDrawable(
        context: Context,
        fillColor: Int,
        strokeColor: Int,
        cornerDp: Int = 18,
        strokeDp: Int = 2
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(context, cornerDp).toFloat()
        setColor(fillColor)
        setStroke(dp(context, strokeDp), strokeColor)
    }

    /**
     * Estiliza botão secundário com contraste seguro em TODOS os 3 temas
     * (evita texto amarelo em fundo amarelo no tema YELLOW_ON_BLACK).
     */
    fun styleSecondaryButton(button: View, palette: SeniorThemePalette) {
        button.background = roundedBoxDrawable(
            context = button.context,
            fillColor = palette.surfaceColor,
            strokeColor = palette.borderColor,
            cornerDp = 18,
            strokeDp = 2
        )
        button.backgroundTintList = null
        if (button is TextView) {
            button.setTextColor(palette.primaryTextColor)
            button.isAllCaps = false
        }
    }

    fun stylePrimaryButton(button: View, palette: SeniorThemePalette) {
        button.background = roundedBoxDrawable(
            context = button.context,
            fillColor = palette.accentButtonBg,
            strokeColor = palette.accentButtonBg,
            cornerDp = 18,
            strokeDp = 2
        )
        button.backgroundTintList = null
        if (button is TextView) {
            button.setTextColor(palette.accentButtonText)
            button.isAllCaps = false
        }
    }

    fun styleDestructiveButton(button: View) {
        val sosBg = ContextCompat.getColor(button.context, R.color.abb_sos)
        val sosFg = ContextCompat.getColor(button.context, R.color.abb_on_sos)
        button.background = roundedBoxDrawable(
            context = button.context,
            fillColor = sosBg,
            strokeColor = sosBg,
            cornerDp = 18,
            strokeDp = 2
        )
        button.backgroundTintList = null
        if (button is TextView) {
            button.setTextColor(sosFg)
            button.isAllCaps = false
        }
    }

    fun styleEditText(editText: EditText, palette: SeniorThemePalette) {
        val padH = dp(editText.context, 16)
        val padV = dp(editText.context, 14)
        editText.background = roundedBoxDrawable(
            context = editText.context,
            fillColor = palette.backgroundColor,
            strokeColor = palette.borderColor,
            cornerDp = 16,
            strokeDp = 2
        )
        editText.setTextColor(palette.primaryTextColor)
        editText.setHintTextColor(palette.secondaryTextColor)
        editText.setPadding(padH, padV, padH, padV)
        editText.minHeight = dp(editText.context, 60)
        editText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
    }

    private fun createShell(
        context: Context,
        palette: SeniorThemePalette,
        title: String,
        subtitle: String?
    ): LinearLayout {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(context, 20), dp(context, 22), dp(context, 20), dp(context, 20))
            background = roundedBoxDrawable(
                context = context,
                fillColor = palette.surfaceColor,
                strokeColor = palette.borderColor,
                cornerDp = 24,
                strokeDp = 2
            )
        }

        val titleView = TextView(context).apply {
            text = title
            setTextColor(palette.primaryTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(
                dp(context, 4),
                0,
                dp(context, 4),
                if (subtitle.isNullOrBlank()) dp(context, 16) else dp(context, 6)
            )
        }
        root.addView(titleView)

        if (!subtitle.isNullOrBlank()) {
            val subtitleView = TextView(context).apply {
                text = subtitle
                setTextColor(palette.secondaryTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setPadding(dp(context, 4), 0, dp(context, 4), dp(context, 16))
            }
            root.addView(subtitleView)
        }

        return root
    }

    private fun createActionButton(
        context: Context,
        palette: SeniorThemePalette,
        action: ActionButton,
        topMarginDp: Int,
        dialogProvider: () -> AlertDialog
    ): AppCompatButton {
        return AppCompatButton(context).apply {
            text = action.label
            isAllCaps = false
            stateListAnimator = null
            minimumHeight = dp(context, 64)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
            when {
                action.isDestructive -> styleDestructiveButton(this)
                action.isPrimary -> stylePrimaryButton(this, palette)
                else -> styleSecondaryButton(this, palette)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(context, topMarginDp)
            }
            setOnClickListener { view ->
                if (SeniorPrefs.isHapticFeedbackEnabled(context)) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
                if (action.dismissOnClick) {
                    dialogProvider().dismiss()
                }
                action.onClick()
            }
        }
    }

    private fun showRoundedDialog(
        context: Context,
        root: View,
        cancelable: Boolean,
        onShow: ((AlertDialog) -> Unit)? = null,
        onDismiss: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null
    ): AlertDialog {
        val dialog = AlertDialog.Builder(context)
            .setView(root)
            .setCancelable(cancelable)
            .create()

        if (onShow != null) {
            dialog.setOnShowListener { onShow(dialog) }
        }
        if (onDismiss != null) {
            dialog.setOnDismissListener { onDismiss() }
        }
        if (onCancel != null) {
            dialog.setOnCancelListener { onCancel() }
        }

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        val activity = context as? android.app.Activity
        if (activity != null && (activity.isFinishing || activity.isDestroyed)) {
            return dialog
        }
        dialog.show()

        dialog.window?.let { window ->
            val width = (context.resources.displayMetrics.widthPixels * 0.92f).toInt()
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            window.decorView.setBackgroundColor(Color.TRANSPARENT)
        }
        return dialog
    }

    fun show(
        context: Context,
        title: String,
        subtitle: String? = null,
        options: List<Option>,
        cancelText: String = context.getString(R.string.sos_cancel),
        extraButton: ActionButton? = null,
        dismissOnOptionClick: Boolean = true,
        onDismiss: (() -> Unit)? = null
    ): AlertDialog {
        val palette = SeniorPrefs.getPalette(context)
        val root = createShell(context, palette, title, subtitle)

        val optionsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addView(optionsContainer)
        }

        if (options.size > 4) {
            val maxScrollHeight = (context.resources.displayMetrics.heightPixels * 0.48f).toInt()
            scrollView.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                maxScrollHeight
            )
        }
        root.addView(scrollView)

        lateinit var dialog: AlertDialog
        val cardViews = mutableListOf<Pair<LinearLayout, TextView>>()

        fun updateSelectionVisuals(selectedIndex: Int) {
            cardViews.forEachIndexed { i, (card, badge) ->
                val isSel = i == selectedIndex
                card.background = roundedBoxDrawable(
                    context = context,
                    fillColor = palette.backgroundColor,
                    strokeColor = if (isSel) palette.accentButtonBg else palette.borderColor,
                    cornerDp = 18,
                    strokeDp = if (isSel) 3 else 2
                )
                badge.text = if (isSel) "✓" else "›"
                badge.setTextColor(if (isSel) palette.accentButtonBg else palette.secondaryTextColor)
            }
        }

        var currentSelectedIdx = options.indexOfFirst { it.selected }

        options.forEachIndexed { index, option ->
            val isSel = option.selected
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(context, 68)
                setPadding(dp(context, 16), dp(context, 14), dp(context, 16), dp(context, 14))
                isClickable = true
                isFocusable = true
                background = roundedBoxDrawable(
                    context = context,
                    fillColor = palette.backgroundColor,
                    strokeColor = if (isSel) palette.accentButtonBg else palette.borderColor,
                    cornerDp = 18,
                    strokeDp = if (isSel) 3 else 2
                )
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = if (index == options.lastIndex) 0 else dp(context, 10)
                }
            }

            if (option.iconDrawable != null || option.iconRes != null) {
                val iconBox = LinearLayout(context).apply {
                    gravity = Gravity.CENTER
                    background = roundedBoxDrawable(
                        context = context,
                        fillColor = palette.surfaceColor,
                        strokeColor = palette.borderColor,
                        cornerDp = 12,
                        strokeDp = 1
                    )
                    layoutParams = LinearLayout.LayoutParams(dp(context, 48), dp(context, 48)).apply {
                        marginEnd = dp(context, 14)
                    }
                }
                val iconView = ImageView(context).apply {
                    if (option.iconDrawable != null) {
                        setImageDrawable(option.iconDrawable)
                        imageTintList = null
                    } else if (option.iconRes != null) {
                        setImageDrawable(ContextCompat.getDrawable(context, option.iconRes))
                        imageTintList = ColorStateList.valueOf(palette.accentButtonBg)
                    }
                    contentDescription = null
                    layoutParams = LinearLayout.LayoutParams(dp(context, 28), dp(context, 28))
                }
                iconBox.addView(iconView)
                card.addView(iconBox)
            }

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val optTitle = TextView(context).apply {
                text = option.title
                setTextColor(palette.primaryTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                setTypeface(typeface, Typeface.BOLD)
            }
            textCol.addView(optTitle)

            if (!option.subtitle.isNullOrBlank()) {
                val optSub = TextView(context).apply {
                    text = option.subtitle
                    setTextColor(palette.secondaryTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    setPadding(0, dp(context, 2), 0, 0)
                }
                textCol.addView(optSub)
            }
            card.addView(textCol)

            val indicator = TextView(context).apply {
                text = if (isSel) "✓" else "›"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(if (isSel) palette.accentButtonBg else palette.secondaryTextColor)
                setPadding(dp(context, 10), 0, 0, 0)
            }
            card.addView(indicator)
            cardViews.add(card to indicator)

            card.setOnClickListener { view ->
                if (SeniorPrefs.isHapticFeedbackEnabled(context)) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
                if (dismissOnOptionClick) {
                    dialog.dismiss()
                } else {
                    currentSelectedIdx = index
                    updateSelectionVisuals(currentSelectedIdx)
                }
                option.onClick()
            }

            optionsContainer.addView(card)
        }

        if (extraButton != null) {
            root.addView(createActionButton(context, palette, extraButton, topMarginDp = 16) { dialog })
        }

        root.addView(
            createActionButton(
                context = context,
                palette = palette,
                action = ActionButton(label = cancelText),
                topMarginDp = if (extraButton != null) 10 else 16
            ) { dialog }
        )

        dialog = showRoundedDialog(context, root, cancelable = true, onDismiss = onDismiss)
        return dialog
    }

    fun showConfirm(
        context: Context,
        title: String,
        message: String,
        positiveLabel: String,
        onPositive: () -> Unit,
        negativeLabel: String = context.getString(R.string.sos_cancel),
        onNegative: (() -> Unit)? = null,
        neutralLabel: String? = null,
        onNeutral: (() -> Unit)? = null,
        isDestructive: Boolean = false,
        cancelable: Boolean = true
    ): AlertDialog {
        val palette = SeniorPrefs.getPalette(context)
        val root = createShell(context, palette, title, subtitle = null)

        val messageView = TextView(context).apply {
            text = message
            setTextColor(palette.secondaryTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setLineSpacing(dp(context, 4).toFloat(), 1.0f)
            setPadding(dp(context, 4), 0, dp(context, 4), dp(context, 8))
        }
        root.addView(messageView)

        lateinit var dialog: AlertDialog

        root.addView(
            createActionButton(
                context = context,
                palette = palette,
                action = ActionButton(
                    label = positiveLabel,
                    isPrimary = !isDestructive,
                    isDestructive = isDestructive,
                    onClick = onPositive
                ),
                topMarginDp = 14
            ) { dialog }
        )

        if (!neutralLabel.isNullOrBlank() && onNeutral != null) {
            root.addView(
                createActionButton(
                    context = context,
                    palette = palette,
                    action = ActionButton(label = neutralLabel, onClick = onNeutral),
                    topMarginDp = 10
                ) { dialog }
            )
        }

        root.addView(
            createActionButton(
                context = context,
                palette = palette,
                action = ActionButton(label = negativeLabel, onClick = { onNegative?.invoke() }),
                topMarginDp = 10
            ) { dialog }
        )

        dialog = showRoundedDialog(
            context = context,
            root = root,
            cancelable = cancelable,
            onCancel = onNegative
        )
        return dialog
    }

    fun showMultiChoice(
        context: Context,
        title: String,
        subtitle: String? = null,
        items: List<Pair<String, Boolean>>,
        positiveLabel: String,
        negativeLabel: String = context.getString(R.string.sos_cancel),
        onSave: (BooleanArray) -> Unit,
        onCancel: (() -> Unit)? = null
    ): AlertDialog {
        val palette = SeniorPrefs.getPalette(context)
        val root = createShell(context, palette, title, subtitle)
        val checked = BooleanArray(items.size) { items[it].second }

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }

        val scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            addView(listContainer)
        }
        if (items.size > 4) {
            val maxScrollHeight = (context.resources.displayMetrics.heightPixels * 0.45f).toInt()
            scrollView.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                maxScrollHeight
            )
        }
        root.addView(scrollView)

        items.forEachIndexed { index, (label, _) ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(context, 64)
                setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = if (index == items.lastIndex) 0 else dp(context, 10)
                }
            }

            val badge = TextView(context).apply {
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(dp(context, 36), dp(context, 36)).apply {
                    marginEnd = dp(context, 14)
                }
            }

            val labelView = TextView(context).apply {
                text = label
                setTextColor(palette.primaryTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            fun refreshRow() {
                val isOn = checked[index]
                card.background = roundedBoxDrawable(
                    context = context,
                    fillColor = palette.backgroundColor,
                    strokeColor = if (isOn) palette.accentButtonBg else palette.borderColor,
                    cornerDp = 18,
                    strokeDp = if (isOn) 3 else 2
                )
                badge.text = if (isOn) "✓" else ""
                badge.setTextColor(palette.accentButtonText)
                badge.background = roundedBoxDrawable(
                    context = context,
                    fillColor = if (isOn) palette.accentButtonBg else palette.surfaceColor,
                    strokeColor = if (isOn) palette.accentButtonBg else palette.borderColor,
                    cornerDp = 10,
                    strokeDp = 2
                )
            }

            refreshRow()
            card.addView(badge)
            card.addView(labelView)
            card.setOnClickListener { view ->
                if (SeniorPrefs.isHapticFeedbackEnabled(context)) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
                checked[index] = !checked[index]
                refreshRow()
            }
            listContainer.addView(card)
        }

        lateinit var dialog: AlertDialog

        root.addView(
            createActionButton(
                context = context,
                palette = palette,
                action = ActionButton(
                    label = positiveLabel,
                    isPrimary = true,
                    onClick = { onSave(checked) }
                ),
                topMarginDp = 16
            ) { dialog }
        )

        root.addView(
            createActionButton(
                context = context,
                palette = palette,
                action = ActionButton(
                    label = negativeLabel,
                    onClick = { onCancel?.invoke() }
                ),
                topMarginDp = 10
            ) { dialog }
        )

        dialog = showRoundedDialog(context, root, cancelable = true, onCancel = onCancel)
        return dialog
    }

    fun showCustom(
        context: Context,
        title: String,
        subtitle: String? = null,
        contentView: View,
        actions: List<ActionButton>,
        cancelable: Boolean = true,
        onShow: ((AlertDialog) -> Unit)? = null,
        onDismiss: (() -> Unit)? = null,
        onCancel: (() -> Unit)? = null
    ): AlertDialog {
        val palette = SeniorPrefs.getPalette(context)
        val root = createShell(context, palette, title, subtitle)
        root.addView(contentView)

        lateinit var dialog: AlertDialog

        actions.forEachIndexed { idx, action ->
            root.addView(
                createActionButton(
                    context = context,
                    palette = palette,
                    action = action,
                    topMarginDp = if (idx == 0) 16 else 10
                ) { dialog }
            )
        }

        dialog = showRoundedDialog(
            context = context,
            root = root,
            cancelable = cancelable,
            onShow = onShow,
            onDismiss = onDismiss,
            onCancel = onCancel
        )
        return dialog
    }

    /**
     * Exibe um popup de carregamento imediato enquanto listas pesadas são montadas em segundo plano.
     */
    fun showLoading(
        context: Context,
        title: String,
        message: String,
        onCancel: (() -> Unit)? = null
    ): AlertDialog {
        val palette = SeniorPrefs.getPalette(context)
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 4), dp(context, 8), dp(context, 4), dp(context, 8))
        }
        val spinner = ProgressBar(context).apply {
            isIndeterminate = true
            indeterminateTintList = ColorStateList.valueOf(palette.accentButtonBg)
            layoutParams = LinearLayout.LayoutParams(dp(context, 44), dp(context, 44)).apply {
                marginEnd = dp(context, 16)
            }
        }
        val msgView = TextView(context).apply {
            text = message
            setTextColor(palette.secondaryTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        row.addView(spinner)
        row.addView(msgView)

        return showCustom(
            context = context,
            title = title,
            contentView = row,
            actions = listOf(
                ActionButton(
                    label = context.getString(R.string.sos_cancel),
                    onClick = { onCancel?.invoke() }
                )
            ),
            cancelable = true,
            onCancel = onCancel
        )
    }

    /**
     * Exibe uma lista grande com busca instantânea usando RecyclerView (sem travar a UI
     * mesmo com centenas de aplicativos instalados).
     */
    fun showSearchableOptions(
        context: Context,
        title: String,
        subtitle: String? = null,
        searchHint: String,
        options: List<Option>,
        cancelText: String = context.getString(R.string.sos_cancel)
    ): AlertDialog {
        val palette = SeniorPrefs.getPalette(context)
        val root = createShell(context, palette, title, subtitle)

        val searchInput = EditText(context).apply {
            hint = searchHint
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            styleEditText(this, palette)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(context, 12)
            }
        }
        root.addView(searchInput)

        val maxListHeight = (context.resources.displayMetrics.heightPixels * 0.45f).toInt()
        val recyclerView = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                maxListHeight
            )
        }
        root.addView(recyclerView)

        lateinit var dialog: AlertDialog

        var filtered: List<Option> = options
        val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun getItemCount(): Int = filtered.size

            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(context, 64)
                    setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
                    isClickable = true
                    isFocusable = true
                    background = roundedBoxDrawable(
                        context = context,
                        fillColor = palette.backgroundColor,
                        strokeColor = palette.borderColor,
                        cornerDp = 18,
                        strokeDp = 2
                    )
                    layoutParams = RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = dp(context, 10)
                    }
                }

                val iconBox = LinearLayout(context).apply {
                    tag = "icon_box"
                    gravity = Gravity.CENTER
                    background = roundedBoxDrawable(
                        context = context,
                        fillColor = palette.surfaceColor,
                        strokeColor = palette.borderColor,
                        cornerDp = 14,
                        strokeDp = 1
                    )
                    layoutParams = LinearLayout.LayoutParams(dp(context, 44), dp(context, 44)).apply {
                        marginEnd = dp(context, 14)
                    }
                }
                val iconView = ImageView(context).apply {
                    tag = "icon_view"
                    imageTintList = ColorStateList.valueOf(palette.accentButtonBg)
                    contentDescription = null
                    layoutParams = LinearLayout.LayoutParams(dp(context, 24), dp(context, 24))
                }
                iconBox.addView(iconView)
                card.addView(iconBox)

                val textCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                val titleView = TextView(context).apply {
                    tag = "title_view"
                    setTextColor(palette.primaryTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                    setTypeface(typeface, Typeface.BOLD)
                }
                val subtitleView = TextView(context).apply {
                    tag = "subtitle_view"
                    setTextColor(palette.secondaryTextColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                    visibility = View.GONE
                }
                textCol.addView(titleView)
                textCol.addView(subtitleView)
                card.addView(textCol)

                val chevron = TextView(context).apply {
                    text = "›"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(palette.secondaryTextColor)
                    setPadding(dp(context, 10), 0, 0, 0)
                }
                card.addView(chevron)

                return object : RecyclerView.ViewHolder(card) {}
            }

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val opt = filtered[position]
                val card = holder.itemView as LinearLayout
                val iconBox = card.findViewWithTag<LinearLayout>("icon_box")
                val iconView = card.findViewWithTag<ImageView>("icon_view")
                val titleView = card.findViewWithTag<TextView>("title_view")
                val subtitleView = card.findViewWithTag<TextView>("subtitle_view")

                titleView.text = opt.title
                if (!opt.subtitle.isNullOrBlank()) {
                    subtitleView.text = opt.subtitle
                    subtitleView.visibility = View.VISIBLE
                } else {
                    subtitleView.visibility = View.GONE
                }
                if (opt.iconDrawable != null) {
                    iconBox.visibility = View.VISIBLE
                    iconView.imageTintList = null
                    iconView.setImageDrawable(opt.iconDrawable)
                } else if (opt.iconRes != null) {
                    iconBox.visibility = View.VISIBLE
                    iconView.imageTintList = ColorStateList.valueOf(palette.accentButtonBg)
                    iconView.setImageDrawable(ContextCompat.getDrawable(context, opt.iconRes))
                } else {
                    iconBox.visibility = View.GONE
                }
                card.setOnClickListener { view ->
                    if (SeniorPrefs.isHapticFeedbackEnabled(context)) {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    }
                    dialog.dismiss()
                    opt.onClick()
                }
            }
        }
        recyclerView.adapter = adapter

        fun normalize(text: String): String =
            Normalizer.normalize(text.lowercase(Locale.getDefault()), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = normalize(s?.toString()?.trim().orEmpty())
                filtered = if (q.isEmpty()) {
                    options
                } else {
                    options.filter {
                        normalize(it.title).contains(q) ||
                            normalize(it.subtitle.orEmpty()).contains(q)
                    }
                }
                adapter.notifyDataSetChanged()
            }
        })

        root.addView(
            createActionButton(
                context = context,
                palette = palette,
                action = ActionButton(label = cancelText),
                topMarginDp = 14
            ) { dialog }
        )

        dialog = showRoundedDialog(context, root, cancelable = true)
        return dialog
    }
}
