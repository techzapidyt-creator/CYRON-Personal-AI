package com.cyron.UserInterface.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cyron.CommunicationEngine.ContactEntry
import com.cyron.CommunicationEngine.MessageChannel
import com.cyron.CommunicationEngine.MessageDraft
import com.cyron.CyronCore.CyronContainer
import com.cyron.NotificationEngine.CyronNotification
import com.cyron.NotificationEngine.NotificationFeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CommunicationUiState(
    val contactsPermission: Boolean = false,
    val smsPermission: Boolean = false,
    val notificationsAuthorized: Boolean = false,
    val query: String = "",
    val contacts: List<ContactEntry> = emptyList(),
    val selectedContact: ContactEntry? = null,
    val draftBody: String = "",
    val channel: MessageChannel = MessageChannel.SMS,
    val sending: Boolean = false,
    val notifications: List<CyronNotification> = emptyList(),
    val message: String = "",
    val error: String? = null,
)

class CommunicationCenterViewModel(private val container: CyronContainer) : ViewModel() {

    private val _state = MutableStateFlow(CommunicationUiState())
    val state: StateFlow<CommunicationUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            NotificationFeed.items.collect { items ->
                _state.update { it.copy(notifications = items) }
            }
        }
        refresh()
    }

    fun refresh() {
        _state.update {
            it.copy(
                contactsPermission = container.contactRepository.hasPermission(),
                smsPermission = container.messageComposer.canSendSms(),
                notificationsAuthorized = NotificationFeed.isAuthorized(container.appContext()),
            )
        }
        search()
    }

    fun setQuery(query: String) {
        _state.update { it.copy(query = query) }
        search()
    }

    fun search() {
        viewModelScope.launch {
            val query = _state.value.query
            val contacts = if (container.contactRepository.hasPermission()) {
                withContext(Dispatchers.IO) { container.contactRepository.search(query, limit = 50) }
            } else {
                emptyList()
            }
            _state.update { it.copy(contacts = contacts) }
        }
    }

    fun selectContact(contact: ContactEntry) {
        _state.update {
            it.copy(selectedContact = contact, draftBody = it.draftBody, error = null)
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selectedContact = null, draftBody = "") }
    }

    fun setDraftBody(body: String) {
        _state.update { it.copy(draftBody = body) }
    }

    fun setChannel(channel: MessageChannel) {
        _state.update { it.copy(channel = channel) }
    }

    fun callSelected() {
        val contact = _state.value.selectedContact ?: return
        val placed = container.callLauncher.call(contact.number)
        _state.update {
            it.copy(
                message = if (placed) "Calling ${contact.name}" else "",
                error = if (placed) null else "The call could not be started",
            )
        }
    }

    fun dialSelected() {
        val contact = _state.value.selectedContact ?: return
        val opened = container.callLauncher.dial(contact.number)
        _state.update {
            it.copy(error = if (opened) null else "No dialer available")
        }
    }

    /** Only called after BiometricPrompt succeeds in the UI. */
    fun sendConfirmed(biometricConfirmed: Boolean) {
        val current = _state.value
        val contact = current.selectedContact
        if (contact == null) {
            _state.update { it.copy(error = "Pick a contact first") }
            return
        }
        if (current.draftBody.isBlank()) {
            _state.update { it.copy(error = "Write a message first") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(sending = true) }
            val draft = MessageDraft(
                recipientName = contact.name,
                recipientNumber = contact.number,
                body = current.draftBody,
                channel = current.channel,
            )
            val sent = withContext(Dispatchers.IO) {
                container.messageComposer.send(draft, biometricConfirmed)
            }
            _state.update {
                it.copy(
                    sending = false,
                    message = if (sent) {
                        if (current.channel == MessageChannel.SMS) "SMS sent" else "WhatsApp draft opened"
                    } else {
                        ""
                    },
                    error = when {
                        sent -> null
                        !biometricConfirmed -> "Biometric confirmation is required before sending"
                        current.channel == MessageChannel.SMS -> "SMS permission is required to send"
                        else -> "WhatsApp could not be opened"
                    },
                )
            }
        }
    }

    fun clearNotifications() {
        NotificationFeed.clear()
        container.loggingEngine.log(
            com.cyron.LoggingEngine.LogCategory.SYSTEM,
            "Notification feed cleared",
        )
    }

    fun refreshNotificationAccess() {
        _state.update {
            it.copy(notificationsAuthorized = NotificationFeed.isAuthorized(container.appContext()))
        }
    }
}
