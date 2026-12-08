package com.example.hrmonitor.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.hrmonitor.di.AppContainer
import com.example.hrmonitor.domain.HeartRateState
import com.example.hrmonitor.ui.*
import com.example.hrmonitor.ui.chat.ChatScreen
import com.example.hrmonitor.ui.chat.ChatViewModel
import com.example.hrmonitor.ui.components.AmbientBackground
import com.example.hrmonitor.ui.components.glass
import com.example.hrmonitor.ui.dashboard.DashboardScreen
import com.example.hrmonitor.ui.dashboard.DashboardViewModel
import com.example.hrmonitor.ui.friends.FriendsScreen
import com.example.hrmonitor.ui.friends.FriendsViewModel
import com.example.hrmonitor.ui.journal.JournalScreen
import com.example.hrmonitor.ui.journal.JournalViewModel
import com.example.hrmonitor.ui.profile.ProfileScreen
import com.example.hrmonitor.ui.profile.ProfileViewModel
import com.example.hrmonitor.ui.recap.RecapScreen
import com.example.hrmonitor.ui.recap.RecapViewModel
import com.example.hrmonitor.ui.theme.Orange
import com.example.hrmonitor.ui.theme.TextSecondary
import com.example.hrmonitor.ui.todo.TodoScreen
import com.example.hrmonitor.ui.todo.TodoViewModel

private enum class Tab(val label: String, val icon: String) {
    Home("Beranda", "🫀"),
    Journal("Jurnal", "📓"),
    Todo("To-do", "✅"),
    Recap("Rekap", "📊"),
    Friends("Teman", "💬")
}

@Composable
fun MainScaffold(container: AppContainer, onSignedOut: () -> Unit) {
    val uid = container.authRepository.currentUserId() ?: "anon"

    val dashVm: DashboardViewModel = viewModel(key = "dash-$uid", factory = dashboardViewModelFactory(container))
    val journalVm: JournalViewModel = viewModel(key = "journal-$uid", factory = journalViewModelFactory(container))
    val todoVm: TodoViewModel = viewModel(key = "todo-$uid", factory = todoViewModelFactory(container))
    val recapVm: RecapViewModel = viewModel(key = "recap-$uid", factory = recapViewModelFactory(container))
    val friendsVm: FriendsViewModel = viewModel(key = "friends-$uid", factory = friendsViewModelFactory(container))

    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var profileSession by rememberSaveable { mutableIntStateOf(0) }
    var chatWith by rememberSaveable { mutableStateOf<String?>(null) }
    val tab = Tab.entries[tabIndex]

    val heartState by dashVm.heartRateState.collectAsStateWithLifecycle()
    val badge by friendsVm.badge.collectAsStateWithLifecycle()
    val friendsUi by friendsVm.ui.collectAsStateWithLifecycle()

    DisposableEffect(uid) {
        friendsVm.start()
        onDispose { friendsVm.stop() }
    }

    LaunchedEffect(tab) {
        when (tab) {
            Tab.Journal -> journalVm.refresh()
            Tab.Todo -> todoVm.refresh()
            Tab.Recap -> recapVm.load()
            Tab.Friends -> friendsVm.refresh()
            Tab.Home -> Unit
        }
    }

    BackHandler(enabled = showProfile) { showProfile = false }
    BackHandler(enabled = !showProfile && chatWith == null && tab != Tab.Home) { tabIndex = 0 }

    val chatFriend = chatWith?.let { id -> friendsUi.rows.firstOrNull { it.userId == id } }

    AmbientBackground(danger = heartState == HeartRateState.DANGER) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    showProfile -> {
                        val profileVm: ProfileViewModel = viewModel(
                            key = "profile-$uid-$profileSession", factory = profileViewModelFactory(container)
                        )
                        ProfileScreen(
                            profileVm,
                            onBack = { showProfile = false },
                            onSignOut = { showProfile = false; dashVm.signOut(onSignedOut) }
                        )
                    }
                    chatFriend != null -> {
                        val chatVm: ChatViewModel = viewModel(
                            key = "chat-$uid-${chatFriend.userId}", factory = chatViewModelFactory(container, chatFriend.userId)
                        )
                        ChatScreen(
                            chatVm, chatFriend,
                            onBack = { chatWith = null },
                            onRemoveFriend = { friendsVm.remove(chatFriend, "Teman dihapus"); chatWith = null }
                        )
                    }
                    else -> when (tab) {
                        Tab.Home -> DashboardScreen(
                            dashVm,
                            onOpenProfile = { profileSession++; showProfile = true },
                            onSignedOut = onSignedOut
                        )
                        Tab.Journal -> JournalScreen(journalVm)
                        Tab.Todo -> TodoScreen(todoVm)
                        Tab.Recap -> RecapScreen(recapVm)
                        Tab.Friends -> FriendsScreen(friendsVm, onOpenChat = { chatWith = it.userId })
                    }
                }
            }

            if (!showProfile && chatFriend == null) {
                BottomBar(tab, badge, onSelect = { tabIndex = it.ordinal })
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Tab, badge: Int, onSelect: (Tab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)
            .glass(CircleShape, .10f).padding(4.dp)
    ) {
        Tab.entries.forEach { t ->
            val on = t == selected
            Column(
                Modifier.weight(1f).height(52.dp)
                    .then(if (on) Modifier.glass(CircleShape, .16f) else Modifier)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(t) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) {
                Box {
                    Text(t.icon, fontSize = 18.sp)
                    if (t == Tab.Friends && badge > 0) {
                        Box(
                            Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-2).dp)
                                .defaultMinSize(minWidth = 14.dp, minHeight = 14.dp)
                                .background(Orange, CircleShape).padding(horizontal = 3.dp),
                            Alignment.Center
                        ) { Text(if (badge > 9) "9+" else badge.toString(), color = Color.Black, fontSize = 9.sp, fontWeight = FontWeight.Bold) }
                    }
                }
                Text(t.label, fontSize = 10.sp, color = if (on) Orange else TextSecondary, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}
