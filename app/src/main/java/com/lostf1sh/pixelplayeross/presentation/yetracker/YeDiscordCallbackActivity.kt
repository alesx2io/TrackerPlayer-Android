package com.lostf1sh.pixelplayeross.presentation.yetracker

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence

/**
 * Ritorno dal dialogo "Autorizza" di Discord (yeplayer-auth://discord/callback?code=...):
 * passa il codice a [YeDiscordPresence] e si chiude, tornando alle impostazioni.
 */
class YeDiscordCallbackActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val data = intent?.data
        if (data == null) {
            finish()
            return
        }
        YeDiscordPresence.handleCallback(this, data) { ok ->
            Toast.makeText(
                applicationContext,
                getString(if (ok) R.string.ye_discord_connected_toast else R.string.ye_discord_failed_toast),
                Toast.LENGTH_SHORT,
            ).show()
        }
        finish()
    }
}
