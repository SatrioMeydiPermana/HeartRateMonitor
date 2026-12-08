package com.example.hrmonitor.ui

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.hrmonitor.di.AppContainer
import com.example.hrmonitor.ui.auth.AuthViewModel
import com.example.hrmonitor.ui.dashboard.DashboardViewModel

fun authViewModelFactory(c: AppContainer) = viewModelFactory {
    initializer { AuthViewModel(c.authRepository) }
}

fun dashboardViewModelFactory(c: AppContainer) = viewModelFactory {
    initializer { DashboardViewModel(
            c.bleRepository, c.authRepository, c.logRepository,
            c.stateClassifier, c.emergencyRepository
        ) }
}

// ---- Fitur V2. Di-key dengan user id (lihat MainScaffold) supaya data tidak bocor antar akun.

fun profileViewModelFactory(c: AppContainer) = viewModelFactory {
    initializer { com.example.hrmonitor.ui.profile.ProfileViewModel(c.authRepository) }
}

fun journalViewModelFactory(c: AppContainer) = viewModelFactory {
    initializer { com.example.hrmonitor.ui.journal.JournalViewModel(c.journalRepository) }
}

fun todoViewModelFactory(c: AppContainer) = viewModelFactory {
    initializer { com.example.hrmonitor.ui.todo.TodoViewModel(c.todoRepository) }
}

fun recapViewModelFactory(c: AppContainer) = viewModelFactory {
    initializer {
        com.example.hrmonitor.ui.recap.RecapViewModel(
            c.recapRepository, c.journalRepository, c.todoRepository, c.exportManager, c.authRepository
        )
    }
}

fun friendsViewModelFactory(c: AppContainer) = viewModelFactory {
    initializer { com.example.hrmonitor.ui.friends.FriendsViewModel(c.socialRepository, c.chatRepository) }
}

fun chatViewModelFactory(c: AppContainer, other: String) = viewModelFactory {
    initializer { com.example.hrmonitor.ui.chat.ChatViewModel(c.chatRepository, c.authRepository, other) }
}
