package com.studio.antiinsta

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity

class BlockedActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_blocked)

        val blockedPkg = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE) ?: "com.instagram.android"
        val rule = ScheduleManager.getRuleForPackage(this, blockedPkg)

        val tvNextWindowInfo = findViewById<TextView>(R.id.tvNextWindowInfo)
        if (rule != null && rule.windows.isNotEmpty()) {
            val formattedWindows = rule.windows.joinToString("  •  ") { it.formatRange() }
            tvNextWindowInfo.text = "Active window: $formattedWindows"
        } else {
            tvNextWindowInfo.text = "No active time window scheduled"
        }

        findViewById<Button>(R.id.btnGoHome).setOnClickListener {
            goToHomeScreen()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goToHomeScreen()
            }
        })
    }

    private fun goToHomeScreen() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }
}
