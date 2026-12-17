package com.cafeorder.app.model

/** UI model only. The database schema and push payload are not defined here. */
data class InboxNotification(
    val id: String,
    val title: String,
    val message: String,
    val timeLabel: String,
    val isRead: Boolean,
)

/** No fabricated notifications or successful empty response before integration. */
sealed interface NotificationInbox {
    data object NotConnected : NotificationInbox
    data object Loading : NotificationInbox
    data object Error : NotificationInbox
    data class Ready(val ownerId: String, val items: List<InboxNotification>) : NotificationInbox

    val unreadCount: Int
        get() = (this as? Ready)?.items?.count { !it.isRead } ?: 0

    fun forAccount(userId: String?): NotificationInbox = when {
        userId == null -> NotConnected
        this is Ready && ownerId != userId -> NotConnected
        else -> this
    }
}
