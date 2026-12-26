package com.example.ui.screens

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.auth.AuthManager
import com.example.data.database.AppDatabase
import com.example.data.repository.CloudSyncRepository
import com.example.feature.discover.DiscoverViewModel
import com.example.ui.viewmodel.CastViewModel
import com.example.ui.viewmodel.ProfileViewModel

@Composable
internal fun rememberMainProfileViewModel(
    castViewModel: CastViewModel
): ProfileViewModel {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val db = remember(application) { AppDatabase.getDatabase(application) }
    val authManager = remember(context) { AuthManager(context) }
    val cloudSyncRepository = remember(application) { CloudSyncRepository.getInstance(application) }

    return viewModel(
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val vm = ProfileViewModel(
                    db = db,
                    authManager = authManager,
                    cloudSyncRepository = cloudSyncRepository,
                    userPrefs = castViewModel.userPrefs,
                    externalLiveRoomFlow = castViewModel.activeLiveRoomForUser
                )
                return requireNotNull(modelClass.cast(vm))
            }
        }
    )
}

@Composable
internal fun rememberMainDiscoverViewModel(): DiscoverViewModel {
    val application = LocalContext.current.applicationContext as Application
    return viewModel(
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return requireNotNull(modelClass.cast(DiscoverViewModel(application)))
            }
        }
    )
}
