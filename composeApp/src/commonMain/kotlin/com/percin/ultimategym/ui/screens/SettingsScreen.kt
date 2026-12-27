package com.percin.ultimategym.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.percin.ultimategym.data.ObservableAppSettings
import com.percin.ultimategym.i18n.AppStrings
import com.percin.ultimategym.i18n.LocalStrings
import com.percin.ultimategym.ui.theme.appColors
import com.percin.ultimategym.util.DeviceInfo
import com.percin.ultimategym.util.sendFeedbackMail
import com.percin.ultimategym.ui.components.RestDurationWheels

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(settings: ObservableAppSettings) {
    val colors = appColors()
    val s = LocalStrings.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.settingsTitle, fontWeight = FontWeight.Bold, fontSize = 22.sp) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier        = Modifier.fillMaxSize().padding(padding),
            contentPadding  = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SettingsSectionHeader(s.sectionWorkout)
            }

            item {
                SettingsCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            s.defaultRestDuration,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier              = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment     = Alignment.CenterVertically
                        ) {
                            key(Unit) {
                                RestDurationWheels(
                                    minutes         = settings.restMinutes,
                                    seconds         = settings.restSeconds,
                                    onMinutesChange = { settings.updateRestMinutes(it) },
                                    onSecondsChange = { settings.updateRestSeconds(it) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsCard {
                    SettingsToggleRow(
                        title    = s.autoStartRest,
                        checked  = settings.autoStartRest,
                        onToggle = { settings.updateAutoStartRest(it) },
                        accentColor = colors.emerald
                    )
                }
            }

            item {
                SettingsSectionHeader(s.sectionNotifications)
            }

            item {
                SettingsCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsToggleRow(
                            title    = s.restTimerNotif,
                            checked  = settings.restNotif,
                            onToggle = { settings.updateRestNotif(it) },
                            accentColor = colors.emerald
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                        SettingsToggleRow(
                            title    = s.restDoneSound,
                            checked  = settings.restSound,
                            onToggle = { settings.updateRestSound(it) },
                            accentColor = colors.emerald
                        )
                    }
                }
            }

            item {
                SettingsSectionHeader(s.sectionGeneral)
            }

            item {
                SettingsCard {
                    SettingsChoiceRow(
                        title    = s.language,
                        options  = listOf("tr" to "Türkçe", "en" to "English"),
                        selected = settings.language,
                        onSelect = { settings.updateLanguage(it) }
                    )
                }
            }

            item {
                SettingsCard {
                    SettingsChoiceRow(
                        title    = s.theme,
                        options  = listOf(
                            "system" to s.themeSystem,
                            "dark"   to s.themeDark,
                            "light"  to s.themeLight
                        ),
                        selected = settings.theme,
                        onSelect = { settings.updateTheme(it) }
                    )
                }
            }

            item { Spacer(Modifier.height(80.dp)) }

            item {
                SettingsSectionHeader(s.sectionFeedback)
            }

            item {
                FeedbackCard(s)
            }

            item { Spacer(Modifier.height(80.dp)) }
        }
    }
}

@Composable
fun SettingsSectionHeader(title: String) {
    Text(
        title,
        style    = MaterialTheme.typography.labelMedium.copy(
            fontWeight    = FontWeight.SemiBold,
            letterSpacing = 0.5.sp
        ),
        color    = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp)
    )
}

@Composable
fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier  = Modifier.fillMaxWidth(),
        shape     = RoundedCornerShape(16.dp),
        colors    = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

/** Baslik ve altinda tek secimlik chip satiri. options: kod to etiket. */
@Composable
private fun SettingsChoiceRow(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (code, label) ->
                FilterChip(
                    selected = selected == code,
                    onClick  = { onSelect(code) },
                    label    = { Text(label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                    modifier = Modifier.weight(1f),
                    colors   = FilterChipDefaults.filterChipColors(
                        selectedContainerColor   = primary.copy(alpha = 0.15f),
                        selectedLabelColor       = primary,
                        selectedLeadingIconColor = primary
                    ),
                    border   = FilterChipDefaults.filterChipBorder(
                        enabled             = true,
                        selected            = selected == code,
                        selectedBorderColor = primary.copy(alpha = 0.5f),
                        selectedBorderWidth = 1.dp
                    )
                )
            }
        }
    }
}

@Composable
fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier              = Modifier.fillMaxWidth(),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            title,
            style    = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked         = checked,
            onCheckedChange = onToggle,
            colors          = SwitchDefaults.colors(
                checkedThumbColor  = Color.White,
                checkedTrackColor  = accentColor
            )
        )
    }
}

@Composable
fun FeedbackCard(s: AppStrings) {
    var message      by remember { mutableStateOf("") }
    var showSent     by remember { mutableStateOf(false) }
    var showEmpty    by remember { mutableStateOf(false) }

    SettingsCard {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                s.feedbackTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value         = message,
                onValueChange = { message = it; showEmpty = false },
                placeholder   = { Text(s.feedbackPlaceholder, fontSize = 13.sp) },
                modifier      = Modifier.fillMaxWidth().height(120.dp),
                shape         = RoundedCornerShape(12.dp),
                isError       = showEmpty
            )
            if (showEmpty) {
                Text(
                    s.feedbackEmpty,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (showSent) {
                Text(
                    s.feedbackSent,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Button(
                onClick = {
                    if (message.isBlank()) {
                        showEmpty = true
                        return@Button
                    }
                    val body = buildString {
                        appendLine(message)
                        appendLine()
                        appendLine("---")
                        appendLine("Platform: ${DeviceInfo.platform()}")
                        appendLine("OS: ${DeviceInfo.osVersion()}")
                        appendLine("Model: ${DeviceInfo.deviceModel()}")
                        appendLine("Version: ${DeviceInfo.appVersion()}")
                    }
                    val success = sendFeedbackMail(body)
                    if (success) {
                        message  = ""
                        showSent = true
                        showEmpty = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape    = RoundedCornerShape(12.dp)
            ) {
                Text(s.feedbackSend, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}