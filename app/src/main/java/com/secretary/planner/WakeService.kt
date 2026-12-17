package com.secretary.planner

import android.app.*
import android.content.Intent
import android.media.*
import android.os.*
import kotlin.math.*

internal fun alarmSamples(rate: Int = 24000): ShortArray {
    // Four overlapping bell voices with a soft attack and independent decay.
    val samples = ShortArray(rate * 5)
    val notes = doubleArrayOf(523.25,659.26,783.99,1046.5)
    for (i in samples.indices) {
        val t = i.toDouble() / rate
        var mix = 0.0
        for (n in notes.indices) {
            val age = t - n * .54
            if (age <= 0) continue
            val phase = 2 * PI * notes[n] * age
            val env = min(1.0,age*32)*exp(-1.9*age)*min(1.0,(5.0-t)*4)
            mix += env*(sin(phase)+.24*sin(phase*2.005)+.10*sin(phase*3.01))
        }
        samples[i] = (mix*17000).roundToInt().coerceIn(-32767,32767).toShort()
    }
    return samples
}

class WakeService: Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var token = 0L
    private var audio: AudioTrack? = null
    private var backup: Ringtone? = null
    private var motor: Vibrator? = null
    private var lock: PowerManager.WakeLock? = null
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()

    override fun onBind(intent: Intent?) = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val current = WakeBook.read(this)
        val active = current.ringing
        val test = current.testAt==active
        if (active <= 0) { stopSelf();return START_NOT_STICKY }
        if (token == active) return START_STICKY
        clear()
        token = active
        val left = RING_MS - (System.currentTimeMillis() - token)
        if (left !in 1..RING_MS) {
            WakeBook.finish(this,active,TIMEOUT)
            stopSelf()
            return START_NOT_STICKY
        }
        WakeBook.channel(this)
        val p = WakeBook.prefs(this)
        fun label(en: String, ja:String) = localized(p.getString("language","en") ?: "en",en,ja)
        fun screen(action: String) = PendingIntent.getActivity(this,7103,
            Intent(this,WakeActivity::class.java).setAction(action).setData(android.net.Uri.parse("secretary://ring/$active"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
        val open = screen(RING)
        val notice = Notification.Builder(this,WAKE_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification_task)
            .setContentTitle((if(test)label("Test alarm","アラームテスト")else label("Time to wake up","起きる時間です"))+"  ·  "+active.clockLabel())
            .setContentText(if(test)"Secretary" else label("Open your morning check-in","朝の振り返りを開く"))
            .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setForegroundServiceBehaviorIfAvailable()
            .addAction(Notification.Action.Builder(null,label("Snooze 5 min","5分スヌーズ"),WakeBook.operation(this,SNOOZE,active)).build())
            .addAction(Notification.Action.Builder(null,if(test)label("Dismiss","閉じる")else label("I'm awake","起きました"),screen(AWAKE)).build())
        if (WakeBook.full(this)) notice.setFullScreenIntent(open,true)
        startForeground(WAKE_NOTICE,notice.build())
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Secretary:Wake")
            .apply { acquire(left+5000L) }
        handler.postDelayed({ WakeBook.finish(this,active,TIMEOUT);stopSelf() },left)
        if (p.getBoolean("vibrate",true)) runCatching {
            @Suppress("DEPRECATION")
            motor = getSystemService(Vibrator::class.java)
            @Suppress("DEPRECATION")
            motor?.vibrate(VibrationEffect.createWaveform(longArrayOf(0,360,180,320,1700),0),attributes)
        }
        if (p.getBoolean("deviceTone",false) && playDeviceTone()) return START_STICKY
        Thread {
            val samples = alarmSamples()
            handler.post {
                if (token == active) runCatching {
                    val player = AudioTrack.Builder().setAudioAttributes(attributes)
                        .setAudioFormat(AudioFormat.Builder().setSampleRate(24000)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                        .setBufferSizeInBytes(samples.size*2).setTransferMode(AudioTrack.MODE_STATIC).build()
                    audio = player
                    check(player.write(samples,0,samples.size)==samples.size)
                    check(player.setLoopPoints(0,samples.size,-1)==AudioTrack.SUCCESS)
                    player.play()
                }.onFailure { playDeviceTone() }
            }
        }.start()
        return START_STICKY
    }

    private fun Notification.Builder.setForegroundServiceBehaviorIfAvailable() = apply {
        if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
    }
    private fun playDeviceTone(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT < 28) return false
        val tone = RingtoneManager.getRingtone(this,RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)) ?: return false
        backup=tone
        tone.audioAttributes=attributes
        tone.isLooping=true
        tone.play()
        tone.isPlaying
    }.getOrDefault(false)

    private fun clear() {
        token=0
        handler.removeCallbacksAndMessages(null)
        runCatching { audio?.stop() }
        audio?.release(); audio=null
        runCatching { backup?.stop() }; backup=null
        motor?.cancel(); motor=null
        lock?.let { if(it.isHeld) it.release() }; lock=null
    }
    override fun onDestroy() {
        clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
