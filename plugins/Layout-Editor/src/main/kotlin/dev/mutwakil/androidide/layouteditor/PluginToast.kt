@file:JvmName("PluginToast")

package dev.mutwakil.androidide.layouteditor

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

@JvmOverloads
fun showPluginToast(
    context: Context,
    message: CharSequence,
    duration: Int = Toast.LENGTH_SHORT,
) {
    if (Looper.myLooper() === Looper.getMainLooper()) {
        Toast.makeText(context, message, duration).show()
        return
    }
    Handler(Looper.getMainLooper()).post {
        Toast.makeText(context, message, duration).show()
    }
}
