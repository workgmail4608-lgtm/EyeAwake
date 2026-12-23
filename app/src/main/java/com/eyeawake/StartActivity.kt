package com.eyeawake

import android.app.Activity
import android.content.Intent
import android.os.Bundle

class StartActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val service = Intent(this, EyeService::class.java)
            .setAction(EyeService.ACTION_SET_ENABLED)
            .putExtra(EyeService.EXTRA_ENABLED, true)
        if (intent.getBooleanExtra("stop", false)) stopService(service)
        else startForegroundService(service)
        finish()
    }
}
