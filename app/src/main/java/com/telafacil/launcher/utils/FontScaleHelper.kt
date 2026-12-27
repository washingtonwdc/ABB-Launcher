package com.telafacil.launcher.utils

import android.app.Activity
import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import com.telafacil.launcher.R

/**
 * Helper modular para aplicar o tamanho de fonte configurado pelo usuário
 * em qualquer tela sem borrar o texto (usa COMPLEX_UNIT_PX direto na rasterização de fonte).
 */
object FontScaleHelper {

    fun relativeScale(context: Context): Float {
        return when (SeniorPrefs.getFontTier(context)) {
            FontTier.NORMAL -> 0.86f
            FontTier.LARGE -> 1.00f
            FontTier.EXTRA_LARGE -> 1.18f
        }
    }

    fun applyToActivity(activity: Activity) {
        val root = activity.findViewById<View>(android.R.id.content) ?: return
        applyToViewTree(root, relativeScale(activity))
    }

    fun applyToViewTree(view: View, scale: Float) {
        if (view is TextView) {
            if (TextViewCompat.getAutoSizeTextType(view) != TextViewCompat.AUTO_SIZE_TEXT_TYPE_UNIFORM) {
                val basePx = (view.getTag(R.id.tag_base_text_size_px) as? Float) ?: run {
                    val current = view.textSize
                    view.setTag(R.id.tag_base_text_size_px, current)
                    current
                }
                view.setTextSize(TypedValue.COMPLEX_UNIT_PX, basePx * scale)
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                applyToViewTree(view.getChildAt(i), scale)
            }
        }
    }
}
