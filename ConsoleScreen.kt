package com.sahlisoft.sqlconsole

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun ConsoleScreen(vm: ConsoleVM, onSettings: () -> Unit) {
    if (vm.viewMode == "classic") ClassicView(vm, onSettings) else TerminalView(vm, onSettings)
}

// ---------------------------------------------------------------------------
// Classic view: everything scrolls together (editor, buttons, result)
// ---------------------------------------------------------------------------

@Composable
private fun ClassicView(vm: ConsoleVM, onSettings: () -> Unit) {
    val listState = rememberLazyListState()
    Box(Modifier.fillMaxSize().background(Bg)) {
        ClassicList(vm, onSettings, listState)
        FastScrollbar(listState, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun ClassicList(vm: ConsoleVM, onSettings: () -> Unit, listState: LazyListState) {
    val hScroll = rememberScrollState()
    val cur = vm.blocks.getOrNull(vm.selected)
    val widths = remember(cur) {
        if (cur is ResultBlock.Table) columnWidths(cur) else emptyList()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(Bg),
        contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 22.dp, bottom = 12.dp),
    ) {
        item { HeaderBar(vm, onSettings) }

        item {
            OutlinedTextField(
                value = vm.sql,
                onValueChange = { vm.sql = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp, max = 220.dp),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                shape = RoundedCornerShape(14.dp),
            )
        }

        item { ActionButtons(vm, terminal = false) }

        item {
            Text(vm.status, fontSize = 13.sp, color = Muted, modifier = Modifier.padding(bottom = 6.dp))
        }

        vm.error?.let { msg -> item { ErrorBox(msg) } }

        if (vm.blocks.size > 1) {
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vm.blocks.forEachIndexed { i, b ->
                        val label = when (b) {
                            is ResultBlock.Table -> "#${i + 1} (${b.rows.size} rows)"
                            is ResultBlock.Message -> "#${i + 1} OK"
                        }
                        FilterChip(
                            selected = i == vm.selected,
                            onClick = { vm.selected = i },
                            label = { Text(label) },
                        )
                    }
                }
            }
        }

        when (cur) {
            is ResultBlock.Table -> tableItems(cur, widths, hScroll, vm.blobAll)
            is ResultBlock.Message -> item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Panel,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        cur.text,
                        modifier = Modifier.padding(16.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        color = TextC,
                    )
                }
            }
            null -> item {
                Text("Results appear here", color = Muted, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

private fun columnWidths(t: ResultBlock.Table): List<Dp> = t.columns.indices.map { i ->
    val longest = t.rows.take(100).maxOfOrNull { (it.getOrNull(i) ?: "<null>").length } ?: 0
    (maxOf(t.columns[i].length, longest) * 8 + 24).coerceIn(72, 300).dp
}

private fun LazyListScope.tableItems(
    t: ResultBlock.Table, widths: List<Dp>, hScroll: ScrollState, full: Boolean,
) {
    item {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Green.copy(alpha = 0.18f))
                .horizontalScroll(hScroll),
        ) {
            Cell("#", 44.dp, bold = true)
            t.columns.forEachIndexed { i, c -> Cell(c, widths[i], bold = true) }
        }
    }
    if (t.rows.isEmpty()) {
        item { Text("No rows.", color = Muted, modifier = Modifier.padding(16.dp)) }
    }
    itemsIndexed(t.rows) { r, row ->
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (r % 2 == 0) Panel else RowAlt)
                .horizontalScroll(hScroll),
        ) {
            Cell((r + 1).toString(), 44.dp, muted = true)
            row.forEachIndexed { i, v ->
                Cell(v ?: "<null>", widths.getOrElse(i) { 72.dp }, isNull = v == null, full = full)
            }
        }
    }
}

