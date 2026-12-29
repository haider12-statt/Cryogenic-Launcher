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

package com.russoviller.cryogenic.ui.components

import androidx.media3.exoplayer.DefaultLoadControl
import android.net.Uri
import android.view.LayoutInflater
import androidx.annotation.FloatRange
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.russoviller.cryogenic.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * 简单的沉浸式视频播放层
 * @param autoPlay 准备好后，是否立即播放视频
 * @param loop 是否循环播放视频
 * @param muted 是否开启静音
 * @param volume 音量
 * @param useSurfaceView Desenha o vídeo em uma SurfaceView (camada própria, abaixo da janela) em vez de
 * uma TextureView. O vídeo continua rodando liso mesmo quando a interface está ocupada (troca de
 * página, abertura de janelas). Só serve para vídeo em tela cheia sem desfoque, recorte arredondado
 * nem transparência aplicados nele.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    videoUri: Uri,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true,
    loop: Boolean = true,
    muted: Boolean = true,
    @FloatRange(from = 0.0, to = 1.0) volume: Float = if (muted) 0.0f else 1.0f,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    refreshTrigger: Any? = null,
    useSurfaceView: Boolean = false,
    /**
     * Continua o vídeo de onde estava quando este player é recriado com a mesma chave (ex.: os
     * wallpapers da tela inicial ao entrar/sair do modo descanso), em vez de voltar ao início.
     */
    resumeKey: String? = null,
    /**
     * Sincroniza a posição do vídeo com outro processo (tela inicial do Launcher <-> tela de
     * carregamento do jogo): ao sair da tela grava onde parou; ao abrir/voltar continua dali se o
     * outro lado gravou depois.
     */
    syncFile: java.io.File? = null
) {
    //o vigia pode trocar o player inteiro por um novo; os erros seguidos continuam contados
    var generation by remember { mutableIntStateOf(0) }
    val failures = remember { IntArray(2) }
    androidx.compose.runtime.key(generation) {
        VideoLayer(
            videoUri, modifier, autoPlay, loop, muted, volume, resizeMode, refreshTrigger, useSurfaceView, resumeKey, syncFile,
            fresh = generation > 0, failures = failures, onRebuild = { generation++ }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoLayer(
    videoUri: Uri,
    modifier: Modifier,
    autoPlay: Boolean,
    loop: Boolean,
    muted: Boolean,
    volume: Float,
    resizeMode: Int,
    refreshTrigger: Any?,
    useSurfaceView: Boolean,
    resumeKey: String?,
    syncFile: java.io.File?,
    /** player que entrou no lugar de um travado: começa o vídeo do início (o ponto onde parou pode ser o problema) */
    fresh: Boolean,
    /** seguidos, até o vídeo andar de novo: [0] = erros, [1] = players novos */
    failures: IntArray,
    onRebuild: () -> Unit
) {
    val context = LocalContext.current
    //o volume vai no próprio som, e não no player, para a live gravar o mesmo que a pessoa ouve
    val gain = remember { SoundGain().apply { level = volume } }
    val player = remember {
        val renderersFactory = GainRenderersFactory(context, gain)
            .setEnableDecoderFallback(true) //开启解码器 fallback

        //Wallpaper é arquivo local em loop: um buffer de poucos segundos basta.
        //O padrão do ExoPlayer (até 50 s de vídeo) podia segurar mais de 100 MB de RAM por vídeo.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_500, 4_000, 500, 1_000)
            .setTargetBufferBytes(6 * 1024 * 1024)
            //com o limite de tamanho mandando, um vídeo pesado enchia os 6 MB com menos de meio segundo e
            //parava de carregar para sempre; o mínimo de tempo vem primeiro e o limite vale depois dele
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .build().apply {
            val audioAttr = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            setAudioAttributes(audioAttr, false)

            this.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        }
    }

    val playerView = remember {
        val playerView = LayoutInflater.from(context)
            .inflate(
                if (useSurfaceView) R.layout.player_surface_view else R.layout.player_texture_view,
                null
            ) as PlayerView

        playerView.apply {
            this.player = player
            this.resizeMode = resizeMode
        }
    }

    LaunchedEffect(videoUri, refreshTrigger) {
        val mediaItem = MediaItem.fromUri(videoUri)
        val start = if (fresh) null else syncFile?.let { VideoSync.read(it, videoUri, 0L) }
            ?: resumeKey?.let { VideoResume.startPosition(it, player) }
        if (start != null) player.setMediaItem(mediaItem, start) else player.setMediaItem(mediaItem)
        player.prepare()
    }

    if (resumeKey != null) {
        DisposableEffect(player, resumeKey) {
            VideoResume.attach(resumeKey, player)
            onDispose { VideoResume.detach(resumeKey, player) }
        }
    }

    LaunchedEffect(autoPlay) {
        player.playWhenReady = autoPlay
    }

    LaunchedEffect(loop) {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    //Fade do som dos wallpapers (cutscene do Liquid Glass, sala da Hyoka): muda só o volume, sem reativar/desativar a faixa de
    //áudio a cada quadro
    val currentVolume = androidx.compose.runtime.rememberUpdatedState(volume)
    LaunchedEffect(player) {
        androidx.compose.runtime.snapshotFlow { currentVolume.value * CryoInterface2.audioScale.floatValue * CryoInterface2.roomDuck.floatValue }
            .collectLatest { level ->
                gain.level = level
                //em zero o player também cala, depois que o fim do fade (que já estava na fila) terminou de tocar
                if (level > 0f) player.volume = 1f else { delay(700); player.volume = 0f }
            }
    }

    LaunchedEffect(muted, volume) {
        //Volume zero: não decodifica o áudio do vídeo (menos CPU e RAM).
        //Vale só o volume: o fundo do Launcher passa o volume sem mexer em "muted".
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, volume <= 0f)
            .build()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val syncState = remember { VideoSync.State() }
    val currentAutoPlayState = androidx.compose.runtime.rememberUpdatedState(autoPlay)

    //Se o decodificador der erro (ex.: o sistema tomou o decodificador de vídeo enquanto o jogo
    //estava aberto), o ExoPlayer fica parado em IDLE e o wallpaper congelava até reabrir o Launcher.
    //Agora ele tenta preparar de novo sozinho.
    DisposableEffect(player) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val retry = Runnable {
            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0 &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            ) {
                //cinco erros seguidos: tenta com um player novo
                if (failures[0] > 0 && failures[0] % 5 == 0) onRebuild()
                else { player.prepare(); player.playWhenReady = currentAutoPlayState.value }
            }
        }
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                //antes ele desistia depois de 6 erros e o fundo ficava parado até reabrir o Launcher
                if (failures[0] < 3 || failures[0] % 10 == 0) videoLog("error ${error.errorCodeName} (${failures[0] + 1}): ${error.cause ?: error}")
                handler.removeCallbacks(retry)
                handler.postDelayed(retry, VideoWatch.retryDelay(failures[0]))
                failures[0]++
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) failures[0] = 0
            }
        }
        player.addListener(listener)
        onDispose {
            handler.removeCallbacks(retry)
            player.removeListener(listener)
        }
    }

    //Vigia: o vídeo pode parar sem dar erro nenhum (decodificador travado, quadro preso na fila da tela)
    val redraw = remember { mutableIntStateOf(0) }
    LaunchedEffect(player, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val watch = VideoWatch(failures[1])
            while (true) {
                kotlinx.coroutines.delay(VideoWatch.EVERY_MS)
                val should = currentAutoPlayState.value && player.mediaItemCount > 0 &&
                    //parado por erro: quem cuida é a nova tentativa acima
                    player.playerError == null && player.playbackState != Player.STATE_ENDED &&
                    player.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
                if (!should) { watch.rest(); continue }
                val frames = player.videoDecoderCounters?.let { c ->
                    c.ensureUpdated()
                    c.renderedOutputBufferCount.toLong() + c.skippedOutputBufferCount + c.droppedBufferCount
                } ?: -1L
                when (val action = watch.step(android.os.SystemClock.elapsedRealtime(), frames, player.currentPosition)) {
                    VideoWatch.Action.NONE -> if (watch.moved) failures[1] = 0
                    VideoWatch.Action.REDRAW -> {
                        player.playWhenReady = true
                        redraw.intValue++
                        playerView.videoSurfaceView?.invalidate()
                    }
                    else -> {
                        videoLog("stuck: ${action.name}, state ${player.playbackState}, at ${player.currentPosition} ms, $frames frames, ${player.videoFormat?.let { "${it.width}x${it.height} ${it.sampleMimeType}" }}")
                        if (action == VideoWatch.Action.REBUILD) { failures[1]++; onRebuild(); break }
                        player.stop()
                        player.prepare()
                        player.playWhenReady = true
                    }
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    //o outro processo (jogo/Launcher) tocou o mesmo vídeo depois: continua de onde ele parou
                    if (syncFile != null && player.mediaItemCount > 0) {
                        VideoSync.read(syncFile, videoUri, syncState.lastWrite)?.let { player.seekTo(it) }
                    }
                    //Volta do segundo plano: recria o decodificador e continua de onde parou
                    if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) {
                        player.prepare()
                    }
                    player.playWhenReady = currentAutoPlayState.value
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (syncFile != null) syncState.lastWrite = VideoSync.write(syncFile, videoUri, player)
                }
                Lifecycle.Event.ON_STOP -> {
                    //Em segundo plano (ex.: jogando) solta o decodificador de vídeo e o buffer,
                    //em vez de só pausar e deixar tudo ocupando RAM e o hardware de vídeo
                    player.playWhenReady = false
                    player.stop()
                }
                else -> {}
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            //release() trava a thread principal até o decodificador ser solto. Como isto roda no meio
            //da troca de página, aqui só paramos o player (não bloqueia) e deixamos o release() para
            //quando a interface estiver parada.
            playerView.player = null
            player.playWhenReady = false
            player.stop()
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            var released = false
            val release = Runnable { if (!released) { released = true; runCatching { player.release() } } }
            handler.postDelayed({ android.os.Looper.myQueue().addIdleHandler { release.run(); false } }, 900L)
            //com a interface sempre desenhando pode não sobrar folga nenhuma: solta de qualquer jeito
            handler.postDelayed(release, 6_000L)
        }
    }

    AndroidView(
        factory = { playerView },
        //ler "redraw" aqui faz a tela pedir o vídeo de novo quando o vigia manda
        modifier = modifier.fillMaxSize().drawWithContent { redraw.intValue; drawContent() }
    )

    //declarado por último: no descarte roda antes do stop() acima, com a posição ainda válida
    if (syncFile != null) {
        DisposableEffect(player, syncFile) {
            onDispose { syncState.lastWrite = VideoSync.write(syncFile, videoUri, player) }
        }
    }
}

