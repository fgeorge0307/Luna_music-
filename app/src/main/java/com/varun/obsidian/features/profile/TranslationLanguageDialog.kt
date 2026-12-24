package com.varun.obsidian.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.varun.obsidian.core.components.ObsidianDialog
import com.varun.obsidian.core.data.local.UserPreferencesManager
import com.varun.obsidian.core.music.lyrics.TRANSLATION_LANGUAGES
import com.varun.obsidian.core.music.lyrics.translationLanguageName
import com.varun.obsidian.theme.ObsidianPalette
import java.util.Locale

@Composable
fun TranslationLanguageDialog(
    userPreferencesManager: UserPreferencesManager,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val selectedCode = userPreferencesManager.translationLanguage
    val appLocale = Locale.getDefault()

    val namedLanguages = remember(appLocale) {
        TRANSLATION_LANGUAGES.map { it to translationLanguageName(it.code, appLocale) }
    }

    val filtered = remember(namedLanguages, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            namedLanguages
        } else {
            namedLanguages.filter { (lang, name) ->
                name.contains(needle, ignoreCase = true) || lang.fallbackName.contains(needle, ignoreCase = true)
            }
        }
    }

    ObsidianDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianPalette.ground,
        borderColor = ObsidianPalette.ink.copy(alpha = 0.10f),
        title = "Translation language",
        showButtons = false,
        modifier = Modifier.fillMaxWidth(0.92f),
        content = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {

                // Search field
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search languages", color = ObsidianPalette.inkMuted) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = ObsidianPalette.inkSecondary)
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = ObsidianPalette.ink,
                        unfocusedTextColor = ObsidianPalette.ink,
                        focusedBorderColor = ObsidianPalette.ink.copy(alpha = 0.5f),
                        unfocusedBorderColor = ObsidianPalette.ink.copy(alpha = 0.15f),
                        cursorColor = ObsidianPalette.ink
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(max = 350.dp)
                ) {
                    // Default Option: Follows app language
                    if (query.isBlank() || "app language".contains(query.trim(), ignoreCase = true)) {
                        item(key = "default_app_language") {
                            val isSelected = selectedCode.isBlank()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) ObsidianPalette.surfaceHigh else Color.Transparent)
                                    .clickable {
                                        userPreferencesManager.translationLanguage = ""
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "App language",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ObsidianPalette.ink,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = ObsidianPalette.ink, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }

                    items(filtered, key = { it.first.code }) { (lang, localizedName) ->
                        val isSelected = selectedCode.equals(lang.code, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) ObsidianPalette.surfaceHigh else Color.Transparent)
                                .clickable {
                                    userPreferencesManager.translationLanguage = lang.code
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = localizedName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = ObsidianPalette.ink,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSelected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = ObsidianPalette.ink, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    )
}
