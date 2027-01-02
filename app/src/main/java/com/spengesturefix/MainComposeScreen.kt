@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.spengesturefix

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

sealed class BindingTarget {
    data class Gesture(val kind: GestureKind) : BindingTarget()
    data class WheelSlot(val index: Int) : BindingTarget()
}

private val WHEEL_COLOR_PRESETS = listOf(
    Color(0xFF29B6F6), Color(0xFF26C6DA), Color(0xFF66BB6A), Color(0xFF9CCC65),
    Color(0xFFFFEE58), Color(0xFFFFA726), Color(0xFFEF5350), Color(0xFFEC407A),
    Color(0xFFAB47BC), Color(0xFF7E57C2), Color(0xFF8D6E63), Color.White
)

private val LANGUAGE_CHOICES = listOf(
    null to R.string.settings_language_system,
    "en" to R.string.settings_language_en,
    "it" to R.string.settings_language_it,
    "es" to R.string.settings_language_es,
    "fr" to R.string.settings_language_fr,
    "de" to R.string.settings_language_de,
    "pt" to R.string.settings_language_pt,
    "nl" to R.string.settings_language_nl,
    "pl" to R.string.settings_language_pl,
    "tr" to R.string.settings_language_tr,
    "ru" to R.string.settings_language_ru,
    "uk" to R.string.settings_language_uk,
    "zh-CN" to R.string.settings_language_zh,
    "ja" to R.string.settings_language_ja,
    "ko" to R.string.settings_language_ko,
    "ar" to R.string.settings_language_ar,
    "hi" to R.string.settings_language_hi,
    "id" to R.string.settings_language_in
)

