package com.lt.videodownloader.domain.share

import android.content.Intent

data class ReceivedSharePayload(
    val rawText: String,
    val sourceAction: String,
    val receivedAtMillis: Long = System.currentTimeMillis(),
)

class SharedLinkReceiver {
    private var lastProcessedSignature: String? = null
    private var lastProcessedAtMillis: Long = 0L

    fun extractFromIntent(intent: Intent?, forceAllowDuplicate: Boolean = false): ReceivedSharePayload? {
        if (intent == null) return null
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return null
        if (intent.getBooleanExtra(EXTRA_CONSUMED, false)) return null

        val action = intent.action ?: return null
        val rawText = when (action) {
            Intent.ACTION_SEND -> {
                intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                    ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                intent.getStringArrayListExtra(Intent.EXTRA_TEXT)
                    ?.firstOrNull { !it.isNullOrBlank() }
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
            }
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }?.trim()

        if (rawText.isNullOrBlank()) return null

        val now = System.currentTimeMillis()
        val signature = "$action::$rawText"
        if (!forceAllowDuplicate &&
            signature == lastProcessedSignature &&
            (now - lastProcessedAtMillis) < DUPLICATE_WINDOW_MS
        ) {
            return null
        }

        lastProcessedSignature = signature
        lastProcessedAtMillis = now
        intent.putExtra(EXTRA_CONSUMED, true)
        return ReceivedSharePayload(
            rawText = rawText,
            sourceAction = action,
            receivedAtMillis = now,
        )
    }

    fun resetDeduplication() {
        lastProcessedSignature = null
        lastProcessedAtMillis = 0L
    }

    companion object {
        private const val EXTRA_CONSUMED = "com.lt.videodownloader.EXTRA_SHARE_CONSUMED"
        private const val DUPLICATE_WINDOW_MS = 1500L
    }
}
