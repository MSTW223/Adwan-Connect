package com.adwan.connect.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.adwan.connect.domain.model.AudioOutputRoute
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

internal object AudioRoutePolicy {
    fun resolveInitialRoute(
        isVideoCall: Boolean,
        hasBluetoothHeadset: Boolean,
        hasWiredHeadset: Boolean
    ): AudioOutputRoute {
        return when {
            hasBluetoothHeadset -> AudioOutputRoute.BLUETOOTH
            hasWiredHeadset -> AudioOutputRoute.WIRED_HEADSET
            isVideoCall -> AudioOutputRoute.SPEAKER
            else -> AudioOutputRoute.EARPIECE
        }
    }
}

/**
 * Manages VoIP AudioManager state, AudioFocus, STREAM_VOICE_CALL level calibration,
 * and modern (API 31+) / legacy (< API 31) Earpiece, Loudspeaker, Wired, and Bluetooth routing.
 *
 * Video calls default to the external loudspeaker (SPEAKER), while voice-only calls
 * default to the regular earpiece (EARPIECE), unless a Bluetooth/wired headset is connected.
 */
@Singleton
class AdwanAudioManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _selectedRoute = MutableStateFlow(AudioOutputRoute.EARPIECE)
    val selectedRoute: StateFlow<AudioOutputRoute> = _selectedRoute.asStateFlow()

    private val _availableRoutes = MutableStateFlow<List<AudioOutputRoute>>(listOf(AudioOutputRoute.EARPIECE, AudioOutputRoute.SPEAKER))
    val availableRoutes: StateFlow<List<AudioOutputRoute>> = _availableRoutes.asStateFlow()

    private var activeSessionStarted = false
    private var savedAudioMode = AudioManager.MODE_NORMAL
    private var savedSpeakerOn = false
    private var savedMicMuted = false
    private var focusRequest: AudioFocusRequest? = null
    private var bluetoothScoActive = false
    private var deviceCallbackRegistered = false
    private var lastAppliedRoute: AudioOutputRoute = AudioOutputRoute.EARPIECE
    private var userOverrodeRoute = false

    private val reassertAudioStateRunnable = Runnable {
        if (!activeSessionStarted) return@Runnable
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
        }
        ensureUsableVoiceCallVolume()
        applyPlatformRoute(lastAppliedRoute)
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refreshAvailableRoutes()
            if (activeSessionStarted && hasBluetoothDevice()) {
                selectRouteInternal(AudioOutputRoute.BLUETOOTH, isManual = false)
            }
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refreshAvailableRoutes()
            if (activeSessionStarted && _selectedRoute.value == AudioOutputRoute.BLUETOOTH && !hasBluetoothDevice()) {
                selectRouteInternal(
                    if (hasWiredHeadset()) AudioOutputRoute.WIRED_HEADSET else AudioOutputRoute.EARPIECE,
                    isManual = false
                )
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (activeSessionStarted) {
                    runCatching {
                        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                        audioManager.isMicrophoneMute = false
                    }
                    applyPlatformRoute(lastAppliedRoute)
                }
            }
        }
    }

    fun startCallAudioSession(preferSpeakerInitially: Boolean) {
        if (activeSessionStarted) {
            refreshAvailableRoutes()
            if (!userOverrodeRoute) {
                val desired = AudioRoutePolicy.resolveInitialRoute(
                    isVideoCall = preferSpeakerInitially,
                    hasBluetoothHeadset = hasBluetoothDevice(),
                    hasWiredHeadset = hasWiredHeadset()
                )
                selectRouteInternal(desired, isManual = false)
            }
            return
        }
        activeSessionStarted = true
        userOverrodeRoute = false

        savedAudioMode = audioManager.mode
        @Suppress("DEPRECATION")
        savedSpeakerOn = audioManager.isSpeakerphoneOn
        savedMicMuted = audioManager.isMicrophoneMute

        if (!deviceCallbackRegistered) {
            runCatching {
                audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)
                deviceCallbackRegistered = true
            }
        }

        requestVoiceCommunicationFocus()

        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isMicrophoneMute = false
        }

        ensureUsableVoiceCallVolume()
        refreshAvailableRoutes()

        val initialRoute = AudioRoutePolicy.resolveInitialRoute(
            isVideoCall = preferSpeakerInitially,
            hasBluetoothHeadset = hasBluetoothDevice(),
            hasWiredHeadset = hasWiredHeadset()
        )
        selectRouteInternal(initialRoute, isManual = false)

        // Telecom Connection.setActive() asynchronously tweaks OS audio routing; re-assert twice
        mainHandler.removeCallbacks(reassertAudioStateRunnable)
        mainHandler.postDelayed(reassertAudioStateRunnable, 250L)
        mainHandler.postDelayed(reassertAudioStateRunnable, 900L)
    }

    fun selectRoute(route: AudioOutputRoute) {
        selectRouteInternal(route, isManual = true)
    }

    fun reapplyActiveRoute() {
        if (!activeSessionStarted) return
        mainHandler.removeCallbacks(reassertAudioStateRunnable)
        mainHandler.post(reassertAudioStateRunnable)
        mainHandler.postDelayed(reassertAudioStateRunnable, 250L)
    }

    private fun selectRouteInternal(route: AudioOutputRoute, isManual: Boolean) {
        if (!activeSessionStarted) return
        if (isManual) {
            userOverrodeRoute = true
        }
        lastAppliedRoute = route
        _selectedRoute.value = route
        applyPlatformRoute(route)
    }

    private fun applyPlatformRoute(route: AudioOutputRoute) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyModernCommunicationDevice(route)
        } else {
            applyLegacyAudioRoute(route)
        }
    }

    fun toggleSpeaker(): AudioOutputRoute {
        val next = if (_selectedRoute.value == AudioOutputRoute.SPEAKER) {
            when {
                hasBluetoothDevice() -> AudioOutputRoute.BLUETOOTH
                hasWiredHeadset() -> AudioOutputRoute.WIRED_HEADSET
                else -> AudioOutputRoute.EARPIECE
            }
        } else {
            AudioOutputRoute.SPEAKER
        }
        selectRoute(next)
        return next
    }

    fun cycleBluetoothOrEarpiece(): AudioOutputRoute {
        val routes = _availableRoutes.value
        val currentIdx = routes.indexOf(_selectedRoute.value).coerceAtLeast(0)
        val next = routes[(currentIdx + 1) % routes.size]
        selectRoute(next)
        return next
    }

    fun refreshAvailableRoutes() {
        val list = mutableListOf<AudioOutputRoute>()
        if (hasBluetoothDevice()) list.add(AudioOutputRoute.BLUETOOTH)
        if (hasWiredHeadset()) list.add(AudioOutputRoute.WIRED_HEADSET)
        list.add(AudioOutputRoute.EARPIECE)
        list.add(AudioOutputRoute.SPEAKER)
        _availableRoutes.value = list.distinct()
    }

    fun releaseAudioSession() {
        if (!activeSessionStarted) return
        activeSessionStarted = false
        mainHandler.removeCallbacks(reassertAudioStateRunnable)

        if (deviceCallbackRegistered) {
            runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
            deviceCallbackRegistered = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        }
        if (bluetoothScoActive) {
            @Suppress("DEPRECATION")
            runCatching {
                audioManager.isBluetoothScoOn = false
                audioManager.stopBluetoothSco()
            }
            bluetoothScoActive = false
        }

        runCatching {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = savedSpeakerOn
            audioManager.isMicrophoneMute = savedMicMuted
            audioManager.mode = savedAudioMode
        }

        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
        _selectedRoute.value = AudioOutputRoute.EARPIECE
    }

    private fun requestVoiceCommunicationFocus() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
            .build()

        focusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    /**
     * Raises STREAM_VOICE_CALL when below 80% of max so conversation is clearly audible
     * without hardware clipping.
     */
    private fun ensureUsableVoiceCallVolume() {
        runCatching {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL)
            val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            val floor = (maxVol * 0.80f).toInt().coerceAtLeast(1)
            if (currentVol < floor) {
                val target = (maxVol * 0.90f).toInt().coerceIn(floor, maxVol)
                audioManager.setStreamVolume(AudioManager.STREAM_VOICE_CALL, target, 0)
            }
        }
    }

    private fun applyModernCommunicationDevice(route: AudioOutputRoute) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (route == AudioOutputRoute.EARPIECE || route == AudioOutputRoute.WIRED_HEADSET) {
            @Suppress("DEPRECATION")
            runCatching { audioManager.isSpeakerphoneOn = false }
        }
        val devices = runCatching { audioManager.availableCommunicationDevices }.getOrDefault(emptyList())
        val targetTypes = when (route) {
            AudioOutputRoute.BLUETOOTH -> listOf(
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            )
            AudioOutputRoute.WIRED_HEADSET -> listOf(
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET
            )
            AudioOutputRoute.SPEAKER -> listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
            AudioOutputRoute.EARPIECE -> listOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)
        }
        val matched = targetTypes.firstNotNullOfOrNull { type ->
            devices.firstOrNull { it.type == type }
        }
        val applied = if (matched != null) {
            runCatching { audioManager.setCommunicationDevice(matched) }.getOrDefault(false)
        } else {
            if (route == AudioOutputRoute.EARPIECE) {
                runCatching { audioManager.clearCommunicationDevice() }
            }
            false
        }
        if (!applied) {
            applyLegacyAudioRoute(route)
        }
    }

    @Suppress("DEPRECATION")
    private fun applyLegacyAudioRoute(route: AudioOutputRoute) {
        runCatching {
            when (route) {
                AudioOutputRoute.BLUETOOTH -> {
                    audioManager.isSpeakerphoneOn = false
                    audioManager.startBluetoothSco()
                    audioManager.isBluetoothScoOn = true
                    bluetoothScoActive = true
                }
                AudioOutputRoute.SPEAKER -> {
                    if (bluetoothScoActive) {
                        audioManager.isBluetoothScoOn = false
                        audioManager.stopBluetoothSco()
                        bluetoothScoActive = false
                    }
                    audioManager.isSpeakerphoneOn = true
                }
                AudioOutputRoute.EARPIECE,
                AudioOutputRoute.WIRED_HEADSET -> {
                    if (bluetoothScoActive) {
                        audioManager.isBluetoothScoOn = false
                        audioManager.stopBluetoothSco()
                        bluetoothScoActive = false
                    }
                    audioManager.isSpeakerphoneOn = false
                }
            }
        }
    }

    private fun hasBluetoothDevice(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val commDevices = runCatching { audioManager.availableCommunicationDevices }.getOrDefault(emptyList())
            if (commDevices.any {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
            ) {
                return true
            }
        }
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrDefault(emptyArray())
        return outputs.any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
    }

    private fun hasWiredHeadset(): Boolean {
        val outputs = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrDefault(emptyArray())
        return outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_USB_HEADSET
        }
    }
}
