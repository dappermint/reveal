package io.github.dappermint.reveal.sample

import android.app.*
import android.content.*
import android.database.ContentObserver
import android.hardware.*
import android.media.AudioManager
import android.os.*
import android.provider.Settings

/** User-started only. Owns every background observation and a visible stop action. */
class HiService : Service(), SensorEventListener {
    companion object {
        const val MONITOR = "monitor"
        const val TIMER = "timer"
    }

    private val hi by lazy { Hi.get(this) }
    private val main = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var plugged: Boolean? = null
    private var volume = -1
    private var candidate = false
    private var sensing = false
    private var readingBattery = false
    private var readingVolume = false
    private val settle = Runnable {
        hi.updateOrientation(candidate)
        if (candidate && plugged == true && hi.running && hi.options.charging && hi.battery > 0 && !hi.silenced) {
            hi.gauge("charge", "Charging", hi.battery)
        }
    }
    private var shownState = ""
    private val tick = object : Runnable {
        override fun run() {
            hi.tick {
                if (notifications.areNotificationsEnabled()) notifications.notify(2,
                    notification("Focus timer finished").setAutoCancel(true).build())
            }
            if (!hi.needsService) {
                stopSelf()
                return
            }
            updateInputs()
            showControls()
            main.postDelayed(this, if (hi.hasTimer && !hi.timerPaused) 500 else 1000)
        }
    }

    private val changes = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (hi.running && current != volume && hi.options.volume) {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                hi.gauge("volume", "Media volume", (100 * current / max).coerceAtLeast(1))
            }
            volume = current
        }
    }

    private val battery = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            if (level < 0 || scale <= 0) return
            val pct = (level * 100 / scale).coerceIn(0, 100)
            val charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            if (hi.running && hi.options.charging && charging && (plugged == false ||
                    (plugged == true && hi.battery in 0..99 && pct == 100))) {
                hi.gauge("charge", "Charging", pct.coerceAtLeast(1))
            }
            hi.battery = pct
            plugged = charging
            if (!charging) hi.stop("charge")
        }
    }

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(NotificationChannel("monitor", "Light controls",
            NotificationManager.IMPORTANCE_LOW))
    }

    // A standalone timer does not need notification routing, volume or battery observation.
    // A face-down start needs the motion sensor only until the countdown actually starts.
    private fun updateInputs() {
        val readVolume = hi.running && hi.options.volume
        if (readVolume != readingVolume) {
            if (readVolume) {
                volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, changes)
            } else contentResolver.unregisterContentObserver(changes)
            readingVolume = readVolume
        }
        val readBattery = hi.running && hi.options.charging
        if (readBattery != readingBattery) {
            plugged = null
            if (readBattery) {
                val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(battery, filter, RECEIVER_NOT_EXPORTED)
                else registerReceiver(battery, filter)
            } else unregisterReceiver(battery)
            readingBattery = readBattery
        }
        val needOrientation = hi.waitingForFlip || hi.running && !hi.bedtime &&
            (hi.options.flip || hi.waitingCount > 0 || plugged == true)
        if (needOrientation && !sensing && hi.hasSensor) {
            val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY, true)
                ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)
                ?: sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            sensing = gravity != null && sensors.registerListener(this, gravity, SensorManager.SENSOR_DELAY_NORMAL)
            hi.hasSensor = sensing
        } else if (!needOrientation && sensing) {
            sensors.unregisterListener(this)
            sensing = false
            main.removeCallbacks(settle)
            candidate = false
            hi.updateOrientation(false)
        }
        if (hi.waitingForFlip && !hi.hasSensor) {
            hi.cancelFocus()
            hi.message = "Face-down detection isn't available. Start the timer without flipping."
        }
    }

    private fun showControls() {
        val title = when {
            hi.waitingForFlip -> "Turn the phone face down to begin"
            hi.timerPaused -> "Focus timer paused"
            hi.hasTimer -> "Focus timer running"
            hi.running -> "Automatic lights are on"
            else -> "Light controls"
        }
        val action = when {
            hi.running && hi.hasTimer -> "Stop both"
            hi.hasTimer -> "Cancel timer"
            else -> "Stop"
        }
        val state = title + action + hi.timerDeadline
        if (shownState == state) return
        shownState = state
        val stop = PendingIntent.getService(this, 1, Intent(this, HiService::class.java)
            .setAction("pause"), PendingIntent.FLAG_IMMUTABLE)
        val controls = notification(title).setOngoing(true).setOnlyAlertOnce(true)
        if (hi.hasTimer && !hi.waitingForFlip && !hi.timerPaused) {
            controls.setWhen(System.currentTimeMillis() + hi.remaining)
                .setUsesChronometer(true).setChronometerCountDown(true)
        }
        startForeground(1, controls.addAction(Notification.Action.Builder(null, action, stop).build()).build())
    }

    private fun notification(text: String): Notification.Builder {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "monitor").setSmallIcon(R.drawable.hi_mono)
            .setContentTitle(getString(R.string.app_name)).setContentText(text).setContentIntent(open)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!sensing) return
        val z = event.values[2]
        val down = if (candidate) z < -7.6f else z < -9f
        if (down != candidate) {
            candidate = down
            main.removeCallbacks(settle)
            main.postDelayed(settle, if (down) 500 else 80)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            MONITOR -> hi.serviceChanged(true)
            TIMER -> hi.connect()
            else -> { stopSelf(); return START_NOT_STICKY }
        }
        showControls()
        updateInputs()
        main.removeCallbacks(tick)
        main.post(tick)
        return START_NOT_STICKY
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onBind(intent: Intent?) = null

    override fun onDestroy() {
        if (sensing) sensors.unregisterListener(this)
        if (readingVolume) contentResolver.unregisterContentObserver(changes)
        if (readingBattery) unregisterReceiver(battery)
        main.removeCallbacksAndMessages(null)
        hi.cancelFocus()
        hi.serviceChanged(false)
        super.onDestroy()
    }
}