private fun videoLog(text: String) {
    runCatching { com.russoviller.cryogenic.utils.logging.Logger.warning("VideoPlayer", "Wallpaper $text") }
}

/**
 * Posição dos vídeos com [VideoPlayer] resumeKey: guarda onde cada wallpaper estava quando o player
 * saiu da tela, e quanto tempo passou desde então, para o novo player continuar no mesmo ponto
 * do loop. Se ainda existe outro player vivo com a mesma chave (troca com animação), copia dele.
 */
private object VideoResume {
    private class Saved(val position: Long, val duration: Long, val at: Long)

    private val live = HashMap<String, MutableList<ExoPlayer>>()
    private val saved = HashMap<String, Saved>()

    fun startPosition(key: String, self: ExoPlayer): Long? {
        live[key]?.firstOrNull { it !== self && it.playbackState == Player.STATE_READY }?.let {
            return it.currentPosition
        }
        val entry = saved[key] ?: return null
        val elapsed = (android.os.SystemClock.elapsedRealtime() - entry.at).coerceAtLeast(0L)
        val position = entry.position + elapsed
        return if (entry.duration > 0) position % entry.duration else entry.position
    }

    fun attach(key: String, player: ExoPlayer) {
        live.getOrPut(key) { mutableListOf() }.add(player)
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    player.duration.takeIf { it != C.TIME_UNSET && it > 0 }?.let { durations[key] = it }
                }
            }
        })
    }

    /** Duração conhecida de cada chave (depois de stop() o player pode não informar mais). */
    private val durations = HashMap<String, Long>()

    fun detach(key: String, player: ExoPlayer) {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
            ?.also { durations[key] = it } ?: durations[key] ?: 0L
        val position = player.currentPosition
        if (player.mediaItemCount > 0 && (position > 0 || saved[key] == null)) {
            saved[key] = Saved(position = position, duration = duration, at = android.os.SystemClock.elapsedRealtime())
        }
        live[key]?.let { list ->
            list.remove(player)
            if (list.isEmpty()) live.remove(key)
        }
    }
}

