package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.OnlineStatus
import com.example.data.model.PrivateChat
import com.example.data.model.PrivateMessage
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MessageBubble
import com.example.ui.components.MessageComposerBar
import com.example.ui.components.formatChatTime
import com.example.ui.viewmodel.ChatViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateChatsTab(
    currentUserId: String,
    myProfile: UserProfile?,
    chatsState: UiState<List<PrivateChat>>,
    discoverableUsersState: UiState<List<PublicProfile>>,
    unreadCounts: Map<String, Int> = emptyMap(),
    onOpenChat: (String) -> Unit,
    onStartChatWithUser: (PublicProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var showNewChatSheet by remember { mutableStateOf(false) }

    val usersById = remember(discoverableUsersState) {
        (discoverableUsersState as? UiState.Success)?.data?.associateBy { it.userId }.orEmpty()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("ابحث في المحادثات الخاصة...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "بحث",
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("private_chats_search"),
            )

            when (chatsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStateView(
                        title = "تعذر تحميل المحادثات",
                        subtitle = chatsState.message,
                    )
                }
                is UiState.Success -> {
                    val filteredChats = remember(chatsState.data, searchQuery) {
                        val q = searchQuery.trim()
                        if (q.isEmpty()) chatsState.data
                        else chatsState.data.filter { chat ->
                            val otherName = if (chat.userOneId == currentUserId) chat.userTwoName else chat.userOneName
                            otherName.contains(q, ignoreCase = true) ||
                                chat.lastMessageText.contains(q, ignoreCase = true)
                        }
                    }

                    if (filteredChats.isEmpty()) {
                        EmptyStateView(
                            title = if (searchQuery.isBlank()) "لا توجد محادثات خاصة بعد" else "لا توجد نتائج مطابقة",
                            subtitle = "ابدأ محادثة خاصة جديدة مع أي عضو مسجّل في تواصل.",
                            actionLabel = "بدء محادثة جديدة",
                            actionTestTag = "empty_start_private_chat_button",
                            onAction = { showNewChatSheet = true },
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(filteredChats, key = { it.id }) { chat ->
                                val isUserOne = chat.userOneId == currentUserId
                                val otherId = if (isUserOne) chat.userTwoId else chat.userOneId
                                val otherProfile = usersById[otherId]
                                val otherName = otherProfile?.displayName ?: if (isUserOne) chat.userTwoName else chat.userOneName
                                val otherColor = otherProfile?.avatarColorIndex ?: if (isUserOne) chat.userTwoColor else chat.userOneColor
                                val otherStatus = otherProfile?.let { OnlineStatus.fromRaw(it.onlineStatus) }

                                PrivateChatRow(
                                    chat = chat,
                                    otherName = otherName,
                                    otherColor = otherColor,
                                    otherStatus = otherStatus,
                                    unreadCount = unreadCounts[chat.id] ?: 0,
                                    onClick = { onOpenChat(chat.id) },
                                )
                            }
                            item { Spacer(modifier = Modifier.height(76.dp)) }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showNewChatSheet = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .minimumInteractiveComponentSize()
                .testTag("new_private_chat_fab"),
        ) {
            Icon(
                imageVector = Icons.Filled.AddComment,
                contentDescription = "محادثة خاصة جديدة",
            )
        }
    }

    if (showNewChatSheet) {
        var userSearch by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showNewChatSheet = false },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = "بدء محادثة خاصة",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = userSearch,
                    onValueChange = { userSearch = it },
                    placeholder = { Text("ابحث بالاسم أو @المعرّف...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("discover_users_search"),
                )
                Spacer(modifier = Modifier.height(12.dp))

                when (discoverableUsersState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    is UiState.Error -> {
                        Text(
                            text = discoverableUsersState.message,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    is UiState.Success -> {
                        val candidates = remember(discoverableUsersState.data, userSearch, currentUserId) {
                            val q = userSearch.trim()
                            discoverableUsersState.data
                                .filter { it.userId != currentUserId }
                                .filter {
                                    q.isEmpty() ||
                                        it.displayName.contains(q, ignoreCase = true) ||
                                        it.handle.contains(q, ignoreCase = true)
                                }
                        }
                        if (candidates.isEmpty()) {
                            Text(
                                text = "لا يوجد مستخدمون متاحون حالياً مطابقون للبحث. عندما يسجل أصدقاؤك دخولهم سيظهرون هنا فوراً.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier.height(300.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(candidates, key = { it.userId }) { user ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        tonalElevation = 1.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clickable(enabled = myProfile != null) {
                                                showNewChatSheet = false
                                                onStartChatWithUser(user)
                                            }
                                            .testTag("pick_user_${user.userId}"),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            AvatarCircle(
                                                name = user.displayName,
                                                colorIndex = user.avatarColorIndex,
                                                size = 44.dp,
                                                onlineStatus = OnlineStatus.fromRaw(user.onlineStatus),
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = user.displayName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = "@${user.handle} • ${OnlineStatus.fromRaw(user.onlineStatus).arabicLabel}",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivateChatRow(
    chat: PrivateChat,
    otherName: String,
    otherColor: Int,
    otherStatus: OnlineStatus?,
    unreadCount: Int,
    onClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("private_chat_row_${chat.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarCircle(
                name = otherName,
                colorIndex = otherColor,
                size = 52.dp,
                onlineStatus = otherStatus,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = otherName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatChatTime(chat.lastMessageAt ?: chat.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unreadCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (unreadCount > 0) FontWeight.Bold else FontWeight.Normal,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = chat.lastMessageText.ifBlank { "ابدأ المحادثة الآن..." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (unreadCount > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (unreadCount > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = CircleShape,
                            modifier = Modifier.testTag("unread_badge_${chat.id}"),
                        ) {
                            Text(
                                text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateChatDetailScreen(
    chat: PrivateChat,
    currentUserId: String,
    myProfile: UserProfile?,
    otherPublicProfile: PublicProfile?,
    viewModel: ChatViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val isUserOne = chat.userOneId == currentUserId
    val otherName = otherPublicProfile?.displayName ?: if (isUserOne) chat.userTwoName else chat.userOneName
    val otherColor = otherPublicProfile?.avatarColorIndex ?: if (isUserOne) chat.userTwoColor else chat.userOneColor
    val otherStatus = otherPublicProfile?.let { OnlineStatus.fromRaw(it.onlineStatus) }

    val messagesFlow = remember(chat.id) { viewModel.observePrivateMessages(chat.id) }
    val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)

    var messageDraft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    DisposableEffect(chat.id) {
        viewModel.setActivePrivateChat(chat.id)
        onDispose {
            viewModel.setActivePrivateChat(null)
        }
    }

    val messagesList = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(chat.id, messagesList.size) {
        val latestMsgMillis = messagesList.maxOfOrNull { it.createdAt?.toDate()?.time ?: 0L } ?: 0L
        viewModel.markPrivateChatRead(chat.id, maxOf(latestMsgMillis, System.currentTimeMillis()))
        if (messagesList.isNotEmpty()) {
            listState.animateScrollToItem(messagesList.lastIndex)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("private_chat_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                            )
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AvatarCircle(
                                name = otherName,
                                colorIndex = otherColor,
                                size = 40.dp,
                                onlineStatus = otherStatus,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = otherName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = otherStatus?.arabicLabel ?: "محادثة خاصة",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }
        },
        bottomBar = {
            MessageComposerBar(
                text = messageDraft,
                onTextChange = { messageDraft = it },
                onSend = {
                    val toSend = messageDraft.trim()
                    if (toSend.isNotEmpty()) {
                        messageDraft = ""
                        viewModel.sendPrivateMessage(
                            chat = chat,
                            senderName = myProfile?.displayName ?: "مستخدم",
                            text = toSend,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when (val state = messagesState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStateView(
                        title = "تعذر تحميل الرسائل",
                        subtitle = state.message,
                    )
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        EmptyStateView(
                            title = "ابدأ المحادثة مع $otherName",
                            subtitle = "أرسل أول رسالة لتبدأوا التواصل الفوري.",
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 720.dp)
                                .align(Alignment.TopCenter),
                            contentPadding = PaddingValues(vertical = 12.dp),
                        ) {
                            items(state.data, key = { it.id }) { msg ->
                                MessageBubble(
                                    senderName = msg.senderName,
                                    text = msg.text,
                                    timeText = formatChatTime(msg.createdAt),
                                    isOutgoing = msg.senderId == currentUserId,
                                    showSenderName = false,
                                    senderColorIndex = otherColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
