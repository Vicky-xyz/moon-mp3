package com.moon.player.online

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource

/**
 * Media3 DataSource.Factory that transparently resolves ytm://<videoId> URIs
 * on ExoPlayer's loader thread while passing local content:// and file:// URIs untouched.
 */
@OptIn(UnstableApi::class)
object StreamDataSourceFactory {
    fun create(ctx: Context): DataSource.Factory {
        val appCtx = ctx.applicationContext
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
        val upstream = DefaultDataSource.Factory(appCtx, httpFactory)
        return ResolvingDataSource.Factory(upstream) { dataSpec ->
            val resolved = StreamResolver.resolvePlayableUri(appCtx, dataSpec.uri)
            if (resolved == dataSpec.uri) dataSpec else dataSpec.withUri(resolved)
        }
    }
}
