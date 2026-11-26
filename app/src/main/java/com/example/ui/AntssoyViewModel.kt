package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AntssoyRepository
import com.example.model.Chat
import com.example.model.ChatMessage
import com.example.model.DirectoryEntry
import com.example.model.StatusUpdate
import com.example.model.UiState
import com.example.model.UserPrivate
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ChatFilter { ALL, UNREAD, GROUPS }

enum class MainTab { CHATS, STATUSES, PROFILE }

class AntssoyViewModel(
    private val repository: AntssoyRepository,
    val currentUserId: String
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(MainTab.CHATS)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _chatFilter = MutableStateFlow(ChatFilter.ALL)
    val chatFilter: StateFlow<ChatFilter> = _chatFilter.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isActionBusy = MutableStateFlow(false)
    val isActionBusy: StateFlow<Boolean> = _isActionBusy.asStateFlow()

    val currentUserProfile: StateFlow<UserPrivate?> = repository.observeCurrentUserProfile(currentUserId)
        .catch { error ->
            unwrapFirestoreOrRethrow(error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    val chatsState: StateFlow<UiState<List<Chat>>> = repository.observeChats(currentUserId)
        .toUiState("Impossible de charger vos discussions")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val directoryState: StateFlow<UiState<List<DirectoryEntry>>> = repository.observeDirectory(currentUserId)
        .toUiState("Impossible de charger l'annuaire")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val statusesState: StateFlow<UiState<List<StatusUpdate>>> = repository.observeStatuses(currentUserId)
        .toUiState("Impossible de charger les statuts")
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeChat: StateFlow<Chat?> = _activeChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) flowOf(null)
            else repository.observeChat(chatId, currentUserId)
                .catch { error ->
                    unwrapFirestoreOrRethrow(error)
                    emit(null)
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> = _activeChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(chatId, currentUserId)
                    .toUiState("Impossible de charger les messages")
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun syncSignedInUser(user: FirebaseUser) {
        viewModelScope.launch {
            repository.ensureUserProfile(user).onFailure { err ->
                _bannerMessage.value = err.localizedMessage ?: "Erreur lors de l'initialisation du profil"
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectChatFilter(filter: ChatFilter) {
        _chatFilter.value = filter
    }

    fun openChat(chat: Chat) {
        _activeChatId.value = chat.id
        viewModelScope.launch {
            repository.markChatAsRead(chat)
        }
    }

    fun openChatById(chatId: String) {
        _activeChatId.value = chatId
    }

    fun closeActiveChat() {
        _activeChatId.value = null
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun startSelfChat() {
        val myName = currentUserProfile.value?.displayName ?: "Moi"
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.openOrCreateSelfChat(myName)
                .onSuccess { chatId -> _activeChatId.value = chatId }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Impossible d'ouvrir le bloc-notes" }
            _isActionBusy.value = false
        }
    }

    fun startDirectChat(target: DirectoryEntry, onOpened: () -> Unit = {}) {
        val myName = currentUserProfile.value?.displayName ?: "Moi"
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.openOrCreateDirectChat(myName, target)
                .onSuccess { chatId ->
                    _activeChatId.value = chatId
                    onOpened()
                }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Impossible de créer la discussion" }
            _isActionBusy.value = false
        }
    }

    fun createGroupChat(title: String, members: List<DirectoryEntry>, onCreated: () -> Unit = {}) {
        val myName = currentUserProfile.value?.displayName ?: "Moi"
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.createGroupChat(myName, title, members)
                .onSuccess { chatId ->
                    _activeChatId.value = chatId
                    onCreated()
                }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Impossible de créer le groupe" }
            _isActionBusy.value = false
        }
    }

    fun sendMessage(
        chat: Chat,
        text: String,
        imageBase64: String? = null,
        replyTo: ChatMessage? = null,
        onSent: () -> Unit = {}
    ) {
        val senderName = currentUserProfile.value?.displayName ?: "Moi"
        viewModelScope.launch {
            repository.sendMessage(chat, senderName, text, imageBase64, replyTo)
                .onSuccess { onSent() }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Échec de l'envoi du message" }
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            repository.toggleReaction(chatId, message, emoji)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Impossible d'ajouter la réaction" }
        }
    }

    fun softDeleteMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            repository.softDeleteMessage(chatId, messageId)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Impossible de supprimer le message" }
        }
    }

    fun updateProfile(displayName: String, bio: String, photoBase64: String?, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.updateProfile(displayName, bio, photoBase64)
                .onSuccess {
                    _bannerMessage.value = "Profil mis à jour"
                    onSuccess()
                }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Échec de la mise à jour" }
            _isActionBusy.value = false
        }
    }

    fun publishStatus(text: String, colorHex: String, onPublished: () -> Unit) {
        val authorName = currentUserProfile.value?.displayName ?: "Moi"
        viewModelScope.launch {
            _isActionBusy.value = true
            repository.publishStatus(authorName, text, colorHex)
                .onSuccess { onPublished() }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Échec de publication" }
            _isActionBusy.value = false
        }
    }

    fun markStatusViewed(status: StatusUpdate) {
        viewModelScope.launch {
            repository.markStatusViewed(status)
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            repository.deleteStatus(statusId)
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Impossible de supprimer le statut" }
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackError: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val root = unwrapFirestoreOrRethrow(error)
                emit(UiState.Error(root.message ?: fallbackError))
            }

    private fun unwrapFirestoreOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
