package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.CyanTealDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

const val GITHUB_REPO_URL = "https://github.com/tonykiran56-oss/sovereign-shell-android"
const val TON_WALLET_ADDRESS = "UQA4nDcmshBgzv-wAUvqLz7OGmbenvJ2BYdcVUHQC_1_Bad6"
const val TONKEEPER_DONATE_URL = "https://tonkeeper.com"

enum class NetworkHostMode(
    val title: String,
    val hint: String,
    val defaultUrl: String
) {
    LOCAL_DEVICE(
        title = "Только этот ПК",
        hint = "127.0.0.1:8765",
        defaultUrl = "http://127.0.0.1:8765"
    ),
    HOME_LAN(
        title = "Домашняя сеть",
        hint = "192.168.x.x:8765",
        defaultUrl = "http://192.168.1.100:8765"
    ),
    TAILSCALE(
        title = "Tailscale",
        hint = "100.x.x.x:8765",
        defaultUrl = "http://100.64.0.1:8765"
    )
}

fun detectNetworkHostMode(rawHost: String): NetworkHostMode? {
    val clean = stripEndpointHost(rawHost).substringBefore(':')
    return when {
        clean == "127.0.0.1" || clean.equals("localhost", ignoreCase = true) -> NetworkHostMode.LOCAL_DEVICE
        clean.startsWith("100.") -> NetworkHostMode.TAILSCALE
        clean.startsWith("192.168.") || clean.startsWith("10.") || clean.startsWith("172.") -> NetworkHostMode.HOME_LAN
        else -> null
    }
}

fun stripEndpointHost(rawUrl: String): String {
    return rawUrl.trim()
        .removePrefix("http://")
        .removePrefix("https://")
        .substringBefore('/')
        .ifBlank { "не задан" }
}

fun formatAgentsDisplayName(rawName: String): String {
    if (rawName.isBlank()) return "Не загружен"
    val decoded = runCatching { Uri.decode(rawName) }.getOrDefault(rawName)
    return decoded
        .substringAfterLast('/')
        .substringAfterLast('\\')
        .substringAfterLast(':')
        .trim()
        .ifBlank { "AGENTS.md" }
}

fun formatThreadsRu(count: Int): String {
    return when (count) {
        1 -> "1 поток"
        2, 3, 4 -> "$count потока"
        else -> "$count потоков"
    }
}

@Composable
fun SettingsAccordionCard(
    title: String,
    statusText: String,
    expanded: Boolean,
    accentColor: Color,
    onToggle: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "accordion_chevron"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(
            width = if (expanded) 1.2.dp else 1.dp,
            color = if (expanded) accentColor.copy(alpha = 0.55f) else ObsidianCardBorder
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .testTag("${testTag}_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily
                        ),
                        color = if (expanded) accentColor else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (expanded) accentColor.copy(alpha = 0.14f) else ObsidianBg)
                ) {
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Свернуть раздел" else "Развернуть раздел",
                        tint = if (expanded) accentColor else TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(chevronRotation)
                    )
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = spring(stiffness = 380f)) + fadeIn(tween(180)),
                exit = shrinkVertically(animationSpec = spring(stiffness = 420f)) + fadeOut(tween(140))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = ObsidianCardBorder.copy(alpha = 0.7f),
                        thickness = 1.dp
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content
                    )
                }
            }
        }
    }
}

@Composable
fun AboutAndDonateCard(
    context: Context,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val openExternalUrl: (String, String) -> Unit = { url, errorLabel ->
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            onShowMessage("Не удалось открыть $errorLabel")
        }
    }

    val copyTonAddress: () -> Unit = {
        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cb?.setPrimaryClip(ClipData.newPlainText("TON Wallet", TON_WALLET_ADDRESS))
        onShowMessage("TON-адрес скопирован в буфер")
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_about_donate_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = CyanElectric,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "О ПРОГРАММЕ",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = EmeraldOk,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = "Sovereign Shell — автономный локальный AI-терминал для Android с поддержкой LOCAL JNI (llama.cpp), Termux, PC Agent, SQLite FTS5/BM25 RAG и Vosk STT.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            OutlinedButton(
                onClick = { openExternalUrl(GITHUB_REPO_URL, "GitHub") },
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("about_github_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Code,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "GitHub • sovereign-shell-android",
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Открыть репозиторий GitHub",
                    modifier = Modifier.size(14.dp)
                )
            }

            HorizontalDivider(
                color = ObsidianCardBorder.copy(alpha = 0.65f),
                thickness = 1.dp
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = GoldAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Поддержать разработку (TON)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianBg,
                border = BorderStroke(1.dp, ObsidianCardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = copyTonAddress)
                    .testTag("about_ton_address_box")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = TON_WALLET_ADDRESS,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp
                        ),
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Скопировать адрес TON",
                        tint = GoldAmber,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = copyTonAddress,
                    border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.65f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAmber),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("about_copy_ton_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Копировать TON",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = {
                        copyTonAddress()
                        openExternalUrl(TONKEEPER_DONATE_URL, "Tonkeeper")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanTealDark,
                        contentColor = CyanElectric
                    ),
                    border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.65f)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("about_tonkeeper_button")
                ) {
                    Text(
                        text = "Tonkeeper",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Открыть Tonkeeper",
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Text(
                text = "Нажмите «Tonkeeper» — адрес кошелька автоматически скопируется в буфер для быстрой вставки.",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
