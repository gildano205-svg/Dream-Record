package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.Chat
import com.example.model.DirectoryEntry
import com.example.model.UiState
import com.example.ui.ChatFilter
import com.example.ui.components.AvatarBadge
import com.example.ui.components.formatChatListDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsTabScreen(
    currentUserId: String,
    chatsState: UiState<List<Chat>>,
    directoryState: UiState<List<DirectoryEntry>>,
    activeChatId: String?,
    searchQuery: String,
    selectedFilter: ChatFilter,
    isBusy: Boolean,
    onSearchChange: (String) -> Unit,
    onFilterChange: (ChatFilter) -> Unit,
    onSelectChat: (Chat) -> Unit,
    onStartSelfChat: () -> Unit,
    onStartDirectChat: (DirectoryEntry, () -> Unit) -> Unit,
    onCreateGroup: (String, List<DirectoryEntry>, () -> Unit) -> Unit
) {
    var showNewChatSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Editorial Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.tab_chats),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                IconButton(
                    onClick = onStartSelfChat,
                    modifier = Modifier.testTag("header_self_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bookmark,
                        contentDescription = stringResource(R.string.self_chat_title),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Search Pill
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.search_chats_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Effacer")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("chat_search_input")
            )

            // Filter Chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    ChatFilterChip(
                        selected = selectedFilter == ChatFilter.ALL,
                        label = stringResource(R.string.filter_all),
                        onClick = { onFilterChange(ChatFilter.ALL) }
                    )
                }
                item {
                    ChatFilterChip(
                        selected = selectedFilter == ChatFilter.UNREAD,
                        label = stringResource(R.string.filter_unread),
                        onClick = { onFilterChange(ChatFilter.UNREAD) }
                    )
                }
                item {
                    ChatFilterChip(
                        selected = selectedFilter == ChatFilter.GROUPS,
                        label = stringResource(R.string.filter_groups),
                        onClick = { onFilterChange(ChatFilter.GROUPS) }
                    )
                }
            }

            when (chatsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = chatsState.message,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                is UiState.Success -> {
                    val filteredChats = remember(chatsState.data, searchQuery, selectedFilter, currentUserId) {
                        chatsState.data.filter { chat ->
                            val matchesFilter = when (selectedFilter) {
                                ChatFilter.ALL -> true
                                ChatFilter.UNREAD -> chat.unreadFor(currentUserId) > 0
                                ChatFilter.GROUPS -> chat.group
                            }
                            val q = searchQuery.trim().lowercase()
                            val matchesSearch = q.isEmpty() ||
                                chat.displayTitle(currentUserId).lowercase().contains(q) ||
                                chat.lastMessageText.lowercase().contains(q)
                            matchesFilter && matchesSearch
                        }
                    }

                    if (filteredChats.isEmpty()) {
                        EmptyChatsState(
                            hasSearch = searchQuery.isNotBlank() || selectedFilter != ChatFilter.ALL,
                            onNewChat = { showNewChatSheet = true },
                            onOpenSelfChat = onStartSelfChat
                        )
                    } else {
                        val directoryMap = remember(directoryState) {
                            (directoryState as? UiState.Success)?.data?.associateBy { it.userId } ?: emptyMap()
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredChats, key = { it.id }) { chat ->
                                val otherUid = chat.otherMemberUid(currentUserId)
                                val otherProfile = directoryMap[otherUid]
                                ChatListCard(
                                    chat = chat,
                                    currentUserId = currentUserId,
                                    otherProfile = otherProfile,
                                    isSelected = chat.id == activeChatId,
                                    onClick = { onSelectChat(chat) }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showNewChatSheet = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("new_chat_fab")
        ) {
            Icon(
                imageVector = Icons.Filled.AddComment,
                contentDescription = stringResource(R.string.new_chat_title)
            )
        }
    }

    if (showNewChatSheet) {
        NewChatBottomSheet(
            currentUserId = currentUserId,
            directoryState = directoryState,
            isBusy = isBusy,
            onDismiss = { showNewChatSheet = false },
            onStartSelfChat = {
                showNewChatSheet = false
                onStartSelfChat()
            },
            onSelectContact = { entry ->
                onStartDirectChat(entry) { showNewChatSheet = false }
            },
            onCreateGroup = { title, members ->
                onCreateGroup(title, members) { showNewChatSheet = false }
            }
        )
    }
}

@Composable
private fun ChatFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant
        )
    )
}

