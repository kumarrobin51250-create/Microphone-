package com.ultron.micboost

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private var isRunning = false
    private lateinit var tvShizukuStatus: TextView
    private lateinit var btnToggleBoost: Button
    private lateinit var seekGain: SeekBar
    private lateinit var tvGain: TextView
    private lateinit var switchMonitor: Switch
    private lateinit var switchLimiter: Switch

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        updateShizukuStatus()
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Shizuku Connected!", Toast.LENGTH_SHORT).show()
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.RECORD_AUDIO] == true) {
            startBoostService()
        } else {
            Toast.makeText(this, "Mic permission zaroori hai!", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvShizukuStatus = findViewById(R.id.tvShizukuStatus)
        btnToggleBoost = findViewById(R.id.btnToggleBoost)
        seekGain = findViewById(R.id.seekGain)
        tvGain = findViewById(R.id.tvGain)
        switchMonitor = findViewById(R.id.switchMonitor)
        switchLimiter = findViewById(R.id.switchLimiter)

        Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        updateShizukuStatus()

        findViewById<Button>(R.id.btnShizuku).setOnClickListener {
            if (Shizuku.pingBinder()) {
                if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                    Shizuku.requestPermission(1001)
                } else {
                    Toast.makeText(this, "Shizuku already granted", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Pehle Shizuku app start karein", Toast.LENGTH_SHORT).show()
            }
        }

        seekGain.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                tvGain.text = "Boost Gain: +$progress dB"
                MicBoostService.gainDb = progress
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        switchMonitor.setOnCheckedChangeListener { _, isChecked ->
            MicBoostService.monitorToEarphones = isChecked
        }

        switchLimiter.setOnCheckedChangeListener { _, isChecked ->
            MicBoostService.hardLimiter = isChecked
        }

        btnToggleBoost.setOnClickListener {
            if (!isRunning) {
                checkAndStart()
            } else {
                stopService(Intent(this, MicBoostService::class.java))
                isRunning = false
                btnToggleBoost.text = "START VIRTUAL BOOST"
            }
        }
    }

    private fun updateShizukuStatus() {
        val status = when {
            !Shizuku.pingBinder() -> "Shizuku: Not Running (Optional / Start Shizuku App)"
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> "Shizuku: Connected & Ready"
            else -> "Shizuku: Running (Permission Needed)"
        }
        tvShizukuStatus.text = status
    }

    private fun checkAndStart() {
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            startBoostService()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun startBoostService() {
        MicBoostService.gainDb = seekGain.progress
        MicBoostService.monitorToEarphones = switchMonitor.isChecked
        MicBoostService.hardLimiter = switchLimiter.isChecked

        val intent = Intent(this, MicBoostService::class.java)
        ContextCompat.startForegroundService(this, intent)
        isRunning = true
        btnToggleBoost.text = "STOP VIRTUAL BOOST"
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
        super.onDestroy()
    }
}
