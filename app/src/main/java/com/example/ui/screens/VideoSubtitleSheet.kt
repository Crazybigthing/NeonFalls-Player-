package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionDisabled
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.DownloadedSubtitle
import com.example.data.OnlineSubtitleOption
import com.example.data.SubtitleSearchResult
import com.example.ui.theme.LocalNeonAccents
import kotlinx.coroutines.launch

private data class SubtitleLangFilter(
    val code: String,
    val label: String
)

private val SUBTITLE_LANG_FILTERS = listOf(
    SubtitleLangFilter("pt", "Português"),
    SubtitleLangFilter("en", "Inglês"),
    SubtitleLangFilter("es", "Espanhol"),
    SubtitleLangFilter("all", "Todos")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoSubtitleSheet(
    videoFileName: String,
    activeSubtitle: DownloadedSubtitle?,
    onDismiss: () -> Unit,
    onSearchSubtitles: suspend (query: String, langFilter: String) -> SubtitleSearchResult,
    onDownloadSubtitle: suspend (OnlineSubtitleOption) -> Result<DownloadedSubtitle>,
    onSubtitleApplied: (DownloadedSubtitle) -> Unit,
    onDisableSubtitle: () -> Unit,
    onPickLocalSubtitle: () -> Unit
) {
    val accents = LocalNeonAccents.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember(videoFileName) { mutableStateOf(videoFileName) }
    var selectedLang by remember { mutableStateOf("pt") }
    var isSearching by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var searchResult by remember { mutableStateOf<SubtitleSearchResult?>(null) }
    var downloadError by remember { mutableStateOf<String?>(null) }

    fun triggerSearch(query: String, lang: String) {
        scope.launch {
            isSearching = true
            downloadError = null
            searchResult = onSearchSubtitles(query, lang)
            isSearching = false
        }
    }

    LaunchedEffect(videoFileName) {
        triggerSearch(videoFileName, selectedLang)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Filled.ClosedCaption,
                    contentDescription = null,
                    tint = accents.glowPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Legendas Online",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                if (activeSubtitle != null) {
                    OutlinedButton(
                        onClick = {
                            onDisableSubtitle()
                            onDismiss()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("subtitle_disable_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ClosedCaptionDisabled,
                            contentDescription = "Desativar legenda",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Desativar", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (activeSubtitle != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accents.glowPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accents.glowPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ativa: ${activeSubtitle.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = accents.glowPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Search input based on video filename
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                label = { Text("Nome do vídeo / filme / série") },
                trailingIcon = {
                    IconButton(
                        onClick = { triggerSearch(searchQuery, selectedLang) },
                        modifier = Modifier.testTag("subtitle_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Buscar legendas online",
                            tint = accents.glowPrimary
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { triggerSearch(searchQuery, selectedLang) }
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_search_input")
            )

            // Language filter chips + local file button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(SUBTITLE_LANG_FILTERS, key = { it.code }) { filter ->
                        val selected = selectedLang == filter.code
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedLang = filter.code
                                triggerSearch(searchQuery, filter.code)
                            },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accents.glowPrimary.copy(alpha = 0.2f),
                                selectedLabelColor = accents.glowPrimary
                            ),
                            modifier = Modifier.testTag("subtitle_lang_${filter.code}")
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = {
                        onPickLocalSubtitle()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("subtitle_pick_local_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.FolderOpen,
                        contentDescription = "Carregar arquivo de legenda .SRT ou .VTT local",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Detected title / episode feedback
            searchResult?.let { result ->
                val detected = buildString {
                    result.matchedMediaTitle?.let { append(it) }
                    result.parsedQuery.formattedEpisodeTag?.let { tag ->
                        if (isNotEmpty()) append(" • ")
                        append(tag)
                    }
                }
                if (detected.isNotBlank()) {
                    Text(
                        text = "Identificado: $detected",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (downloadError != null) {
                Text(
                    text = downloadError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            when {
                isSearching -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp)
                    ) {
                        CircularProgressIndicator(
                            color = accents.glowPrimary,
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Buscando legendas online...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                searchResult?.options.isNullOrEmpty() -> {
                    Text(
                        text = searchResult?.errorMessage
                            ?: "Nenhuma legenda encontrada. Edite o nome acima ou carregue um arquivo .SRT/.VTT do aparelho.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 18.dp)
                    )
                }

                else -> {
                    val options = searchResult?.options.orEmpty()
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                    ) {
                        items(options, key = { "${it.id}_${it.downloadUrl.hashCode()}" }) { option ->
                            val isLoadingItem = downloadingId == option.id
                            Surface(
                                onClick = {
                                    if (downloadingId == null) {
                                        scope.launch {
                                            downloadingId = option.id
                                            downloadError = null
                                            val downloaded = onDownloadSubtitle(option)
                                            downloadingId = null
                                            downloaded.onSuccess { sub ->
                                                onSubtitleApplied(sub)
                                                onDismiss()
                                            }.onFailure { err ->
                                                downloadError = err.message
                                                    ?: "Não foi possível baixar esta legenda."
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("subtitle_option_${option.id}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${option.languageLabel} • ${option.sourceLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accents.glowPrimary
                                        )
                                    }
                                    if (isLoadingItem) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        CircularProgressIndicator(
                                            color = accents.glowPrimary,
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