@Composable
private fun ChatListCard(
    chat: Chat,
    currentUserId: String,
    otherProfile: DirectoryEntry?,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val unread = chat.unreadFor(currentUserId)
    val isSelf = chat.isSelfChat(currentUserId)
    val title = chat.displayTitle(currentUserId)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLowest
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 0.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("chat_item_${chat.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(
                name = title,
                colorHex = otherProfile?.avatarColor ?: "#C2536F",
                photoBase64 = otherProfile?.photoBase64,
                size = 52.dp,
                isGroup = chat.group,
                isSelfChat = isSelf
            )

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatChatListDate(chat.lastMessageAt ?: chat.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unread > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (chat.lastMessageSenderId == currentUserId && chat.lastMessageText.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Filled.DoneAll,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = chat.lastMessageText.ifBlank {
                                if (isSelf) stringResource(R.string.self_chat_subtitle)
                                else "Aucun message pour le moment"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (unread > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = unread.coerceAtMost(99).toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatsState(
    hasSearch: Boolean,
    onNewChat: () -> Unit,
    onOpenSelfChat: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_chats),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(160.dp)
                .clip(RoundedCornerShape(28.dp))
        )
        Spacer(Modifier.height(20.dp))
        Text(
            text = if (hasSearch) "Aucun résultat" else stringResource(R.string.empty_chats_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (hasSearch) "Essayez un autre mot-clé ou réinitialisez les filtres."
            else stringResource(R.string.empty_chats_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!hasSearch) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onNewChat,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.testTag("empty_new_chat_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.start_chat_cta))
            }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenSelfChat,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("empty_self_chat_button")
            ) {
                Icon(Icons.Filled.Bookmark, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.self_chat_title))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewChatBottomSheet(
    currentUserId: String,
    directoryState: UiState<List<DirectoryEntry>>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onStartSelfChat: () -> Unit,
    onSelectContact: (DirectoryEntry) -> Unit,
    onCreateGroup: (String, List<DirectoryEntry>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isGroupMode by remember { mutableStateOf(false) }
    var groupTitle by remember { mutableStateOf("") }
    var contactFilter by remember { mutableStateOf("") }
    val selectedMembers = remember { mutableStateListOf<DirectoryEntry>() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isGroupMode) stringResource(R.string.new_group_title)
                    else stringResource(R.string.new_chat_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FilterChip(
                    selected = isGroupMode,
                    onClick = { isGroupMode = !isGroupMode },
                    leadingIcon = {
                        Icon(Icons.Filled.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    label = { Text(if (isGroupMode) "Mode 1-à-1" else "Créer un groupe") },
                    modifier = Modifier.testTag("toggle_group_mode")
                )
            }

            AnimatedVisibility(visible = isGroupMode) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = groupTitle,
                        onValueChange = { groupTitle = it.take(80) },
                        label = { Text("Nom du groupe") },
                        placeholder = { Text("Ex. Amis, Vacances, Projet…") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("group_title_input")
                    )
                    Button(
                        onClick = { onCreateGroup(groupTitle, selectedMembers.toList()) },
                        enabled = groupTitle.isNotBlank() && !isBusy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_group_confirm")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Créer le groupe (${selectedMembers.size + 1} membres)")
                    }
                }
            }

            if (!isGroupMode) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(enabled = !isBusy, onClick = onStartSelfChat)
                        .testTag("self_chat_option")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarBadge(
                            name = "Moi",
                            size = 44.dp,
                            isSelfChat = true
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.self_chat_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = stringResource(R.string.self_chat_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = contactFilter,
                onValueChange = { contactFilter = it },
                placeholder = { Text("Chercher un contact Antssoy…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            )

            when (directoryState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Text(directoryState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    val others = directoryState.data.filter {
                        it.userId != currentUserId &&
                            (contactFilter.isBlank() || it.displayName.contains(contactFilter, ignoreCase = true))
                    }
                    if (others.isEmpty()) {
                        Text(
                            text = "Aucun autre utilisateur trouvé pour l'instant. Invitez un ami à se connecter sur Antssoy ou créez un groupe / bloc-notes !",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.height(260.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(others, key = { it.userId }) { entry ->
                                val isChecked = selectedMembers.any { it.userId == entry.userId }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(enabled = !isBusy) {
                                            if (isGroupMode) {
                                                if (isChecked) selectedMembers.removeAll { it.userId == entry.userId }
                                                else selectedMembers.add(entry)
                                            } else {
                                                onSelectContact(entry)
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AvatarBadge(
                                            name = entry.displayName,
                                            colorHex = entry.avatarColor,
                                            photoBase64 = entry.photoBase64,
                                            size = 42.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = entry.displayName,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = entry.bio,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (isGroupMode) {
                                            Checkbox(
                                                checked = isChecked,
                                                onCheckedChange = { checked ->
                                                    if (checked) {
                                                        if (!isChecked) selectedMembers.add(entry)
                                                    } else {
                                                        selectedMembers.removeAll { it.userId == entry.userId }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
