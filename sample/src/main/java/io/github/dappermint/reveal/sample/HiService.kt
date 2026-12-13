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
    private val hi by lazy { Hi.get(this) }
    private val main = Handler(Looper.getMainLooper())
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val sensors by lazy { getSystemService(SensorManager::class.java) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private var plugged: Boolean? = null
    private var volume = -1
    private var candidate = false
    private val settle = Runnable { hi.updateOrientation(candidate) }
    private val tick = object : Runnable {
        override fun run() {
            hi.tick {
                if (notifications.areNotificationsEnabled()) notifications.notify(2,
                    notification("Focus timer finished").setAutoCancel(true).build())
            }
            main.postDelayed(this, if (hi.remaining > 0) 500 else 1000)
        }
    }

    private val changes = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (current != volume && hi.options.volume) {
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
            if (hi.options.charging && charging && (plugged == false ||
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
        val pause = PendingIntent.getService(this, 1, Intent(this, HiService::class.java)
            .setAction("pause"), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, notification("Light monitoring is on")
            .setOngoing(true).addAction(Notification.Action.Builder(null, "Stop", pause).build()).build())
        hi.serviceChanged(true)
        volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, changes)
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(battery, filter, RECEIVER_NOT_EXPORTED)
        else registerReceiver(battery, filter)
        val gravity = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY, true)
            ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)
            ?: sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        hi.hasSensor = gravity != null && sensors.registerListener(this, gravity, SensorManager.SENSOR_DELAY_NORMAL)
        main.post(tick)
    }

    private fun notification(text: String): Notification.Builder {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "monitor").setSmallIcon(R.drawable.hi_mono)
            .setContentTitle(getString(R.string.app_name)).setContentText(text).setContentIntent(open)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val z = event.values[2]
        val down = if (candidate) z < -7.6f else z < -9f
        if (down != candidate) {
            candidate = down
            main.removeCallbacks(settle)
            main.postDelayed(settle, if (down) 500 else 80)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "pause") stopSelf()
        return START_NOT_STICKY
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    override fun onBind(intent: Intent?) = null

    override fun onDestroy() {
        sensors.unregisterListener(this)
        contentResolver.unregisterContentObserver(changes)
        unregisterReceiver(battery)
        main.removeCallbacksAndMessages(null)
        hi.serviceChanged(false)
        super.onDestroy()
    }
}
