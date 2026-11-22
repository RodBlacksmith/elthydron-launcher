package com.elthydron.launcher.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.elthydron.launcher.MainActivity
import com.elthydron.launcher.ui.theme.ElthBackground
import com.elthydron.launcher.ui.theme.LocalPalette
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(act: MainActivity, homeEvents: Int) {
    val state = act.store.state
    val scope = rememberCoroutineScope()

    var drawerOpen by remember { mutableStateOf(false) }
    var pickAppForPage by remember { mutableStateOf<Long?>(null) }
    var editMode by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var widgetPickerFor by remember { mutableStateOf<Long?>(null) }
    var framePage by remember { mutableStateOf<Long?>(null) }

    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val target = framePage
        framePage = null
        if (uri != null && target != null) act.addPictureFrame(target, uri)
    }

    val pagerState = rememberPagerState(
        initialPage = state.homeIndex.coerceIn(0, state.pages.lastIndex),
    ) { act.store.state.pages.size }

    val currentIndex = pagerState.currentPage.coerceIn(0, state.pages.lastIndex)
    val currentPage = state.pages[currentIndex]

    // Home button while already home: close everything and go to the home page.
    LaunchedEffect(homeEvents) {
        if (homeEvents == 0) return@LaunchedEffect
        drawerOpen = false
        pickAppForPage = null
        editMode = false
        showSettings = false
        widgetPickerFor = null
        val s = act.store.state
        val home = s.homeIndex.coerceIn(0, s.pages.lastIndex)
        if (pagerState.currentPage != home) pagerState.animateScrollToPage(home)
    }

    BackHandler(enabled = drawerOpen || editMode || showSettings || widgetPickerFor != null) {
        when {
            widgetPickerFor != null -> widgetPickerFor = null
            showSettings -> showSettings = false
            drawerOpen -> {
                drawerOpen = false
                pickAppForPage = null
            }
            editMode -> editMode = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        ElthBackground(state.useWallpaper)

        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            if (!act.isDefaultHome && !editMode) {
                DefaultHomeBanner { act.requestDefaultHome() }
            }
            if (editMode) {
                EditBar(
                    title = currentPage.title,
                    pageNumber = currentIndex + 1,
                    pageCount = state.pages.size,
                    onPrev = { scope.launch { pagerState.animateScrollToPage((currentIndex - 1).coerceAtLeast(0)) } },
                    onNext = {
                        scope.launch {
                            pagerState.animateScrollToPage((currentIndex + 1).coerceAtMost(act.store.state.pages.lastIndex))
                        }
                    },
                    onAddApp = {
                        pickAppForPage = currentPage.id
                        drawerOpen = true
                    },
                    onAddWidget = { widgetPickerFor = currentPage.id },
                    onAddClock = { act.addClock(currentPage.id) },
                    onAddFrame = {
                        framePage = currentPage.id
                        pickPicture.launch("image/*")
                    },
                    onSettings = { showSettings = true },
                    onDone = { editMode = false },
                )
            }

            // Swipe up → app drawer. Swipe down → notifications.
            val swipe = if (editMode) Modifier else Modifier.pointerInput(Unit) {
                val threshold = 64.dp.toPx()
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -threshold) drawerOpen = true
                        else if (total > threshold) act.expandNotifications()
                    },
                    onDragCancel = { total = 0f },
                ) { change, dragAmount ->
                    change.consume()
                    total += dragAmount
                }
            }

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !editMode,
                modifier = Modifier.weight(1f).fillMaxWidth().then(swipe),
            ) { index ->
                val page = act.store.state.pages.getOrNull(index)
                if (page != null) {
                    GridPage(
                        act = act,
                        page = page,
                        cols = act.store.state.columns,
                        rows = act.store.state.rows,
                        editMode = editMode,
                        onEnterEdit = { editMode = true },
                    )
                }
            }

            PageIndicator(state.pages.size, currentIndex) { drawerOpen = true }
        }

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            AppDrawer(
                act = act,
                pickMode = pickAppForPage != null,
                onPick = { app ->
                    val target = pickAppForPage
                    if (target != null) act.addApp(target, app.pkg, app.cls, app.userSerial)
                    pickAppForPage = null
                    drawerOpen = false
                },
                onAddToHome = { app ->
                    act.addApp(currentPage.id, app.pkg, app.cls, app.userSerial)
                    drawerOpen = false
                },
                onClose = {
                    drawerOpen = false
                    pickAppForPage = null
                },
            )
        }

        val pickerPage = widgetPickerFor
        if (pickerPage != null) {
            WidgetPicker(
                act = act,
                onPick = { info ->
                    widgetPickerFor = null
                    act.beginAddWidget(info, pickerPage)
                },
                onDismiss = { widgetPickerFor = null },
            )
        }

        if (showSettings) {
            SettingsScreen(act = act, onDismiss = { showSettings = false })
        }
    }
}

@Composable
private fun DefaultHomeBanner(onSet: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(p.surface)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Make Elthydron your home screen", color = p.text, modifier = Modifier.weight(1f))
        TextButton(onClick = onSet) { Text("Set") }
    }
}

@Composable
private fun EditBar(
    title: String,
    pageNumber: Int,
    pageCount: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onAddApp: () -> Unit,
    onAddWidget: () -> Unit,
    onAddClock: () -> Unit,
    onAddFrame: () -> Unit,
    onSettings: () -> Unit,
    onDone: () -> Unit,
) {
    val p = LocalPalette.current
    var elthMenu by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(p.surfaceSolid)
            .padding(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPrev, enabled = pageNumber > 1) { Text("◀") }
            Text(
                "$title · $pageNumber/$pageCount",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                color = p.text,
                maxLines = 1,
            )
            TextButton(onClick = onNext, enabled = pageNumber < pageCount) { Text("▶") }
            Button(onClick = onDone) { Text("Done") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onAddApp) { Text("+ App") }
            TextButton(onClick = onAddWidget) { Text("+ Widget") }
            Box {
                TextButton(onClick = { elthMenu = true }) { Text("+ Elthydron") }
                DropdownMenu(expanded = elthMenu, onDismissRequest = { elthMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Clock & P.F. date") },
                        onClick = {
                            elthMenu = false
                            onAddClock()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Picture frame (photos & GIFs)") },
                        onClick = {
                            elthMenu = false
                            onAddFrame()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Vyr, your assistant (coming in stage 2)") },
                        onClick = { elthMenu = false },
                        enabled = false,
                    )
                    DropdownMenuItem(
                        text = { Text("Character sheet & map (coming in stage 3)") },
                        onClick = { elthMenu = false },
                        enabled = false,
                    )
                }
            }
            TextButton(onClick = onSettings) { Text("⚙ Settings") }
        }
    }
}

@Composable
private fun PageIndicator(count: Int, current: Int, onOpenDrawer: () -> Unit) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onOpenDrawer).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("︿", color = p.textDim, fontSize = 14.sp)
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            repeat(count) { i ->
                val selected = i == current
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .size(if (selected) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (selected) p.accent else p.textDim.copy(alpha = 0.5f))
                )
            }
        }
    }
}
