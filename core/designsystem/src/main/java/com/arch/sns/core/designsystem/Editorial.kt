package com.arch.sns.core.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.Image
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder
import coil.request.ImageRequest

val EditorialInk = Powder.onSurface
val EditorialInkSoft = Powder.onSurfaceVariant
val EditorialMute = Powder.outline
val EditorialPaper = Powder.background
val EditorialMist = Powder.surfaceContainerLow
val EditorialLine = Powder.surfaceContainerHigh
val EditorialLineSoft = Powder.outlineVariant.copy(alpha = 0.6f)
val EditorialTerracotta = Powder.primary
val EditorialHeader = Powder.background.copy(alpha = 0.8f)

data class PhotoFrame(
    val widthScale: Float = 1f,
    val heightScale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
)

val LocalEditorialLoader = staticCompositionLocalOf<ImageLoader> {
    error("Editorial image loader is missing")
}

@Composable
fun ProvideEditorialImages(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val loader = remember(context) {
        ImageLoader.Builder(context)
            .components { add(SvgDecoder.Factory()) }
            .build()
    }
    CompositionLocalProvider(LocalEditorialLoader provides loader, content = content)
}

@Composable
fun AssetIcon(
    name: String,
    width: Dp,
    height: Dp,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val context = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data("file:///android_asset/editorial/$name")
            .build(),
        imageLoader = LocalEditorialLoader.current,
        contentDescription = contentDescription,
        modifier = modifier.size(width, height),
        contentScale = ContentScale.Fit,
        colorFilter = tint?.let(ColorFilter::tint),
    )
}

@Composable
fun FramedImage(
    @DrawableRes resId: Int,
    frame: PhotoFrame,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Box(modifier.clipToBounds()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(resId),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .requiredWidth(maxWidth * frame.widthScale)
                    .requiredHeight(maxHeight * frame.heightScale)
                    .offset(x = maxWidth * frame.offsetX, y = maxHeight * frame.offsetY),
            )
        }
    }
}
