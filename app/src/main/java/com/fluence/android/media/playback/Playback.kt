package com.fluence.android.media.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.fluence.android.data.api.AudioAsset
import com.fluence.android.data.api.FluenceApi
import com.fluence.android.media.capture.WavClip
import okhttp3.OkHttpClient

@OptIn(UnstableApi::class)
class Playback(context: Context, client: OkHttpClient, private val onError: (String?) -> Unit) {
    private val player = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(AudioAttributes.DEFAULT, true)
        setHandleAudioBecomingNoisy(true)
        addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                onError("Could not play this audio. It may have expired or been removed.")
            }
        })
    }
    private val network = ProgressiveMediaSource.Factory(OkHttpDataSource.Factory(client))

    fun play(assets: List<AudioAsset>, api: FluenceApi) {
        val sources = assets.mapNotNull { asset ->
            asset.playbackUrl?.let(api::playbackUrl)?.let {
                network.createMediaSource(MediaItem.fromUri(it.toString()))
            }
        }
        if (sources.isEmpty()) {
            onError("Audio unavailable.")
            return
        }
        onError(null)
        player.setMediaSources(sources)
        player.prepare()
        player.play()
    }

    fun play(clip: WavClip) {
        onError(null)
        val source = ProgressiveMediaSource.Factory(DataSource.Factory { ByteArrayDataSource(clip.bytes) })
            .createMediaSource(MediaItem.fromUri("memory:///turn.wav"))
        player.setMediaSource(source)
        player.prepare()
        player.play()
    }

    fun speed(rate: Float) { player.setPlaybackSpeed(rate) }
    fun stop() { player.stop(); player.clearMediaItems() }
    fun release() { player.release() }
}
