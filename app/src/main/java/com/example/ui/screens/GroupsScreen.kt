package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.GroupVisibility
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MessageBubble
import com.example.ui.components.MessageComposerBar
import com.example.ui.components.formatChatTime
import com.example.ui.theme.AvatarPalette
import com.example.ui.viewmodel.ChatViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsTab(
    currentUserId: String,
    myProfile: UserProfile?,
    myGroupsState: UiState<List<GroupChat>>,
    publicGroupsState: UiState<List<GroupChat>>,
    discoverableUsersState: UiState<List<PublicProfile>>,
    onOpenGroup: (GroupChat) -> Unit,
    onCreateGroup: (
        name: String,
        description: String,
        visibility: GroupVisibility,
        colorIndex: Int,
        initialMemberUids: List<String>,
    ) -> Unit,
    onJoinGroup: (GroupChat) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDiscover by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = !showDiscover,
                    onClick = { showDiscover = false },
                    label = { Text("مجموعاتي") },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("groups_filter_mine"),
                )
                FilterChip(
                    selected = showDiscover,
                    onClick = { showDiscover = true },
                    label = { Text("استكشاف المجموعات العامة") },
                    shape = CircleShape,
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("groups_filter_discover"),
                )
            }

            val activeState = if (showDiscover) publicGroupsState else myGroupsState
            when (activeState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStateView(
                        title = "تعذر تحميل المجموعات",
                        subtitle = activeState.message,
                    )
                }
                is UiState.Success -> {
                    if (activeState.data.isEmpty()) {
                        EmptyStateView(
                            title = if (showDiscover) "لا توجد مجموعات عامة بعد" else "لست منضماً لأي مجموعة بعد",
                            subtitle = "أنشئ مجموعة جديدة للمناقشة مع فريقك أو أصدقائك.",
                            actionLabel = "إنشاء مجموعة",
                            actionTestTag = "empty_create_group_button",
                            onAction = { showCreateGroupSheet = true },
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(activeState.data, key = { it.id }) { group ->
                                val isMember = currentUserId in group.memberUids
                                GroupCardRow(
                                    group = group,
                                    isMember = isMember,
                                    onClick = {
                                        if (isMember) onOpenGroup(group)
                                        else onJoinGroup(group)
                                    },
                                    onJoinClick = { onJoinGroup(group) },
                                )
                            }
                            item { Spacer(modifier = Modifier.height(76.dp)) }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateGroupSheet = true },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .minimumInteractiveComponentSize()
                .testTag("create_group_fab"),
        ) {
            Icon(
                imageVector = Icons.Filled.GroupAdd,
                contentDescription = "إنشاء مجموعة جديدة",
            )
        }
    }

    if (showCreateGroupSheet && myProfile != null) {
        var groupName by remember { mutableStateOf("") }
        var groupDesc by remember { mutableStateOf("") }
        var visibility by remember { mutableStateOf(GroupVisibility.PUBLIC) }
        var selectedColor by remember { mutableIntStateOf(0) }
        var selectedMembers by remember { mutableStateOf(setOf<String>()) }

        val candidates = remember(discoverableUsersState, currentUserId) {
            (discoverableUsersState as? UiState.Success)?.data
                ?.filter { it.userId != currentUserId }
                .orEmpty()
        }

        ModalBottomSheet(onDismissRequest = { showCreateGroupSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(
                    text = "إنشاء مجموعة جديدة",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = groupName,
                    onValueChange = { if (it.length <= 60) groupName = it },
                    label = { Text("اسم المجموعة") },
                    placeholder = { Text("مثال: أصدقاء الجامعة") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = groupDesc,
                    onValueChange = { if (it.length <= 250) groupDesc = it },
                    label = { Text("وصف المجموعة (اختياري)") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_desc_input"),
                )
                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "خصوصية المجموعة",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = visibility == GroupVisibility.PUBLIC,
                        onClick = { visibility = GroupVisibility.PUBLIC },
                        label = { Text("عامة") },
                        leadingIcon = { Icon(Icons.Filled.Public, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                    FilterChip(
                        selected = visibility == GroupVisibility.PRIVATE,
                        onClick = { visibility = GroupVisibility.PRIVATE },
                        label = { Text("خاصة") },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "لون المجموعة",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(AvatarPalette.indices.toList()) { idx ->
                        val isSelected = selectedColor == idx
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AvatarPalette[idx])
                                .border(
                                    width = if (isSelected) 3.dp else 0.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { selectedColor = idx },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(Icons.Filled.Check, contentDescription = "محدد", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (candidates.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "إضافة أعضاء (اختياري)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    candidates.take(15).forEach { candidate ->
                        val checked = candidate.userId in selectedMembers
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedMembers = if (checked) selectedMembers - candidate.userId
                                    else selectedMembers + candidate.userId
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedMembers = if (checked) selectedMembers - candidate.userId
                                    else selectedMembers + candidate.userId
                                },
                            )
                            AvatarCircle(name = candidate.displayName, colorIndex = candidate.avatarColorIndex, size = 34.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = candidate.displayName, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        showCreateGroupSheet = false
                        onCreateGroup(
                            groupName.trim(),
                            groupDesc.trim(),
                            visibility,
                            selectedColor,
                            selectedMembers.toList(),
                        )
                    },
                    enabled = groupName.trim().length >= 2,
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("submit_create_group_button"),
                ) {
                    Text("إنشاء المجموعة", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun GroupCardRow(
    group: GroupChat,
    isMember: Boolean,
    onClick: () -> Unit,
    onJoinClick: () -> Unit,
) {
    val visibility = GroupVisibility.fromRaw(group.visibility)
    Card(
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag("group_row_${group.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AvatarCircle(
                name = group.name,
                colorIndex = group.avatarColorIndex,
                size = 52.dp,
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = if (visibility == GroupVisibility.PUBLIC) Icons.Filled.Public else Icons.Filled.Lock,
                            contentDescription = visibility.arabicLabel,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = formatChatTime(group.lastMessageAt ?: group.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                val preview = when {
                    group.lastMessageText.isNotBlank() && group.lastMessageSenderName.isNotBlank() ->
                        "${group.lastMessageSenderName}: ${group.lastMessageText}"
                    group.description.isNotBlank() -> group.description
                    else -> "${group.memberUids.size} عضو"
                }
                Text(
                    text = preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!isMember && visibility == GroupVisibility.PUBLIC) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onJoinClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("join_group_${group.id}"),
                ) {
                    Text("انضمام")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupChatDetailScreen(
    group: GroupChat,
    currentUserId: String,
    myProfile: UserProfile?,
    discoverableUsersState: UiState<List<PublicProfile>>,
    viewModel: ChatViewModel,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val visibility = GroupVisibility.fromRaw(group.visibility)
    val messagesFlow = remember(group.id, visibility) {
        viewModel.observeGroupMessages(group.id, visibility)
    }
    val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)

    var messageDraft by remember { mutableStateOf("") }
    var replyingTo by remember(group.id) { mutableStateOf<GroupMessage?>(null) }
    var showGroupInfoSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val messagesList = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messagesList.size) {
        if (messagesList.isNotEmpty()) {
            listState.animateScrollToItem(messagesList.lastIndex)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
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
                                .testTag("group_chat_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "رجوع",
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { showGroupInfoSheet = true },
                        ) {
                            AvatarCircle(
                                name = group.name,
                                colorIndex = group.avatarColorIndex,
                                size = 40.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = group.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${group.memberUids.size} عضو • ${if (visibility == GroupVisibility.PUBLIC) "عامة" else "خاصة"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showGroupInfoSheet = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("group_info_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = "تفاصيل المجموعة",
                            )
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            }
        },
        bottomBar = {
            if (currentUserId in group.memberUids && myProfile != null) {
                MessageComposerBar(
                    text = messageDraft,
                    onTextChange = { messageDraft = it },
                    replyingToSender = replyingTo?.senderName,
                    replyingToText = replyingTo?.text,
                    onCancelReply = { replyingTo = null },
                    onSend = {
                        val toSend = messageDraft.trim()
                        if (toSend.isNotEmpty()) {
                            val targetReply = replyingTo
                            messageDraft = ""
                            replyingTo = null
                            viewModel.sendGroupMessage(
                                group = group,
                                senderProfile = myProfile,
                                text = toSend,
                                replyToMessageId = targetReply?.id,
                                replyToText = targetReply?.text,
                            )
                        }
                    },
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Button(
                            onClick = { viewModel.joinPublicGroup(group) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize(),
                        ) {
                            Text("انضم للمجموعة للمشاركة في المحادثة")
                        }
                    }
                }
            }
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
                        title = "تعذر تحميل رسائل المجموعة",
                        subtitle = state.message,
                    )
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        EmptyStateView(
                            title = "مرحباً بكم في ${group.name}",
                            subtitle = group.description.ifBlank { "أرسل أول رسالة للمجموعة!" },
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
                                    showSenderName = true,
                                    senderColorIndex = msg.senderColorIndex,
                                    replyToText = msg.replyToText,
                                    onLongPress = if (currentUserId in group.memberUids) {
                                        { replyingTo = msg }
                                    } else {
                                        null
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGroupInfoSheet) {
        val discoverableUsers = (discoverableUsersState as? UiState.Success)?.data.orEmpty()
        val addableUsers = remember(discoverableUsers, group.memberUids) {
            discoverableUsers.filter { it.userId !in group.memberUids }
        }
        val usersMap = remember(discoverableUsers) {
            discoverableUsers.associateBy { it.userId }
        }
        ModalBottomSheet(onDismissRequest = { showGroupInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarCircle(name = group.name, colorIndex = group.avatarColorIndex, size = 56.dp)
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "المنشئ: ${group.ownerName} • ${group.memberUids.size} / 50 عضو",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (group.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = group.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "الأعضاء الحاليون (${group.memberUids.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(8.dp))
                group.memberUids.forEach { memberUid ->
                    val memberProfile = usersMap[memberUid]
                    val memberName = when {
                        memberUid == currentUserId -> myProfile?.displayName ?: "أنت"
                        memberProfile != null -> memberProfile.displayName
                        memberUid == group.ownerId -> group.ownerName
                        else -> "عضو (${memberUid.take(5)})"
                    }
                    val memberColor = when {
                        memberUid == currentUserId -> myProfile?.avatarColorIndex ?: 0
                        memberProfile != null -> memberProfile.avatarColorIndex
                        else -> 0
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarCircle(name = memberName, colorIndex = memberColor, size = 36.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(text = memberName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        if (memberUid == group.ownerId) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = "المشرف",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }

                if (group.ownerId == currentUserId && addableUsers.isNotEmpty() && group.memberUids.size < 50) {
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = "إضافة عضو جديد",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    addableUsers.take(10).forEach { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarCircle(name = candidate.displayName, colorIndex = candidate.avatarColorIndex, size = 36.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = candidate.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { viewModel.addMemberToGroup(group, candidate.userId) },
                                modifier = Modifier.minimumInteractiveComponentSize(),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "إضافة ${candidate.displayName}")
                            }
                        }
                    }
                }

                if (group.ownerId != currentUserId && currentUserId in group.memberUids) {
                    Spacer(modifier = Modifier.height(20.dp))
                    OutlinedButton(
                        onClick = {
                            showGroupInfoSheet = false
                            viewModel.leaveGroup(group, onLeft = onBack)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("leave_group_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("مغادرة المجموعة")
                    }
                }
            }
        }
    }
}
