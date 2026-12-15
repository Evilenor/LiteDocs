// Copyright (c) 2026 Evilenor. All rights reserved. See LICENSE.
package com.litepptx.viewer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Background read-aloud using the device's own TextToSpeech engine, so it
 * works fully offline with zero dependencies. The viewer hands over the
 * remaining paragraphs; paragraphs are spoken one by one so Stop stays
 * instant and the queue never holds the whole book.
 */
class TtsService : Service(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ready = false
    private val queue = ArrayDeque<String>()
    @Volatile private var speaking = false
    private var title: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            stopSelf()
            return
        }
        ready = true
        val rate = getSharedPreferences(PREFS, MODE_PRIVATE).getFloat(KEY_RATE, 1f)
        tts?.setSpeechRate(rate.coerceIn(0.5f, 2f))
        val voiceName = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_VOICE, null)
        if (voiceName != null) {
            try {
                tts?.voices?.firstOrNull { it.name == voiceName }?.let { tts?.voice = it }
            } catch (_: Throwable) {
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                speakNext()
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                speakNext()
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                speakNext()
            }
        })
        speakNext()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSpeaking()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SPEAK -> {
                title = intent.getStringExtra(EXTRA_TITLE) ?: ""
                val texts = intent.getStringArrayListExtra(EXTRA_TEXTS) ?: ArrayList()
                queue.clear()
                queue.addAll(texts.filter { it.isNotBlank() }.take(MAX_QUEUE))
                if (queue.isEmpty()) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundCompat()
                if (ready) speakNext()
            }
        }
        return START_STICKY
    }

    private fun speakNext() {
        if (!speaking && queue.isEmpty()) return
        val next = queue.removeFirstOrNull()
        if (next == null) {
            speaking = false
            stopForegroundCompat()
            stopSelf()
            return
        }
        speaking = true
        val engine = tts ?: return
        engine.speak(next, TextToSpeech.QUEUE_ADD, null, "p${System.nanoTime()}")
    }

    private fun stopSpeaking() {
        speaking = false
        queue.clear()
        try { tts?.stop() } catch (_: Throwable) { }
        stopForegroundCompat()
    }

    override fun onDestroy() {
        speaking = false
        queue.clear()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Throwable) {
        }
        tts = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ notification

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, getString(R.string.tts_channel), NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun startForegroundCompat() {
        val stopIntent = Intent(this, TtsService::class.java).setAction(ACTION_STOP)
        val piFlags = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        val stopPi = PendingIntent.getService(this, 1, stopIntent, piFlags)
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        builder
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.tts_reading))
            .setContentText(title.ifEmpty { getString(R.string.tts_reading) })
            .setOngoing(true)
        // Notification actions need API 23; below that the notification still
        // shows, and reading stops from the reader menu instead.
        if (Build.VERSION.SDK_INT >= 23) {
            builder.addAction(
                Notification.Action.Builder(
                    android.graphics.drawable.Icon.createWithResource(
                        this, android.R.drawable.ic_menu_close_clear_cancel
                    ),
                    getString(R.string.tts_stop), stopPi
                ).build()
            )
        }
        val n = builder.build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun stopForegroundCompat() {
        try {
            if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
            else @Suppress("DEPRECATION") stopForeground(true)
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val ACTION_SPEAK = "com.litepptx.viewer.tts.SPEAK"
        const val ACTION_STOP = "com.litepptx.viewer.tts.STOP"
        const val EXTRA_TEXTS = "texts"
        const val EXTRA_TITLE = "title"
        private const val CHANNEL = "tts"
        private const val NOTIF_ID = 42
        private const val MAX_QUEUE = 4000
        private const val PREFS = "lite"
        const val KEY_RATE = "tts_rate"
        const val KEY_VOICE = "tts_voice"

        fun speakIntent(ctx: Context, title: String, texts: List<String>): Intent =
            Intent(ctx, TtsService::class.java).apply {
                action = ACTION_SPEAK
                putExtra(EXTRA_TITLE, title)
                putStringArrayListExtra(EXTRA_TEXTS, ArrayList(texts))
            }

        fun stopIntent(ctx: Context): Intent =
            Intent(ctx, TtsService::class.java).apply { action = ACTION_STOP }

        /** The voice the system engine would use for [locale] — for display only. */
        fun defaultLocale(): Locale = Locale.getDefault()
    }
}