/**
 * Posição do wallpaper compartilhada entre o Launcher e o processo do jogo por um arquivo pequeno
 * (uri, posição, horário e quem gravou). Só vale para o mesmo vídeo.
 */
internal object VideoSync {
    class State { var lastWrite = 0L }

    fun write(file: java.io.File, uri: Uri, player: ExoPlayer): Long {
        if (player.mediaItemCount == 0) return 0L
        val now = System.currentTimeMillis()
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = java.io.File(file.parentFile, file.name + ".tmp")
            tmp.writeText("$uri\n${player.currentPosition}\n$now\n${android.os.Process.myPid()}")
            if (!tmp.renameTo(file)) {
                file.writeText(tmp.readText())
                tmp.delete()
            }
        }
        return now
    }

    /** Posição gravada pelo OUTRO processo depois de [after]; null se não houver. */
    fun read(file: java.io.File, uri: Uri, after: Long): Long? = runCatching {
        if (!file.isFile) return@runCatching null
        val lines = file.readLines()
        if (lines.size < 4 || lines[0] != uri.toString()) return@runCatching null
        val pos = lines[1].toLong()
        val at = lines[2].toLong()
        val pid = lines[3].toInt()
        if (pid == android.os.Process.myPid() || at <= after) null else pos.coerceAtLeast(0L)
    }.getOrNull()
}
