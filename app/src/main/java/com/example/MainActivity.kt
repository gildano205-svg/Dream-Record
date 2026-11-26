package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AntssoyRepository
import com.example.data.authStateFlow
import com.example.data.signOut
import com.example.model.UiState
import com.example.ui.AntssoyViewModel
import com.example.ui.MainTab
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatDetailScreen
import com.example.ui.screens.ChatsTabScreen
import com.example.ui.screens.ProfileTabScreen
import com.example.ui.screens.StatusesTabScreen
import com.example.ui.theme.AntssoyTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AntssoyTheme {
                AntssoyApp()
            }
        }
    }
}

@Composable
fun AntssoyApp() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AntssoyMainShell(user = user)
        }
    }
}

@Composable
private fun AntssoyMainShell(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AntssoyViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AntssoyViewModel(AntssoyRepository(db), user.uid)
            }
        }
    )

    LaunchedEffect(user.uid) {
        viewModel.syncSignedInUser(user)
    }

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val activeChatId by viewModel.activeChatId.collectAsStateWithLifecycle()
    val activeChat by viewModel.activeChat.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val directoryState by viewModel.directoryState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val profile by viewModel.currentUserProfile.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val chatFilter by viewModel.chatFilter.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isActionBusy.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(bannerMessage) {
        val msg = bannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val directoryMap = remember(directoryState) {
        (directoryState as? UiState.Success)?.data?.associateBy { it.userId } ?: emptyMap()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 720.dp

        if (isExpanded) {
            // Adaptive Tablet / Foldable Layout: NavigationRail + List-Detail
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.statusBars
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = { TabIcon(tab, selected) },
                                label = { Text(tabLabel(tab)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
                            )
                        }
                    }

                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    when (selectedTab) {
                        MainTab.CHATS -> {
                            Row(modifier = Modifier.fillMaxSize()) {
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier
                                        .width(360.dp)
                                        .fillMaxHeight()
                                ) {
                                    ChatsTabScreen(
                                        currentUserId = user.uid,
                                        chatsState = chatsState,
                                        directoryState = directoryState,
                                        activeChatId = activeChatId,
                                        searchQuery = searchQuery,
                                        selectedFilter = chatFilter,
                                        isBusy = isBusy,
                                        onSearchChange = viewModel::updateSearchQuery,
                                        onFilterChange = viewModel::selectChatFilter,
                                        onSelectChat = viewModel::openChat,
                                        onStartSelfChat = viewModel::startSelfChat,
                                        onStartDirectChat = viewModel::startDirectChat,
                                        onCreateGroup = viewModel::createGroupChat
                                    )
                                }
                                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                androidx.compose.foundation.layout.Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    ChatDetailScreen(
                                        chat = activeChat,
                                        currentUserId = user.uid,
                                        messagesState = messagesState,
                                        directoryMap = directoryMap,
                                        showBackButton = false,
                                        onBack = null,
                                        onSendMessage = { text, img, reply, done ->
                                            activeChat?.let {
                                                viewModel.sendMessage(it, text, img, reply, done)
                                            }
                                        },
                                        onToggleReaction = { msg, emoji ->
                                            activeChat?.let { viewModel.toggleReaction(it.id, msg, emoji) }
                                        },
                                        onDeleteMessage = { msg ->
                                            activeChat?.let { viewModel.softDeleteMessage(it.id, msg.id) }
                                        }
                                    )
                                }
                            }
                        }
                        MainTab.STATUSES -> {
                            StatusesTabScreen(
                                currentUserId = user.uid,
                                myName = profile?.displayName ?: user.displayName ?: "Moi",
                                myPhotoBase64 = profile?.photoBase64,
                                statusesState = statusesState,
                                directoryMap = directoryMap,
                                isBusy = isBusy,
                                onPublishStatus = viewModel::publishStatus,
                                onViewStatus = viewModel::markStatusViewed,
                                onDeleteStatus = viewModel::deleteStatus
                            )
                        }
                        MainTab.PROFILE -> {
                            ProfileTabScreen(
                                profile = profile,
                                isBusy = isBusy,
                                onSaveProfile = { name, bio, photo ->
                                    viewModel.updateProfile(name, bio, photo) {}
                                },
                                onSignOut = {
                                    signOut(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        } else {
            // Compact Phone Layout: Full-screen ChatDetail or 3-Tab NavigationBar
            if (selectedTab == MainTab.CHATS && activeChatId != null) {
                ChatDetailScreen(
                    chat = activeChat,
                    currentUserId = user.uid,
                    messagesState = messagesState,
                    directoryMap = directoryMap,
                    showBackButton = true,
                    onBack = viewModel::closeActiveChat,
                    onSendMessage = { text, img, reply, done ->
                        activeChat?.let { viewModel.sendMessage(it, text, img, reply, done) }
                    },
                    onToggleReaction = { msg, emoji ->
                        activeChat?.let { viewModel.toggleReaction(it.id, msg, emoji) }
                    },
                    onDeleteMessage = { msg ->
                        activeChat?.let { viewModel.softDeleteMessage(it.id, msg.id) }
                    }
                )
            } else {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets.statusBars,
                    bottomBar = {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = selectedTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { TabIcon(tab, selected) },
                                    label = { Text(tabLabel(tab)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (selectedTab) {
                            MainTab.CHATS -> ChatsTabScreen(
                                currentUserId = user.uid,
                                chatsState = chatsState,
                                directoryState = directoryState,
                                activeChatId = activeChatId,
                                searchQuery = searchQuery,
                                selectedFilter = chatFilter,
                                isBusy = isBusy,
                                onSearchChange = viewModel::updateSearchQuery,
                                onFilterChange = viewModel::selectChatFilter,
                                onSelectChat = viewModel::openChat,
                                onStartSelfChat = viewModel::startSelfChat,
                                onStartDirectChat = viewModel::startDirectChat,
                                onCreateGroup = viewModel::createGroupChat
                            )
                            MainTab.STATUSES -> StatusesTabScreen(
                                currentUserId = user.uid,
                                myName = profile?.displayName ?: user.displayName ?: "Moi",
                                myPhotoBase64 = profile?.photoBase64,
                                statusesState = statusesState,
                                directoryMap = directoryMap,
                                isBusy = isBusy,
                                onPublishStatus = viewModel::publishStatus,
                                onViewStatus = viewModel::markStatusViewed,
                                onDeleteStatus = viewModel::deleteStatus
                            )
                            MainTab.PROFILE -> ProfileTabScreen(
                                profile = profile,
                                isBusy = isBusy,
                                onSaveProfile = { name, bio, photo ->
                                    viewModel.updateProfile(name, bio, photo) {}
                                },
                                onSignOut = {
                                    signOut(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: MainTab, selected: Boolean) {
    val icon = when (tab) {
        MainTab.CHATS -> if (selected) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Outlined.Chat
        MainTab.STATUSES -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
        MainTab.PROFILE -> if (selected) Icons.Filled.Person else Icons.Outlined.Person
    }
    Icon(imageVector = icon, contentDescription = tabLabel(tab))
}

@Composable
private fun tabLabel(tab: MainTab): String = when (tab) {
    MainTab.CHATS -> stringResource(R.string.tab_chats)
    MainTab.STATUSES -> stringResource(R.string.tab_statuses)
    MainTab.PROFILE -> stringResource(R.string.tab_profile)
}
