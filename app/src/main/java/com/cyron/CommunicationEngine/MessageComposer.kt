package com.cyron.CommunicationEngine

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine

enum class MessageChannel(val label: String) {
    SMS("SMS"),
    WHATSAPP("WhatsApp"),
}

data class MessageDraft(
    val recipientName: String,
    val recipientNumber: String,
    val body: String,
    val channel: MessageChannel,
)

/**
 * Drafts and dispatches messages. Every send path is gated on the
 * `biometricConfirmed` flag that only the UI can set after a successful
 * BiometricPrompt; the engine refuses otherwise and logs the refusal.
 */
class MessageComposer(
    context: Context,
    private val loggingEngine: LoggingEngine,
) {

    private val appContext = context.applicationContext

    fun canSendSms(): Boolean = ContextCompat.checkSelfPermission(
        appContext,
        Manifest.permission.SEND_SMS,
    ) == PackageManager.PERMISSION_GRANTED

    fun isWhatsAppInstalled(): Boolean = runCatching {
        appContext.packageManager.getPackageInfo("com.whatsapp", 0)
        true
    }.getOrDefault(false)

    fun send(draft: MessageDraft, biometricConfirmed: Boolean): Boolean {
        if (!biometricConfirmed) {
            loggingEngine.log(
                LogCategory.SECURITY,
                "Message send refused: biometric confirmation missing",
            )
            return false
        }
        if (draft.recipientNumber.isBlank() || draft.body.isBlank()) return false

        return when (draft.channel) {
            MessageChannel.SMS -> sendSms(draft)
            MessageChannel.WHATSAPP -> openWhatsAppComposer(draft)
        }
    }

    private fun sendSms(draft: MessageDraft): Boolean {
        if (!canSendSms()) return false
        val manager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        } ?: return false

        val digits = draft.recipientNumber.filter { it.isDigit() || it == '+' }
        if (digits.isEmpty()) return false
        return runCatching {
            manager.sendTextMessage(digits, null, draft.body, null, null)
            loggingEngine.log(
                LogCategory.VOICE,
                "Owner-confirmed SMS sent to ${draft.recipientName.ifBlank { digits }}",
            )
            true
        }.getOrDefault(false)
    }

    private fun openWhatsAppComposer(draft: MessageDraft): Boolean {
        val digits = draft.recipientNumber.filter { it.isDigit() || it == '+' }.removePrefix("+")
        if (digits.isEmpty()) return false
        val uri = Uri.parse("https://wa.me/$digits?text=${Uri.encode(draft.body)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (isWhatsAppInstalled()) {
            intent.setPackage("com.whatsapp")
        }
        return runCatching {
            appContext.startActivity(intent)
            loggingEngine.log(
                LogCategory.VOICE,
                "Owner-confirmed WhatsApp draft opened for ${draft.recipientName.ifBlank { digits }}",
            )
            true
        }.getOrDefault(false)
    }
}
