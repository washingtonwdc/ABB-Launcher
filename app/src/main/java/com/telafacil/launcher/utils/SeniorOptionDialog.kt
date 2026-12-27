package com.telafacil.launcher.utils

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import com.telafacil.launcher.R

/**
 * Popup padronizado no estilo Papel Quente (tokens SeniorThemePalette / abb_*),
 * com cantos arredondados, alvos de toque grandes (>= 64dp) e botão Cancelar
 * padronizado para uso por idosos e familiares.
 */
object SeniorOptionDialog {

    data class Option(
        val title: String,
        val subtitle: String? = null,
        @DrawableRes val iconRes: Int? = null,
        val onClick: () -> Unit
    )

    fun show(
        context: Context,
        title: String,
        subtitle: String? = null,
        options: List<Option>,
        cancelText: String = context.getString(R.string.sos_cancel)
    ) {
        val palette = SeniorPrefs.getPalette(context)
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(22), dp(20), dp(20))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24).toFloat()
                setColor(palette.surfaceColor)
                setStroke(dp(2), palette.borderColor)
            }
        }

        val titleView = TextView(context).apply {
            text = title
            setTextColor(palette.primaryTextColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(4), 0, dp(4), if (subtitle.isNullOrBlank()) dp(16) else dp(6))
        }
        root.addView(titleView)

        if (!subtitle.isNullOrBlank()) {
            val subtitleView = TextView(context).apply {
                text = subtitle
                setTextColor(palette.secondaryTextColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(dp(4), 0, dp(4), dp(16))
            }
            root.addView(subtitleView)
        }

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

        // Limita a altura da lista em listas longas (apps/contatos) para manter o botão Cancelar sempre visível
        val maxScrollHeight = (context.resources.displayMetrics.heightPixels * 0.48f).toInt()
        if (options.size > 4) {
            scrollView.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                maxScrollHeight
            )
        }
        root.addView(scrollView)

        lateinit var dialog: AlertDialog

        options.forEachIndexed { index, option ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = dp(68)
                setPadding(dp(16), dp(14), dp(14), dp(14))
                isClickable = true
                isFocusable = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(18).toFloat()
                    setColor(palette.backgroundColor)
                    setStroke(dp(2), palette.borderColor)
                }
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = if (index == options.lastIndex) 0 else dp(12)
                }
            }

            if (option.iconRes != null) {
                val iconBox = LinearLayout(context).apply {
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(14).toFloat()
                        setColor(palette.surfaceColor)
                        setStroke(dp(1), palette.borderColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                        marginEnd = dp(14)
                    }
                }
                val iconView = ImageView(context).apply {
                    setImageDrawable(ContextCompat.getDrawable(context, option.iconRes))
                    setColorFilter(palette.accentButtonBg)
                    layoutParams = LinearLayout.LayoutParams(dp(26), dp(26))
                }
                iconBox.addView(iconView)
                card.addView(iconBox)
            }

            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                )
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
                    setPadding(0, dp(2), 0, 0)
                }
                textCol.addView(optSub)
            }
            card.addView(textCol)

            val chevron = ImageView(context).apply {
                setImageDrawable(ContextCompat.getDrawable(context, R.drawable.ic_chevron_right))
                setColorFilter(palette.secondaryTextColor)
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(24)).apply {
                    marginStart = dp(8)
                }
            }
            card.addView(chevron)

            card.setOnClickListener { view ->
                if (SeniorPrefs.isHapticFeedbackEnabled(context)) {
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                }
                dialog.dismiss()
                option.onClick()
            }

            optionsContainer.addView(card)
        }

        val cancelBtn = Button(context).apply {
            text = cancelText
            isAllCaps = false
            minimumHeight = dp(64)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(palette.primaryTextColor)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(palette.surfaceColor)
                setStroke(dp(2), palette.borderColor)
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(64)
            ).apply {
                topMargin = dp(16)
            }
        }
        root.addView(cancelBtn)

        dialog = AlertDialog.Builder(context)
            .setView(root)
            .setCancelable(true)
            .create()

        cancelBtn.setOnClickListener { view ->
            if (SeniorPrefs.isHapticFeedbackEnabled(context)) {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            }
            dialog.dismiss()
        }

        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()

        // Margem lateral confortável para o card arredondado
        dialog.window?.let { window ->
            val width = (context.resources.displayMetrics.widthPixels * 0.90f).toInt()
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT)
            window.decorView.setBackgroundColor(Color.TRANSPARENT)
        }
    }
}
