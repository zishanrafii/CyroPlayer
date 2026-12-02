package com.rafi.cyroplayer

import android.app.Application
import coil.Coil
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import com.rafi.cyroplayer.data.repository.privacy.AppLockRepository
import com.rafi.cyroplayer.data.repository.privacy.FolderLockRepository
import com.rafi.cyroplayer.data.repository.privacy.HiddenFolderRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class CyroPlayerApp : Application() {

    // Hidden-folder set must be in memory before the first library scan filters against it —
    // loaded here rather than lazily inside MediaRepository so there's no first-run race.
    @Inject lateinit var hiddenFolderRepository: HiddenFolderRepository
    @Inject lateinit var folderLockRepository: FolderLockRepository
    @Inject lateinit var appLockRepository: AppLockRepository
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Registering VideoFrameDecoder here means any AsyncImage(model = videoContentUri)
        // anywhere in the app automatically pulls a real frame instead of failing to decode.
        Coil.setImageLoader(
            ImageLoader.Builder(this)
                .components { add(VideoFrameDecoder.Factory()) }
                .build()
        )
        appScope.launch { hiddenFolderRepository.refresh() }
        appScope.launch { folderLockRepository.refresh() }
        appScope.launch { appLockRepository.refresh() }
    }
}
