package com.spengesturefix

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Foreground service for a rooted Wacom digitizer.
 *
 * Presence and digitizer readers are independent. Tablet Mode temporarily owns
 * the digitizer device exclusively, preventing two getevent readers from
 * splitting the same input stream. The presence switch continues separately.
 */
class SPenGestureService : Service() {
    companion object {
        private const val TAG = "SPenGestureService"
        const val CHANNEL_ID = "spen_gesture_service"
        const val NOTIFICATION_ID = 1
        const val DIGITIZER_DEVICE_NAME = "sec_e-pen"
        const val PRESENCE_DEVICE_NAME = "w1"
        const val PRESENCE_SWITCH_CODE = "001a"
        /** No pen input for this long => the pen is considered inserted. */
        const val PEN_IDLE_INSERTED_MS = 5_000L
        private const val WATCHDOG_INTERVAL_MS = 1_000L

        /** Strictly greater than five seconds, matching the user-facing rule. */
        @JvmStatic
        fun isPenIdle(now: Long, lastInputAt: Long): Boolean =
            lastInputAt > 0L && now - lastInputAt > PEN_IDLE_INSERTED_MS

        /**
         * Pure battery-saver decision: park the digitizer reader only when
         * the physical slot switch CONFIRMS the pen is stored and no input
         * arrived for five seconds. A pen flagged removed, or an unknown
         * presence (no working switch), must never park the reader — that
         * would kill gestures with no event left to wake them. Injectable
         * for tests.
         */
        @JvmStatic
        fun shouldSleepDigitizer(
            now: Long,
            lastInputAt: Long,
            penPresent: Boolean
        ): Boolean = isPenIdle(now, lastInputAt) && penPresent

        /**
         * Whether the idle rule may infer INSERTED at all. The fallback exists
         * only for ROMs whose pen switch never fires; a switch that has reported
         * REMOVED must not be overridden by a stale idle clock, because the
         * digitizer reader is parked while the pen is stored and lastInputAt is
         * minutes old at the moment the pen is pulled out. Injectable for tests.
         */
        @JvmStatic
        fun shouldInferInsertedFromIdle(
            now: Long,
            lastInputAt: Long,
            switchPresence: PenPresenceState
        ): Boolean = switchPresence == PenPresenceState.UNKNOWN && isPenIdle(now, lastInputAt)

        /**
         * Legacy presence rule (restored): while the slot switch has never
         * sent a live event, pen activity on the digitizer marks the pen as
         * extracted. A device with a working switch (Galaxy Note 20) is never
         * affected: the first live switch event switches to switch authority.
         */
        @JvmStatic
        fun shouldPromoteActivityToRemoved(
            presence: PenPresenceState,
            liveSwitchSeen: Boolean
        ): Boolean = !liveSwitchSeen && presence != PenPresenceState.REMOVED

        /**
         * Only a real slot-switch event may flip presence. The old presence
         * fallback promoted ANY digitizer event to "pen extracted", which
         * auto-opened the wheel on ordinary writing. It now only feeds the
         * idle clock.
         */
        @JvmStatic
        fun isPresenceEvent(type: String, code: String): Boolean {
            val normalized = code.trim().uppercase()
            val isSwitch = type.trim().uppercase() == "EV_SW" &&
                (normalized in PenPresenceDecoder.SUPPORTED_CODES ||
                    normalized.endsWith("001A"))
            return isSwitch && type != "EV_SYN"
        }
    }

    /**
     * Presence as reported by the physical slot switch ONLY. The idle-based
     * inference (presenceWatchdog) must never feed this: parking the reader
     * on an inferred state would leave nothing alive to wake it back up.
     */
    @Volatile private var switchPresence = PenPresenceState.UNKNOWN

    /**
     * True once a real EV_SW event arrived from the presence reader. Until
     * then the switch counts as silent (some ROMs only expose the state,
     * e.g. Note 3 `epen_connection`) and the legacy rules apply: pen activity
     * marks extraction, five idle seconds mark insertion, and the digitizer
     * reader is never parked (nothing else could wake it).
     */
    @Volatile private var liveSwitchSeen = false

