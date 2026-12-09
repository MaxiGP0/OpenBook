package io.github.maxigp0.openbook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as OpenBookApplication).container
        setContent {
            OpenBookApp(container)
        }
    }

    override fun onStop() {
        super.onStop()
        val container = (application as OpenBookApplication).container
        val pendingDrafts = container.recoveryInfo.value?.drafts?.isNotEmpty() == true
        if (!pendingDrafts) container.markCleanExitIfSaved()
    }
}
