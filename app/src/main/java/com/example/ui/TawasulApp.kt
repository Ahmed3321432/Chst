package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.firebase.ChatRepository
import com.example.data.firebase.signOut
import com.example.data.local.ReadReceiptStore
import com.example.data.model.OnlineStatus
import com.example.data.model.UiState
import com.example.ui.components.AvatarCircle
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GroupChatDetailScreen
import com.example.ui.screens.GroupsTab
import com.example.ui.screens.PhoneOnboardingScreen
import com.example.ui.screens.PrivateChatDetailScreen
import com.example.ui.screens.PrivateChatsTab
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsTab
import com.example.ui.theme.TawasulTheme
import com.example.ui.viewmodel.ChatViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class BottomTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    PRIVATE("الخاص", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline, "nav_private_chats"),
    GROUPS("المجموعات", Icons.Filled.Groups, Icons.Outlined.Groups, "nav_groups"),
    SETTINGS("الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
}

private sealed interface ActiveDestination {
    data object MainTabs : ActiveDestination
    data class PrivateChatRoom(val chatId: String) : ActiveDestination
    data class GroupChatRoom(val groupId: String) : ActiveDestination
    data object ProfileEditor : ActiveDestination
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        TawasulTheme(darkTheme = false) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            )
        }
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedChatApp(currentUserId = uid)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedChatApp(currentUserId: String) {
    val chatViewModel: ChatViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ChatViewModel(
                    repository = ChatRepository(db),
                    readReceiptStore = ReadReceiptStore(app),
                    currentUserId = currentUserId,
                )
            }
        }
    )

    val myProfileState by chatViewModel.myProfile.collectAsStateWithLifecycle()
    val discoverableUsersState by chatViewModel.discoverableUsers.collectAsStateWithLifecycle()
    val privateChatsState by chatViewModel.privateChats.collectAsStateWithLifecycle()
    val unreadCounts by chatViewModel.unreadCounts.collectAsStateWithLifecycle()
    val findFriendsState by chatViewModel.findFriendsState.collectAsStateWithLifecycle()
    val myGroupsState by chatViewModel.myGroups.collectAsStateWithLifecycle()
    val publicGroupsState by chatViewModel.publicGroups.collectAsStateWithLifecycle()
    val actionMessage by chatViewModel.actionMessage.collectAsStateWithLifecycle()
    val isBusy by chatViewModel.isBusy.collectAsStateWithLifecycle()
    val phonePromptSkipped by chatViewModel.phonePromptSkipped.collectAsStateWithLifecycle()

    val myProfile = (myProfileState as? UiState.Success)?.data
    val darkTheme = myProfile?.darkModeEnabled ?: false

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            chatViewModel.clearActionMessage()
        }
    }

    var selectedTab by remember { mutableStateOf(BottomTab.PRIVATE) }
    var destination by remember { mutableStateOf<ActiveDestination>(ActiveDestination.MainTabs) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    TawasulTheme(darkTheme = darkTheme) {
        val needsPhoneOnboarding = myProfileState is UiState.Success &&
            myProfile != null &&
            myProfile.phoneNumber == null &&
            !phonePromptSkipped

        if (needsPhoneOnboarding) {
            PhoneOnboardingScreen(
                isBusy = isBusy,
                errorMessage = actionMessage,
                onSavePhoneNumber = { e164 ->
                    chatViewModel.savePhoneNumber(e164)
                },
                onSkip = {
                    chatViewModel.skipPhoneOnboarding()
                },
            )
        } else {
            when (val dest = destination) {
            is ActiveDestination.ProfileEditor -> {
                ProfileScreen(
                    myProfile = myProfile,
                    isBusy = isBusy,
                    onSave = { name, handle, phone, bio, status, colorIdx, discoverable ->
                        chatViewModel.updateProfile(
                            displayName = name,
                            handle = handle,
                            phoneNumber = phone,
                            bio = bio,
                            onlineStatus = status,
                            avatarColorIndex = colorIdx,
                            discoverable = discoverable,
                            onSuccess = { destination = ActiveDestination.MainTabs },
                        )
                    },
                    onBack = { destination = ActiveDestination.MainTabs },
                )
            }

            is ActiveDestination.PrivateChatRoom -> {
                val activeChat = (privateChatsState as? UiState.Success)
                    ?.data
                    ?.firstOrNull { it.id == dest.chatId }
                if (activeChat != null) {
                    val otherId = if (activeChat.userOneId == currentUserId) activeChat.userTwoId else activeChat.userOneId
                    val otherPublicProfile = (discoverableUsersState as? UiState.Success)
                        ?.data
                        ?.firstOrNull { it.userId == otherId }
                    PrivateChatDetailScreen(
                        chat = activeChat,
                        currentUserId = currentUserId,
                        myProfile = myProfile,
                        otherPublicProfile = otherPublicProfile,
                        viewModel = chatViewModel,
                        onBack = { destination = ActiveDestination.MainTabs },
                    )
                } else {
                    LaunchedEffect(Unit) {
                        destination = ActiveDestination.MainTabs
                    }
                }
            }

            is ActiveDestination.GroupChatRoom -> {
                val allGroups = ((myGroupsState as? UiState.Success)?.data.orEmpty() +
                    (publicGroupsState as? UiState.Success)?.data.orEmpty())
                    .distinctBy { it.id }
                val activeGroup = allGroups.firstOrNull { it.id == dest.groupId }
                if (activeGroup != null) {
                    GroupChatDetailScreen(
                        group = activeGroup,
                        currentUserId = currentUserId,
                        myProfile = myProfile,
                        discoverableUsersState = discoverableUsersState,
                        viewModel = chatViewModel,
                        onBack = { destination = ActiveDestination.MainTabs },
                    )
                } else {
                    LaunchedEffect(Unit) {
                        destination = ActiveDestination.MainTabs
                    }
                }
            }

            is ActiveDestination.MainTabs -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ),
                                title = {
                                    Text(
                                        text = when (selectedTab) {
                                            BottomTab.PRIVATE -> "المحادثات الخاصة"
                                            BottomTab.GROUPS -> "المجموعات"
                                            BottomTab.SETTINGS -> "الإعدادات"
                                        },
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                },
                                actions = {
                                    Box(
                                        modifier = Modifier
                                            .padding(end = 12.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable { destination = ActiveDestination.ProfileEditor }
                                            .testTag("topbar_profile_button"),
                                    ) {
                                        AvatarCircle(
                                            name = myProfile?.displayName ?: "ت",
                                            colorIndex = myProfile?.avatarColorIndex ?: 0,
                                            size = 38.dp,
                                            onlineStatus = myProfile?.let { OnlineStatus.fromRaw(it.onlineStatus) },
                                        )
                                    }
                                },
                            )
                        },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar(
                                    windowInsets = WindowInsets.navigationBars,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ) {
                                    BottomTab.entries.forEach { tab ->
                                        val isSelected = selectedTab == tab
                                        NavigationBarItem(
                                            selected = isSelected,
                                            onClick = { selectedTab = tab },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            icon = {
                                                Icon(
                                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                )
                                            },
                                            label = { Text(tab.label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                            modifier = Modifier.testTag(tab.testTag),
                                        )
                                    }
                                }
                            }
                        },
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            if (useRail) {
                                NavigationRail(
                                    modifier = Modifier.fillMaxHeight(),
                                    containerColor = MaterialTheme.colorScheme.surface,
                                ) {
                                    BottomTab.entries.forEach { tab ->
                                        val isSelected = selectedTab == tab
                                        NavigationRailItem(
                                            selected = isSelected,
                                            onClick = { selectedTab = tab },
                                            colors = NavigationRailItemDefaults.colors(
                                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            ),
                                            icon = {
                                                Icon(
                                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label,
                                                )
                                            },
                                            label = { Text(tab.label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                                            modifier = Modifier.testTag(tab.testTag),
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                when (selectedTab) {
                                    BottomTab.PRIVATE -> PrivateChatsTab(
                                        currentUserId = currentUserId,
                                        myProfile = myProfile,
                                        chatsState = privateChatsState,
                                        discoverableUsersState = discoverableUsersState,
                                        unreadCounts = unreadCounts,
                                        findFriendsState = findFriendsState,
                                        onFindFriends = {
                                            chatViewModel.findFriendsFromContacts(context, myProfile?.phoneNumber)
                                        },
                                        onDismissFindFriends = {
                                            chatViewModel.clearFindFriendsState()
                                        },
                                        onOpenChat = { chatId ->
                                            chatViewModel.markPrivateChatRead(chatId)
                                            destination = ActiveDestination.PrivateChatRoom(chatId)
                                        },
                                        onStartChatWithUser = { otherUser ->
                                            if (myProfile != null) {
                                                chatViewModel.startOrOpenPrivateChat(myProfile, otherUser) { chatId ->
                                                    destination = ActiveDestination.PrivateChatRoom(chatId)
                                                }
                                            }
                                        },
                                    )

                                    BottomTab.GROUPS -> GroupsTab(
                                        currentUserId = currentUserId,
                                        myProfile = myProfile,
                                        myGroupsState = myGroupsState,
                                        publicGroupsState = publicGroupsState,
                                        discoverableUsersState = discoverableUsersState,
                                        onOpenGroup = { group ->
                                            destination = ActiveDestination.GroupChatRoom(group.id)
                                        },
                                        onCreateGroup = { name, desc, vis, colorIdx, members ->
                                            if (myProfile != null) {
                                                chatViewModel.createGroup(
                                                    name = name,
                                                    description = desc,
                                                    visibility = vis,
                                                    avatarColorIndex = colorIdx,
                                                    ownerProfile = myProfile,
                                                    initialMemberUids = members,
                                                ) { groupId ->
                                                    destination = ActiveDestination.GroupChatRoom(groupId)
                                                }
                                            }
                                        },
                                        onJoinGroup = { group ->
                                            chatViewModel.joinPublicGroup(group) {
                                                destination = ActiveDestination.GroupChatRoom(group.id)
                                            }
                                        },
                                    )

                                    BottomTab.SETTINGS -> SettingsTab(
                                        myProfile = myProfile,
                                        onOpenProfile = { destination = ActiveDestination.ProfileEditor },
                                        onToggleDarkMode = { enabled ->
                                            chatViewModel.updateSettings(
                                                darkModeEnabled = enabled,
                                                notificationsEnabled = myProfile?.notificationsEnabled ?: true,
                                                discoverable = myProfile?.discoverable ?: true,
                                            )
                                        },
                                        onToggleNotifications = { enabled ->
                                            chatViewModel.updateSettings(
                                                darkModeEnabled = myProfile?.darkModeEnabled ?: false,
                                                notificationsEnabled = enabled,
                                                discoverable = myProfile?.discoverable ?: true,
                                            )
                                        },
                                        onToggleDiscoverable = { enabled ->
                                            chatViewModel.updateSettings(
                                                darkModeEnabled = myProfile?.darkModeEnabled ?: false,
                                                notificationsEnabled = myProfile?.notificationsEnabled ?: true,
                                                discoverable = enabled,
                                            )
                                        },
                                        onSignOut = {
                                            signOut(credentialManager, scope)
                                        },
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