    /**
     * Battery saver: when the slot switch confirms the pen is stored and no
     * input arrived for five seconds, the digitizer reader process is parked
     * entirely. Pulling the pen out fires a real switch event which restarts
     * the reader instantly (see applyPresenceChanged).
     */
    private val digitizerSleepWatchdog = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            // Park only when a live switch has confirmed the pen is stored:
            // on switch-silent ROMs (Note 3) parking would kill the only
            // extraction source, so the legacy activity rule needs it awake.
            if (AppSettings.isBatterySaver(applicationContext) &&
                shouldSleepDigitizer(
                    now,
                    PenInputActivity.lastInputAt(),
                    liveSwitchSeen && switchPresence == PenPresenceState.INSERTED
                ) &&
                digitizerReader?.isRunning == true &&
                !TabletModeState.isActive
            ) {
                Log.i(TAG, "Pen stored and idle; parking digitizer reader until the pen is extracted")
                setupExecutor.execute { stopNormalDigitizerReader(waitForTermination = true) }
            }
            mainHandler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val setupExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SpenServiceSetup").apply { isDaemon = true }
    }
    @Volatile private var digitizerReader: EPenInputReader? = null
    @Volatile private var presenceReader: EPenInputReader? = null
    @Volatile private var lastPresence = PenPresenceState.UNKNOWN
    private val presenceState = AtomicReference(PenPresenceState.UNKNOWN)
    private val digitizerLock = Any()
    @Volatile private var serviceRunning = false
    private lateinit var gestureAnalyzer: PenGestureAnalyzer
    private lateinit var wheelOverlay: WheelOverlay
    private var wakeLock: PowerManager.WakeLock? = null
    private var removeTabletModeListener: (() -> Unit)? = null

    /**
     * Presence fallback (legacy rule). It runs ONLY until a live switch event
     * has been seen (`liveSwitchSeen == false`): then the pen is treated as
     * extracted on pen activity and as inserted after five seconds without
     * pen input, which keeps switch-silent ROMs (Note 3) working. Once the
     * switch has reported live, it is the sole authority, because right after
     * a real extraction the digitizer reader has only just been restarted and
     * `lastInputAt` is still stale from the parked slot (Note 20 fix). This
     * only updates state; it never blocks or gates the active reader.
     */
    private val presenceWatchdog = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            // Switch authority (Note 20): once a live switch event arrived,
            // the switch is the only presence source (v2.3 fix preserved).
            // Legacy mode (switch silent, Note 3): five idle seconds mark the
            // pen as inserted again; the next pen activity marks it extracted.
            val switchAuthority = if (liveSwitchSeen) switchPresence else PenPresenceState.UNKNOWN
            if (presenceState.get() != PenPresenceState.INSERTED &&
                shouldInferInsertedFromIdle(now, PenInputActivity.lastInputAt(), switchAuthority)
            ) {
                // Inferred state: NOT from the switch, so it must never arm
                // the battery-saver park (nothing would wake the reader up).
                handlePresenceChanged(PenPresenceState.INSERTED, fromSwitch = false)
            }
            mainHandler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.notif_starting)))
        acquireWakeLock()
        wheelOverlay = WheelOverlay(applicationContext)
        removeTabletModeListener = TabletModeState.addListener { active ->
            if (active) {
                wheelOverlay.dismiss()
                if (::gestureAnalyzer.isInitialized) gestureAnalyzer.cancelPendingGesture()
                // The reader owns a root process and may need a short wait
                // during shutdown. Keep that handoff off the main/UI looper;
                // Tablet Mode waits for the release latch before opening the
                // same kernel device.
                setupExecutor.execute { stopNormalDigitizerReader() }
            } else {
                // Tablet capture has released the shared input device. Restore
                // normal gesture handling after any queued stop has completed.
                if (serviceRunning) setupExecutor.execute { startDigitizerReader() }
            }
        }
        PenInputActivity.mark()

        gestureAnalyzer = PenGestureAnalyzer(
            onSingleClick = { runBinding(GestureKind.CLICK) },
            onDoubleClick = { runBinding(GestureKind.DOUBLE_CLICK) },
            onLongPress = { runBinding(GestureKind.LONG_PRESS) },
            onHoverChanged = { hovering ->
                if (!TabletModeState.isActive) {
                    sendGestureBroadcast(if (hovering) "HOVER_START" else "HOVER_END")
                }
            }
        )

        serviceRunning = true
        TabletModeState.setNormalInputOwner(true)
        PenRuntimeState.publish(this, serviceActive = true, digitizerActive = false)
        mainHandler.post(presenceWatchdog)
        mainHandler.postDelayed(digitizerSleepWatchdog, WATCHDOG_INTERVAL_MS)
        setupExecutor.execute { startReaders() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startReaders() {
        startDigitizerReader()
        startPresenceReader()
    }

    /**
     * Presence comes from the physical slot switch when it reports live
     * events. On switch-silent ROMs (Note 3) digitizer pen activity marks
     * extraction (legacy rule); it never flips presence once a live switch
     * event has been seen (Note 20 fix).
     */
    private fun startDigitizerReader() {
        if (TabletModeState.isActive || digitizerReader?.isRunning == true) return
        val digitizerPath = EventDeviceFinder.findDevicePath(DIGITIZER_DEVICE_NAME)
        if (digitizerPath == null) {
            updateNotification(getString(R.string.notif_not_found, DIGITIZER_DEVICE_NAME))
            PenRuntimeState.publish(this, digitizerActive = false)
            return
        }

        Log.i(TAG, "Starting digitizer reader on $digitizerPath")
        val reader = EPenInputReader(digitizerPath) { type, code, value ->
            // EV_SW events belong to the presence reader (the Note 20 exposes
            // the pen switch on the digitizer node too); never treat a switch
            // event as pen activity.
            if (type != "EV_SW") {
                // This callback stays on the reader thread. The analyzer posts only
                // low-frequency gesture results to the main looper.
                if (!TabletModeState.isActive) gestureAnalyzer.onEvent(type, code, value)
                // Every digitizer event feeds the idle clock used by the presence
                // inference. With a live slot switch it NEVER flips presence.
                PenInputActivity.mark()
                // Legacy presence (no live switch event yet): pen activity means
                // the pen left the slot, so it marks the pen as extracted.
                maybePromotePenActivity()
            }
        }
        synchronized(digitizerLock) {
            if (TabletModeState.isActive || digitizerReader?.isRunning == true) return
            digitizerReader = reader
            reader.start()
        }
        PenRuntimeState.publish(this, digitizerActive = true)
        updateNotification(getString(R.string.notif_active, digitizerPath))
    }

    /**
     * Legacy extraction rule: pen input on the digitizer while the pen is
     * still flagged inserted means the pen left the slot (its ROM switch is
     * silent). Ignored as soon as a live switch event has been seen, so the
     * Note 20 switch-first behavior is unchanged.
     */
    private fun maybePromotePenActivity() {
        if (TabletModeState.isActive) return
        val current = presenceState.get()
        if (shouldPromoteActivityToRemoved(current, liveSwitchSeen)) {
            Log.i(TAG, "Legacy presence: pen activity while stored, treating as extracted")
            handlePresenceChanged(PenPresenceState.REMOVED, fromSwitch = false)
        }
    }

    private fun startPresenceReader() {
        if (presenceReader?.isRunning == true) return
        val dedicatedPath = EventDeviceFinder.findDevicePath(PRESENCE_DEVICE_NAME)
        val presencePath = dedicatedPath
            ?: EventDeviceFinder.findPenSwitchDevicePath()
            ?: EventDeviceFinder.findDevicePath(DIGITIZER_DEVICE_NAME)
        if (presencePath == null) {
            Log.w(TAG, "Presence switch $PRESENCE_DEVICE_NAME not found; continuing digitizer-only")
            return
        }
        if (dedicatedPath == null) {
            Log.i(TAG, "Presence switch $PRESENCE_DEVICE_NAME not found; reading switch from $presencePath")
        }

        EventDeviceFinder.readSwitchState(PRESENCE_DEVICE_NAME)?.let { rawState ->
            Log.i(TAG, "Initial presence raw state: $rawState")
            PenPresenceDecoder.decode("EV_SW", PRESENCE_SWITCH_CODE, rawState)
                ?.let { handlePresenceChanged(it, fromSwitch = true) }
        }
        Log.i(TAG, "Starting presence reader on $presencePath")
        presenceReader = EPenInputReader(presencePath) { type, code, value ->
            PenPresenceDecoder.decode(type, code, value)
                ?.let {
                    // A live switch event switches to switch authority: the
                    // legacy activity/idle rules stop from this moment on.
                    liveSwitchSeen = true
                    handlePresenceChanged(it, fromSwitch = true)
                }
        }.also { it.start() }
    }

    private fun stopNormalDigitizerReader(waitForTermination: Boolean = true) {
        val reader = synchronized(digitizerLock) {
            val current = digitizerReader
            digitizerReader = null
            current
        }
        if (reader != null) {
            if (waitForTermination) reader.stopAndWait(750L) else reader.stop()
        }
        PenRuntimeState.publish(this, digitizerActive = false)
        TabletModeState.markNormalInputReleased()
    }

    private fun handlePresenceChanged(state: PenPresenceState, fromSwitch: Boolean) {
        // Only genuine slot-switch evidence may feed the battery saver; the
        // idle-based inference stays invisible to it.
        if (fromSwitch) switchPresence = state
        // Presence callbacks come from root reader threads. Deduplicate before
        // posting so a switch event cannot flood the main queue.
        if (presenceState.getAndSet(state) == state) return
        mainHandler.post { applyPresenceChanged(state) }
    }

    private fun applyPresenceChanged(state: PenPresenceState) {
        if (state == lastPresence) return
        lastPresence = state
        Log.i(TAG, "Presence changed: $state")
        PenRuntimeState.publish(
            this,
            presence = state,
            digitizerActive = digitizerReader?.isRunning == true
        )
        sendGestureBroadcast(if (state == PenPresenceState.REMOVED) "PEN_REMOVED" else "PEN_INSERTED")

        when (state) {
            PenPresenceState.REMOVED -> {
                // A real extraction must first interrupt any parked reader so
                // gestures and the wheel work the moment the pen appears.
                if (digitizerReader?.isRunning != true && !TabletModeState.isActive) {
                    setupExecutor.execute { startDigitizerReader() }
                }
                if (!TabletModeState.isActive && AppSettings.isAutoStartOnPen(applicationContext)) {
                    wheelOverlay.show()
                }
                updateNotification(getString(R.string.notif_pen_extracted))
            }
            PenPresenceState.INSERTED -> {
                wheelOverlay.dismiss()
                updateNotification(getString(R.string.notif_pen_inserted))
            }
            PenPresenceState.UNKNOWN -> Unit
        }
    }

    private fun runBinding(gesture: GestureKind) {
        if (TabletModeState.isActive) return
        val action = GestureBindings.load(applicationContext, gesture)
        Log.i(TAG, "Gesture recognized: ${gesture.name} -> ${action.type}")
        sendGestureBroadcast(gesture.name)
        ActionExecutor.execute(applicationContext, action, wheelOverlay)
    }

    private fun sendGestureBroadcast(gestureType: String) {
        sendBroadcast(Intent("com.spengesturefix.GESTURE").apply {
            setPackage(packageName)
            putExtra("type", gestureType)
        })
    }

    private fun acquireWakeLock() {
        try {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "SPenFix::Digitizer"
            ).apply { acquire() }
        } catch (error: Exception) {
            Log.w(TAG, "Could not acquire wake lock", error)
        }
    }

    private fun releaseWakeLock() {
        try {
            wakeLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        } finally {
            wakeLock = null
        }
    }

    override fun onDestroy() {
        serviceRunning = false
        TabletModeState.setNormalInputOwner(false)
        mainHandler.removeCallbacks(presenceWatchdog)
        mainHandler.removeCallbacks(digitizerSleepWatchdog)
        stopNormalDigitizerReader(waitForTermination = false)
        presenceReader?.stop()
        presenceReader = null
        gestureAnalyzer.close()
        setupExecutor.shutdownNow()
        removeTabletModeListener?.invoke()
        removeTabletModeListener = null
        mainHandler.post { wheelOverlay.dismiss() }
        PenRuntimeState.publish(this, serviceActive = false, digitizerActive = false)
        releaseWakeLock()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setOngoing(true)
            .build()

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)?.notify(
            NOTIFICATION_ID,
            buildNotification(text)
        )
    }
}
