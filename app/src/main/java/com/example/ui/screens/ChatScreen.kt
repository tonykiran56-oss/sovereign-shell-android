package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.actions.QuickActionType
import com.example.actions.QuickActionsHelper
import com.example.audio.SfxEvent
import com.example.model.AttachedFile
import com.example.model.AttachedImage
import com.example.model.ChatMessage
import com.example.model.ShellMode
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.storage.ImageMediaHelper
import com.example.ui.components.QuickActionsBar
import com.example.ui.components.QuickAlarmDialog
import com.example.ui.components.QuickBrightnessDialog
import com.example.ui.components.QuickNoteDialog
import com.example.ui.components.QuickSoundDialog
import com.example.ui.components.OrbState
import com.example.ui.components.QuickTimerDialog
import com.example.ui.components.SovereignMobileOrb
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
    isOrbVisible: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inputText by rememberSaveable { mutableStateOf("") }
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

    LaunchedEffect(uiState.messages.size, isImeVisible, uiState.isChatExpanded) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    val canSend = (inputText.isNotBlank() || uiState.attachedImage != null || uiState.attachedFile != null) && !uiState.isSending && !uiState.isProcessingFile
    val submitMessage = {
        val trimmed = inputText.trim()
        if ((trimmed.isNotEmpty() || uiState.attachedImage != null || uiState.attachedFile != null) && !uiState.isSending && !uiState.isProcessingFile) {
            onSendMessage(trimmed)
            inputText = ""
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

            Surface(
                onClick = onToggleTarget,
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF0D1624).copy(alpha = 0.72f),
                border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.48f)),
                modifier = Modifier.testTag("toggle_target_chip")
            ) {
                Text(
                    text = uiState.settings.targetBackend.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldAmber,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }

        // Collapse & completely pause SovereignMobileOrb when keyboard is open, chat is fullscreen, or tab changes (0% CPU/GPU)
        val orbState = when {
            uiState.isListening -> OrbState.LISTENING
            uiState.isSpeaking -> OrbState.SPEAKING
            uiState.isSending -> OrbState.THINKING
            else -> OrbState.IDLE
        }
        val showOrb = isOrbVisible && !isImeVisible && !uiState.isChatExpanded
        AnimatedVisibility(
            visible = showOrb,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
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
                    size = 132.dp
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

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

        // Mode chips row (compactly hidden when expanded so console fills maximum screen height)
        AnimatedVisibility(
            visible = !uiState.isChatExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShellMode.entries.forEach { mode ->
                    val selected = uiState.selectedMode == mode
                    val interactionSource = remember { MutableInteractionSource() }
                    Surface(
                        onClick = { onSelectMode(mode) },
                        interactionSource = interactionSource,
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) {
                            CyanElectric.copy(alpha = 0.12f)
                        } else {
                            Color(0xFF0D1624).copy(alpha = 0.56f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (selected) {
                                CyanElectric.copy(alpha = 0.70f)
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .hudPressScale(interactionSource)
                            .testTag("mode_chip_${mode.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) Color(0xFFF3FBFF) else TextSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // CONSOLE LOG Card (stepped cyber-HUD visor frame with zero-lag glow & side brackets)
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
                // Console Header with Expand/Collapse and Clear buttons (cleared below top stepped shelf)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.console_log),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = uiState.selectedMode.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanElectric,
                            fontWeight = FontWeight.Bold
                        )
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
                            onOpenImage = { path -> fullscreenImagePath = path }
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

                // Mode-specific compact toolbar (Vision / Generate)
                AnimatedVisibility(
                    visible = uiState.selectedMode == ShellMode.VISION && !isImeVisible,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    VisionActionStrip(
                        onOpenGallery = launchGalleryPicker,
                        onOpenCamera = launchCameraCapture
                    )
                }

                // Attached Vision photo preview chip (always visible above input when attached)
                val attachedImage = uiState.attachedImage
                AnimatedVisibility(
                    visible = attachedImage != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    if (attachedImage != null) {
                        AttachedImagePreviewChip(
                            image = attachedImage,
                            onRemove = onClearAttachedImage,
                            onOpen = { fullscreenImagePath = attachedImage.localPath }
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

                // Quick Actions horizontal chip bar (bypass LLM — works even without a loaded model)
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
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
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
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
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
                        if (inputText.isEmpty()) {
                                val placeholderText = when {
                                    uiState.attachedImage != null -> "Вопрос к фото (опционально)..."
                                    uiState.attachedFile != null -> "Вопрос к файлу ${uiState.attachedFile.fileName}..."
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
                                value = inputText,
                                onValueChange = { inputText = it },
                                textStyle = TextStyle(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 14.sp,
                                    lineHeight = 20.sp,
                                    color = TextPrimary
                                ),
                                cursorBrush = SolidColor(CyanElectric),
                                maxLines = 4,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences,
                                    imeAction = ImeAction.Send
                                ),
                                keyboardActions = KeyboardActions(
                                    onSend = { submitMessage() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("chat_command_input")
                            )
                        }

                        IconButton(
                            onClick = launchDocumentPicker,
                            modifier = Modifier.testTag("chat_attach_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AttachFile,
                                contentDescription = "Прикрепить файл (.md, .txt, .py, .docx, .pdf)",
                                tint = if (uiState.attachedFile != null) CyanElectric else TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        IconButton(
                            onClick = launchGalleryPicker,
                            modifier = Modifier.testTag("chat_attach_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "Прикрепить фото",
                                tint = if (uiState.attachedImage != null) EmeraldOk else TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (uiState.isSending || uiState.isSpeaking) {
                            IconButton(
                                onClick = onStopGeneration,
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
                                onClick = submitMessage,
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
        }

        // Bottom Voice Mic + TTS Bar (collapsed when IME is open or chat is expanded)
        AnimatedVisibility(
            visible = !isImeVisible && !uiState.isChatExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp)
            ) {
                val ringColor = if (uiState.isListening) CoralError else CyanElectric.copy(alpha = 0.88f)
                val haloColor = if (uiState.isListening) CoralError else CyanElectric
                val micBrush = Brush.radialGradient(
                    colors = if (uiState.isListening) {
                        listOf(CoralError, CoralError.copy(alpha = 0.50f))
                    } else {
                        listOf(Color(0xFF4BF3FF), CyanElectric, Color(0xFF0B586B))
                    }
                )
                val micInteractionSource = remember { MutableInteractionSource() }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .drawBehind {
                            // Lightweight layered neon halo around mic button (no BlurMaskFilter)
                            val r = size.minDimension * 0.5f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        haloColor.copy(alpha = 0.34f),
                                        haloColor.copy(alpha = 0.14f),
                                        Color.Transparent
                                    ),
                                    radius = r * 1.48f
                                ),
                                radius = r * 1.48f
                            )
                            drawCircle(
                                color = haloColor.copy(alpha = 0.28f),
                                radius = r * 1.15f,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx())
                            )
                        }
                        .hudPressScale(micInteractionSource)
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(micBrush)
                        .border(1.8.dp, ringColor, CircleShape)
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
                        modifier = Modifier.size(25.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .hudGlassPanel(
                            cornerRadius = 12.dp,
                            fillAlpha = 0.78f,
                            borderTopAlpha = 0.34f,
                            borderBottomAlpha = 0.14f,
                            topHighlightAlpha = 0.12f
                        )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.tts_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(
                            checked = uiState.settings.ttsEnabled,
                            onCheckedChange = onToggleTts,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TextPrimary,
                                checkedTrackColor = CyanGlow,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = ObsidianSurfaceElevated
                            ),
                            modifier = Modifier.testTag("tts_switch")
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
            text = "Termux: --mmproj <файл>  •  PC: /api/v1/vision",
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
    onRemove: () -> Unit,
    onOpen: () -> Unit
) {
    val thumb by produceState<Bitmap?>(initialValue = null, key1 = image.localPath) {
        value = withContext(Dispatchers.IO) {
            ImageMediaHelper.decodeThumbnail(image.localPath, maxSizePx = 160)
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ObsidianBg,
        border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(ObsidianSurfaceElevated)
                    .clickable(onClick = onOpen),
                contentAlignment = Alignment.Center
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
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Фото прикреплено",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldOk,
                    maxLines = 1
                )
                Text(
                    text = "${image.width}x${image.height} • ${image.sizeKb} КБ",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_attached_image_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Убрать прикреплённое фото",
                    tint = CoralError,
                    modifier = Modifier.size(18.dp)
                )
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
                    append("${file.text.length} симв.")
                    if (file.truncated) append(" (обрезано из ${file.originalLength})")
                    if (file.parsedViaPc) append(" • PC Agent")
                    append(" • только текущий запрос")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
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
    onOpenImage: (String) -> Unit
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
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
