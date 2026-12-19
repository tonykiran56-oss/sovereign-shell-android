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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloseFullscreen
import androidx.compose.material.icons.filled.DeleteSweep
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
import com.example.model.AttachedImage
import com.example.model.ChatMessage
import com.example.model.ImageGenBackend
import com.example.model.ShellMode
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.storage.ImageMediaHelper
import com.example.ui.components.QuickActionsBar
import com.example.ui.components.QuickAlarmDialog
import com.example.ui.components.QuickBrightnessDialog
import com.example.ui.components.QuickNoteDialog
import com.example.ui.components.QuickSoundDialog
import com.example.ui.components.QuickTimerDialog
import com.example.ui.components.SmithStyleCore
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
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SovereignUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val IMAGE_GEN_SIZES = listOf(
    512 to 512,
    768 to 768,
    512 to 768,
    1024 to 1024
)

private val IMAGE_GEN_STEPS = listOf(12, 20, 28, 35)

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
    onSaveImageToGallery: (String) -> Unit,
    onSelectImageGenBackend: (ImageGenBackend) -> Unit,
    onSelectImageGenSize: (Int, Int) -> Unit,
    onSelectImageGenSteps: (Int) -> Unit,
    onUpdateNegativePrompt: (String) -> Unit,
    onMicClick: () -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onPlaySfx: (SfxEvent) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var inputText by rememberSaveable { mutableStateOf("") }
    var showPromptMenu by remember { mutableStateOf(false) }
    var fullscreenImagePath by remember { mutableStateOf<String?>(null) }
    var showNegativePrompt by rememberSaveable { mutableStateOf(false) }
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

    val activePresetName = remember(uiState.promptPresets, uiState.settings.activePromptPresetId) {
        uiState.promptPresets.firstOrNull { it.id == uiState.settings.activePromptPresetId }?.name
            ?: "Свой"
    }

    LaunchedEffect(uiState.messages.size, isImeVisible, uiState.isChatExpanded) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.lastIndex)
        }
    }

    val canSend = (inputText.isNotBlank() || uiState.attachedImage != null) && !uiState.isSending
    val submitMessage = {
        val trimmed = inputText.trim()
        if ((trimmed.isNotEmpty() || uiState.attachedImage != null) && !uiState.isSending) {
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
                shape = RoundedCornerShape(8.dp),
                color = ObsidianSurface,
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
                shape = RoundedCornerShape(8.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.45f)),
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

        // Collapse SmithStyleCore smoothly when keyboard is open OR chat window is expanded OR Vision/Generate toolbar active
        AnimatedVisibility(
            visible = !isImeVisible && !uiState.isChatExpanded &&
                uiState.selectedMode != ShellMode.GENERATE,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(2.dp))
                SmithStyleCore(
                    isSpeaking = uiState.isSpeaking,
                    isListening = uiState.isListening,
                    voiceLevel = uiState.voiceAmplitude,
                    isThinking = uiState.isSending,
                    size = 132.dp
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // Mode chips row (compactly hidden when expanded so console fills maximum screen height)
        AnimatedVisibility(
            visible = !uiState.isChatExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShellMode.entries.forEach { mode ->
                    val selected = uiState.selectedMode == mode
                    Surface(
                        onClick = { onSelectMode(mode) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) CyanTealDark else ObsidianSurface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) CyanElectric else ObsidianCardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_chip_${mode.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) TextPrimary else TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // CONSOLE LOG Card (flexible height + expandable to full height)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ObsidianSurface.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, ObsidianCardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Console Header with Expand/Collapse and Clear buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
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

                HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.8f))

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

                AnimatedVisibility(
                    visible = uiState.selectedMode == ShellMode.GENERATE && !isImeVisible,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    GenerateToolbarStrip(
                        selectedBackend = uiState.settings.imageGenBackend,
                        selectedWidth = uiState.settings.imageGenWidth,
                        selectedHeight = uiState.settings.imageGenHeight,
                        selectedSteps = uiState.settings.imageGenSteps,
                        negativePrompt = uiState.settings.imageGenNegativePrompt,
                        showNegativePrompt = showNegativePrompt,
                        onToggleNegativePrompt = { showNegativePrompt = !showNegativePrompt },
                        onSelectBackend = onSelectImageGenBackend,
                        onSelectSize = onSelectImageGenSize,
                        onSelectSteps = onSelectImageGenSteps,
                        onUpdateNegativePrompt = onUpdateNegativePrompt
                    )
                }

                // Attached Vision photo preview chip (always visible above input when attached)
                val attachedImage = uiState.attachedImage
                AnimatedVisibility(
                    visible = attachedImage != null && uiState.selectedMode != ShellMode.GENERATE,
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

                // Quick Actions horizontal chip bar (bypass LLM — works even without a loaded model)
                if (!uiState.isChatExpanded && uiState.selectedMode != ShellMode.GENERATE) {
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
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                // Terminal Input Row inside Console Card (always visible above IME)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianBg,
                    border = BorderStroke(
                        1.dp,
                        if (isImeVisible) CyanElectric.copy(alpha = 0.85f) else ObsidianCardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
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
                                    uiState.selectedMode == ShellMode.GENERATE -> "Опишите изображение..."
                                    uiState.attachedImage != null -> "Вопрос к фото (опционально)..."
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

                        if (uiState.selectedMode != ShellMode.GENERATE) {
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
                        }

                        if ((uiState.isSending || uiState.isSpeaking) &&
                            uiState.selectedMode != ShellMode.GENERATE
                        ) {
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
                val ringColor = if (uiState.isListening) CoralError else GoldAmber
                val micBrush = Brush.radialGradient(
                    colors = if (uiState.isListening) {
                        listOf(CoralError, CoralError.copy(alpha = 0.45f))
                    } else {
                        listOf(CyanElectric, CyanTealDark)
                    }
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(micBrush)
                        .border(2.dp, ringColor, CircleShape)
                        .clickable(onClick = onMicClick)
                        .testTag("voice_mic_button")
                ) {
                    Icon(
                        imageVector = if (uiState.isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = stringResource(R.string.mic_cd),
                        tint = ObsidianBg,
                        modifier = Modifier.size(25.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianCardBorder),
                    modifier = Modifier.align(Alignment.CenterEnd)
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
private fun GenerateToolbarStrip(
    selectedBackend: ImageGenBackend,
    selectedWidth: Int,
    selectedHeight: Int,
    selectedSteps: Int,
    negativePrompt: String,
    showNegativePrompt: Boolean,
    onToggleNegativePrompt: () -> Unit,
    onSelectBackend: (ImageGenBackend) -> Unit,
    onSelectSize: (Int, Int) -> Unit,
    onSelectSteps: (Int) -> Unit,
    onUpdateNegativePrompt: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.6f))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 2.dp)
        ) {
            items(ImageGenBackend.entries, key = { it.name }) { backend ->
                val active = backend == selectedBackend
                Surface(
                    onClick = { onSelectBackend(backend) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) CyanTealDark else ObsidianBg,
                    border = BorderStroke(1.dp, if (active) CyanElectric else ObsidianCardBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("gen_backend_${backend.name.lowercase()}")
                ) {
                    Text(
                        text = backend.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) CyanElectric else TextSecondary,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            item(key = "toggle_negative") {
                Surface(
                    onClick = onToggleNegativePrompt,
                    shape = RoundedCornerShape(8.dp),
                    color = if (showNegativePrompt) ObsidianSurfaceElevated else ObsidianBg,
                    border = BorderStroke(
                        1.dp,
                        if (showNegativePrompt) GoldAmber else ObsidianCardBorder
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("gen_negative_toggle")
                ) {
                    Text(
                        text = "Negative",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (showNegativePrompt) GoldAmber else TextSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(IMAGE_GEN_SIZES, key = { "${it.first}x${it.second}" }) { (w, h) ->
                val active = selectedWidth == w && selectedHeight == h
                Surface(
                    onClick = { onSelectSize(w, h) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) ObsidianSurfaceElevated else ObsidianBg,
                    border = BorderStroke(
                        1.dp,
                        if (active) GoldAmber.copy(alpha = 0.8f) else ObsidianCardBorder
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "${w}x${h}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) GoldAmber else TextSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                    )
                }
            }

            items(IMAGE_GEN_STEPS, key = { "steps_$it" }) { steps ->
                val active = selectedSteps == steps
                Surface(
                    onClick = { onSelectSteps(steps) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) CyanTealDark else ObsidianBg,
                    border = BorderStroke(
                        1.dp,
                        if (active) CyanElectric.copy(alpha = 0.75f) else ObsidianCardBorder
                    ),
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text(
                        text = "$steps st",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) CyanElectric else TextSecondary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = showNegativePrompt) {
            OutlinedTextField(
                value = negativePrompt,
                onValueChange = onUpdateNegativePrompt,
                label = { Text("Negative prompt") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = GoldAmber,
                    unfocusedBorderColor = ObsidianCardBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedLabelColor = GoldAmber,
                    unfocusedLabelColor = TextSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gen_negative_input")
            )
        }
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                border = BorderStroke(
                    1.dp,
                    if (message.isGeneratedImage) CyanElectric.copy(alpha = 0.5f) else ObsidianCardBorder
                ),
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
                            contentDescription = if (message.isGeneratedImage) {
                                "Сгенерированное изображение"
                            } else {
                                "Прикреплённое изображение"
                            },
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
                                text = if (message.isGeneratedImage) "SD / FLUX • открыть" else "ФОТО • открыть",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (message.isGeneratedImage) CyanElectric else GoldAmber,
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
