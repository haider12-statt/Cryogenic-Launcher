/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.terracotta

import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import com.russoviller.cryogenic.coroutine.MutableTransitionStateFlow
import com.russoviller.cryogenic.path.PathManager
import com.russoviller.cryogenic.terracotta.profile.PlayerDevices
import com.russoviller.cryogenic.utils.logging.Logger
import com.russoviller.cryogenic.viewmodel.EventViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import net.burningtnt.terracotta.TerracottaAndroidAPI
import java.io.File
import java.io.IOException
import java.io.StringWriter
import java.util.concurrent.atomic.AtomicReference
import kotlin.time.Duration.Companion.milliseconds

private const val TAG = "Terracotta"

/** De quanto em quanto tempo o estado da sala é lido. */
private const val POLL_MS = 150L

/**
 * [Reference FCL](https://github.com/FCL-Team/FoldCraftLauncher/blob/52f0542/FCL/src/main/java/com/tungsten/fcl/terracotta/Terracotta.java)
 */
object Terracotta {
    const val TERRACOTTA_USER_NOTICE_VERSION = 1

    enum class Mode {
        /** 房主模式 */
        Host,
        /** 房客模式 */
        Guest
    }

    var initialized = false
        private set

    private var eventViewModel: EventViewModel? = null

    private var notificationJob: Job? = null
    private var metadata: TerracottaAndroidAPI.Metadata? = null

    var mode: Mode? = null
        private set

    private val _state = MutableTransitionStateFlow<TerracottaState.Ready?>(null)
    val state = _state.stateFlow
    val stateChanges = _state.changes

    private val stateRef = AtomicReference<TerracottaState.Ready?>(null)

    /**
     * Os comandos do núcleo, um de cada vez e fora da tela: fechar uma sala espera o EasyTier parar, o que leva uns 4 a 6 segundos
     * (e congelava o jogo inteiro quando era feito na thread da tela).
     */
    private val commandThread = Dispatchers.IO.limitedParallelism(1)
    private val commands = CoroutineScope(SupervisorJob() + commandThread)

    fun initialize(
        lifecycleScope: CoroutineScope,
        eventViewModel: EventViewModel
    ) {
        if (initialized) return
        this.eventViewModel = eventViewModel

        //o núcleo guarda o número desta máquina em rs/machine-id e lê uma vez só: a marca do celular entra antes
        runCatching { PlayerDevices.markThisPhone(File(PathManager.DIR_TERRACOTTA, "rs/machine-id")) }
            .onFailure { Logger.warning(TAG, "Cannot mark this device as mobile", it) }

        metadata = TerracottaAndroidAPI.initialize(
            PathManager.DIR_TERRACOTTA.absolutePath,
            PathManager.FILE_TERRACOTTA_LOG.absolutePath
        ) {
            eventViewModel.sendEvent(EventViewModel.Event.Terracotta.RequestVPN)
            lifecycleScope.startNotificationJob()
        }

        lifecycleScope.launch(Dispatchers.Default) {
            var lastJson: String? = null
            while (true) {
                try {
                    val stateJson = TerracottaAndroidAPI.getState()
                    //só interpreta quando algo mudou na sala
                    if (stateJson != lastJson) {
                        lastJson = stateJson
                        val current = stateRef.get()
                        val obj = TerracottaState.TerracottaStateGson.fromJson<TerracottaState.Ready>(
                            stateJson,
                            object : TypeToken<TerracottaState.Ready>() {}.type
                        ) ?: throw JsonParseException("Json object cannot be null.")

                        if (obj.index > (current?.index ?: -1)) {
                            compareAndSet(current, obj)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    //um estado que não deu para ler não pode derrubar o jogo: espera o próximo
                    Logger.warning(TAG, "Cannot read the room state", e)
                }

                delay(POLL_MS.milliseconds)
            }
        }

        initialized = true
    }

    fun setWaiting(manual: Boolean) {
        if (!initialized) return

        stopNotificationJob()
        if (manual) this.eventViewModel?.sendEvent(EventViewModel.Event.Terracotta.StopVPN)
        commands.launch {
            runCatching { TerracottaAndroidAPI.setWaiting() }
                .onFailure { Logger.warning(TAG, "Cannot leave the room", it) }
        }
    }

    suspend fun setScanning(room: String?, player: String?, extraNodes: List<String>?) {
        checkInitialized()
        if (_state.value !is TerracottaState.Waiting)
            throw Exception("reset state to waiting first!")

        mode = Mode.Host
        withContext(commandThread) {
            TerracottaAndroidAPI.setScanning(room, player, extraNodes)
        }
    }

    suspend fun setGuesting(room: String, player: String?, extraNodes: List<String>?): Boolean {
        checkInitialized()
        if (_state.value !is TerracottaState.Waiting)
            throw Exception("reset state to waiting first!")

        mode = Mode.Guest
        return withContext(commandThread) {
            TerracottaAndroidAPI.setGuesting(room, player, extraNodes)
        }
    }

    fun parseRoomCode(room: String?): TerracottaAndroidAPI.RoomType? {
        if (!initialized || room == null) return null
        return TerracottaAndroidAPI.parseRoomCode(room)
    }

    fun getMetadata(): TerracottaAndroidAPI.Metadata =
        metadata ?: TerracottaAndroidAPI.Metadata("unknown", 0, "unknown")

    fun collectLogs(): String? {
        if (!initialized) return null
        return try {
            TerracottaAndroidAPI.collectLogs().use { reader ->
                val writer = StringWriter()
                val buf = CharArray(4096)
                var n: Int
                while (reader.read(buf).also { n = it } != -1) {
                    writer.write(buf, 0, n)
                }
                writer.toString()
            }
        } catch (e: IOException) {
            e.message?.let { Logger.warning(TAG, it) }
            "Failed to collect logs: ${e.message}"
        }
    }

    @Deprecated("This API is exposed for debug purpose.")
    fun testNativePanic() {
        if (!initialized) return
        TerracottaAndroidAPI.panic()
    }

    private fun checkInitialized() {
        if (!initialized) throw Exception("initialize Terracotta first!")
    }

    private fun compareAndSet(previous: TerracottaState.Ready?, next: TerracottaState.Ready) {
        if (stateRef.compareAndSet(previous, next)) {
            _state.set(next)
        }
    }

    private fun CoroutineScope.startNotificationJob() {
        notificationJob?.cancel()
        notificationJob = launch(Dispatchers.Default) {
            state.collect { state ->
                if (state != null && state !is TerracottaState.Waiting) {
                    val stringRes = state.localStringRes()
                    eventViewModel?.sendEvent(EventViewModel.Event.Terracotta.VPNUpdateState(stringRes))
                }
            }
        }
    }

    private fun stopNotificationJob() {
        notificationJob?.cancel()
        notificationJob = null
    }
}
