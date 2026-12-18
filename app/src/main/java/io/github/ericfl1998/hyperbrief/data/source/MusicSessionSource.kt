package io.github.ericfl1998.hyperbrief.data.source

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import io.github.ericfl1998.hyperbrief.data.model.MusicRecommendData
import io.github.ericfl1998.hyperbrief.data.model.MusicSource

internal class MusicSessionSource(private val context: Context) {
    fun read(provider: MusicProvider): MusicRecommendData? = sessions(provider)
        .sortedByDescending { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        .firstNotNullOfOrNull { controller ->
            val metadata = controller.metadata ?: return@firstNotNullOfOrNull null
            val title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?.takeIf(String::isNotBlank) ?: return@firstNotNullOfOrNull null
            MusicRecommendData(
                songTitle = title,
                artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                coverUrl = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                    ?: metadata.getString(MediaMetadata.METADATA_KEY_ART_URI).orEmpty(),
                tag = "继续收听",
                provider = provider,
                songId = metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID).orEmpty(),
                source = MusicSource.MEDIA_SESSION
            )
        }

    fun activate(data: MusicRecommendData): Boolean {
        val provider = data.provider
        if (data.source == MusicSource.MEDIA_SESSION) {
            val controller = sessions(provider).firstOrNull { controller ->
                val metadata = controller.metadata ?: return@firstOrNull false
                metadata.getString(MediaMetadata.METADATA_KEY_TITLE) == data.songTitle &&
                    metadata.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty() == data.artist &&
                    (data.songId.isBlank() || metadata.getString(MediaMetadata.METADATA_KEY_MEDIA_ID) == data.songId)
            }
            val state = controller?.playbackState
            if (state?.state == PlaybackState.STATE_PLAYING) return true
            if (controller != null && state != null &&
                state.actions and (PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE) != 0L
            ) {
                if (runCatching { controller.transportControls.play() }.isSuccess) return true
            }
        }
        val uri = MusicRecommendationCodec.playbackUri(data)
        if (uri != null && launch(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(provider.packages.first()))) {
            return true
        }
        return if (data.source == MusicSource.ENTRY) openProvider(provider) else false
    }

    private fun sessions(provider: MusicProvider): List<MediaController> = runCatching {
        context.getSystemService(MediaSessionManager::class.java)
            ?.getActiveSessions(ComponentName(context, SuggestionListenerService::class.java))
            .orEmpty().filter { it.packageName in provider.packages }
    }.getOrDefault(emptyList())

    private fun openProvider(provider: MusicProvider): Boolean {
        val packageName = ServiceProviderDetector.installedPackage(context, provider.packages) ?: return false
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return launch(intent)
    }

    private fun launch(intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
