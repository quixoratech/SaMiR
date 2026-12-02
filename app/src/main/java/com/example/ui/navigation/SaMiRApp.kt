package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.AppVisibilityTracker
import com.example.core.NotificationHelper
import com.example.data.local.AppPreferences
import com.example.data.local.SettingsDataStore
import com.example.data.model.CallSession
import com.example.data.repository.AiRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.CallRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.StatusRepository
import com.example.data.repository.authStateFlow
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChatsHomeScreen
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.ExploreContactsScreen
import com.example.ui.screens.GlobalSearchScreen
import com.example.ui.screens.GroupChannelInfoScreen
import com.example.ui.screens.LockScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoriesScreen
import com.example.ui.screens.VideoCallScreen
import com.example.viewmodel.AiAssistantViewModel
import com.example.viewmodel.CallViewModel
import com.example.viewmodel.ConversationViewModel
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.SettingsViewModel
import com.example.viewmodel.StoriesViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import androidx.compose.material3.SnackbarResult

private data class NavTab(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun SaMiRApp(
    appPreferences: AppPreferences,
    settingsDataStore: SettingsDataStore,
    sharedTextFromIntent: String?,
    onConsumeSharedText: () -> Unit,
    pendingCallIdFromIntent: String? = null,
    pendingAnswerCallFromIntent: Boolean = false,
    onConsumeCallIntent: () -> Unit = {},
    pendingConvIdFromIntent: String? = null,
    onConsumeConvIntent: () -> Unit = {},
    isInPipMode: Boolean
) {
    val context = LocalContext.current.applicationContext
    val authRepo = remember { AuthRepository(context) }
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    if (currentUser == null) {
        AuthScreen(
            authRepo = authRepo,
            onAuthSuccess = { /* authStateFlow automatically transitions into the authenticated shell */ }
        )
        return
    }

    val uid = currentUser!!.uid
    key(uid) {
        AuthenticatedShell(
            uid = uid,
            authRepo = authRepo,
            settingsDataStore = settingsDataStore,
            appPreferences = appPreferences,
            sharedTextFromIntent = sharedTextFromIntent,
            onConsumeSharedText = onConsumeSharedText,
            pendingCallIdFromIntent = pendingCallIdFromIntent,
            pendingAnswerCallFromIntent = pendingAnswerCallFromIntent,
            onConsumeCallIntent = onConsumeCallIntent,
            pendingConvIdFromIntent = pendingConvIdFromIntent,
            onConsumeConvIntent = onConsumeConvIntent,
            isInPipMode = isInPipMode
        )
    }
}

@Composable
private fun AuthenticatedShell(
    uid: String,
    authRepo: AuthRepository,
    settingsDataStore: SettingsDataStore,
    appPreferences: AppPreferences,
    sharedTextFromIntent: String?,
    onConsumeSharedText: () -> Unit,
    pendingCallIdFromIntent: String?,
    pendingAnswerCallFromIntent: Boolean,
    onConsumeCallIntent: () -> Unit,
    pendingConvIdFromIntent: String?,
    onConsumeConvIntent: () -> Unit,
    isInPipMode: Boolean
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val chatRepo = remember(uid) { ChatRepository(appContext) }
    val statusRepo = remember(uid) { StatusRepository(appContext) }
    val callRepo = remember(uid) { CallRepository(appContext) }
    val aiRepo = remember { AiRepository() }

    val mainVm: MainViewModel = viewModel(
        key = "main_$uid",
        factory = simpleFactory { MainViewModel(authRepo, chatRepo, callRepo, uid, appContext) }
    )
    val storiesVm: StoriesViewModel = viewModel(
        key = "stories_$uid",
        factory = simpleFactory { StoriesViewModel(statusRepo, chatRepo, uid, appContext) }
    )
    val callVm: CallViewModel = viewModel(
        key = "calls_$uid",
        factory = simpleFactory { CallViewModel(callRepo, uid, appContext) }
    )
    val settingsVm: SettingsViewModel = viewModel(
        key = "settings_$uid",
        factory = simpleFactory { SettingsViewModel(settingsDataStore, authRepo, chatRepo, uid) }
    )
    val aiVm: AiAssistantViewModel = viewModel(
        key = "ai_$uid",
        factory = simpleFactory { AiAssistantViewModel(aiRepo) }
    )

    var appUnlocked by remember(uid, appPreferences.appLockEnabled) {
        mutableStateOf(!appPreferences.appLockEnabled)
    }
    var pendingLockedConvId by remember { mutableStateOf<String?>(null) }

    val publicProfile by mainVm.publicProfile.collectAsStateWithLifecycle()
    val privateVault by mainVm.privateVault.collectAsStateWithLifecycle()
    val conversationsState by mainVm.conversationsState.collectAsStateWithLifecycle()
    val contacts by mainVm.contacts.collectAsStateWithLifecycle()
    val savedNotes by mainVm.savedNotes.collectAsStateWithLifecycle()
    val selectedFolder by mainVm.selectedFolder.collectAsStateWithLifecycle()
    val isOnlineNetwork by mainVm.isOnlineNetwork.collectAsStateWithLifecycle()
    val lookupResult by mainVm.lookupResult.collectAsStateWithLifecycle()
    val statusBanner by mainVm.statusBanner.collectAsStateWithLifecycle()

    val statusesState by storiesVm.statusesState.collectAsStateWithLifecycle()
    val storiesMessage by storiesVm.message.collectAsStateWithLifecycle()

    val callsHistory by callVm.allCalls.collectAsStateWithLifecycle()
    val activeCall by callVm.activeCall.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var pendingAutoAcceptSession by remember { mutableStateOf<CallSession?>(null) }
    val answerCallPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val session = pendingAutoAcceptSession
        pendingAutoAcceptSession = null
        if (session != null && grants[Manifest.permission.RECORD_AUDIO] == true) {
            callVm.acceptIncomingCall(session)
        }
    }

    // Request POST_NOTIFICATIONS permission on Android 13+
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* optional notification permission handled gracefully */ }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(uid, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    scope.launch { authRepo.updateOnlinePresence(uid, true) }
                }
                Lifecycle.Event.ON_STOP -> {
                    scope.launch(NonCancellable) { authRepo.updateOnlinePresence(uid, false) }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        NotificationHelper.ensureChannels(appContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(statusBanner) {
        if (!statusBanner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusBanner!!)
            mainVm.clearBanner()
        }
    }
    LaunchedEffect(storiesMessage) {
        if (!storiesMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(storiesMessage!!)
            storiesVm.clearMessage()
        }
    }

    // Watch incoming ringing WebRTC calls in foreground
    val incomingRinging = remember(callsHistory, uid) {
        callsHistory.firstOrNull { it.status == "ringing" && it.callerUid != uid }
    }
    LaunchedEffect(incomingRinging?.id) {
        if (incomingRinging != null) {
            callVm.showIncomingCall(incomingRinging)
        }
    }

    // Handle notification Answer or Open Incoming Call Screen intent
    var intentResolvedSession by remember { mutableStateOf<CallSession?>(null) }
    LaunchedEffect(pendingCallIdFromIntent, pendingAnswerCallFromIntent) {
        val callId = pendingCallIdFromIntent ?: return@LaunchedEffect
        val session = callsHistory.firstOrNull { it.id == callId } ?: callRepo.getCallById(callId)
        if (session != null && session.status == "ringing") {
            intentResolvedSession = session
            callVm.showIncomingCall(session)
            if (pendingAnswerCallFromIntent) {
                val isVideo = session.callType.contains("video", ignoreCase = true)
                val hasAudio = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                val hasCam = !isVideo || ContextCompat.checkSelfPermission(appContext, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (hasAudio && hasCam) {
                    callVm.acceptIncomingCall(session)
                } else {
                    pendingAutoAcceptSession = session
                    val perms = if (isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                    else arrayOf(Manifest.permission.RECORD_AUDIO)
                    answerCallPermLauncher.launch(perms)
                }
            }
        }
        onConsumeCallIntent()
    }

    // Share Sheet banner hint
    LaunchedEffect(sharedTextFromIntent) {
        if (!sharedTextFromIntent.isNullOrBlank()) {
            mainVm.showBanner("Open any chat to paste & send your shared content")
        }
    }

    if (!appUnlocked && appPreferences.appLockEnabled) {
        LockScreen(
            title = "SaMiR App Locked",
            pinHash = appPreferences.pinHash,
            biometricEnabled = appPreferences.biometricEnabled,
            onUnlocked = { appUnlocked = true }
        )
        return
    }

    if (pendingLockedConvId != null) {
        LockScreen(
            title = "Locked Chat",
            pinHash = appPreferences.pinHash,
            biometricEnabled = appPreferences.biometricEnabled,
            onUnlocked = {
                val targetId = pendingLockedConvId!!
                pendingLockedConvId = null
                navController.navigate(ConversationRoute(targetId))
            }
        )
        return
    }

    val allConversations = (conversationsState as? UiState.Success)?.data.orEmpty()
    val allStatuses = (statusesState as? UiState.Success)?.data.orEmpty()
    val lockedChatIds = privateVault?.lockedChatIds.orEmpty()

    fun openChatSafely(convId: String, onDirectWideSelect: ((String) -> Unit)? = null) {
        NotificationHelper.cancelMessageNotification(appContext, convId)
        if (convId in lockedChatIds) {
            pendingLockedConvId = convId
        } else if (onDirectWideSelect != null) {
            onDirectWideSelect(convId)
        } else {
            navController.navigate(ConversationRoute(convId))
        }
    }

    LaunchedEffect(pendingConvIdFromIntent) {
        val convId = pendingConvIdFromIntent ?: return@LaunchedEffect
        openChatSafely(convId)
        onConsumeConvIntent()
    }

    val tabs = remember {
        listOf(
            NavTab(ChatsHomeRoute, "Chats", Icons.Default.Forum, "tab_chats"),
            NavTab(StoriesRoute, "Status", Icons.Default.RadioButtonChecked, "tab_stories"),
            NavTab(CallsRoute, "Calls", Icons.Default.Call, "tab_calls"),
            NavTab(ExploreRoute, "Contacts", Icons.Default.Explore, "tab_explore"),
            NavTab(SettingsRoute, "Settings", Icons.Default.Settings, "tab_settings")
        )
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val isTopLevelTab = currentDest == null ||
        currentDest.hasRoute<ChatsHomeRoute>() ||
        currentDest.hasRoute<StoriesRoute>() ||
        currentDest.hasRoute<CallsRoute>() ||
        currentDest.hasRoute<ExploreRoute>() ||
        currentDest.hasRoute<SettingsRoute>()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp
        var wideSelectedConvId by remember { mutableStateOf<String?>(null) }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isExpanded && isTopLevelTab) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is ChatsHomeRoute -> currentDest?.hasRoute<ChatsHomeRoute>() == true
                                is StoriesRoute -> currentDest?.hasRoute<StoriesRoute>() == true
                                is CallsRoute -> currentDest?.hasRoute<CallsRoute>() == true
                                is ExploreRoute -> currentDest?.hasRoute<ExploreRoute>() == true
                                is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(ChatsHomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpanded && isTopLevelTab) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = when (tab.route) {
                                is ChatsHomeRoute -> currentDest?.hasRoute<ChatsHomeRoute>() == true
                                is StoriesRoute -> currentDest?.hasRoute<StoriesRoute>() == true
                                is CallsRoute -> currentDest?.hasRoute<CallsRoute>() == true
                                is ExploreRoute -> currentDest?.hasRoute<ExploreRoute>() == true
                                is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(ChatsHomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ChatsHomeRoute,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    composable<ChatsHomeRoute> {
                        if (isExpanded) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                ChatsHomeScreen(
                                    conversationsState = conversationsState,
                                    privateVault = privateVault,
                                    contacts = contacts,
                                    selectedFolder = selectedFolder,
                                    isOnlineNetwork = isOnlineNetwork,
                                    currentUserId = uid,
                                    onSelectFolder = mainVm::selectFolder,
                                    onOpenConversation = { cid ->
                                        openChatSafely(cid) { wideSelectedConvId = it }
                                    },
                                    onOpenGlobalSearch = { navController.navigate(GlobalSearchRoute) },
                                    onOpenAiAssistant = { navController.navigate(AiAssistantRoute) },
                                    onCreateGroupOrChannel = { type, vis, title, desc, members, photoUri ->
                                        mainVm.createGroupOrChannel(type, vis, title, desc, members, photoUri) { cid ->
                                            wideSelectedConvId = cid
                                        }
                                    },
                                    onJoinInviteCode = { code ->
                                        mainVm.joinByInviteCode(code) { wideSelectedConvId = it }
                                    },
                                    onToggleChatFlag = mainVm::toggleChatFlag,
                                    onSwipeArchiveChat = { conv, archive ->
                                        mainVm.toggleChatFlag("archivedChatIds", conv.id, !archive)
                                        scope.launch {
                                            val res = snackbarHostState.showSnackbar(
                                                message = if (archive) "Archived '${conv.title}'" else "Restored '${conv.title}'",
                                                actionLabel = "Undo"
                                            )
                                            if (res == SnackbarResult.ActionPerformed) {
                                                mainVm.toggleChatFlag("archivedChatIds", conv.id, archive)
                                            }
                                        }
                                    },
                                    onOpenContactsTab = { navController.navigate(ExploreRoute) },
                                    statuses = allStatuses,
                                    onOpenStoriesTab = {
                                        navController.navigate(StoriesRoute) {
                                            popUpTo(ChatsHomeRoute) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    modifier = Modifier.weight(0.42f)
                                )
                                Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                                    val activeCid = wideSelectedConvId ?: allConversations.firstOrNull()?.id
                                    if (activeCid != null) {
                                        DisposableEffect(activeCid) {
                                            AppVisibilityTracker.activeConversationId = activeCid
                                            NotificationHelper.cancelMessageNotification(appContext, activeCid)
                                            onDispose {
                                                if (AppVisibilityTracker.activeConversationId == activeCid) {
                                                    AppVisibilityTracker.activeConversationId = null
                                                }
                                            }
                                        }
                                        val convVm: ConversationViewModel = viewModel(
                                            key = "conv_${uid}_$activeCid",
                                            factory = simpleFactory {
                                                ConversationViewModel(activeCid, uid, chatRepo, authRepo, aiRepo, appContext)
                                            }
                                        )
                                        LaunchedEffect(sharedTextFromIntent, activeCid) {
                                            if (!sharedTextFromIntent.isNullOrBlank()) {
                                                convVm.onDraftChanged(sharedTextFromIntent)
                                                onConsumeSharedText()
                                            }
                                        }
                                        ConversationScreen(
                                            viewModel = convVm,
                                            currentUserId = uid,
                                            currentProfile = publicProfile,
                                            allConversations = allConversations,
                                            originalQualityMedia = appPreferences.originalQualityMedia,
                                            bubbleCornerDp = appPreferences.bubbleCornerDp,
                                            onBack = { wideSelectedConvId = null },
                                            onOpenGroupInfo = { navController.navigate(GroupInfoRoute(it)) },
                                            onStartCall = { peers, name, type ->
                                                callVm.startOutgoingCall(
                                                    callerName = publicProfile?.displayName ?: "SaMiR User",
                                                    peerUids = peers,
                                                    peerDisplayName = name,
                                                    callType = type
                                                )
                                            }
                                        )
                                    } else {
                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                            Text("Select a conversation to start messaging", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        } else {
                            ChatsHomeScreen(
                                conversationsState = conversationsState,
                                privateVault = privateVault,
                                contacts = contacts,
                                selectedFolder = selectedFolder,
                                isOnlineNetwork = isOnlineNetwork,
                                currentUserId = uid,
                                onSelectFolder = mainVm::selectFolder,
                                onOpenConversation = { cid -> openChatSafely(cid) },
                                onOpenGlobalSearch = { navController.navigate(GlobalSearchRoute) },
                                onOpenAiAssistant = { navController.navigate(AiAssistantRoute) },
                                onCreateGroupOrChannel = { type, vis, title, desc, members, photoUri ->
                                    mainVm.createGroupOrChannel(type, vis, title, desc, members, photoUri) { cid ->
                                        navController.navigate(ConversationRoute(cid))
                                    }
                                },
                                onJoinInviteCode = { code ->
                                    mainVm.joinByInviteCode(code) { cid ->
                                        navController.navigate(ConversationRoute(cid))
                                    }
                                },
                                onToggleChatFlag = mainVm::toggleChatFlag,
                                onSwipeArchiveChat = { conv, archive ->
                                    mainVm.toggleChatFlag("archivedChatIds", conv.id, !archive)
                                    scope.launch {
                                        val res = snackbarHostState.showSnackbar(
                                            message = if (archive) "Archived '${conv.title}'" else "Restored '${conv.title}'",
                                            actionLabel = "Undo"
                                        )
                                        if (res == SnackbarResult.ActionPerformed) {
                                            mainVm.toggleChatFlag("archivedChatIds", conv.id, archive)
                                        }
                                    }
                                },
                                onOpenContactsTab = { navController.navigate(ExploreRoute) },
                                statuses = allStatuses,
                                onOpenStoriesTab = {
                                    navController.navigate(StoriesRoute) {
                                        popUpTo(ChatsHomeRoute) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                    }

                    composable<StoriesRoute> {
                        StoriesScreen(
                            statusesState = statusesState,
                            currentUser = publicProfile,
                            contacts = contacts,
                            currentUserId = uid,
                            onPublishText = { text, caption, bgHex, priv, aud ->
                                storiesVm.publishTextStatus(
                                    authorName = publicProfile?.displayName ?: "SaMiR User",
                                    avatarColor = publicProfile?.avatarColor ?: 0L,
                                    text = text,
                                    caption = caption,
                                    bgHex = bgHex,
                                    privacyMode = priv,
                                    audienceUids = aud
                                )
                            },
                            onPublishImage = { uri, caption, priv, aud ->
                                storiesVm.publishImageStatus(
                                    authorName = publicProfile?.displayName ?: "SaMiR User",
                                    avatarColor = publicProfile?.avatarColor ?: 0L,
                                    uri = uri,
                                    caption = caption,
                                    privacyMode = priv,
                                    audienceUids = aud
                                )
                            },
                            onPublishVoice = { b64, dur, caption, priv, aud ->
                                storiesVm.publishVoiceStatus(
                                    authorName = publicProfile?.displayName ?: "SaMiR User",
                                    avatarColor = publicProfile?.avatarColor ?: 0L,
                                    base64Audio = b64,
                                    durationSec = dur,
                                    caption = caption,
                                    privacyMode = priv,
                                    audienceUids = aud
                                )
                            },
                            onMarkViewed = storiesVm::markViewed,
                            onReact = storiesVm::react,
                            onArchive = storiesVm::archiveStatus,
                            onDelete = storiesVm::deleteStatus,
                            onReplyToStatus = { st, reply ->
                                storiesVm.replyToStatus(st, reply, publicProfile?.displayName ?: "SaMiR User")
                            }
                        )
                    }

                    composable<CallsRoute> {
                        CallsScreen(
                            calls = callsHistory,
                            contacts = contacts,
                            groups = allConversations.filter { it.type == "group" },
                            currentUserId = uid,
                            onStartCall = { peers, name, type ->
                                callVm.startOutgoingCall(
                                    callerName = publicProfile?.displayName ?: "SaMiR User",
                                    peerUids = peers,
                                    peerDisplayName = name,
                                    callType = type
                                )
                            }
                        )
                    }

                    composable<ExploreRoute> {
                        ExploreContactsScreen(
                            profile = publicProfile,
                            privateVault = privateVault,
                            contacts = contacts,
                            savedNotes = savedNotes,
                            lookupResult = lookupResult,
                            onSearchFriend = mainVm::searchFriendByGmailOrHandle,
                            onAddAndChat = { peer ->
                                mainVm.addContactAndOpenChat(peer) { cid -> openChatSafely(cid) }
                            },
                            onOpenContactChat = { contact ->
                                mainVm.openDirectChatWithContact(contact) { cid -> openChatSafely(cid) }
                            },
                            onJoinInvite = { code ->
                                mainVm.joinByInviteCode(code) { cid -> openChatSafely(cid) }
                            },
                            onSaveNote = { title, content -> mainVm.saveNote(title, content) },
                            onDeleteNote = mainVm::deleteNote,
                            onOpenAiAssistant = { navController.navigate(AiAssistantRoute) },
                            onUnblockUser = { peerUid -> mainVm.blockUser(peerUid, currentlyBlocked = true) }
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            viewModel = settingsVm,
                            profile = publicProfile,
                            privateVault = privateVault,
                            onSignOut = {
                                authRepo.signOut(credentialManager, scope)
                            }
                        )
                    }

                    composable<ConversationRoute> { entry ->
                        val route = entry.toRoute<ConversationRoute>()
                        DisposableEffect(route.convId) {
                            AppVisibilityTracker.activeConversationId = route.convId
                            NotificationHelper.cancelMessageNotification(appContext, route.convId)
                            onDispose {
                                if (AppVisibilityTracker.activeConversationId == route.convId) {
                                    AppVisibilityTracker.activeConversationId = null
                                }
                            }
                        }
                        val convVm: ConversationViewModel = viewModel(
                            key = "conv_${uid}_${route.convId}",
                            factory = simpleFactory {
                                ConversationViewModel(route.convId, uid, chatRepo, authRepo, aiRepo, appContext)
                            }
                        )
                        LaunchedEffect(sharedTextFromIntent) {
                            if (!sharedTextFromIntent.isNullOrBlank()) {
                                convVm.onDraftChanged(sharedTextFromIntent)
                                onConsumeSharedText()
                            }
                        }
                        ConversationScreen(
                            viewModel = convVm,
                            currentUserId = uid,
                            currentProfile = publicProfile,
                            allConversations = allConversations,
                            originalQualityMedia = appPreferences.originalQualityMedia,
                            bubbleCornerDp = appPreferences.bubbleCornerDp,
                            onBack = { navController.popBackStack() },
                            onOpenGroupInfo = { cid -> navController.navigate(GroupInfoRoute(cid)) },
                            onStartCall = { peers, name, type ->
                                callVm.startOutgoingCall(
                                    callerName = publicProfile?.displayName ?: "SaMiR User",
                                    peerUids = peers,
                                    peerDisplayName = name,
                                    callType = type
                                )
                            }
                        )
                    }

                    composable<GroupInfoRoute> { entry ->
                        val route = entry.toRoute<GroupInfoRoute>()
                        val convVm: ConversationViewModel = viewModel(
                            key = "conv_${uid}_${route.convId}",
                            factory = simpleFactory {
                                ConversationViewModel(route.convId, uid, chatRepo, authRepo, aiRepo, appContext)
                            }
                        )
                        GroupChannelInfoScreen(
                            viewModel = convVm,
                            currentUserId = uid,
                            onBack = { navController.popBackStack() },
                            onReportRoom = { roomId ->
                                mainVm.reportAbuse(null, roomId, "User reported inappropriate content")
                            }
                        )
                    }

                    composable<GlobalSearchRoute> {
                        GlobalSearchScreen(
                            conversations = allConversations,
                            lookupResult = lookupResult,
                            recentSearches = privateVault?.recentSearches.orEmpty(),
                            onSearchUser = mainVm::searchFriendByGmailOrHandle,
                            onOpenConversation = { cid -> openChatSafely(cid) },
                            onAddAndChat = { peer ->
                                mainVm.addContactAndOpenChat(peer) { cid -> openChatSafely(cid) }
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<AiAssistantRoute> {
                        AiAssistantScreen(
                            viewModel = aiVm,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }

        if (activeCall != null) {
            VideoCallScreen(
                callViewModel = callVm,
                incomingSession = incomingRinging ?: intentResolvedSession,
                isInPipMode = isInPipMode
            )
        }
    }
}

private inline fun <reified VM : ViewModel> simpleFactory(crossinline creator: () -> VM): ViewModelProvider.Factory {
    return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = creator() as T
    }
}
