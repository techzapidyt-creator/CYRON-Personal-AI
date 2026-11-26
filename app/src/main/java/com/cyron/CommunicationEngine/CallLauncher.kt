package com.cyron.CommunicationEngine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat

/**
 * Places calls through the system dialer. CALL_PHONE lets CYRON start the call
 * directly; without it the owner still gets a pre-filled dialer instead of an
 * error.
 */
class CallLauncher(context: Context) {

    private val appContext = context.applicationContext

    fun canCallDirectly(): Boolean = ContextCompat.checkSelfPermission(
        appContext,
        Manifest.permission.CALL_PHONE,
    ) == PackageManager.PERMISSION_GRANTED

    fun call(number: String): Boolean {
        val digits = normalize(number)
        if (digits.isEmpty()) return false
        val uri = Uri.parse("tel:$digits")

        if (canCallDirectly()) {
            val placed = runCatching {
                appContext.startActivity(
                    Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            }.getOrDefault(false)
            if (placed) return true
        }
        return dial(digits)
    }

    fun dial(number: String): Boolean {
        val digits = normalize(number)
        if (digits.isEmpty()) return false
        return runCatching {
            appContext.startActivity(
                Intent(Intent.ACTION_DIAL, Uri.parse("tel:$digits"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        }.getOrDefault(false)
    }

    private fun normalize(number: String): String =
        number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
}
