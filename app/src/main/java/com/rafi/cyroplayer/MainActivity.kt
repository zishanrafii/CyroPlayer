package com.rafi.cyroplayer

import android.app.PictureInPictureParams
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import com.rafi.cyroplayer.playback.PlaybackConnection
import com.rafi.cyroplayer.ui.components.AppLockGate
import com.rafi.cyroplayer.ui.components.PermissionGate
import com.rafi.cyroplayer.ui.navigation.AppNavHost
import com.rafi.cyroplayer.ui.theme.MediaPlayerTheme
import com.rafi.cyroplayer.ui.theme.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    // Same singleton the whole app shares — lets us check "is a video currently playing"
    // without threading that state through the navigation graph just for this one purpose.
    @Inject lateinit var playbackConnection: PlaybackConnection

    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val themeSettings by themeViewModel.settings.collectAsState()
            MediaPlayerTheme(settings = themeSettings) {
                // App Lock (PIN/biometric) gates everything, including the media-permission
                // prompt, so a locked device never reveals "we're about to scan your files"
                // before the person has proven who they are.
                AppLockGate {
                    PermissionGate {
                        AppNavHost()
                    }
                }
            }
        }
    }

    /** Leaving the app (home button, recents) while a video is playing — drop into PiP. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val state = playbackConnection.state.value
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && state.isVideo && state.isPlaying) {
            runCatching {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder()
                        .setAspectRatio(Rational(16, 9))
                        .build()
                )
            }
        }
    }
}
