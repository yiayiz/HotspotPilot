package com.fang.hotspotpilot.ui

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Enables edge-to-edge drawing on all Android versions and pads the toolbar and
 * bottom bar so content never overlaps the system status/navigation bars.
 */
fun AppCompatActivity.applyEdgeToEdgeWithInsets(root: View, toolbar: View?, bottomBar: View?) {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    )
    val baseToolbarHeight = toolbar?.layoutParams?.height ?: 0
    val baseBottomPadding = bottomBar?.paddingBottom ?: 0
    ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
        if (toolbar != null) {
            val lp = toolbar.layoutParams
            val target = baseToolbarHeight + bars.top
            if (lp.height != target) {
                lp.height = target
                toolbar.layoutParams = lp
            }
            toolbar.setPadding(bars.left, bars.top, bars.right, 0)
        }
        if (bottomBar != null) {
            bottomBar.setPadding(bars.left, bottomBar.paddingTop, bars.right, baseBottomPadding + bars.bottom)
        }
        insets
    }
    ViewCompat.requestApplyInsets(root)
}

fun Fragment.dp(value: Int): Int = requireContext().dp(value)

fun Fragment.color(id: Int): Int = requireContext().color(id)

fun Fragment.toast(message: String) = requireContext().toast(message)

fun Fragment.runOnUiThread(action: () -> Unit) {
    activity?.runOnUiThread(action)
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

fun View.setVisible(visible: Boolean) {
    visibility = if (visible) View.VISIBLE else View.GONE
}

fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

fun Context.color(id: Int): Int = ContextCompat.getColor(this, id)

fun Context.pillBackground(color: Int, radiusDp: Int = 8): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = dp(radiusDp).toFloat()
    setColor(color)
}

fun Context.outlinedBackground(fill: Int, stroke: Int, radiusDp: Int = 10): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = dp(radiusDp).toFloat()
    setColor(fill)
    setStroke(dp(1), stroke)
}

fun formatTime(ts: Long): String {
    if (ts <= 0L) return "—"
    return SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()).format(Date(ts))
}
