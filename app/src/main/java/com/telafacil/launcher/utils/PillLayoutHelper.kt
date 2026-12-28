package com.telafacil.launcher.utils

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatButton
import com.telafacil.launcher.R

/**
 * Helper modular para padronizar altura, alinhamento e comportamento
 * de todas as pílulas e linhas de botões horizontais em qualquer módulo do Tela Fácil.
 */
object PillLayoutHelper {

    const val STANDARD_PILL_HEIGHT_DP = 64

    fun dp(context: Context, value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    /**
     * Garante que uma linha horizontal de pílulas não desalinhe botões por baseline de texto.
     */
    fun configurePillRow(row: LinearLayout) {
        row.isBaselineAligned = false
        row.gravity = Gravity.CENTER_VERTICAL
    }

    /**
     * Cria um botão em pílula padronizado com altura fixa e alinhamento central.
     */
    fun createStandardPillButton(
        context: Context,
        label: String,
        backgroundColor: Int,
        textColor: Int,
        heightDp: Int = STANDARD_PILL_HEIGHT_DP,
        textSp: Float = 15f,
        maxLines: Int = 2,
        minWidthDp: Int = 0,
        paddingHorizontalDp: Int = 12,
        marginEndDp: Int = 8,
        weight: Float? = null
    ): AppCompatButton {
        val heightPx = dp(context, heightDp)
        val padH = dp(context, paddingHorizontalDp)
        val marginEnd = dp(context, marginEndDp)
        val minW = if (minWidthDp > 0) dp(context, minWidthDp) else 0

        return AppCompatButton(context).apply {
            text = label
            isAllCaps = false
            stateListAnimator = null
            setBackgroundResource(R.drawable.bg_btn_standard)
            backgroundTintList = ColorStateList.valueOf(backgroundColor)
            setTextColor(textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            this.maxLines = maxLines
            ellipsize = TextUtils.TruncateAt.END
            includeFontPadding = false
            minHeight = heightPx
            if (minW > 0) {
                minWidth = minW
            }
            setPadding(padH, 0, padH, 0)
            layoutParams = LinearLayout.LayoutParams(
                if (weight != null) 0 else LinearLayout.LayoutParams.WRAP_CONTENT,
                heightPx
            ).apply {
                if (weight != null) {
                    this.weight = weight
                }
                this.marginEnd = marginEnd
            }
        }
    }
}