@Composable
private fun Cell(
    text: String,
    width: Dp,
    bold: Boolean = false,
    muted: Boolean = false,
    isNull: Boolean = false,
    full: Boolean = false,
) {
    if (full) {
        // Show the complete value: split long text into several Text pieces
        Column(
            Modifier
                .width(width)
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            val parts = if (text.isEmpty()) listOf("") else text.chunked(1500)
            parts.forEach { part ->
                Text(
                    text = part,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontStyle = if (isNull) FontStyle.Italic else FontStyle.Normal,
                    color = if (muted || isNull) Muted else TextC,
                )
            }
        }
        return
    }
    Text(
        text = text,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        fontFamily = FontFamily.Monospace,
        fontSize = 13.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (isNull) FontStyle.Italic else FontStyle.Normal,
        color = if (muted || isNull) Muted else TextC,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

// ---------------------------------------------------------------------------
// Terminal view: looks like isql in cmd
// ---------------------------------------------------------------------------

@Composable
private fun TerminalView(vm: ConsoleVM, onSettings: () -> Unit) {
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()

    LaunchedEffect(vm.transcript) {
        val n = vm.transcript.size
        if (n > 0) {
            listState.scrollToItem(n - 1)
            listState.scrollBy(1_000_000f)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Bg)
            .padding(12.dp),
    ) {
        HeaderBar(vm, onSettings)

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Panel,
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            Box(Modifier.fillMaxSize()) {
            if (vm.transcript.isEmpty()) {
                Text(
                    "Firebird SQL Console\nType a statement below and press Run.",
                    color = Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(12.dp),
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 10.dp, top = 10.dp, end = 22.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items(vm.transcript) { line ->
                    val color = when (line.kind) {
                        TLine.CMD -> Green
                        TLine.ERR -> ErrorRed
                        TLine.INFO -> Muted
                        else -> TextC
                    }
                    if (line.kind == TLine.OUT) {
                        Text(
                            line.text,
                            modifier = Modifier.horizontalScroll(hScroll),
                            softWrap = false,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            color = color,
                        )
                    } else {
                        Text(
                            line.text,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = if (line.kind == TLine.CMD) 8.dp else 0.dp),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            fontWeight = if (line.kind == TLine.CMD) FontWeight.Bold else FontWeight.Normal,
                            color = color,
                        )
                    }
                }
            }
            FastScrollbar(listState, Modifier.align(Alignment.TopEnd))
            }
        }

        Text(vm.status, fontSize = 12.sp, color = Muted, modifier = Modifier.padding(top = 6.dp))

        ActionButtons(vm, terminal = true)

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "SQL>",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = Green,
                modifier = Modifier.padding(end = 8.dp, bottom = 18.dp),
            )
            OutlinedTextField(
                value = vm.sql,
                onValueChange = { vm.sql = it },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 56.dp, max = 150.dp),
                textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                shape = RoundedCornerShape(14.dp),
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Shared pieces
// ---------------------------------------------------------------------------

@Composable
private fun HeaderBar(vm: ConsoleVM, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val dot = when (vm.lastOk) {
            true -> Green
            false -> ErrorRed
            null -> Muted
        }
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dot),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Firebird SQL Console",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = TextC,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = { vm.changeView(if (vm.viewMode == "classic") "console" else "classic") },
        ) { Text(if (vm.viewMode == "classic") "isql view" else "Classic view") }
        IconButton(onClick = onSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Settings")
        }
    }
}

