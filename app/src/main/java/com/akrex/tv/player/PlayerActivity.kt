package com.akrex.tv.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.akrex.tv.ui.theme.AkrexTheme

class PlayerActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        val ids = intent.getStringArrayListExtra(EXTRA_IDS).orEmpty()
        vm.init(id, ids)
        setContent {
            AkrexTheme { PlayerScreen(vm, onBack = { finish() }) }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.onForeground()
    }

    override fun onStop() {
        super.onStop()
        vm.onBackground()
    }

    companion object {
        private const val EXTRA_ID = "channel_id"
        private const val EXTRA_IDS = "channel_ids"

        fun start(context: Context, channelId: String, ids: ArrayList<String>) {
            context.startActivity(
                Intent(context, PlayerActivity::class.java)
                    .putExtra(EXTRA_ID, channelId)
                    .putStringArrayListExtra(EXTRA_IDS, ids)
            )
        }
    }
}
