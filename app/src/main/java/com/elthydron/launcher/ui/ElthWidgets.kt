package com.elthydron.launcher.ui

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Outline
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.AlarmClock
import android.text.format.DateFormat
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.elth.ElthCalendar
import com.elthydron.launcher.ui.theme.LabelShadow
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Big clock with the date in P.F. Tap it to open your alarms. */
@Composable
fun ClockWidget(heightDp: Dp, editMode: Boolean) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            val msToNextMinute = (60 - now.second) * 1000L - now.nano / 1_000_000L + 50L
            delay(msToNextMinute.coerceAtLeast(500L))
        }
    }

    val pattern = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm"
    val timeSize = (heightDp.value * 0.42f).coerceIn(28f, 110f).sp
    val shadowed = LocalTextStyle.current.copy(shadow = LabelShadow)

    Column(
        Modifier.fillMaxSize().clickable(enabled = !editMode) { openAlarms(ctx) },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            now.format(DateTimeFormatter.ofPattern(pattern)),
            color = p.accent,
            fontSize = timeSize,
            fontWeight = FontWeight.Light,
            maxLines = 1,
            style = shadowed,
        )
        Text(
            ElthCalendar.format(now.toLocalDate()),
            color = p.text,
            fontSize = 15.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
            style = shadowed,
        )
    }
}

/** A framed photo; GIFs play, like the one on your current home screen. */
@Composable
fun PhotoFrame(path: String) {
    val p = LocalPalette.current
    val drawable by produceState<Drawable?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) { loadPicture(path) }
    }
    val d = drawable
    if (d == null) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(p.surface))
        return
    }
    AndroidView(
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                outlineProvider = RoundedOutline(16f * ctx.resources.displayMetrics.density)
                clipToOutline = true
            }
        },
        modifier = Modifier.fillMaxSize(),
        update = { iv ->
            if (iv.drawable !== d) {
                iv.setImageDrawable(d)
                if (Build.VERSION.SDK_INT >= 28 && d is AnimatedImageDrawable) d.start()
            }
        },
    )
}

private class RoundedOutline(private val radius: Float) : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, radius)
    }
}

private fun loadPicture(path: String): Drawable? = try {
    val file = File(path)
    when {
        !file.exists() -> null
        Build.VERSION.SDK_INT >= 28 -> ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > 1400) decoder.setTargetSampleSize(longest / 1400 + 1)
        }
        else -> BitmapFactory.decodeFile(path)?.let { BitmapDrawable(Resources.getSystem(), it) }
    }
} catch (e: Exception) {
    null
}

private fun openAlarms(ctx: Context) {
    try {
        ctx.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
    }
}
