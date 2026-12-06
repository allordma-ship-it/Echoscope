package com.sonopulse.echoguide.features.search

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Vaccines
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.LocalizedText
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoSurface
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.FullScreenDialog
import com.sonopulse.echoguide.features.calculators.EchoCalculator

/** Calculator names in all three languages (string resources), for matching in any language. */
@Composable
private fun rememberCalculatorLabels(): Map<EchoCalculator, LocalizedText> {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) {
        fun inLanguage(language: AppLanguage) = context.createConfigurationContext(
            Configuration(configuration).apply { setLocale(language.locale) }
        ).resources
        val en = inLanguage(AppLanguage.EN)
        val de = inLanguage(AppLanguage.DE)
        val ar = inLanguage(AppLanguage.AR)
        EchoCalculator.entries.associateWith { LocalizedText(en.getString(it.labelRes), de.getString(it.labelRes), ar.getString(it.labelRes)) }
    }
}

private val SearchCategory.icon: ImageVector
    get() = when (this) {
        SearchCategory.VIEW -> Icons.Filled.MonitorHeart
        SearchCategory.STEP -> Icons.AutoMirrored.Filled.FormatListBulleted
        SearchCategory.REFERENCE -> Icons.Filled.Straighten
        SearchCategory.VALVE -> Icons.AutoMirrored.Filled.FactCheck
        SearchCategory.PATHOLOGY -> Icons.Filled.Vaccines
        SearchCategory.CALCULATOR -> Icons.Filled.Calculate
    }

/**
 * Global offline search (top bar): views, guided steps, normal values, valves, pathology cases
 * and calculators, matched in Arabic, German and English at once; a result opens its screen.
 */
@Composable
fun GlobalSearchDialog(
    protocol: EchoProtocol,
    language: AppLanguage,
    onDismiss: () -> Unit,
    onOpen: (SearchTarget) -> Unit
) {
    val labels = rememberCalculatorLabels()
    val index = remember(protocol, labels) { buildSearchIndex(protocol, labels) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategoryName by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCategory = selectedCategoryName?.let { runCatching { SearchCategory.valueOf(it) }.getOrNull() }
    val results = remember(index, query, selectedCategory) { searchIndex(index, query, category = selectedCategory) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    FullScreenDialog(onDismiss = onDismiss) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(60) },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus)
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategoryName = null },
                label = { Text(stringResource(R.string.search_cat_all)) }
            )
            SearchCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategoryName = if (selectedCategory == cat) null else cat.name },
                    label = { Text(stringResource(cat.labelRes)) }
                )
            }
        }
        when {
            query.isBlank() -> Text(stringResource(R.string.search_intro), color = EchoMuted, style = MaterialTheme.typography.bodySmall)
            results.isEmpty() -> Text(stringResource(R.string.search_no_results), color = EchoMuted, style = MaterialTheme.typography.bodyMedium)
            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(results) { entry ->
                    SearchResultRow(entry, language) { onOpen(entry.target) }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(entry: SearchEntry, language: AppLanguage, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(EchoSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(entry.category.icon, contentDescription = null, tint = EchoPrimary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.title.get(language), color = EchoText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val context = entry.context?.get(language)
            Text(
                listOfNotNull(stringResource(entry.category.labelRes), context).joinToString(" · "),
                color = EchoMuted, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
    }
}
