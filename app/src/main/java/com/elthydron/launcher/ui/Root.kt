package com.elthydron.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.data.AppEntry
import com.elthydron.launcher.data.FolderId
import com.elthydron.launcher.ui.theme.ElthBackground
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What an Archive opened "to choose an app" is choosing for. */
sealed class PickTarget {
    object Path : PickTarget()
    data class Folder(val id: FolderId) : PickTarget()
}

const val PAGE_HERO = 0
const val PAGE_HEARTH = 1
const val PAGE_VYR = 2
const val PAGE_OBSERVATORY = 3
const val PAGE_HALLS = 4
const val PAGE_COUNT = 5

/**
 * Five fixed screens, left to right: Hero · Hearth (home) · Vyr · the Observatory · the Halls.
 * The Archive (all apps) slides up from the Hearth.
 */
@Composable
fun Root(act: MainActivity, homeEvents: Int) {
    val vault = act.vault.state
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(initialPage = PAGE_HEARTH) { PAGE_COUNT }

    var archiveOpen by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf<PickTarget?>(null) }
    var folder by remember { mutableStateOf<FolderId?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var widgetPickerOpen by remember { mutableStateOf(false) }
    var stoneOpen by remember { mutableStateOf(false) }
    var logsOpen by remember { mutableStateOf(false) }

    // Home while already home: close everything and return to the Hearth.
    LaunchedEffect(homeEvents) {
        if (homeEvents == 0) return@LaunchedEffect
        archiveOpen = false
        pick = null
        folder = null
        settingsOpen = false
        widgetPickerOpen = false
        stoneOpen = false
        logsOpen = false
        if (pager.currentPage != PAGE_HEARTH) pager.animateScrollToPage(PAGE_HEARTH)
    }

    // Keep the calendar and alarm fresh while the launcher is open.
    LaunchedEffect(Unit) {
        while (true) {
            delay(5 * 60 * 1000L)
            act.refresh()
        }
    }

    // Always handled: Back must never close the home screen itself.
    BackHandler(enabled = true) {
        when {
            archiveOpen -> {
                archiveOpen = false
                pick = null
            }
            widgetPickerOpen -> widgetPickerOpen = false
            folder != null -> folder = null
            stoneOpen -> stoneOpen = false
            logsOpen -> logsOpen = false
            settingsOpen -> settingsOpen = false
            pager.currentPage != PAGE_HEARTH -> scope.launch { pager.animateScrollToPage(PAGE_HEARTH) }
            else -> {}
        }
    }

    fun picked(app: AppEntry) {
        when (val target = pick) {
            is PickTarget.Path -> act.vault.addPath(app.key)
            is PickTarget.Folder -> act.vault.addToFolder(target.id, app.key)
            null -> {}
        }
        pick = null
        archiveOpen = false
    }

    Box(Modifier.fillMaxSize()) {
        ElthBackground(vault.useWallpaper)

        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1,
        ) { page ->
            when (page) {
                PAGE_HERO -> HeroScreen(act, onOpenLogs = { logsOpen = true })
                PAGE_HEARTH -> HearthScreen(
                    act = act,
                    onOpenArchive = { archiveOpen = true },
                    onOpenVyr = { scope.launch { pager.animateScrollToPage(PAGE_VYR) } },
                    onOpenSettings = { settingsOpen = true },
                    onAddPath = {
                        pick = PickTarget.Path
                        archiveOpen = true
                    },
                )
                PAGE_VYR -> VyrScreen(act)
                PAGE_OBSERVATORY -> ObservatoryScreen(act, onAddWidget = { widgetPickerOpen = true })
                else -> HallsScreen(act, onOpen = { folder = it }, onOpenStone = { stoneOpen = true })
            }
        }

        PageMarks(pager.currentPage, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 2.dp))

        val openFolder = folder
        if (openFolder != null) {
            FolderOverlay(
                act = act,
                id = openFolder,
                onClose = { folder = null },
                onAdd = {
                    pick = PickTarget.Folder(openFolder)
                    archiveOpen = true
                },
            )
        }

        if (logsOpen) {
            MoonwakeLogsOverlay(act = act, onClose = { logsOpen = false })
        }

        if (stoneOpen) {
            SendingStoneOverlay(act = act, onClose = { stoneOpen = false })
        }

        if (widgetPickerOpen) {
            WidgetPicker(
                act = act,
                onPick = { info ->
                    widgetPickerOpen = false
                    act.beginAddWidget(info)
                },
                onDismiss = { widgetPickerOpen = false },
            )
        }

        if (settingsOpen) {
            SettingsScreen(
                act = act,
                onClose = { settingsOpen = false },
                onAddPath = {
                    pick = PickTarget.Path
                    archiveOpen = true
                },
            )
        }

        AnimatedVisibility(
            visible = archiveOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            ArchiveScreen(
                act = act,
                pick = pick,
                onPicked = { picked(it) },
                onClose = {
                    archiveOpen = false
                    pick = null
                },
                onSettings = {
                    archiveOpen = false
                    settingsOpen = true
                },
            )
        }
    }
}

/** Four small marks at the bottom: which screen you're on. */
@Composable
private fun PageMarks(current: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(modifier) {
        for (i in 0 until PAGE_COUNT) {
            val on = i == current
            Box(
                Modifier
                    .padding(horizontal = 4.dp)
                    .size(if (on) 7.dp else 5.dp)
                    .clip(CircleShape)
                    .background(if (on) p.accent else p.textDim.copy(alpha = 0.45f))
            )
        }
    }
}
