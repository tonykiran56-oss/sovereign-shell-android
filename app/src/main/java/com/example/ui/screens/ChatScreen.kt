package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.actions.CommandSafetyLevel
import com.example.actions.CommandSafetyResult
import com.example.actions.QuickActionType
import com.example.actions.QuickActionsHelper
import com.example.actions.TermuxDispatchResult
import com.example.actions.TermuxIntentHelper
import com.example.ambient.AmbientNotice
import com.example.audio.SfxEvent
import com.example.model.AttachedFile
import com.example.model.AttachedImage
import com.example.model.ChatMessage
import com.example.model.ShellMode
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.storage.ImageMediaHelper
import com.example.ui.components.AmbientNoticeCard
import com.example.ui.components.CodeBlockCard
import com.example.ui.components.ConsoleCollapseIndicator
import com.example.ui.components.EphemeralRequestCard
import com.example.ui.components.EphemeralResponseCard
import com.example.ui.components.MessageSegment
import com.example.ui.components.QuickActionsBar
import com.example.ui.components.QuickAlarmDialog
import com.example.ui.components.QuickBrightnessDialog
import com.example.ui.components.QuickNoteDialog
import com.example.ui.components.QuickSoundDialog
import com.example.ui.components.OrbState
import com.example.ui.components.QuickTimerDialog
import com.example.ui.components.SovereignMobileOrb
import com.example.ui.components.findLatestCodeBlock
import com.example.ui.components.parseMessageSegments
import com.example.ui.components.shouldAutoExpandConsole
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanTealDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.HudFadingDivider
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.hudConsoleFrame
import com.example.ui.theme.hudGlassPanel
import com.example.ui.theme.hudInputFrame
import com.example.ui.theme.hudNeonGlow
import com.example.ui.theme.hudPressScale
import com.example.ui.theme.hudRightEdgeFade
import com.example.ui.theme.hudTactileGradient
import com.example.ui.theme.rememberChamferShape
import com.example.ui.theme.rememberVisorShape
import com.example.viewmodel.SovereignUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    uiState: SovereignUiState,
    onToggleTarget: () -> Unit,
    onSelectMode: (ShellMode) -> Unit,
    onToggleChatExpanded: () -> Unit,
    onSelectPromptPreset: (SystemPromptPreset) -> Unit,
    onUpdatePromptText: (String) -> Unit,
    onSaveCustomPrompt: (name: String, prompt: String) -> Unit,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onRetryLastRequest: () -> Unit,
    onInstantReply: (String, Boolean) -> Unit,
    onAddQuickNote: (String) -> Unit,
    onSetFlashlightEnabled: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onClearChat: () -> Unit,
    onPinMessage: (ChatMessage) -> Unit,
    onAttachImageUri: (Uri?) -> Unit,
    onAttachCameraBitmap: (Bitmap?) -> Unit,
    onClearAttachedImage: () -> Unit,
    onAttachFileUri: (Uri?) -> Unit = {},
    onClearAttachedFile: () -> Unit = {},
    onSaveImageToGallery: (String) -> Unit,
    onMicClick: () -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onPlaySfx: (SfxEvent) -> Unit = {},
    onPerformAmbientAction: (AmbientNotice) -> Unit = {},
    onDismissAmbientNotice: () -> Unit = {},
    isOrbVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inputValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }
    var pendingCommandDialog by remember { mutableStateOf<PendingCommandAction?>(null) }
    var isConsoleCollapsed by rememberSaveable { mutableStateOf(true) }
    val initialLastId = remember { uiState.messages.lastOrNull()?.id }
    var lastSeenUserMsgId by remember { mutableStateOf(uiState.messages.lastOrNull { it.role == "user" }?.id) }
    var lastSeenAssistantMsgId by remember { mutableStateOf(initialLastId) }
    var lastAutoExpandedMsgId by remember { mutableStateOf(initialLastId) }
    var activeEphemeralRequest by remember { mutableStateOf<Pair<String, String>?>(null) }
    var activeEphemeralResponseId by remember { mutableStateOf<String?>(null) }
    var showPromptMenu by remember { mutableStateOf(false) }
    var fullscreenImagePath by remember { mutableStateOf<String?>(null) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var showBrightnessDialog by remember { mutableStateOf(false) }
    var showSoundDialog by remember { mutableStateOf(false) }
    var showAlarmDialog by remember { mutableStateOf(false) }
    var clipboardPreview by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val isImeVisible = WindowInsets.isImeVisible

    val pickImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onAttachImageUri(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            onAttachCameraBitmap(bitmap)
        }
    }

    val launchGalleryPicker = {
        pickImageLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchCameraCapture = {
        takePictureLauncher.launch(null)
    }

    val pickDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onAttachFileUri(uri)
        }
    }

    val launchDocumentPicker = {
        pickDocumentLauncher.launch(arrayOf("*/*"))
    }

    val activePresetName = remember(uiState.promptPresets, uiState.settings.activePromptPresetId) {
        uiState.promptPresets.firstOrNull { it.id == uiState.settings.activePromptPresetId }?.name
            ?: "Свой"
    }

    val latestMsg = uiState.messages.lastOrNull()
    LaunchedEffect(latestMsg?.id, latestMsg?.content, uiState.isSending, uiState.isChatExpanded) {
        if (uiState.isChatExpanded) {
            isConsoleCollapsed = false
        }
        if (latestMsg != null) {
            if (latestMsg.role == "user" && latestMsg.id != lastSeenUserMsgId) {
                lastSeenUserMsgId = latestMsg.id
                if (isConsoleCollapsed) {
                    activeEphemeralRequest = latestMsg.id to latestMsg.content
                }
            }
            if (latestMsg.role == "assistant") {
                if (
                    isConsoleCollapsed &&
                    latestMsg.id != lastAutoExpandedMsgId &&
                    shouldAutoExpandConsole(latestMsg.content)
                ) {
                    lastAutoExpandedMsgId = latestMsg.id
                    activeEphemeralResponseId = null
                    isConsoleCollapsed = false
                } else if (latestMsg.id != lastSeenAssistantMsgId) {
                    lastSeenAssistantMsgId = latestMsg.id
                    if (isConsoleCollapsed) {
                        activeEphemeralResponseId = latestMsg.id
                    }
                }
            }
        }
        if (uiState.messages.isNotEmpty() && !isConsoleCollapsed) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    BackHandler(enabled = !isConsoleCollapsed && !uiState.isChatExpanded) {
        isConsoleCollapsed = true
    }

    val canSend = (inputValue.text.isNotBlank() || uiState.attachedImage != null || uiState.attachedFile != null) && !uiState.isSending && !uiState.isProcessingFile
    val submitMessage = {
        val trimmed = inputValue.text.trim()
        if ((trimmed.isNotEmpty() || uiState.attachedImage != null || uiState.attachedFile != null) && !uiState.isSending && !uiState.isProcessingFile) {
            onSendMessage(trimmed)
            inputValue = TextFieldValue("")
        }
    }
    val copyTextToClipboard: (String, String) -> Unit = { text, label ->
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText(label, text))
        onShowMessage("Скопировано: $label")
    }
    val dispatchToTermux: (String) -> Unit = { code ->
        when (val result = TermuxIntentHelper.sendToTermux(context, code, openInForeground = true)) {
            is TermuxDispatchResult.SentViaRunCommand ->
                onShowMessage("Передано в Termux (RUN_COMMAND)")
            is TermuxDispatchResult.CopiedAndOpenedTermux ->
                onShowMessage("Команда в буфере — Termux открыт (вставьте вручную)")
            is TermuxDispatchResult.CopiedOnly ->
                onShowMessage(result.message)
        }
    }
    val dispatchToPc: (String, String, String) -> Unit = { code, lang, fileName ->
        if (uiState.settings.targetBackend == TargetBackend.PC_AGENT || uiState.settings.smartRoutingEnabled) {
            onSendMessage("Выполни/проверь код ($fileName) на ПК:\n```$lang\n$code\n```")
        } else {
            onShowMessage("Переключите TARGET на PC AGENT или включите авто-роутинг в Settings")
        }
    }
    val handleCodeAction: (String, String, String, PendingCodeTarget) -> Unit = { code, lang, fileName, target ->
        val safety = TermuxIntentHelper.evaluateCommandSafety(code)
        if (safety.level == CommandSafetyLevel.SAFE_WHITELISTED) {
            when (target) {
                PendingCodeTarget.TERMUX -> dispatchToTermux(code)
                PendingCodeTarget.PC_AGENT -> dispatchToPc(code, lang, fileName)
            }
        } else {
            pendingCommandDialog = PendingCommandAction(
                code = code,
                language = lang,
                fileName = fileName,
                target = target,
                safety = safety
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
    ) {
        // Status strip: ACTIVE model, Prompt menu chip & TARGET backend
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = TextSecondary)) { append("ACTIVE: ") }
                    withStyle(SpanStyle(color = CyanElectric, fontWeight = FontWeight.SemiBold)) {
                        append(uiState.settings.activeModelName)
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Surface(
                onClick = { showPromptMenu = true },
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF0D1624).copy(alpha = 0.72f),
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.45f)),
                modifier = Modifier.testTag("open_prompt_menu_chip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Меню системного промпта",
                        tint = CyanElectric,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = activePresetName,
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanElectric,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val visionNeedsPcOrTermux = uiState.selectedMode == ShellMode.VISION &&
                uiState.settings.targetBackend == TargetBackend.LOCAL_JNI
            Surface(
                onClick = onToggleTarget,
                shape = RoundedCornerShape(6.dp),
                color = if (visionNeedsPcOrTermux) {
                    GoldAmber.copy(alpha = 0.20f)
                } else {
                    Color(0xFF0D1624).copy(alpha = 0.72f)
                },
                border = BorderStroke(
                    width = if (visionNeedsPcOrTermux) 1.3.dp else 1.dp,
                    color = GoldAmber.copy(alpha = if (visionNeedsPcOrTermux) 0.92f else 0.48f)
                ),
                modifier = Modifier.testTag("toggle_target_chip")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    if (visionNeedsPcOrTermux) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "LOCAL JNI без Vision — переключите на PC AGENT или TERMUX",
                            tint = GoldAmber,
                            modifier = Modifier
                                .size(12.dp)
                                .padding(end = 1.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                    }
                    Text(
                        text = uiState.settings.targetBackend.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAmber,
                        fontWeight = if (visionNeedsPcOrTermux) FontWeight.Bold else FontWeight.SemiBold
                    )
                }
            }
        }

        // Central Sovereign Orb restored as in v10.4 (enlarges & centers when console is collapsed)
        val orbState = when {
            uiState.isListening -> OrbState.LISTENING
            uiState.isSpeaking -> OrbState.SPEAKING
            uiState.isSending -> OrbState.THINKING
            else -> OrbState.IDLE
        }
        val showOrb = isOrbVisible && !uiState.isChatExpanded && (isConsoleCollapsed || !isImeVisible)
        val orbSize by animateDpAsState(
            targetValue = when {
                isConsoleCollapsed && isImeVisible -> 118.dp
                isConsoleCollapsed -> 188.dp
                else -> 132.dp
            },
            animationSpec = tween(240),
            label = "orb_size"
        )
        val consoleShape = rememberVisorShape(
            chamfer = 14.dp,
            notchDepth = 7.dp
        )
        val inputShape = rememberChamferShape(
            cutTopStart = 10.dp,
            cutTopEnd = 10.dp,
            cutBottomEnd = 10.dp,
            cutBottomStart = 10.dp
        )

        if (isConsoleCollapsed) {
            // Spatial HUD mode (v10.7): LazyColumn unmounted, Orb owns the viewport,
            // ephemeral request rises from input → orb, ephemeral response drops orb → reading zone.
            val ephemeralResponseMsg = remember(uiState.messages, activeEphemeralResponseId) {
                val id = activeEphemeralResponseId ?: return@remember null
                uiState.messages.firstOrNull { it.id == id }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 8.dp)
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showOrb,
                        enter = fadeIn(animationSpec = tween(220)),
                        exit = fadeOut(animationSpec = tween(160))
                    ) {
                        SovereignMobileOrb(
                            state = orbState,
                            isVisible = showOrb,
                            micAmplitude = if (uiState.isListening) uiState.voiceAmplitude else 0f,
                            ttsAmplitude = if (uiState.isSpeaking) uiState.voiceAmplitude else 0f,
                            size = orbSize
                        )
                    }

                    if (ephemeralResponseMsg != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        EphemeralResponseCard(
                            text = ephemeralResponseMsg.content,
                            responseKey = ephemeralResponseMsg.id,
                            isStreaming = uiState.isSending && ephemeralResponseMsg.id == latestMsg?.id,
                            isError = ephemeralResponseMsg.isError,
                            sourceBadge = ephemeralResponseMsg.sourceBadge,
                            onOpenConsole = {
                                activeEphemeralResponseId = null
                                isConsoleCollapsed = false
                            },
                            onArchived = {
                                if (activeEphemeralResponseId == ephemeralResponseMsg.id) {
                                    activeEphemeralResponseId = null
                                }
                            }
                        )
                    } else if (uiState.isSending || uiState.isListening || uiState.isSpeaking) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (uiState.isSending) {
                                CircularProgressIndicator(
                                    color = CyanElectric,
                                    strokeWidth = 1.8.dp,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                            Text(
                                text = when {
                                    uiState.isListening -> "Слушаю…"
                                    uiState.isSpeaking -> "Озвучиваю…"
                                    else -> uiState.sendingStatusText
                                        ?: "Ядро ${uiState.settings.targetBackend.displayName}…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = CyanElectric,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Request vector: rises smoothly from bottom input area toward the central orb
                val pendingReq = activeEphemeralRequest
                if (pendingReq != null) {
                    EphemeralRequestCard(
                        text = pendingReq.second,
                        requestKey = pendingReq.first,
                        onFinished = {
                            if (activeEphemeralRequest?.first == pendingReq.first) {
                                activeEphemeralRequest = null
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                    )
                }
            }
        } else {
        AnimatedVisibility(
            visible = showOrb,
            enter = expandVertically(animationSpec = tween(240)) + fadeIn(animationSpec = tween(200)),
            exit = shrinkVertically(animationSpec = tween(240)) + fadeOut(animationSpec = tween(180))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(2.dp))
                SovereignMobileOrb(
                    state = orbState,
                    isVisible = showOrb,
                    micAmplitude = if (uiState.isListening) uiState.voiceAmplitude else 0f,
                    ttsAmplitude = if (uiState.isSpeaking) uiState.voiceAmplitude else 0f,
                    size = orbSize
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // CONSOLE LOG Card (stepped cyber-HUD visor frame with integrated Chat • Vision • Code header)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(consoleShape)
                .hudConsoleFrame(
                    chamfer = 14.dp,
                    notchDepth = 7.dp
                )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Integrated Console Header: inline Mode Tabs (Chat • Vision • Code) + Expand/Clear
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 0.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {

                        ShellMode.entries.forEachIndexed { index, mode ->
                            if (index > 0) {
                                Text(
                                    text = "•",
                                    color = TextMuted.copy(alpha = 0.65f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                            val selected = uiState.selectedMode == mode
                            val accentColor = if (mode == ShellMode.CODE) EmeraldOk else CyanElectric
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable { onSelectMode(mode) }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .testTag("mode_chip_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = if (selected) mode.label.uppercase() else mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) Color(0xFFF3FBFF) else TextSecondary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .width(if (selected) 34.dp else 0.dp)
                                        .height(2.dp)
                                        .background(if (selected) accentColor else Color.Transparent)
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                if (uiState.isChatExpanded) onToggleChatExpanded()
                                isConsoleCollapsed = true
                            },
                            modifier = Modifier.testTag("collapse_console_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Свернуть консоль (оставить сферу и ввод)",
                                tint = CyanElectric,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleChatExpanded,
                            modifier = Modifier.testTag("expand_chat_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isChatExpanded) {
                                    Icons.Default.CloseFullscreen
                                } else {
                                    Icons.Default.OpenInFull
                                },
                                contentDescription = if (uiState.isChatExpanded) {
                                    "Свернуть окно чата"
                                } else {
                                    "Расширить окно чата"
                                },
                                tint = CyanElectric,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onClearChat,
                            modifier = Modifier.testTag("clear_console_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = stringResource(R.string.clear_console_cd),
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                HudFadingDivider(color = CyanElectric, alpha = 0.28f)

                // Messages List
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(uiState.messages, key = { it.id }) { msg ->
                        ConsoleMessageRow(
                            message = msg,
                            onPin = { onPinMessage(msg) },
                            onOpenImage = { path -> fullscreenImagePath = path },
                            onCopyCode = { code, fileName -> copyTextToClipboard(code, fileName) },
                            onRunCodeInTermux = { code, lang, fileName ->
                                handleCodeAction(code, lang, fileName, PendingCodeTarget.TERMUX)
                            },
                            onRunCodeOnPc = { code, lang, fileName ->
                                handleCodeAction(code, lang, fileName, PendingCodeTarget.PC_AGENT)
                            }
                        )
                    }

                    if (uiState.isSending) {
                        item(key = "sending_indicator") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = CyanElectric,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = uiState.sendingStatusText
                                        ?: "Запрос к ${uiState.settings.targetBackend.displayName}...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanElectric
                                )
                            }
                        }
                    }
                }

                // Vision compact pick strip (hidden once an image is attached — buttons move onto preview corners!)
                val attachedImage = uiState.attachedImage
                AnimatedVisibility(
                    visible = uiState.selectedMode == ShellMode.VISION && attachedImage == null && !isImeVisible,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    VisionActionStrip(
                        onOpenGallery = launchGalleryPicker,
                        onOpenCamera = launchCameraCapture
                    )
                }

                // Attached Vision photo preview with corner Gallery/Camera icons & overlay JNI warning pill
                AnimatedVisibility(
                    visible = attachedImage != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    if (attachedImage != null) {
                        AttachedImagePreviewChip(
                            image = attachedImage,
                            showJniVisionWarning = uiState.settings.targetBackend == TargetBackend.LOCAL_JNI,
                            onRemove = onClearAttachedImage,
                            onOpen = { fullscreenImagePath = attachedImage.localPath },
                            onOpenGallery = launchGalleryPicker,
                            onOpenCamera = launchCameraCapture
                        )
                    }
                }

                // Active file context chip (temporary single-turn context, not saved to RAG)
                val attachedFile = uiState.attachedFile
                AnimatedVisibility(
                    visible = attachedFile != null || uiState.isProcessingFile,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    if (uiState.isProcessingFile && attachedFile == null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    color = CyanElectric,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Чтение файла...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                        }
                    } else if (attachedFile != null) {
                        AttachedFilePreviewChip(
                            file = attachedFile,
                            onRemove = onClearAttachedFile
                        )
                    }
                }

                // Zero-Trust: clean chat without embedded terminal keyboard; keep QuickActionsBar across modes
                if (!uiState.isChatExpanded) {
                    QuickActionsBar(
                        isFlashlightOn = uiState.isFlashlightOn,
                        onActionClick = { action ->
                            when (action) {
                                QuickActionType.TIME -> {
                                    onPlaySfx(SfxEvent.TIME)
                                    onInstantReply(QuickActionsHelper.formatCurrentTimeReport(), true)
                                }
                                QuickActionType.NOTE -> {
                                    clipboardPreview = QuickActionsHelper.readClipboardText(context)
                                    showNoteDialog = true
                                }
                                QuickActionType.TIMER -> showTimerDialog = true
                                QuickActionType.FLASHLIGHT -> {
                                    val next = !uiState.isFlashlightOn
                                    QuickActionsHelper.toggleFlashlight(context, next)
                                        .onSuccess { enabled ->
                                            onPlaySfx(SfxEvent.NOTE)
                                            onSetFlashlightEnabled(enabled)
                                            onShowMessage(if (enabled) "Фонарик включён" else "Фонарик выключен")
                                        }
                                        .onFailure { err ->
                                            onShowMessage("Фонарик: ${err.message}")
                                        }
                                }
                                QuickActionType.BRIGHTNESS -> showBrightnessDialog = true
                                QuickActionType.SOUND -> showSoundDialog = true
                                QuickActionType.CALCULATOR -> {
                                    QuickActionsHelper.openCalculator(context)
                                        .onFailure { onShowMessage("Калькулятор не найден") }
                                }
                                QuickActionType.ALARM -> showAlarmDialog = true
                                QuickActionType.RETRY -> onRetryLastRequest()
                            }
                        },
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .hudRightEdgeFade(fadeWidth = 36.dp)
                    )
                }

                // Terminal Input Row inside Console Card (chamfered cyan HUD glass frame)
                TerminalInputBar(
                    inputValue = inputValue,
                    onValueChange = { inputValue = it },
                    inputShape = inputShape,
                    isImeVisible = isImeVisible,
                    attachedImage = uiState.attachedImage,
                    attachedFile = uiState.attachedFile,
                    selectedMode = uiState.selectedMode,
                    isSending = uiState.isSending,
                    isSpeaking = uiState.isSpeaking,
                    canSend = canSend,
                    onSubmit = submitMessage,
                    onStop = onStopGeneration,
                    onAttachFile = launchDocumentPicker,
                    onAttachPhoto = launchGalleryPicker,
                    onAttachCamera = launchCameraCapture,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                )
            }
        }
        }

        val activeAmbientNotice = uiState.ambientNotice
        if (activeAmbientNotice != null) {
            AmbientNoticeCard(
                notice = activeAmbientNotice,
                onAction = onPerformAmbientAction,
                onDismiss = onDismissAmbientNotice,
                modifier = Modifier.padding(
                    horizontal = if (isConsoleCollapsed) 4.dp else 0.dp,
                    vertical = 6.dp
                )
            )
        }

        if (isConsoleCollapsed) {
            // Attachment chips remain visible if the user attached media/files in Spatial HUD mode
            val collapsedImage = uiState.attachedImage
            if (collapsedImage != null) {
                AttachedImagePreviewChip(
                    image = collapsedImage,
                    showJniVisionWarning = uiState.settings.targetBackend == TargetBackend.LOCAL_JNI,
                    onRemove = onClearAttachedImage,
                    onOpen = { fullscreenImagePath = collapsedImage.localPath },
                    onOpenGallery = launchGalleryPicker,
                    onOpenCamera = launchCameraCapture
                )
            }
            val collapsedFile = uiState.attachedFile
            if (collapsedFile != null) {
                AttachedFilePreviewChip(
                    file = collapsedFile,
                    onRemove = onClearAttachedFile
                )
            }
            // Swipe-up & tap handle to expand the full console
            ConsoleCollapseIndicator(
                messageCount = uiState.messages.size,
                onExpand = {
                    activeEphemeralResponseId = null
                    isConsoleCollapsed = false
                }
            )
            // Standalone Input Bar in collapsed Spatial HUD mode (clean '>' prefix + unified attach menu)
            TerminalInputBar(
                inputValue = inputValue,
                onValueChange = { inputValue = it },
                inputShape = inputShape,
                isImeVisible = isImeVisible,
                attachedImage = uiState.attachedImage,
                attachedFile = uiState.attachedFile,
                selectedMode = uiState.selectedMode,
                isSending = uiState.isSending,
                isSpeaking = uiState.isSpeaking,
                canSend = canSend,
                onSubmit = submitMessage,
                onStop = onStopGeneration,
                onAttachFile = launchDocumentPicker,
                onAttachPhoto = launchGalleryPicker,
                onAttachCamera = launchCameraCapture,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
            )
        }

        // Compact Bottom Dock (60dp bar matching reference proportions, 48dp accessible hit targets)
        AnimatedVisibility(
            visible = !isImeVisible && !uiState.isChatExpanded,
            enter = expandVertically(animationSpec = tween(200)) + fadeIn(),
            exit = shrinkVertically(animationSpec = tween(180)) + fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 4.dp)
            ) {
                // Contextual left quick action (Retry in Chat, Camera in Vision, Copy latest code in Code)
                val leftIcon = when (uiState.selectedMode) {
                    ShellMode.CHAT -> Icons.Default.Refresh
                    ShellMode.VISION -> Icons.Default.CameraAlt
                    ShellMode.CODE -> Icons.Default.ContentCopy
                }
                val leftCd = when (uiState.selectedMode) {
                    ShellMode.CHAT -> "Повторить последний запрос"
                    ShellMode.VISION -> "Сделать фото"
                    ShellMode.CODE -> "Скопировать последний блок кода"
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            when (uiState.selectedMode) {
                                ShellMode.CHAT -> onRetryLastRequest()
                                ShellMode.VISION -> launchCameraCapture()
                                ShellMode.CODE -> {
                                    val latest = findLatestCodeBlock(uiState.messages.map { it.content })
                                    if (latest != null) {
                                        copyTextToClipboard(latest, "код")
                                    } else {
                                        onShowMessage("В консоли пока нет блока кода")
                                    }
                                }
                            }
                        }
                        .testTag("dock_context_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0E1D2B).copy(alpha = 0.85f))
                            .border(1.dp, CyanElectric.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                    ) {
                        Icon(
                            imageVector = leftIcon,
                            contentDescription = leftCd,
                            tint = CyanElectric.copy(alpha = 0.90f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Center glowing Mic button (50dp crisp circle)
                val ringColor = if (uiState.isListening) CoralError else CyanElectric.copy(alpha = 0.92f)
                val haloColor = if (uiState.isListening) CoralError else CyanElectric
                val micBrush = Brush.radialGradient(
                    colors = if (uiState.isListening) {
                        listOf(CoralError, CoralError.copy(alpha = 0.55f))
                    } else {
                        listOf(Color(0xFF5CF6FF), CyanElectric, Color(0xFF0A6073))
                    }
                )
                val micInteractionSource = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .drawBehind {
                            val r = size.minDimension * 0.5f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        haloColor.copy(alpha = 0.34f),
                                        Color.Transparent
                                    ),
                                    radius = r * 1.38f
                                ),
                                radius = r * 1.38f
                            )
                        }
                        .hudPressScale(micInteractionSource)
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(micBrush)
                        .border(1.5.dp, ringColor, CircleShape)
                        .clickable(
                            interactionSource = micInteractionSource,
                            indication = androidx.compose.material3.ripple(bounded = true),
                            onClick = onMicClick
                        )
                        .testTag("voice_mic_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = stringResource(R.string.mic_cd),
                        tint = ObsidianBg,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Right sleek compact TTS capsule pill (34dp tall visual inside 48dp touch target)
                val ttsOn = uiState.settings.ttsEnabled
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .minimumInteractiveComponentSize()
                        .height(48.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onToggleTts(!ttsOn) }
                        .testTag("tts_switch")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(
                                if (ttsOn) {
                                    Color(0xFF102A3A).copy(alpha = 0.86f)
                                } else {
                                    Color(0xFF0C1622).copy(alpha = 0.76f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = if (ttsOn) {
                                    CyanElectric.copy(alpha = 0.42f)
                                } else {
                                    Color.White.copy(alpha = 0.14f)
                                },
                                shape = RoundedCornerShape(17.dp)
                            )
                            .padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = if (ttsOn) {
                                Icons.AutoMirrored.Filled.VolumeUp
                            } else {
                                Icons.AutoMirrored.Filled.VolumeOff
                            },
                            contentDescription = if (ttsOn) "Озвучка включена (выключить)" else "Озвучка выключена (включить)",
                            tint = if (ttsOn) CyanElectric else TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.tts_label),
                            color = if (ttsOn) TextPrimary else TextMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    if (showPromptMenu) {
        SystemPromptMenuDialog(
            presets = uiState.promptPresets,
            activePresetId = uiState.settings.activePromptPresetId,
            currentPrompt = uiState.settings.systemPrompt,
            onDismiss = { showPromptMenu = false },
            onSelectPreset = { preset ->
                onSelectPromptPreset(preset)
                showPromptMenu = false
            },
            onApplyCustomText = { text ->
                onUpdatePromptText(text)
                showPromptMenu = false
            },
            onSaveNewPreset = { name, text ->
                onSaveCustomPrompt(name, text)
                showPromptMenu = false
            }
        )
    }

    val previewPath = fullscreenImagePath
    if (!previewPath.isNullOrBlank()) {
        FullscreenImageDialog(
            localPath = previewPath,
            onDismiss = { fullscreenImagePath = null },
            onSaveToGallery = { onSaveImageToGallery(previewPath) }
        )
    }

    if (showNoteDialog) {
        QuickNoteDialog(
            clipboardPreview = clipboardPreview,
            onDismiss = { showNoteDialog = false },
            onSave = { content -> onAddQuickNote(content) }
        )
    }

    if (showTimerDialog) {
        QuickTimerDialog(
            onDismiss = { showTimerDialog = false },
            onStartTimer = { mins ->
                onPlaySfx(SfxEvent.TIMER)
                QuickActionsHelper.setTimer(context, mins)
                    .onSuccess { msg -> onInstantReply(msg, true) }
                    .onFailure { err -> onShowMessage(err.message ?: "Ошибка таймера") }
            }
        )
    }

    if (showBrightnessDialog) {
        val activity = remember(context) { context.findActivity() }
        val initialBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
        QuickBrightnessDialog(
            initialBrightness = initialBrightness,
            onDismiss = { showBrightnessDialog = false },
            onApplyBrightness = { level ->
                val win = activity?.window ?: return@QuickBrightnessDialog
                val attrs = win.attributes
                attrs.screenBrightness = level
                win.attributes = attrs
            }
        )
    }

    if (showSoundDialog) {
        QuickSoundDialog(
            onDismiss = { showSoundDialog = false },
            onVolumeUp = { QuickActionsHelper.adjustVolume(context, AudioManager.ADJUST_RAISE) },
            onVolumeDown = { QuickActionsHelper.adjustVolume(context, AudioManager.ADJUST_LOWER) },
            onVolumeMute = { QuickActionsHelper.adjustVolume(context, AudioManager.ADJUST_TOGGLE_MUTE) }
        )
    }

    if (showAlarmDialog) {
        QuickAlarmDialog(
            onDismiss = { showAlarmDialog = false },
            onSetAlarm = { hour, minute ->
                onPlaySfx(SfxEvent.TIMER)
                QuickActionsHelper.setAlarm(context, hour, minute)
                    .onSuccess { msg -> onInstantReply(msg, true) }
                    .onFailure { err -> onShowMessage(err.message ?: "Ошибка будильника") }
            }
        )
    }
    val pendingCmd = pendingCommandDialog
    if (pendingCmd != null) {
        val isBlocked = pendingCmd.safety.level == CommandSafetyLevel.BLOCKED_DANGEROUS
        val targetLabel = if (pendingCmd.target == PendingCodeTarget.TERMUX) "Termux" else "PC Agent"
        AlertDialog(
            onDismissRequest = { pendingCommandDialog = null },
            containerColor = ObsidianSurfaceElevated,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (isBlocked) CoralError else GoldAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isBlocked) {
                            "Команда заблокирована"
                        } else {
                            "Подтвердить отправку в $targetLabel?"
                        },
                        color = if (isBlocked) CoralError else GoldAmber,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = pendingCmd.safety.reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, ObsidianCardBorder)
                    ) {
                        Text(
                            text = pendingCmd.code.take(360) + if (pendingCmd.code.length > 360) "\n…" else "",
                            style = TextStyle(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                if (!isBlocked) {
                    Button(
                        onClick = {
                            pendingCommandDialog = null
                            when (pendingCmd.target) {
                                PendingCodeTarget.TERMUX -> dispatchToTermux(pendingCmd.code)
                                PendingCodeTarget.PC_AGENT -> dispatchToPc(
                                    pendingCmd.code,
                                    pendingCmd.language,
                                    pendingCmd.fileName
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldAmber,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier.testTag("confirm_code_action_button")
                    ) {
                        Text("Отправить")
                    }
                } else {
                    Button(
                        onClick = {
                            copyTextToClipboard(pendingCmd.code, pendingCmd.fileName)
                            pendingCommandDialog = null
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanElectric,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Text("Только копировать")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCommandDialog = null }) {
                    Text(if (isBlocked) "Понятно" else "Отмена", color = TextSecondary)
                }
            }
        )
    }
}

private enum class PendingCodeTarget {
    TERMUX,
    PC_AGENT
}

private data class PendingCommandAction(
    val code: String,
    val language: String,
    val fileName: String,
    val target: PendingCodeTarget,
    val safety: CommandSafetyResult
)

@Composable
private fun TerminalInputBar(
    inputValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    inputShape: androidx.compose.ui.graphics.Shape,
    isImeVisible: Boolean,
    attachedImage: AttachedImage?,
    attachedFile: AttachedFile?,
    selectedMode: ShellMode,
    isSending: Boolean,
    isSpeaking: Boolean,
    canSend: Boolean,
    onSubmit: () -> Unit,
    onStop: () -> Unit,
    onAttachFile: () -> Unit,
    onAttachPhoto: () -> Unit,
    onAttachCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAttachMenu by remember { mutableStateOf(false) }
    val hasAttachment = attachedFile != null || attachedImage != null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(inputShape)
            .hudInputFrame(
                cutTopStart = 10.dp,
                cutTopEnd = 10.dp,
                cutBottomEnd = 10.dp,
                cutBottomStart = 10.dp,
                focused = isImeVisible
            )
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = 12.dp,
                    end = 4.dp,
                    top = 4.dp,
                    bottom = 4.dp
                )
        ) {
            Text(
                text = ">",
                style = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = EmeraldOk
                )
            )
            Spacer(modifier = Modifier.width(8.dp))

            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 6.dp)
            ) {
                if (inputValue.text.isEmpty()) {
                    val placeholderText = when {
                        attachedImage != null -> "Вопрос к фото (опционально)..."
                        attachedFile != null -> "Вопрос к файлу ${attachedFile.fileName}..."
                        selectedMode == ShellMode.CODE -> "Введите код или задачу..."
                        else -> stringResource(R.string.input_hint)
                    }
                    Text(
                        text = placeholderText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = inputValue,
                    onValueChange = onValueChange,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = TextPrimary
                    ),
                    cursorBrush = SolidColor(CyanElectric),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        capitalization = if (selectedMode == ShellMode.CODE) {
                            KeyboardCapitalization.None
                        } else {
                            KeyboardCapitalization.Sentences
                        },
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { onSubmit() }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_command_input")
                )
            }

            Box {
                IconButton(
                    onClick = { showAttachMenu = true },
                    modifier = Modifier.testTag("chat_attach_menu_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.AttachFile,
                            contentDescription = "Вложения: документ, галерея или камера",
                            tint = if (hasAttachment) CyanElectric else TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                        if (hasAttachment) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(CyanElectric)
                            )
                        }
                    }
                }
                DropdownMenu(
                    expanded = showAttachMenu,
                    onDismissRequest = { showAttachMenu = false },
                    containerColor = ObsidianSurface
                ) {
                    DropdownMenuItem(
                        text = { Text("Документ / Код (.md, .txt, .py)", color = TextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = CyanElectric,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            showAttachMenu = false
                            onAttachFile()
                        },
                        modifier = Modifier.testTag("attach_menu_document")
                    )
                    DropdownMenuItem(
                        text = { Text("Галерея (Vision)", color = TextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = null,
                                tint = EmeraldOk,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            showAttachMenu = false
                            onAttachPhoto()
                        },
                        modifier = Modifier.testTag("attach_menu_gallery")
                    )
                    DropdownMenuItem(
                        text = { Text("Камера (Vision)", color = TextPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = GoldAmber,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            showAttachMenu = false
                            onAttachCamera()
                        },
                        modifier = Modifier.testTag("attach_menu_camera")
                    )
                }
            }

            if (isSending || isSpeaking) {
                IconButton(
                    onClick = onStop,
                    modifier = Modifier.testTag("chat_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Остановить генерацию и озвучку",
                        tint = CoralError,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = onSubmit,
                    enabled = canSend,
                    modifier = Modifier.testTag("chat_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.send_cd),
                        tint = if (canSend) CyanElectric else TextMuted,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun VisionActionStrip(
    onOpenGallery: () -> Unit,
    onOpenCamera: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.6f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onOpenGallery,
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("vision_gallery_button")
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Галерея", style = MaterialTheme.typography.labelMedium)
            }

            OutlinedButton(
                onClick = onOpenCamera,
                border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAmber),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("vision_camera_button")
            ) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Камера", style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(
            text = "Termux: --mmproj  •  PC: /api/v1/vision",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AttachedImagePreviewChip(
    image: AttachedImage,
    showJniVisionWarning: Boolean,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenCamera: () -> Unit
) {
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = image.localPath) {
        value = withContext(Dispatchers.IO) {
            ImageMediaHelper.decodeThumbnail(image.localPath, maxSizePx = 320)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .height(92.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (showJniVisionWarning) GoldAmber.copy(alpha = 0.72f) else EmeraldOk.copy(alpha = 0.55f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onOpen)
    ) {
        val bmp = thumb
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Прикреплённое фото",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.PhotoLibrary,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier
                    .size(24.dp)
                    .align(Alignment.Center)
            )
        }

        // Subtle dark scrim for corner icon readability
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.35f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.55f)
                        )
                    )
                )
        )

        // Top-left meta badge
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = ObsidianBg.copy(alpha = 0.76f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
        ) {
            Text(
                text = "${image.width}x${image.height} • ${image.sizeKb} КБ",
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldOk,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Top-right close icon
        IconButton(
            onClick = onRemove,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .testTag("remove_attached_image_button")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .background(ObsidianBg.copy(alpha = 0.78f), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Убрать прикреплённое фото",
                    tint = CoralError,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Bottom-left overlay toast warning when LOCAL JNI has no Vision (no layout shift!)
        if (showJniVisionWarning) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = ObsidianBg.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.78f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = GoldAmber,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "JNI без Vision → PC / Termux",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAmber,
                        fontSize = 10.sp
                    )
                }
            }
        }

        // Bottom-right compact Gallery & Camera icon buttons embedded on preview corner
        Row(
            modifier = Modifier.align(Alignment.BottomEnd),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenGallery,
                modifier = Modifier.testTag("vision_gallery_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .background(ObsidianBg.copy(alpha = 0.78f), CircleShape)
                        .border(1.dp, CyanElectric.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = "Выбрать другое фото из галереи",
                        tint = CyanElectric,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            IconButton(
                onClick = onOpenCamera,
                modifier = Modifier.testTag("vision_camera_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .background(ObsidianBg.copy(alpha = 0.78f), CircleShape)
                        .border(1.dp, GoldAmber.copy(alpha = 0.55f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.CameraAlt,
                        contentDescription = "Переснять на камеру",
                        tint = GoldAmber,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachedFilePreviewChip(
    file: AttachedFile,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ObsidianBg,
        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("attached_file_chip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                tint = CyanElectric,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "📎 ${file.fileName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanElectric,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildString {
                    if (file.estimatedTokens > 0) {
                        append("~${file.estimatedTokens} tok / ${file.contextPercent}% ctx")
                    } else {
                        append("${file.text.length} симв.")
                    }
                    when {
                        file.trimmedForNCtx -> append(" • Файл обрезан под n_ctx")
                        file.truncated -> append(" (обрезано)")
                    }
                    if (file.parsedViaPc) append(" • PC Agent")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (file.trimmedForNCtx || file.contextPercent >= 90) CoralError else if (file.contextPercent >= 70) GoldAmber else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_attached_file_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Убрать прикреплённый файл",
                    tint = CoralError,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun FullscreenImageDialog(
    localPath: String,
    onDismiss: () -> Unit,
    onSaveToGallery: () -> Unit
) {
    val fullBitmap by produceState<Bitmap?>(initialValue = null, key1 = localPath) {
        value = withContext(Dispatchers.IO) {
            ImageMediaHelper.decodeThumbnail(localPath, maxSizePx = 1440)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ObsidianBg,
            border = BorderStroke(1.dp, ObsidianCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Просмотр изображения",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_fullscreen_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Закрыть просмотр",
                            tint = TextSecondary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 480.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianSurface),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = fullBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Полноразмерное изображение",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        CircularProgressIndicator(color = CyanElectric, strokeWidth = 2.dp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSaveToGallery,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanElectric,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_image_to_gallery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Сохранить в галерею", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemPromptMenuDialog(
    presets: List<SystemPromptPreset>,
    activePresetId: String,
    currentPrompt: String,
    onDismiss: () -> Unit,
    onSelectPreset: (SystemPromptPreset) -> Unit,
    onApplyCustomText: (String) -> Unit,
    onSaveNewPreset: (name: String, prompt: String) -> Unit
) {
    var editedPrompt by remember(currentPrompt) { mutableStateOf(currentPrompt) }
    var newPresetName by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyanElectric,
        unfocusedBorderColor = ObsidianCardBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = CyanElectric,
        unfocusedLabelColor = TextSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        titleContentColor = TextPrimary,
        title = {
            Text(
                text = "System Prompt модели",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "БЫСТРЫЕ ПРЕСЕТЫ",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp)
                ) {
                    items(presets, key = { it.id }) { preset ->
                        val selected = preset.id == activePresetId
                        Surface(
                            onClick = { onSelectPreset(preset) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) CyanTealDark else ObsidianBg,
                            border = BorderStroke(
                                1.dp,
                                if (selected) CyanElectric else ObsidianCardBorder
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) CyanElectric else TextPrimary
                                    )
                                    Text(
                                        text = preset.prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = CyanElectric,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = editedPrompt,
                    onValueChange = { editedPrompt = it },
                    label = { Text("Текст System Prompt") },
                    minLines = 3,
                    maxLines = 5,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prompt_dialog_text_input")
                )

                OutlinedTextField(
                    value = newPresetName,
                    onValueChange = { newPresetName = it },
                    label = { Text("Сохранить как новый пресет (имя)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (newPresetName.isNotBlank() && editedPrompt.isNotBlank()) {
                    Button(
                        onClick = { onSaveNewPreset(newPresetName, editedPrompt) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldAmber,
                            contentColor = ObsidianBg
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Создать")
                    }
                }
                Button(
                    onClick = { onApplyCustomText(editedPrompt) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanElectric,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text("Применить")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Закрыть", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun ConsoleMessageRow(
    message: ChatMessage,
    onPin: () -> Unit,
    onOpenImage: (String) -> Unit,
    onCopyCode: (code: String, fileName: String) -> Unit,
    onRunCodeInTermux: (code: String, lang: String, fileName: String) -> Unit,
    onRunCodeOnPc: (code: String, lang: String, fileName: String) -> Unit
) {
    val isUser = message.role == "user"
    val roleLabel = if (isUser) "user:" else "assistant:"
    val roleColor = when {
        message.isError -> CoralError
        isUser -> CyanElectric
        else -> TextSecondary
    }
    val textColor = when {
        message.isError -> CoralError.copy(alpha = 0.92f)
        isUser -> TextPrimary
        else -> TextPrimary.copy(alpha = 0.88f)
    }

    val imagePath = message.imagePath

    val accentBarColor = when {
        message.isError -> CoralError
        isUser -> GoldAmber.copy(alpha = 0.72f)
        else -> CyanElectric
    }
    val plateColor = when {
        message.isError -> CoralError.copy(alpha = 0.08f)
        isUser -> Color(0xFF111D2E).copy(alpha = 0.42f)
        else -> Color(0xFF0D1A2B).copy(alpha = 0.56f)
    }

    val segments = remember(message.content) { parseMessageSegments(message.content) }
    val hasCodeBlock = segments.any { it is MessageSegment.CodeBlock }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!isUser && !message.sourceBadge.isNullOrBlank()) {
            val badgeTint = when {
                message.isError -> CoralError
                message.sourceBadge.contains("27B", ignoreCase = true) -> GoldAmber
                message.sourceBadge.contains("STDOUT", ignoreCase = true) -> EmeraldOk
                else -> CyanElectric
            }
            Text(
                text = "[${message.sourceBadge}]",
                color = badgeTint,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .background(badgeTint.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                    .border(0.6.dp, badgeTint.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        if (hasCodeBlock) {
            segments.forEachIndexed { idx, segment ->
                when (segment) {
                    is MessageSegment.CodeBlock -> {
                        CodeBlockCard(
                            fileName = segment.fileName,
                            code = segment.code,
                            onCopy = { onCopyCode(segment.code, segment.fileName) },
                            onRunInTermux = { onRunCodeInTermux(segment.code, segment.language, segment.fileName) },
                            onRunOnPc = { onRunCodeOnPc(segment.code, segment.language, segment.fileName) }
                        )
                    }
                    is MessageSegment.PlainText -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(plateColor)
                                .drawBehind {
                                    drawRect(
                                        color = accentBarColor,
                                        topLeft = androidx.compose.ui.geometry.Offset.Zero,
                                        size = androidx.compose.ui.geometry.Size(width = 2.6.dp.toPx(), height = size.height)
                                    )
                                }
                                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            SelectionContainer(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = buildAnnotatedString {
                                        if (idx == 0) {
                                            withStyle(
                                                SpanStyle(
                                                    color = roleColor,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            ) {
                                                append(roleLabel)
                                                append("  ")
                                            }
                                        }
                                        withStyle(SpanStyle(color = textColor)) {
                                            append(segment.text)
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (idx == 0 && !isUser && !message.isError) {
                                IconButton(
                                    onClick = onPin,
                                    modifier = Modifier.testTag("pin_message_${message.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.BookmarkAdd,
                                        contentDescription = "Сохранить в Memory",
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(plateColor)
                    .drawBehind {
                        // Crisp left accent bar (cyan for assistant, amber for user, coral for error)
                        drawRect(
                            color = accentBarColor,
                            topLeft = androidx.compose.ui.geometry.Offset.Zero,
                            size = androidx.compose.ui.geometry.Size(width = 2.6.dp.toPx(), height = size.height)
                        )
                        // Hairline top glass sheen
                        drawLine(
                            color = Color.White.copy(alpha = 0.06f),
                            start = androidx.compose.ui.geometry.Offset(2.6.dp.toPx(), 0.5.dp.toPx()),
                            end = androidx.compose.ui.geometry.Offset(size.width, 0.5.dp.toPx()),
                            strokeWidth = 0.8.dp.toPx()
                        )
                    }
                    .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.Top
            ) {
                SelectionContainer(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    color = roleColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            ) {
                                append(roleLabel)
                                append("  ")
                            }
                            withStyle(SpanStyle(color = textColor)) {
                                append(message.content)
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                if (!isUser && !message.isError) {
                    IconButton(
                        onClick = onPin,
                        modifier = Modifier.testTag("pin_message_${message.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.BookmarkAdd,
                            contentDescription = "Сохранить в Memory",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (!imagePath.isNullOrBlank()) {
            val messageBitmap by produceState<Bitmap?>(initialValue = null, key1 = imagePath) {
                value = withContext(Dispatchers.IO) {
                    ImageMediaHelper.decodeThumbnail(imagePath, maxSizePx = 720)
                }
            }

            Surface(
                onClick = { onOpenImage(imagePath) },
                shape = RoundedCornerShape(12.dp),
                color = ObsidianBg,
                border = BorderStroke(1.dp, ObsidianCardBorder),
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .testTag("message_image_${message.id}")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 260.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = messageBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Прикреплённое изображение",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 260.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = ObsidianBg.copy(alpha = 0.78f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "ФОТО • открыть",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldAmber,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "Файл изображения недоступен",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
        }
    }
}