@Composable
private fun ActionButtons(vm: ConsoleVM, terminal: Boolean) {
    val clipboard = LocalClipboardManager.current
    var templatesOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var manage by remember { mutableStateOf(false) }

    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(onClick = { vm.run() }, enabled = !vm.running) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text(if (vm.running) "Running…" else "Run")
        }

        Box {
            OutlinedButton(onClick = { templatesOpen = true }) { Text("Templates") }
            DropdownMenu(expanded = templatesOpen, onDismissRequest = { templatesOpen = false }) {
                if (vm.templates.isEmpty()) {
                    DropdownMenuItem(text = { Text("No templates") }, onClick = { templatesOpen = false })
                }
                vm.templates.forEach { (name, sql) ->
                    DropdownMenuItem(
                        text = { Text(name) },
                        onClick = {
                            vm.sql = sql
                            templatesOpen = false
                        },
                    )
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text("Manage templates…", color = Green, fontWeight = FontWeight.Bold) },
                    onClick = {
                        templatesOpen = false
                        manage = true
                    },
                )
            }
        }

        Box {
            OutlinedButton(onClick = { historyOpen = true }) { Text("History") }
            DropdownMenu(expanded = historyOpen, onDismissRequest = { historyOpen = false }) {
                if (vm.history.isEmpty()) {
                    DropdownMenuItem(text = { Text("No history yet") }, onClick = { historyOpen = false })
                } else {
                    DropdownMenuItem(
                        text = { Text("Delete all history", color = ErrorRed, fontWeight = FontWeight.Bold) },
                        onClick = {
                            vm.clearHistory()
                            historyOpen = false
                        },
                    )
                    HorizontalDivider()
                }
                vm.history.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item.replace('\n', ' ').take(60), maxLines = 1) },
                        onClick = {
                            vm.sql = item
                            historyOpen = false
                        },
                        trailingIcon = {
                            IconButton(onClick = { vm.deleteHistory(item) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete")
                            }
                        },
                    )
                }
            }
        }

        OutlinedButton(onClick = { vm.sql = "" }) { Text("Clear") }
        if (terminal) {
            OutlinedButton(onClick = { vm.clearConsole() }) { Text("Clear screen") }
        }
        OutlinedButton(
            onClick = {
                val t = vm.blocks.getOrNull(vm.selected) as? ResultBlock.Table
                if (t != null) {
                    clipboard.setText(AnnotatedString(t.toTsv()))
                    vm.status = "Copied ${t.rows.size} row(s)"
                }
            },
        ) { Text("Copy result") }
    }

    if (manage) TemplatesDialog(vm) { manage = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplatesDialog(vm: ConsoleVM, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var editing by remember { mutableIntStateOf(-1) }

    fun resetForm() {
        name = ""
        body = ""
        editing = -1
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Templates") },
        confirmButton = { TextButton(onClick = onClose) { Text("Close") } },
        dismissButton = {
            TextButton(
                onClick = {
                    vm.resetTemplates()
                    resetForm()
                },
            ) { Text("Reset defaults") }
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (vm.templates.isEmpty()) {
                    Text("No templates.", color = Muted)
                }
                vm.templates.forEachIndexed { i, tpl ->
                    val n = tpl.first
                    val s = tpl.second
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            n,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (i == editing) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    editing = i
                                    name = n
                                    body = s
                                },
                        )
                        IconButton(
                            onClick = {
                                editing = i
                                name = n
                                body = s
                            },
                        ) { Icon(Icons.Filled.Edit, contentDescription = "Edit") }
                        IconButton(
                            onClick = {
                                vm.deleteTemplate(i)
                                if (editing == i) {
                                    resetForm()
                                } else if (editing > i) {
                                    editing = editing - 1
                                }
                            },
                        ) { Icon(Icons.Filled.Delete, contentDescription = "Delete") }
                    }
                }

                HorizontalDivider()
                Text(
                    if (editing >= 0) "Edit template" else "New template",
                    fontWeight = FontWeight.Bold,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("SQL") },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Button(
                        enabled = name.isNotBlank() && body.isNotBlank(),
                        onClick = {
                            if (editing >= 0) vm.updateTemplate(editing, name, body) else vm.addTemplate(name, body)
                            resetForm()
                        },
                    ) { Text(if (editing >= 0) "Update" else "Add") }
                    OutlinedButton(onClick = { body = vm.sql }) { Text("Use editor SQL") }
                    if (editing >= 0) {
                        TextButton(onClick = { resetForm() }) { Text("Cancel") }
                    }
                }
            }
        },
    )
}

@Composable
private fun ErrorBox(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ErrorBg,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        SelectionContainer {
            Text(
                message,
                modifier = Modifier
                    .heightIn(max = 150.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                color = ErrorRed,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Fast scrollbar: always visible, drag the thumb to move quickly
// ---------------------------------------------------------------------------

@Composable
private fun FastScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    val info = state.layoutInfo
    val total = info.totalItemsCount
    val sizes = remember(total) { HashMap<Int, Int>() }
    for (v in info.visibleItemsInfo) sizes[v.index] = v.size

    val viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
    val density = LocalDensity.current
    val minThumb = with(density) { 48.dp.toPx() }

    var known = 0f
    for (sz in sizes.values) known += sz
    val avg = if (sizes.isEmpty()) 0f else known / sizes.size
    val est = known + (total - sizes.size) * avg

    var before = 0f
    for (i in 0 until state.firstVisibleItemIndex) before += sizes[i]?.toFloat() ?: avg
    before += state.firstVisibleItemScrollOffset

    val range = est - viewport
    val show = total > 0 && viewport > 0f && range > viewport * 0.05f
    val thumbPx = if (show) (viewport * viewport / est).coerceAtLeast(minThumb).coerceAtMost(viewport) else 0f
    val frac = if (show) (before / range).coerceIn(0f, 1f) else 0f
    val top = frac * (viewport - thumbPx)
    val ratio by rememberUpdatedState(
        if (show && viewport - thumbPx > 1f) range / (viewport - thumbPx) else 0f,
    )
    var dragging by remember { mutableStateOf(false) }

    if (show) {
        Box(
            modifier
                .offset { IntOffset(0, top.roundToInt()) }
                .width(28.dp)
                .height(with(density) { thumbPx.toDp() })
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    ) { change, dragAmount ->
                        change.consume()
                        state.dispatchRawDelta(dragAmount * ratio)
                    }
                },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(
                Modifier
                    .padding(end = 3.dp)
                    .width(if (dragging) 12.dp else 8.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Green.copy(alpha = if (dragging) 1f else 0.8f)),
            )
        }
    }
}
