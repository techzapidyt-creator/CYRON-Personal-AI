package com.cyron.NotificationEngine

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CyronNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val isOngoing: Boolean,
)

/**
 * In-memory feed of notifications the owner explicitly authorized CYRON to
 * read. Nothing is persisted to disk or uploaded; clearing or killing the
 * process empties it.
 */
object NotificationFeed {

    private const val MAX_ITEMS = 80

    private val _items = MutableStateFlow<List<CyronNotification>>(emptyList())
    val items: StateFlow<List<CyronNotification>> = _items.asStateFlow()

    fun add(item: CyronNotification) {
        _items.value = (listOf(item) + _items.value.filterNot { it.key == item.key })
            .take(MAX_ITEMS)
    }

    fun remove(key: String) {
        _items.value = _items.value.filterNot { it.key == key }
    }

    fun clear() {
        _items.value = emptyList()
    }

    fun countFor(packageName: String): Int =
        _items.value.count { it.packageName == packageName }

    /** True when the owner enabled CYRON under Settings → Notification access. */
    fun isAuthorized(context: Context): Boolean {
        val packageName = context.packageName
        val enabled = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            )
        }.getOrNull().orEmpty()
        return enabled.split(':').any { it.contains(packageName) }
    }
}
