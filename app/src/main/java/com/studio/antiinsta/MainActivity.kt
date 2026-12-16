package com.studio.antiinsta

import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var tvServiceBadge: TextView
    private lateinit var cardPermission: LinearLayout
    private lateinit var cardCooldown: LinearLayout
    private lateinit var tvCooldownTimer: TextView
    private lateinit var appsContainer: LinearLayout

    private val uiHandler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateCooldownBanner()
            uiHandler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvServiceBadge = findViewById(R.id.tvServiceBadge)
        cardPermission = findViewById(R.id.cardPermission)
        cardCooldown = findViewById(R.id.cardCooldown)
        tvCooldownTimer = findViewById(R.id.tvCooldownTimer)
        appsContainer = findViewById(R.id.appsContainer)

        findViewById<Button>(R.id.btnEnablePermission).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btnAddApp).setOnClickListener {
            showAppPickerDialog()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        renderAppCards()
        uiHandler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        uiHandler.removeCallbacks(ticker)
    }

    private fun refreshPermissionStatus() {
        val enabled = isAccessibilityServiceEnabled(this, AppBlockerAccessibilityService::class.java)
        if (enabled) {
            cardPermission.visibility = View.GONE
            tvServiceBadge.text = "Active"
            tvServiceBadge.setBackgroundResource(R.drawable.bg_pill_mint)
            tvServiceBadge.setTextColor(ContextCompat.getColor(this, R.color.pastel_sage_dark))
        } else {
            cardPermission.visibility = View.VISIBLE
            tvServiceBadge.text = "Setup Needed"
            tvServiceBadge.setBackgroundResource(R.drawable.bg_pill_peach)
            tvServiceBadge.setTextColor(ContextCompat.getColor(this, R.color.pastel_peach_text))
        }
    }

    private fun updateCooldownBanner() {
        val remainingMs = ScheduleManager.getRemainingCooldownMillis(this)
        if (remainingMs > 0L) {
            cardCooldown.visibility = View.VISIBLE
            val totalSeconds = remainingMs / 1000L
            val mins = totalSeconds / 60L
            val secs = totalSeconds % 60L
            tvCooldownTimer.text = String.format(Locale.US, "Activates in %dm %02ds", mins, secs)
        } else {
            if (cardCooldown.visibility == View.VISIBLE) {
                cardCooldown.visibility = View.GONE
                renderAppCards()
            }
        }
    }

    private fun renderAppCards() {
        appsContainer.removeAllViews()
        val rules = ScheduleManager.getEditableRules(this)
        val inflater = LayoutInflater.from(this)

        for ((appIndex, rule) in rules.withIndex()) {
            val card = inflater.inflate(R.layout.item_managed_app, appsContainer, false)
            val tvAppName = card.findViewById<TextView>(R.id.tvAppName)
            val tvPackageName = card.findViewById<TextView>(R.id.tvPackageName)
            val tvAppStatus = card.findViewById<TextView>(R.id.tvAppStatus)
            val windowsList = card.findViewById<LinearLayout>(R.id.windowsList)
            val btnAddWindow = card.findViewById<Button>(R.id.btnAddWindow)
            val btnRemoveApp = card.findViewById<Button>(R.id.btnRemoveApp)

            tvAppName.text = rule.appLabel
            tvPackageName.text = rule.packageName

            val allowedNow = ScheduleManager.isAppCurrentlyAllowed(this, rule.packageName)
            if (allowedNow) {
                tvAppStatus.text = "Open Now"
                tvAppStatus.setBackgroundResource(R.drawable.bg_pill_mint)
                tvAppStatus.setTextColor(ContextCompat.getColor(this, R.color.pastel_sage_dark))
            } else {
                tvAppStatus.text = "Locked Now"
                tvAppStatus.setBackgroundResource(R.drawable.bg_pill_peach)
                tvAppStatus.setTextColor(ContextCompat.getColor(this, R.color.pastel_peach_text))
            }

            // Render each time window
            for ((winIndex, window) in rule.windows.withIndex()) {
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(28, 22, 28, 22)
                    setBackgroundResource(R.drawable.bg_pill_mint)
                    val lp = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    lp.bottomMargin = 16
                    layoutParams = lp
                }

                val tvTime = TextView(this).apply {
                    text = window.formatRange()
                    textSize = 15f
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_charcoal))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val tvEdit = TextView(this).apply {
                    text = "Edit"
                    textSize = 13f
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.pastel_sage_dark))
                    setPadding(16, 4, 16, 4)
                    setOnClickListener {
                        pickTimeRange(window.startMinutes, window.endMinutes) { newStart, newEnd ->
                            val updated = ScheduleManager.getEditableRules(this@MainActivity)
                            updated[appIndex].windows[winIndex] = TimeWindow(newStart, newEnd)
                            ScheduleManager.queueRuleUpdate(this@MainActivity, updated)
                            renderAppCards()
                            updateCooldownBanner()
                            Toast.makeText(
                                this@MainActivity,
                                "Change queued — takes effect in 30 minutes",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }

                row.addView(tvTime)
                row.addView(tvEdit)

                if (rule.windows.size > 1) {
                    val tvDelete = TextView(this).apply {
                        text = "✕"
                        textSize = 14f
                        setTextColor(ContextCompat.getColor(this@MainActivity, R.color.pastel_peach_text))
                        setPadding(16, 4, 4, 4)
                        setOnClickListener {
                            val updated = ScheduleManager.getEditableRules(this@MainActivity)
                            updated[appIndex].windows.removeAt(winIndex)
                            ScheduleManager.queueRuleUpdate(this@MainActivity, updated)
                            renderAppCards()
                            updateCooldownBanner()
                            Toast.makeText(
                                this@MainActivity,
                                "Window removal queued (30 min delay)",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    row.addView(tvDelete)
                }

                windowsList.addView(row)
            }

            btnAddWindow.setOnClickListener {
                // Default suggested second window: 9:00 AM - 10:00 AM
                pickTimeRange(9 * 60, 10 * 60) { newStart, newEnd ->
                    val updated = ScheduleManager.getEditableRules(this)
                    updated[appIndex].windows.add(TimeWindow(newStart, newEnd))
                    ScheduleManager.queueRuleUpdate(this, updated)
                    renderAppCards()
                    updateCooldownBanner()
                    Toast.makeText(
                        this,
                        "New window queued — activates in 30 minutes",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            // Allow removing extra apps (keep Instagram protected as primary unless user adds others)
            if (rule.packageName != "com.instagram.android") {
                btnRemoveApp.visibility = View.VISIBLE
                btnRemoveApp.setOnClickListener {
                    val updated = ScheduleManager.getEditableRules(this)
                    updated.removeAt(appIndex)
                    ScheduleManager.queueRuleUpdate(this, updated)
                    renderAppCards()
                    updateCooldownBanner()
                }
            }

            appsContainer.addView(card)
        }
    }

    private fun pickTimeRange(
        initialStart: Int,
        initialEnd: Int,
        onRangePicked: (Int, Int) -> Unit
    ) {
        TimePickerDialog(
            this,
            { _, startHour, startMin ->
                val startTotal = startHour * 60 + startMin
                TimePickerDialog(
                    this,
                    { _, endHour, endMin ->
                        val endTotal = endHour * 60 + endMin
                        if (startTotal == endTotal) {
                            Toast.makeText(this, "Start and end time cannot be the same", Toast.LENGTH_SHORT).show()
                        } else {
                            onRangePicked(startTotal, endTotal)
                        }
                    },
                    initialEnd / 60,
                    initialEnd % 60,
                    false
                ).apply {
                    setTitle("Select End Time")
                    show()
                }
            },
            initialStart / 60,
            initialStart % 60,
            false
        ).apply {
            setTitle("Select Start Time")
            show()
        }
    }

    private fun showAppPickerDialog() {
        val pm = packageManager
        val existingPackages = ScheduleManager.getEditableRules(this).map { it.packageName }.toSet()

        val installedApps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { appInfo ->
                (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0 &&
                        appInfo.packageName != packageName &&
                        !existingPackages.contains(appInfo.packageName)
            }
            .map { appInfo ->
                val label = pm.getApplicationLabel(appInfo).toString()
                Pair(label, appInfo.packageName)
            }
            .sortedBy { it.first.lowercase(Locale.US) }

        if (installedApps.isEmpty()) {
            Toast.makeText(this, "No additional user apps found", Toast.LENGTH_SHORT).show()
            return
        }

        val labels = installedApps.map { it.first }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Choose App to Control")
            .setItems(labels) { _, which ->
                val selected = installedApps[which]
                pickTimeRange(17 * 60 + 15, 20 * 60 + 15) { startMin, endMin ->
                    val updated = ScheduleManager.getEditableRules(this)
                    updated.add(
                        ManagedAppRule(
                            packageName = selected.second,
                            appLabel = selected.first,
                            windows = mutableListOf(TimeWindow(startMin, endMin))
                        )
                    )
                    ScheduleManager.queueRuleUpdate(this, updated)
                    renderAppCards()
                    updateCooldownBanner()
                    Toast.makeText(
                        this,
                        "${selected.first} queued — rules activate in 30 minutes",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun isAccessibilityServiceEnabled(context: Context, service: Class<*>): Boolean {
        val expectedComponent = ComponentName(context, service)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentName = ComponentName.unflattenFromString(splitter.next())
            if (componentName != null && componentName == expectedComponent) {
                return true
            }
        }
        return false
    }
}
