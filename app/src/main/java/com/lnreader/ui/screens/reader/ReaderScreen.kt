package com.lnreader.ui.screens.reader

import android.app.Activity
import android.content.Intent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnreader.data.preferences.AppSettings
import com.lnreader.data.preferences.ReaderFont
import com.lnreader.data.preferences.ReaderTextAlign
import com.lnreader.data.preferences.ReaderThemePreset
import com.lnreader.data.preferences.SettingsDataStore
import com.lnreader.data.reader.HtmlContentParser
import com.lnreader.data.reader.ReaderBlock
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.theme.toFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    novelId: Long,
    initialChapterId: Long,
    repository: LNReaderRepository,
    settingsStore: SettingsDataStore,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val novel by repository.observeNovel(novelId).collectAsStateWithLifecycle(initialValue = null)
    val chapters by repository.observeChapters(novelId).collectAsStateWithLifecycle(initialValue = emptyList())
    var activeChapterId by remember(initialChapterId) { mutableLongStateOf(initialChapterId) }
    val activeChapter = chapters.firstOrNull { it.id == activeChapterId }
    val activeIndex = chapters.indexOfFirst { it.id == activeChapterId }

    var chromeVisible by remember { mutableStateOf(true) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showChapterSheet by remember { mutableStateOf(false) }
    var showTtsSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val blocks = remember(activeChapter?.content) {
        HtmlContentParser.parseToBlocks(activeChapter?.content.orEmpty())
    }

    val readerBg = Color(settings.readerTheme.backgroundHex)
    val readerFg = Color(settings.readerTheme.textHex)
    val readerSurface = Color(settings.readerTheme.surfaceHex)
    val readerFontFamily = settings.readerFont.toFontFamily()

    // Keep screen on while reading if enabled
    DisposableEffect(settings.keepScreenOn) {
        val window = (context as? Activity)?.window
        if (settings.keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Native Android Text-To-Speech controller (mirrors nitro-tts)
    var ttsReady by remember { mutableStateOf(false) }
    var ttsSpeaking by remember { mutableStateOf(false) }
    var ttsParagraphIdx by remember { mutableIntStateOf(0) }
    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.getDefault()
                ttsReady = true
            }
        }
        instance
    }

    fun speakParagraph(index: Int) {
        val target = blocks.getOrNull(index)
        if (target == null || target.plainText.isBlank()) {
            if (index + 1 < blocks.size) {
                speakParagraph(index + 1)
            } else {
                ttsSpeaking = false
            }
            return
        }
        ttsParagraphIdx = index
        ttsSpeaking = true
        tts.setSpeechRate(settings.ttsSpeechRate)
        tts.setPitch(settings.ttsPitch)
        tts.speak(target.plainText, TextToSpeech.QUEUE_FLUSH, null, "p_$index")
        scope.launch {
            listState.animateScrollToItem((index + 1).coerceAtMost(blocks.size))
        }
    }

    LaunchedEffect(ttsReady, blocks) {
        if (!ttsReady) return@LaunchedEffect
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                val idx = utteranceId?.removePrefix("p_")?.toIntOrNull() ?: return
                scope.launch {
                    if (ttsSpeaking && idx + 1 < blocks.size) {
                        speakParagraph(idx + 1)
                    } else {
                        ttsSpeaking = false
                    }
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                ttsSpeaking = false
            }
        })
    }

    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    // Track scroll progress %
    val progressPercent by remember(blocks.size) {
        derivedStateOf {
            if (blocks.isEmpty()) 0
            else {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                ((lastVisible.toFloat() / (blocks.size + 1).toFloat()) * 100f).toInt().coerceIn(0, 100)
            }
        }
    }

    // Reset scroll & stop TTS when changing chapter
    LaunchedEffect(activeChapterId) {
        tts.stop()
        ttsSpeaking = false
        ttsParagraphIdx = 0
        listState.scrollToItem(0)
        // Mark opened in history immediately
        repository.recordChapterProgress(
            novelId = novelId,
            chapterId = activeChapterId,
            progressPercent = 1,
            deltaSeconds = 0,
            markRead = false
        )
    }

    // Periodically persist reading progress & time spent
    LaunchedEffect(activeChapterId, progressPercent) {
        delay(2500)
        repository.recordChapterProgress(
            novelId = novelId,
            chapterId = activeChapterId,
            progressPercent = progressPercent,
            deltaSeconds = 2,
            markRead = progressPercent >= 92
        )
    }

    val textAlign = when (settings.readerTextAlign) {
        ReaderTextAlign.LEFT -> TextAlign.Start
        ReaderTextAlign.JUSTIFY -> TextAlign.Justify
        ReaderTextAlign.CENTER -> TextAlign.Center
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(readerBg)
    ) {
        if (activeChapter == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = readerFg)
            }
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = settings.readerPaddingDp.dp,
                    end = settings.readerPaddingDp.dp,
                    top = 84.dp,
                    bottom = 116.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { chromeVisible = !chromeVisible }
            ) {
                item(key = "chapter_header") {
                    Column(modifier = Modifier.padding(bottom = 12.dp)) {
                        Text(
                            text = activeChapter.name,
                            fontFamily = readerFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (settings.readerTextSize + 6f).sp,
                            lineHeight = (settings.readerTextSize + 12f).sp,
                            color = readerFg
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = readerFg.copy(alpha = 0.2f))
                    }
                }

                itemsIndexed(blocks, key = { idx, _ -> "blk_$idx" }) { idx, block ->
                    val highlight = ttsSpeaking && idx == ttsParagraphIdx
                    val bgModifier = if (highlight) {
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    } else Modifier.fillMaxWidth()

                    when (block) {
                        is ReaderBlock.Heading -> Text(
                            text = block.text,
                            fontFamily = readerFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (settings.readerTextSize + (5 - block.level.coerceIn(1, 4))).sp,
                            lineHeight = (settings.readerTextSize * 1.45f).sp,
                            color = readerFg,
                            modifier = bgModifier.padding(top = 8.dp)
                        )

                        is ReaderBlock.Quote -> Box(
                            modifier = bgModifier
                                .border(
                                    width = 1.dp,
                                    color = readerFg.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .background(readerSurface.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = block.text,
                                fontFamily = readerFontFamily,
                                fontStyle = FontStyle.Italic,
                                fontSize = (settings.readerTextSize - 1f).sp,
                                lineHeight = (settings.readerTextSize * settings.readerLineHeight).sp,
                                color = readerFg.copy(alpha = 0.88f)
                            )
                        }

                        ReaderBlock.Divider -> HorizontalDivider(
                            color = readerFg.copy(alpha = 0.22f),
                            modifier = Modifier.padding(vertical = 8.dp)
                        )

                        is ReaderBlock.Paragraph -> Text(
                            text = block.text,
                            fontFamily = readerFontFamily,
                            fontSize = settings.readerTextSize.sp,
                            lineHeight = (settings.readerTextSize * settings.readerLineHeight).sp,
                            textAlign = textAlign,
                            color = readerFg,
                            modifier = bgModifier
                        )
                    }
                }

                // Bottom next-chapter button
                item(key = "chapter_footer") {
                    Spacer(modifier = Modifier.height(24.dp))
                    val nextChapter = chapters.getOrNull(activeIndex + 1)
                    if (nextChapter != null) {
                        Button(
                            onClick = {
                                scope.launch {
                                    repository.markChaptersRead(novelId, listOf(activeChapterId), read = true)
                                    activeChapterId = nextChapter.id
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("reader_next_chapter_button")
                        ) {
                            Text(
                                text = "Next: ${nextChapter.name}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = "End of book",
                            style = MaterialTheme.typography.titleSmall,
                            color = readerFg.copy(alpha = 0.6f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Tiny persistent bottom progress hint
        if (!chromeVisible) {
            Text(
                text = "${activeChapter?.name.orEmpty()} • $progressPercent%",
                style = MaterialTheme.typography.labelSmall,
                color = readerFg.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 6.dp)
            )
        }

        // Top overlay bar
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = readerSurface.copy(alpha = 0.96f),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = readerFg)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = novel?.name.orEmpty(),
                            style = MaterialTheme.typography.titleSmall,
                            color = readerFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeChapter?.name.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = readerFg.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    activeChapter?.let { ch ->
                        IconButton(onClick = {
                            scope.launch { repository.toggleChapterBookmark(ch.id, !ch.bookmark) }
                        }) {
                            Icon(
                                imageVector = if (ch.bookmark) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Bookmark chapter",
                                tint = if (ch.bookmark) MaterialTheme.colorScheme.secondary else readerFg
                            )
                        }
                        IconButton(onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "${novel?.name.orEmpty()} — ${ch.name}")
                            }
                            context.startActivity(Intent.createChooser(send, "Share chapter"))
                        }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share chapter", tint = readerFg)
                        }
                    }
                }
            }
        }

        // Bottom overlay controls
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                color = readerSurface.copy(alpha = 0.96f),
                tonalElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            enabled = activeIndex > 0,
                            onClick = {
                                chapters.getOrNull(activeIndex - 1)?.let { activeChapterId = it.id }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = "Previous chapter", tint = readerFg)
                        }
                        Slider(
                            value = if (chapters.size > 1) activeIndex.coerceAtLeast(0).toFloat() else 0f,
                            onValueChange = { idx ->
                                chapters.getOrNull(idx.toInt())?.let { activeChapterId = it.id }
                            },
                            valueRange = 0f..(chapters.size - 1).coerceAtLeast(1).toFloat(),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            enabled = activeIndex in 0 until chapters.lastIndex,
                            onClick = {
                                chapters.getOrNull(activeIndex + 1)?.let { activeChapterId = it.id }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = "Next chapter", tint = readerFg)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        IconButton(onClick = { showChapterSheet = true }) {
                            Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, contentDescription = "Chapters", tint = readerFg)
                        }
                        IconButton(onClick = { showTtsSheet = true }) {
                            Icon(
                                Icons.Rounded.RecordVoiceOver,
                                contentDescription = "Read aloud (TTS)",
                                tint = if (ttsSpeaking) MaterialTheme.colorScheme.primary else readerFg
                            )
                        }
                        IconButton(
                            onClick = { showSettingsSheet = true },
                            modifier = Modifier.testTag("reader_settings_button")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Reader settings", tint = readerFg)
                        }
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }, sheetState = state) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Reader appearance", style = MaterialTheme.typography.titleMedium)

                // Theme swatches
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ReaderThemePreset.entries.forEach { preset ->
                        val selected = settings.readerTheme == preset
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable {
                                scope.launch { settingsStore.update { it.copy(readerTheme = preset) } }
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.backgroundHex))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("Aa", color = Color(preset.textHex), fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(preset.label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // Font selector
                Text("Font family", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReaderFont.entries.forEach { font ->
                        FilterChip(
                            selected = settings.readerFont == font,
                            onClick = { scope.launch { settingsStore.update { it.copy(readerFont = font) } } },
                            label = { Text(font.label, fontFamily = font.toFontFamily()) }
                        )
                    }
                }

                // Size slider
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Text size", modifier = Modifier.width(90.dp), style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = settings.readerTextSize,
                        onValueChange = { v -> scope.launch { settingsStore.update { it.copy(readerTextSize = v) } } },
                        valueRange = 13f..30f,
                        modifier = Modifier.weight(1f)
                    )
                    Text("${settings.readerTextSize.toInt()}sp", modifier = Modifier.width(42.dp), style = MaterialTheme.typography.labelMedium)
                }

                // Line height
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Line spacing", modifier = Modifier.width(90.dp), style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = settings.readerLineHeight,
                        onValueChange = { v -> scope.launch { settingsStore.update { it.copy(readerLineHeight = v) } } },
                        valueRange = 1.25f..2.2f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(String.format(Locale.US, "%.1fx", settings.readerLineHeight), modifier = Modifier.width(42.dp), style = MaterialTheme.typography.labelMedium)
                }

                // Alignment
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderTextAlign.entries.forEach { align ->
                        FilterChip(
                            selected = settings.readerTextAlign == align,
                            onClick = { scope.launch { settingsStore.update { it.copy(readerTextAlign = align) } } },
                            label = { Text(align.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Keep screen awake")
                    Switch(
                        checked = settings.keepScreenOn,
                        onCheckedChange = { checked ->
                            scope.launch { settingsStore.update { it.copy(keepScreenOn = checked) } }
                        }
                    )
                }
            }
        }
    }

    if (showChapterSheet) {
        ModalBottomSheet(onDismissRequest = { showChapterSheet = false }) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                Text(
                    "Chapters (${chapters.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
                HorizontalDivider()
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    itemsIndexed(chapters, key = { _, ch -> ch.id }) { _, ch ->
                        val isCurrent = ch.id == activeChapterId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeChapterId = ch.id
                                    showChapterSheet = false
                                }
                                .background(
                                    if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    else Color.Transparent
                                )
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ch.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                                ),
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (ch.bookmark) {
                                Icon(Icons.Rounded.Bookmark, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTtsSheet) {
        ModalBottomSheet(onDismissRequest = { showTtsSheet = false }) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Read aloud (Text-to-Speech)", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { speakParagraph((ttsParagraphIdx - 1).coerceAtLeast(0)) }) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous paragraph")
                    }
                    IconButton(
                        onClick = {
                            if (ttsSpeaking) {
                                tts.stop()
                                ttsSpeaking = false
                            } else {
                                speakParagraph(ttsParagraphIdx)
                            }
                        },
                        modifier = Modifier.size(64.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (ttsSpeaking) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (ttsSpeaking) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }
                    IconButton(onClick = { speakParagraph((ttsParagraphIdx + 1).coerceAtMost((blocks.size - 1).coerceAtLeast(0))) }) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next paragraph")
                    }
                    IconButton(onClick = {
                        tts.stop()
                        ttsSpeaking = false
                        ttsParagraphIdx = 0
                    }) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Speed", modifier = Modifier.width(64.dp))
                    Slider(
                        value = settings.ttsSpeechRate,
                        onValueChange = { r ->
                            scope.launch { settingsStore.update { it.copy(ttsSpeechRate = r) } }
                            tts.setSpeechRate(r)
                        },
                        valueRange = 0.6f..2.0f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(String.format(Locale.US, "%.2fx", settings.ttsSpeechRate), modifier = Modifier.width(48.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Pitch", modifier = Modifier.width(64.dp))
                    Slider(
                        value = settings.ttsPitch,
                        onValueChange = { p ->
                            scope.launch { settingsStore.update { it.copy(ttsPitch = p) } }
                            tts.setPitch(p)
                        },
                        valueRange = 0.7f..1.5f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(String.format(Locale.US, "%.2fx", settings.ttsPitch), modifier = Modifier.width(48.dp))
                }
            }
        }
    }
}
