package core

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.request.crossfade

fun getAsyncImageLoader(context: PlatformContext) = ImageLoader.Builder(context).crossfade(true).build()