@Composable
fun MainComposeScreen(
    presence: PenPresenceState,
    serviceActive: Boolean,
    digitizerActive: Boolean,
    rootChecked: Boolean?,
    overlayGranted: Boolean,
    notificationGranted: Boolean,
    amoled: Boolean,
    autoStart: Boolean,
    batterySaver: Boolean,
    languageCode: String?,
    gestures: Map<GestureKind, PenAction>,
    wheelSlots: List<PenAction>,
    wheelColor: Color,
    wheelStyle: WheelStyle,
    wheelSlotCount: Int,
    wheelThemeId: String?,
    onCheckRoot: () -> Unit,
    onRequestOverlay: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onAmoledChanged: (Boolean) -> Unit,
    onAutoStartChanged: (Boolean) -> Unit,
    onBatterySaverChanged: (Boolean) -> Unit,
    onLanguageChanged: (String?) -> Unit,
    onActionPicked: (BindingTarget, PenAction) -> Unit,
    onWheelColorChanged: (Color) -> Unit,
    onWheelStyleChanged: (WheelStyle) -> Unit,
    onWheelThemeChanged: (String?) -> Unit,
    onWheelSlotCountChanged: (Int) -> Unit,
    onPickWheelSound: (Boolean) -> Unit,
    onClearWheelSound: (Boolean) -> Unit,
    onMoveWheelSlot: (Int, Int) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenTablet: () -> Unit,
    onOpenTabletSettings: () -> Unit
) {
    val context = LocalContext.current
    val gestureKinds = remember { GestureKind.values().toList() }
    val emptyAction = remember(context) {
        PenAction(ActionType.NONE, ActionType.NONE.label(context))
    }
    var pickerTarget by remember { mutableStateOf<BindingTarget?>(null) }
    var languageDialog by remember { mutableStateOf(false) }
    var permissionDialog by remember { mutableStateOf(!overlayGranted || !notificationGranted) }
    // Hub navigation: null shows the home page; a value opens that section.
    var section by rememberSaveable { mutableStateOf<DashboardSection?>(null) }

    // Android back leaves the open section first; only the home page exits.
    BackHandler(enabled = section != null) {
        section = null
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
                TopAppBar(
                    title = {
                        val current = section
                        if (current == null) {
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = stringResource(R.string.subtitle_device),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(current.titleRes),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    navigationIcon = {
                        if (section != null) {
                            IconButton(onClick = { section = null }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_nav_back),
                                    contentDescription = stringResource(R.string.dialog_back)
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                    ),
                    scrollBehavior = scrollBehavior
                )
            }
        ) { insets ->
        Box(Modifier.fillMaxSize()) {
            // Subtle top glow behind the transparent app bar and the pages.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            0.30f to MaterialTheme.colorScheme.primary.copy(alpha = 0.04f),
                            0.50f to Color.Transparent,
                            startY = 0f,
                            endY = 900f
                        )
                    )
            )
            AnimatedContent(
                targetState = section,
                transitionSpec = {
                    val forward = targetState != null
                    val enter = fadeIn(tween(220)) +
                        slideInHorizontally(tween(260)) { full ->
                            if (forward) full / 10 else -full / 10
                        }
                    val exit = fadeOut(tween(150)) +
                        slideOutHorizontally(tween(200)) { full ->
                            if (forward) -full / 12 else full / 12
                        }
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "section",
                modifier = Modifier.fillMaxSize()
            ) { current ->
                if (current == DashboardSection.THEMES) {
                    ThemeGallery(
                        selectedId = wheelThemeId,
                        styleIsClassic = wheelStyle == WheelStyle.RETRO,
                        onUseClassic = { onWheelStyleChanged(WheelStyle.RETRO) },
                        onSelect = { id -> onWheelThemeChanged(id) },
                        modifier = Modifier
                            .padding(insets)
                            .padding(horizontal = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(insets)
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (current == null) {
                            // Home: greeting, live status, section tiles, footer.
                            item(key = "intro", contentType = "header") {
                                Column(Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = stringResource(R.string.home_tagline),
                                        style = MaterialTheme.typography.headlineSmall
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(R.string.home_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            item(key = "status", contentType = "card") {
                                DeviceStatusCard(
                                    presence = presence,
                                    serviceActive = serviceActive,
                                    digitizerActive = digitizerActive,
                                    rootChecked = rootChecked,
                                    overlayGranted = overlayGranted,
                                    notificationGranted = notificationGranted,
                                    onCheckRoot = onCheckRoot,
                                    onRequestOverlay = onRequestOverlay,
                                    onStartService = onStartService,
                                    onStopService = onStopService
                                )
                            }

                            item(key = "tiles", contentType = "grid") {
                                DashboardGrid(onOpen = { section = it })
                            }

                            item(key = "footer", contentType = "footer") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = stringResource(R.string.footer_experimental),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    TextButton(
                                        onClick = {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://github.com/clutsy")
                                                )
                                            )
                                        }
                                    ) {
                                        Text(stringResource(R.string.made_by))
                                    }
                                }
                            }
                        } else {
                            when (current) {
                                DashboardSection.TABLET -> {
                                    item(key = "tablet_intro") {
                                        SectionIntro(stringResource(R.string.tablet_mode_subtitle))
                                    }
                                    item(key = "tablet_card", contentType = "card") {
                                        GroupSurface {
                                            Button(
                                                onClick = onOpenTablet,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                            ) {
                                                Text(stringResource(R.string.btn_start_tablet))
                                            }
                                            Spacer(Modifier.height(8.dp))
                                            OutlinedButton(
                                                onClick = onOpenTabletSettings,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(46.dp)
                                            ) {
                                                Text(stringResource(R.string.btn_tablet_settings))
                                            }
                                        }
                                    }
                                }

                                DashboardSection.WHEEL_LOOK -> item(key = "wheel_look", contentType = "card") {
                                    GroupSurface {
                                        WheelStyleRow(
                                            selected = wheelStyle,
                                            onSelect = onWheelStyleChanged
                                        )
                                        Spacer(Modifier.height(14.dp))
                                        GroupDivider()
                                        Spacer(Modifier.height(14.dp))
                                        WheelColorRow(
                                            selected = wheelColor,
                                            onSelect = onWheelColorChanged
                                        )
                                    }
                                }

                                DashboardSection.WHEEL_SLOTS -> {
                                    item(key = "wheel_slots_intro") {
                                        SectionIntro(stringResource(R.string.wheel_slots_subtitle))
                                    }
                                    item(key = "wheel_slots_card", contentType = "card") {
                                        GroupSurface {
                                            // Never render more rows than configured slots: the
                                            // classic style serves at most six authentic discs.
                                            val slotRows = minOf(wheelSlotCount, wheelSlots.size)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                WheelConfig.SLOT_COUNT_CHOICES.forEach { count ->
                                                    ChoicePill(
                                                        label = count.toString(),
                                                        selected = wheelSlotCount == count,
                                                        onClick = { onWheelSlotCountChanged(count) },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(12.dp))
                                            repeat(slotRows) { index ->
                                                ActionRow(
                                                    title = stringResource(
                                                        R.string.wheel_slot_label,
                                                        index + 1
                                                    ),
                                                    action = wheelSlots.getOrNull(index) ?: emptyAction,
                                                    onClick = {
                                                        pickerTarget = BindingTarget.WheelSlot(index)
                                                    },
                                                    onMoveUp = if (index > 0) {
                                                        { onMoveWheelSlot(index, index - 1) }
                                                    } else null,
                                                    onMoveDown = if (index < slotRows - 1) {
                                                        { onMoveWheelSlot(index, index + 1) }
                                                    } else null
                                                )
                                                if (index < slotRows - 1) {
                                                    GroupDivider()
                                                }
                                            }
                                        }
                                    }
                                }

                                DashboardSection.WHEEL_SOUNDS -> {
                                    item(key = "wheel_sounds_intro") {
                                        SectionIntro(stringResource(R.string.wheel_sounds_subtitle))
                                    }
                                    item(key = "wheel_sounds_card", contentType = "card") {
                                        GroupSurface {
                                            WheelSoundsRow(
                                                onPick = onPickWheelSound,
                                                onClear = onClearWheelSound
                                            )
                                        }
                                    }
                                }

                                DashboardSection.GESTURES -> {
                                    item(key = "gestures_intro") {
                                        SectionIntro(stringResource(R.string.hint_tap_row))
                                    }
                                    item(key = "gestures_card", contentType = "card") {
                                        GroupSurface {
                                            gestureKinds.forEach { gesture ->
                                                ActionRow(
                                                    title = gestureLabel(gesture),
                                                    action = gestures[gesture] ?: emptyAction,
                                                    onClick = {
                                                        pickerTarget =
                                                            BindingTarget.Gesture(gesture)
                                                    }
                                                )
                                                if (gesture != gestureKinds.last()) {
                                                    GroupDivider()
                                                }
                                            }
                                        }
                                    }
                                }

                                DashboardSection.NOTES -> {
                                    item(key = "notes_intro") {
                                        SectionIntro(stringResource(R.string.notes_card_subtitle))
                                    }
                                    item(key = "notes_card", contentType = "card") {
                                        GroupSurface {
                                            Button(
                                                onClick = onOpenNotes,
                                                shape = RoundedCornerShape(14.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(
                                                        R.drawable.ic_act_quick_note
                                                    ),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(stringResource(R.string.btn_view_notes))
                                            }
                                        }
                                    }
                                }

                                DashboardSection.SETTINGS -> {
                                    item(key = "settings_intro") {
                                        SectionIntro(stringResource(R.string.settings_subtitle))
                                    }
                                    item(key = "settings_card", contentType = "card") {
                                        GroupSurface {
                                            SettingsRow(
                                                title = stringResource(R.string.settings_language),
                                                value = languageLabel(languageCode),
                                                onClick = { languageDialog = true }
                                            )
                                            GroupDivider()
                                            ToggleRow(
                                                title = stringResource(R.string.settings_amoled),
                                                subtitle = stringResource(R.string.settings_amoled_desc),
                                                checked = amoled,
                                                onCheckedChange = onAmoledChanged
                                            )
                                            GroupDivider()
                                            ToggleRow(
                                                title = stringResource(R.string.settings_autostart_pen),
                                                subtitle = stringResource(R.string.settings_autostart_pen_desc),
                                                checked = autoStart,
                                                onCheckedChange = onAutoStartChanged
                                            )
                                            GroupDivider()
                                            ToggleRow(
                                                title = stringResource(R.string.settings_battery_saver),
                                                subtitle = stringResource(R.string.settings_battery_saver_desc),
                                                checked = batterySaver,
                                                onCheckedChange = onBatterySaverChanged
                                            )
                                        }
                                    }
                                }

                                DashboardSection.THEMES, null -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    if (languageDialog) {
        LanguageDialog(
            selected = languageCode,
            onDismiss = { languageDialog = false },
            onSelected = {
                languageDialog = false
                onLanguageChanged(it)
            }
        )
    }

    if (permissionDialog) {
        PermissionDialog(
            overlayGranted = overlayGranted,
            notificationGranted = notificationGranted,
            onGrant = {
                permissionDialog = false
                onRequestOverlay()
                onStartService()
            },
            onContinue = { permissionDialog = false }
        )
    }

    pickerTarget?.let { target ->
        ActionPickerSheet(
            target = target,
            onDismiss = { pickerTarget = null },
            onPicked = { action ->
                onActionPicked(target, action)
                pickerTarget = null
            }
        )
    }
}

/** Rounded section container with a hairline border, shared by every page. */
@Composable
private fun GroupSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp), content = content)
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    )
}

/** One-line page description shown above the first card. */
@Composable
private fun SectionIntro(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun DeviceStatusCard(
    presence: PenPresenceState,
    serviceActive: Boolean,
    digitizerActive: Boolean,
    rootChecked: Boolean?,
    overlayGranted: Boolean,
    notificationGranted: Boolean,
    onCheckRoot: () -> Unit,
    onRequestOverlay: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit
) {
    GroupSurface {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(presenceLabel(presence), presenceColor(presence))
            Spacer(Modifier.width(8.dp))
            StatusPill(
                if (serviceActive) stringResource(R.string.status_service_active)
                else stringResource(R.string.status_service_stopped),
                if (serviceActive) Color(0xFF73D7A5) else MaterialTheme.colorScheme.outline
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(7.dp)
                    .background(
                        if (digitizerActive) Color(0xFF73D7A5)
                        else MaterialTheme.colorScheme.outline,
                        CircleShape
                    )
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (digitizerActive) stringResource(R.string.status_digitizer_active)
                else stringResource(R.string.status_digitizer_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!notificationGranted) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.notification_missing),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStartService,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Text(stringResource(R.string.btn_start), maxLines = 1)
            }
            OutlinedButton(
                onClick = onStopService,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Text(stringResource(R.string.btn_stop), maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = onCheckRoot,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            ) {
                Text(
                    text = when (rootChecked) {
                        true -> stringResource(R.string.root_ok)
                        false -> stringResource(R.string.root_failed)
                        null -> stringResource(R.string.btn_check_root)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
            FilledTonalButton(
                onClick = onRequestOverlay,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
            ) {
                Text(
                    text = if (overlayGranted) stringResource(R.string.overlay_ready)
                    else stringResource(R.string.btn_overlay_permission),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun SettingsRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            painter = painterResource(R.drawable.ic_nav_back),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(18.dp)
                .rotate(180f)
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ActionRow(
    title: String,
    action: PenAction,
    onClick: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = action.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onMoveUp != null || onMoveDown != null) {
            if (onMoveUp != null) MoveButton(up = true, onClick = onMoveUp)
            if (onMoveDown != null) MoveButton(up = false, onClick = onMoveDown)
            Spacer(Modifier.width(6.dp))
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(38.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(action.type.iconResId),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MoveButton(up: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(horizontal = 1.dp)
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_nav_back),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(16.dp)
                .rotate(if (up) 90f else -90f)
        )
    }
}

/** Two equal options, pill-shaped: wheel style and slot count use it. */
@Composable
private fun ChoicePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        shape = shape,
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = .16f),
        contentColor = color,
        shape = CircleShape,
        modifier = Modifier.height(30.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .background(color, CircleShape)
            )
            Spacer(Modifier.width(7.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun LanguageDialog(
    selected: String?,
    onDismiss: () -> Unit,
    onSelected: (String?) -> Unit
) {
    val choices = LANGUAGE_CHOICES
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_language)) },
        text = {
            // Keep the dialog bounded on compact phone displays while allowing every
            // locale to be reached with ordinary touch scrolling.
            LazyColumn(
                modifier = Modifier.heightIn(min = 56.dp, max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(
                    items = choices,
                    key = { (code, _) -> code ?: "system" }
                ) { (code, labelRes) ->
                    val label = stringResource(labelRes)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelected(code) }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == code, onClick = { onSelected(code) })
                        Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        }
    )
}

@Composable
private fun PermissionDialog(
    overlayGranted: Boolean,
    notificationGranted: Boolean,
    onGrant: () -> Unit,
    onContinue: () -> Unit
) {
    val missing = buildList {
        if (!overlayGranted) add(stringResource(R.string.perm_overlay))
        if (!notificationGranted) add(stringResource(R.string.perm_notification))
    }
    AlertDialog(
        onDismissRequest = onContinue,
        title = { Text(stringResource(R.string.perm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                missing.forEach { Text("• $it") }
                Text(stringResource(R.string.perm_root))
            }
        },
        confirmButton = {
            Button(onClick = onGrant) { Text(stringResource(R.string.perm_grant_all)) }
        },
        dismissButton = {
            TextButton(onClick = onContinue) { Text(stringResource(R.string.perm_continue)) }
        },
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false)
    )
}

@Composable
private fun ActionPickerSheet(
    target: BindingTarget,
    onDismiss: () -> Unit,
    onPicked: (PenAction) -> Unit
) {
    val context = LocalContext.current
    var selectedType by remember(target) { mutableStateOf<ActionType?>(null) }
    var shellCommand by remember(target) { mutableStateOf("") }
    var query by remember(target) { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val allApps = remember(context) { queryLauncherApps(context) }
    val actionTypes = remember { ActionType.values().toList() }
    val visibleApps = remember(query, allApps) {
        allApps.filter { it.label.contains(query, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selectedType != null) {
                    IconButton(onClick = { selectedType = null }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_nav_back),
                            contentDescription = stringResource(R.string.dialog_back)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = when (target) {
                        is BindingTarget.Gesture -> gestureLabel(target.kind)
                        is BindingTarget.WheelSlot ->
                            stringResource(R.string.wheel_slot_label, target.index + 1)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            when {
                selectedType == null -> {
                    Text(
                        stringResource(R.string.dialog_choose_action),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(Modifier.heightIn(max = 520.dp)) {
                        items(actionTypes, key = { it.name }) { type ->
                            ListItem(
                                headlineContent = { Text(type.label(context)) },
                                leadingContent = {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(type.iconResId),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (type.needsAppTarget || type.needsTextTarget) {
                                            selectedType = type
                                        } else {
                                            onPicked(
                                                PenAction(type, type.label(context))
                                            )
                                        }
                                    },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }
                selectedType?.needsAppTarget == true -> {
                    Text(
                        stringResource(R.string.dialog_choose_app),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        label = { Text(stringResource(R.string.dialog_search_app)) }
                    )
                    LazyColumn(Modifier.heightIn(max = 470.dp)) {
                        items(visibleApps, key = { it.packageName }) { app ->
                            ListItem(
                                headlineContent = { Text(app.label) },
                                supportingContent = { Text(app.packageName) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        val type = selectedType ?: return@clickable
                                        onPicked(PenAction(type, app.label, app.packageName))
                                    },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                            )
                        }
                    }
                }
                else -> {
                    Text(
                        stringResource(R.string.dialog_shell_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = shellCommand,
                        onValueChange = { shellCommand = it },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        minLines = 3,
                        label = { Text(stringResource(R.string.dialog_shell_hint)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { selectedType = null },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.dialog_back))
                        }
                        Button(
                            onClick = {
                                val type = selectedType ?: return@Button
                                if (shellCommand.isNotBlank()) {
                                    onPicked(
                                        PenAction(
                                            type,
                                            context.getString(
                                                R.string.command_prefix,
                                                shellCommand.take(24)
                                            ),
                                            shellCommand
                                        )
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text(stringResource(R.string.dialog_ok)) }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

private data class LauncherApp(val label: String, val packageName: String)

private fun queryLauncherApps(context: Context): List<LauncherApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return context.packageManager.queryIntentActivities(intent, 0)
        .map { LauncherApp(it.loadLabel(context.packageManager).toString(), it.activityInfo.packageName) }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

@Composable
private fun languageLabel(code: String?): String = when (code) {
    "en" -> stringResource(R.string.settings_language_en)
    "it" -> stringResource(R.string.settings_language_it)
    "es" -> stringResource(R.string.settings_language_es)
    "fr" -> stringResource(R.string.settings_language_fr)
    "de" -> stringResource(R.string.settings_language_de)
    "pt" -> stringResource(R.string.settings_language_pt)
    "nl" -> stringResource(R.string.settings_language_nl)
    "pl" -> stringResource(R.string.settings_language_pl)
    "tr" -> stringResource(R.string.settings_language_tr)
    "ru" -> stringResource(R.string.settings_language_ru)
    "uk" -> stringResource(R.string.settings_language_uk)
    "zh-CN" -> stringResource(R.string.settings_language_zh)
    "ja" -> stringResource(R.string.settings_language_ja)
    "ko" -> stringResource(R.string.settings_language_ko)
    "ar" -> stringResource(R.string.settings_language_ar)
    "hi" -> stringResource(R.string.settings_language_hi)
    "id" -> stringResource(R.string.settings_language_in)
    else -> stringResource(R.string.settings_language_system)
}

@Composable
private fun gestureLabel(gesture: GestureKind): String = when (gesture) {
    GestureKind.CLICK -> stringResource(R.string.gesture_click)
    GestureKind.DOUBLE_CLICK -> stringResource(R.string.gesture_double_click)
    GestureKind.LONG_PRESS -> stringResource(R.string.gesture_long_press)
}

@Composable
private fun presenceLabel(presence: PenPresenceState): String = when (presence) {
    PenPresenceState.UNKNOWN -> stringResource(R.string.status_presence_unknown)
    PenPresenceState.INSERTED -> stringResource(R.string.status_presence_inserted)
    PenPresenceState.REMOVED -> stringResource(R.string.status_presence_extracted)
}

private fun presenceColor(presence: PenPresenceState): Color = when (presence) {
    PenPresenceState.UNKNOWN -> Color(0xFFAAA7B7)
    PenPresenceState.INSERTED -> Color(0xFF73D7A5)
    PenPresenceState.REMOVED -> Color(0xFFFFC470)
}

/**
 * Parses a custom color from free text: hex (#RGB, #RRGGBB, #AARRGGBB, with
 * optional "0x" prefix) or a decimal RGB triple ("R,G,B", semicolons or
 * spaces as separators). Returns null when the text is not a valid color.
 * Internal so the pure parsing logic stays unit-testable.
 */
internal fun parseWheelColorInput(raw: String): Color? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    val hex = text.removePrefix("#").removePrefix("0x").removePrefix("0X")
    if (hex.isNotEmpty() && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
        return when (hex.length) {
            3 -> {
                val channels = hex.map { it.digitToInt(16) * 17 }
                Color(0xFF000000.toInt() or (channels[0] shl 16) or (channels[1] shl 8) or channels[2])
            }
            6 -> hex.toLongOrNull(16)?.let { Color((0xFF000000L or it).toInt()) }
            8 -> hex.toLongOrNull(16)?.let { Color(it.toInt()) }
            else -> null
        }
    }
    val parts = text.split(",", ";", " ").filter { it.isNotBlank() }
    if (parts.size == 3) {
        val channels = parts.map { it.toIntOrNull() }
        if (channels.all { it != null && it in 0..255 }) {
            return Color(
                0xFF000000.toInt() or (channels[0]!! shl 16) or (channels[1]!! shl 8) or channels[2]!!
            )
        }
    }
    return null
}

@Composable
private fun WheelColorRow(
    selected: Color,
    onSelect: (Color) -> Unit
) {
    val context = LocalContext.current
    val presets = WHEEL_COLOR_PRESETS
    // Recent colors refresh whenever the applied color changes (the caller
    // updates `selected`), so the row always mirrors persistence.
    val recent = remember(selected) { WheelConfig.getRecentWheelColors(context) }
    var showPicker by rememberSaveable { mutableStateOf(false) }

    Column {
        Text(
            text = stringResource(R.string.wheel_color_title),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.wheel_color_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        // Real color picker: HSV plane + hue slider + hex sync, like a
        // desktop picker — the old text-only entry could never compete.
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { showPicker = true }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .background(selected, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.wheel_color_choose),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "#%06X".format(0xFFFFFF and (selected.toArgb().toLong().toInt())),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            presets.forEach { color -> ColorSwatch(color, selected, onSelect) }
        }

        if (showPicker) {
            ColorPickerDialog(
                initial = selected,
                onDismiss = { showPicker = false },
                onApply = { color ->
                    showPicker = false
                    onSelect(color)
                }
            )
        }

        if (recent.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.wheel_color_recent_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                recent.forEach { color -> ColorSwatch(color, selected, onSelect) }
            }
        }
    }
}

@Composable
private fun WheelStyleRow(
    selected: WheelStyle,
    onSelect: (WheelStyle) -> Unit
) {
    Column {
        Text(
            text = stringResource(R.string.wheel_style_title),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(R.string.wheel_style_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            WheelStyle.values().forEach { style ->
                ChoicePill(
                    label = stringResource(style.labelResId),
                    selected = selected == style,
                    onClick = { onSelect(style) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ThemeGallery(
    selectedId: String?,
    styleIsClassic: Boolean,
    onUseClassic: () -> Unit,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val themes = remember { WheelThemeCatalog.all(context) }
    val categories = remember(themes) {
        listOf("") + themes.map { it.category }.distinct()
    }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("") }
    val filtered = remember(themes, query, category) {
        val needle = query.trim()
        themes.filter { theme ->
            (category.isEmpty() || theme.category == category) &&
                (needle.isEmpty() || theme.name.contains(needle, ignoreCase = true))
        }
    }
    val showDefault = category.isEmpty() && query.isBlank()

    Column(modifier.fillMaxSize()) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.themes_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!styleIsClassic) {
            Spacer(Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.themes_classic_hint),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onUseClassic) {
                        Text(stringResource(R.string.themes_use_classic))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.wheel_theme_search)) }
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { entry ->
                FilterChip(
                    selected = category == entry,
                    onClick = { category = entry },
                    label = {
                        Text(
                            if (entry.isEmpty()) stringResource(R.string.wheel_theme_all)
                            else entry
                        )
                    }
                )
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (showDefault) {
                item(key = "classic_default") {
                    WheelThemeDefaultTile(
                        selected = selectedId == null,
                        onClick = { onSelect(null) }
                    )
                }
            }
            items(filtered, key = { it.id }) { theme ->
                WheelThemeTile(
                    theme = theme,
                    selected = theme.id == selectedId,
                    onClick = { onSelect(theme.id) }
                )
            }
        }
    }
}

/** Fan artwork preview with the theme center button, shared by card and grid. */
@Composable
internal fun WheelThemePreview(theme: WheelTheme, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val bg by produceState<ImageBitmap?>(initialValue = null, theme.bgFile) {
        value = withContext(Dispatchers.Default) {
            WheelThemeCatalog.thumbnail(context, theme.bgFile, 288)?.asImageBitmap()
        }
    }
    val center by produceState<ImageBitmap?>(initialValue = null, theme.centerFile) {
        value = withContext(Dispatchers.Default) {
            theme.centerFile?.let {
                WheelThemeCatalog.thumbnail(context, it, 128)?.asImageBitmap()
            }
        }
    }
    Canvas(modifier) {
        val previewWidth = size.width
        bg?.let { image ->
            val height = (previewWidth * image.height / image.width)
                .roundToInt()
                .coerceAtMost(size.height.roundToInt())
            drawImage(
                image = image,
                dstOffset = IntOffset(0, 0),
                dstSize = IntSize(previewWidth.roundToInt(), height.coerceAtLeast(1))
            )
        }
        center?.let { image ->
            val side = previewWidth * (ThemeWheelLayout.CENTER_IMAGE_DP / ThemeWheelLayout.CANVAS_DP)
            val cx = previewWidth * (ThemeWheelLayout.CENTER_X_DP / ThemeWheelLayout.CANVAS_DP)
            val cy = previewWidth * (ThemeWheelLayout.CENTER_Y_DP / ThemeWheelLayout.CANVAS_DP)
            val sidePx = side.roundToInt().coerceAtLeast(1)
            drawImage(
                image = image,
                dstOffset = IntOffset(
                    (cx - side / 2f).roundToInt(),
                    (cy - side / 2f).roundToInt()
                ),
                dstSize = IntSize(sidePx, sidePx)
            )
        }
    }
}

@Composable
private fun ThemeTile(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    preview: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Surface(
            color = Color(0xFF10141B),
            shape = shape,
            border = BorderStroke(
                if (selected) 2.dp else 1.dp,
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.08f)
        ) {
            preview()
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
    }
}

@Composable
private fun WheelThemeTile(
    theme: WheelTheme,
    selected: Boolean,
    onClick: () -> Unit
) {
    ThemeTile(label = theme.name, selected = selected, onClick = onClick) {
        WheelThemePreview(
            theme = theme,
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
        )
    }
}

@Composable
private fun WheelThemeDefaultTile(
    selected: Boolean,
    onClick: () -> Unit
) {
    ThemeTile(
        label = stringResource(R.string.wheel_theme_default),
        selected = selected,
        onClick = onClick
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.wheel_classic_frame_18),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun WheelSoundsRow(
    onPick: (Boolean) -> Unit,
    onClear: (Boolean) -> Unit
) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(
            Triple(true, stringResource(R.string.wheel_sound_open), WheelSoundStore.getOpenSound(context)),
            Triple(false, stringResource(R.string.wheel_sound_close), WheelSoundStore.getCloseSound(context))
        ).forEach { (open, label, uri) ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        IconButton(onClick = { WheelSoundStore.play(context, open) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_act_media_play),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = uri?.lastPathSegment ?: stringResource(R.string.wheel_sound_none),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = { onPick(open) },
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text(stringResource(R.string.wheel_sound_choose), maxLines = 1)
                    }
                    if (uri != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onClear(open) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✕",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    color: Color,
    selected: Color,
    onSelect: (Color) -> Unit
) {
    val isSelected = selected == color
    Surface(
        color = color,
        shape = CircleShape,
        modifier = Modifier
            .size(38.dp)
            .then(
                if (isSelected) Modifier.border(3.dp, Color.White, CircleShape)
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
            .clickable { onSelect(color) }
    ) {}
}

/** Home sections of the hub. Each tile opens its own page. */
enum class DashboardSection(val titleRes: Int, val subtitleRes: Int, val iconRes: Int) {
    TABLET(R.string.section_tablet_mode, R.string.tablet_mode_subtitle, R.drawable.ic_act_screen_write),
    WHEEL_LOOK(R.string.section_wheel, R.string.wheel_style_subtitle, R.drawable.ic_act_open_wheel),
    THEMES(R.string.section_themes, R.string.themes_subtitle, R.drawable.ic_sec_themes),
    WHEEL_SLOTS(R.string.wheel_slot_count_title, R.string.wheel_slots_subtitle, R.drawable.ic_sec_slots),
    WHEEL_SOUNDS(R.string.wheel_sounds_title, R.string.wheel_sounds_subtitle, R.drawable.ic_act_media_play),
    GESTURES(R.string.section_spen_button, R.string.hint_tap_row, R.drawable.ic_sec_gestures),
    NOTES(R.string.section_notes, R.string.notes_card_subtitle, R.drawable.ic_act_quick_note),
    SETTINGS(R.string.section_settings, R.string.settings_subtitle, R.drawable.ic_act_settings)
}

@Composable
private fun DashboardGrid(onOpen: (DashboardSection) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DashboardSection.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { entry ->
                    SectionTile(entry, Modifier.weight(1f), onOpen)
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SectionTile(
    entry: DashboardSection,
    modifier: Modifier,
    onOpen: (DashboardSection) -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = shape,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        modifier = modifier
            .heightIn(min = 132.dp)
            .clip(shape)
            .clickable { onOpen(entry) }
    ) {
        Column(Modifier.padding(15.dp)) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(entry.iconRes),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(entry.titleRes),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(entry.subtitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** HSV coordinates of [color] (h in 0..360, s/v in 0..1). */
internal fun colorToHsv(color: Color): Triple<Float, Float, Float> {
    val hsv = FloatArray(3)
    android.graphics.Color.RGBToHSV(
        (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt(), hsv
    )
    return Triple(hsv[0], hsv[1], hsv[2])
}

internal fun hsvToColor(hue: Float, sat: Float, value: Float): Color =
    Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, sat, value)))

@Composable
private fun ColorPickerDialog(
    initial: Color,
    onDismiss: () -> Unit,
    onApply: (Color) -> Unit
) {
    val startHsv = remember { colorToHsv(initial) }
    var hue by rememberSaveable { mutableStateOf(startHsv.first) }
    var sat by rememberSaveable { mutableStateOf(startHsv.second) }
    var value by rememberSaveable { mutableStateOf(startHsv.third) }
    var textInput by rememberSaveable { mutableStateOf("") }
    val current = hsvToColor(hue, sat, value)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wheel_color_title)) },
        text = {
            Column {
                // SV plane: x = saturation, y = value, at the current hue.
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(hue) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                sat = change.position.x.coerceIn(0f, size.width.toFloat()) /
                                    size.width.coerceAtLeast(1).toFloat()
                                value = 1f - change.position.y.coerceIn(0f, size.height.toFloat()) /
                                    size.height.coerceAtLeast(1).toFloat()
                            }
                        }
                        .pointerInput(hue) {
                            detectTapGestures { offset ->
                                sat = offset.x.coerceIn(0f, size.width.toFloat()) /
                                    size.width.coerceAtLeast(1).toFloat()
                                value = 1f - offset.y.coerceIn(0f, size.height.toFloat()) /
                                    size.height.coerceAtLeast(1).toFloat()
                            }
                        }
                ) {
                    val width = size.width
                    val height = size.height
                    val steps = 24
                    for (column in 0 until steps) {
                        for (row in 0 until steps) {
                            val s = column / (steps - 1).toFloat()
                            val v = 1f - row / (steps - 1).toFloat()
                            drawRect(
                                color = hsvToColor(hue, s, v),
                                topLeft = Offset(column * width / steps, row * height / steps),
                                size = androidx.compose.ui.geometry.Size(
                                    width / steps + 1f, height / steps + 1f
                                )
                            )
                        }
                    }
                    // selection ring
                    drawCircle(
                        color = Color.White,
                        radius = 9.dp.toPx(),
                        center = Offset(sat * width, (1f - value) * height),
                        style = Stroke(width = 3.dp.toPx())
                    )
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.5f),
                        radius = 9.dp.toPx(),
                        center = Offset(sat * width, (1f - value) * height),
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
                Spacer(Modifier.height(8.dp))
                // Hue slider drawn as a rainbow gradient with the thumb ring.
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                hue = (change.position.x.coerceIn(0f, size.width.toFloat()) /
                                    size.width.coerceAtLeast(1).toFloat()) * 360f
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                hue = (offset.x.coerceIn(0f, size.width.toFloat()) /
                                    size.width.coerceAtLeast(1).toFloat()) * 360f
                            }
                        }
                ) {
                    val rainbow = Brush.horizontalGradient(
                        List(13) { i -> hsvToColor(i * 30f, 1f, 1f) }
                    )
                    drawRoundRect(
                        brush = rainbow,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = size.height * 0.42f,
                        center = Offset(hue / 360f * size.width, size.height / 2f),
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .background(current, CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                    OutlinedTextField(
                        value = textInput,
                        onValueChange = { raw ->
                            textInput = raw
                            parseWheelColorInput(raw)?.let { parsed ->
                                val hsv = colorToHsv(parsed)
                                hue = hsv.first; sat = hsv.second; value = hsv.third
                            }
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        placeholder = { Text(stringResource(R.string.wheel_color_hint)) }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(current) }) {
                Text(stringResource(R.string.wheel_color_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        }
    )
}
