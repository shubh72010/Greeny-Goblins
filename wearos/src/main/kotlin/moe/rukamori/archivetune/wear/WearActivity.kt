/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.wear.ambient.AmbientLifecycleObserver
import moe.rukamori.archivetune.wear.data.WearModeController
import moe.rukamori.archivetune.wear.ui.WearApp

class WearActivity : ComponentActivity() {
    private var isAmbient by mutableStateOf(false)

    private val ambientObserver by lazy {
        AmbientLifecycleObserver(
            this,
            object : AmbientLifecycleObserver.AmbientLifecycleCallback {
                override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
                    isAmbient = true
                }

                override fun onExitAmbient() {
                    isAmbient = false
                }
            },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(ambientObserver)
        WearModeController.start(this)
        setContent {
            WearApp(isAmbient = isAmbient)
        }
    }

    override fun onStart() {
        super.onStart()
        WearModeController.start(this)
    }

    override fun onDestroy() {
        if (isFinishing) {
            WearModeController.stop(this)
        }
        super.onDestroy()
    }
}
