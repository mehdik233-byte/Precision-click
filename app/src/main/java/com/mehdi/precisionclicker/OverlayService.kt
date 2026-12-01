package com.mehdi.precisionclicker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var controlView: View? = null
    private var targetView: View? = null

    private var targetX = 300
    private var targetY = 600

    private val executor = Executors.newSingleThreadExecutor()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        startInForeground()
        buildTargetView()
        buildControlPanel()
    }

    private fun startInForeground() {
        val channelId = "precision_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Precision Overlay",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Precision Clicker Active")
            .setContentText("Overlay and target are running")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(1001, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1001, notification)
        }
    }

    private fun buildControlPanel() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#CC111827"))
            setPadding(24, 24, 24, 24)
        }

        val title = TextView(this).apply {
            text = "Precision Clicker"
            setTextColor(Color.WHITE)
            textSize = 16f
        }

        val input = EditText(this).apply {
            hint = "HH:mm:ss.SSS"
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            setText(defaultTargetString())
        }

        val status = TextView(this).apply {
            text = "Status: idle"
            setTextColor(Color.YELLOW)
            setPadding(0, 12, 0, 12)
        }

        val armButton = Button(this).apply {
            text = "ARM TARGET"
            setBackgroundColor(Color.parseColor("#10B981"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val targetText = input.text.toString()
                status.text = "Armed for $targetText"
                schedulePreciseClick(targetText, status)
            }
        }

        val closeButton = Button(this).apply {
            text = "CLOSE"
            setBackgroundColor(Color.parseColor("#EF4444"))
            setTextColor(Color.WHITE)
            setOnClickListener { stopSelf() }
        }

        root.addView(title)
        root.addView(input)
        root.addView(armButton)
        root.addView(closeButton)
        root.addView(status)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 80
            y = 140
        }

        setupDrag(root, params)
        controlView = root
        windowManager.addView(root, params)
    }

    private fun buildTargetView() {
        val target = TextView(this).apply {
            text = "+"
            textSize = 34f
            setTextColor(Color.RED)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#44FF0000"))
        }

        val params = WindowManager.LayoutParams(
            130,
            130,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = targetX
            y = targetY
        }

        setupTargetDrag(target, params)
        targetView = target
        windowManager.addView(target, params)
    }

    private fun schedulePreciseClick(targetText: String, statusView: TextView) {
        executor.execute {
            try {
                val targetTimeOfDay = ClockMath.parseTargetTimeOfDayMillis(targetText)
                val targetEpoch = ClockMath.computeTargetEpochMillis(targetTimeOfDay)
                val targetNanos = ClockMath.targetEpochToElapsedRealtimeNanos(targetEpoch)

                val coarseSleepNanos = 2_000_000L
                while (targetNanos - System.nanoTime() > coarseSleepNanos) {
                    Thread.sleep(1)
                }

                while (System.nanoTime() < targetNanos) {
                    // busy-wait spin loop for millisecond precision
                }

                val firedNanos = System.nanoTime()
                val deltaMicros = (firedNanos - targetNanos) / 1000.0

                ClickAccessibilityService.instance?.dispatchClick(
                    targetX.toFloat() + 65f,
                    targetY.toFloat() + 65f
                )

                statusView.post {
                    statusView.text = "Fired! offset: ${String.format(Locale.US, "%.2f", deltaMicros)} us"
                }
            } catch (t: Throwable) {
                statusView.post {
                    statusView.text = "Error: ${t.message}"
                }
            }
        }
    }

    private fun setupDrag(view: View, params: WindowManager.LayoutParams) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    windowManager.updateViewLayout(view, params)
                    true
                }
                else -> false
            }
        }
    }

    private fun setupTargetDrag(view: View, params: WindowManager.LayoutParams) {
        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (event.rawX - touchX).toInt()
                    params.y = startY + (event.rawY - touchY).toInt()
                    targetX = params.x
                    targetY = params.y
                    windowManager.updateViewLayout(view, params)
                    true
                }
                else -> false
            }
        }
    }

    private fun defaultTargetString(): String {
        val sdf = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return sdf.format(Date(System.currentTimeMillis() + 10_000))
    }

    override fun onDestroy() {
        super.onDestroy()
        controlView?.let { windowManager.removeView(it) }
        targetView?.let { windowManager.removeView(it) }
        executor.shutdownNow()
    }
}
