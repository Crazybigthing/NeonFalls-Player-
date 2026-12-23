package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppSettings
import com.example.model.NeonThemePalette
import com.example.model.ThemeAppearanceMode
import com.example.ui.theme.LocalNeonAccents
import com.example.ui.theme.NeonGreenPrimary
import com.example.ui.theme.NeonLimeSecondary
import com.example.ui.theme.NeonMagentaSecondary
import com.example.ui.theme.NeonPurplePrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianGreenBlack

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onSelectPalette: (NeonThemePalette) -> Unit,
    onSelectAppearance: (ThemeAppearanceMode) -> Unit,
    onToggleGapless: (Boolean) -> Unit,
    onToggleHighResArtwork: (Boolean) -> Unit,
    onToggleAutoLyrics: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = LocalNeonAccents.current
    val context = LocalContext.current
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)
    var showPrivacyDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 124.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Ajustes & Personalização",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        // 1. Two Neon Theme Palettes
        SettingsSectionCard(
            title = "Temas Neon",
            icon = Icons.Filled.Palette
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ThemePreviewCard(
                    title = "Preto & Roxo Neon",
                    bgColor = ObsidianBlack,
                    primaryAccent = NeonPurplePrimary,
                    secondaryAccent = NeonMagentaSecondary,
                    selected = settings.themePalette == NeonThemePalette.PURPLE_NEON,
                    onClick = { onSelectPalette(NeonThemePalette.PURPLE_NEON) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("theme_purple_neon_card")
                )
                ThemePreviewCard(
                    title = "Preto & Verde Neon",
                    bgColor = ObsidianGreenBlack,
                    primaryAccent = NeonGreenPrimary,
                    secondaryAccent = NeonLimeSecondary,
                    selected = settings.themePalette == NeonThemePalette.GREEN_NEON,
                    onClick = { onSelectPalette(NeonThemePalette.GREEN_NEON) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("theme_green_neon_card")
                )
            }
        }

        // 2. Automatic Dark Mode Selector
        SettingsSectionCard(
            title = "Modo Escuro Automático",
            icon = Icons.Filled.DarkMode
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeAppearanceMode.entries.forEach { mode ->
                    val selected = settings.appearanceMode == mode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) accents.glowPrimary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = if (selected) 1.2.dp else 0.8.dp,
                            color = if (selected) accents.glowPrimary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectAppearance(mode) }
                            .testTag("appearance_mode_${mode.name}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = mode.labelPt,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) accents.glowPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = mode.subtitlePt,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Selecionado",
                                    tint = accents.glowPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. Audiophile Quality & Metadata Settings
        SettingsSectionCard(
            title = "Qualidade Máxima & Metadados",
            icon = Icons.Filled.HighQuality
        ) {
            SettingsToggleRow(
                title = "Reprodução Contínua (Gapless)",
                subtitle = "Transições sem pausas entre faixas de álbuns ao vivo",
                checked = settings.gaplessPlayback,
                onCheckedChange = onToggleGapless
            )
            SettingsToggleRow(
                title = "Capas em Alta Resolução",
                subtitle = "Busca automática de capas 1000×1000px quando ausentes no arquivo",
                checked = settings.highResArtworkAutoFetch,
                onCheckedChange = onToggleHighResArtwork
            )
            SettingsToggleRow(
                title = "Letras Sincronizadas Automáticas",
                subtitle = "Carrega letras .LRC sincronizadas via LRCLIB ao trocar de faixa",
                checked = settings.autoFetchSyncedLyrics,
                onCheckedChange = onToggleAutoLyrics
            )
        }

        // 4. Home Screen Widget & Notification Controls Info Card
        SettingsSectionCard(
            title = "Widget & Notificação de Mídia",
            icon = Icons.Filled.Widgets
        ) {
            Text(
                text = "O NeonFalls Player inclui widget interativo para a tela inicial (que acompanha seu tema Roxo ou Verde Neon) e controles completos pela barra de notificações e tela de bloqueio.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Como adicionar o widget: mantenha pressionada a tela inicial do Android → Widgets → NeonFalls Player (4×1).",
                style = MaterialTheme.typography.labelMedium,
                color = accents.glowPrimary
            )
        }

        // 5. Privacy Policy (Google Play requirement)
        SettingsSectionCard(
            title = stringResource(R.string.privacy_policy_title),
            icon = Icons.Filled.PrivacyTip
        ) {
            Text(
                text = "O NeonFalls Player não coleta, não vende e não compartilha dados pessoais. Suas playlists, presets e preferências ficam salvos apenas no seu aparelho.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_read_privacy_button")
                ) {
                    Text("Ler no app")
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(privacyPolicyUrl))
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_open_privacy_link_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Abrir política de privacidade no navegador",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Abrir link")
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.privacy_policy_title)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1. Sem coleta de dados pessoais\nO NeonFalls Player não exige conta, não exibe anúncios, não utiliza rastreadores e não coleta dados pessoais.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "2. Dados locais no aparelho\nPlaylists, favoritos, lista de vídeos, temas e presets do equalizador ficam armazenados apenas no dispositivo e são apagados ao desinstalar o app.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "3. Permissões\nO acesso a áudio local é usado apenas para tocar suas músicas. Vídeos (MP4/MKV), playlists e legendas locais usam o seletor nativo do Android. Notificações servem exclusivamente para controles de mídia em segundo plano.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "4. Consultas opcionais online\nQuando ativado ou solicitado por você, o app consulta apenas títulos de músicas ou nomes de arquivos de vídeo em APIs públicas para letras (LRCLIB), capas (iTunes) e legendas (IMDb/TVMaze/OpenSubtitles), sem enviar dados pessoais.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPrivacyDialog = false },
                    modifier = Modifier.testTag("privacy_dialog_close")
                ) {
                    Text("Fechar")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    val accents = LocalNeonAccents.current
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accents.glowPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun ThemePreviewCard(
    title: String,
    bgColor: Color,
    primaryAccent: Color,
    secondaryAccent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (selected) 2.2.dp else 1.dp,
            color = if (selected) primaryAccent else Color.White.copy(alpha = 0.16f)
        ),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(primaryAccent, secondaryAccent)))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(primaryAccent.copy(alpha = 0.7f))
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 2
            )
            Text(
                text = if (selected) "Ativo" else "Aplicar",
                style = MaterialTheme.typography.labelSmall,
                color = primaryAccent
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val accents = LocalNeonAccents.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = accents.glowPrimary
            )
        )
    }
}
