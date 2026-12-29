package fr.ibdjournal.app.ui.settings

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.ibdjournal.app.R
import fr.ibdjournal.app.ui.SCREEN_MARGIN
import fr.ibdjournal.app.ui.ScreenHeader
import fr.ibdjournal.app.ui.Section
import fr.ibdjournal.app.ui.emergency.EmergencyViewModel
import androidx.compose.foundation.layout.Arrangement
import fr.ibdjournal.app.data.Appearance
import fr.ibdjournal.app.data.NotificationSettings
import fr.ibdjournal.app.data.PhotoSummary
import fr.ibdjournal.app.data.ThemeMode
import fr.ibdjournal.app.data.ThemePalette
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.security.AppAlertDialog
import fr.ibdjournal.app.ui.theme.IBDJournalTheme
import fr.ibdjournal.app.domain.localDateTimeAt
import fr.ibdjournal.app.domain.isBackupOverdue
import fr.ibdjournal.app.domain.today
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.toJavaDayOfWeek
import kotlinx.datetime.minus

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings = viewModel.settings.collectAsStateWithLifecycle().value
    val appearance = viewModel.appearance.collectAsStateWithLifecycle().value
    val backup = viewModel.backupSettings.collectAsStateWithLifecycle().value
    val weighIn = viewModel.weighIn.collectAsStateWithLifecycle().value
    // Read by the sections themselves; waited for here so that they all appear together.
    val profile = hiltViewModel<ProfileSettingsViewModel>().profile.collectAsStateWithLifecycle().value
    val emergency = hiltViewModel<EmergencyViewModel>().info.collectAsStateWithLifecycle().value
    val calendar = hiltViewModel<CalendarSettingsViewModel>().settings.collectAsStateWithLifecycle().value

    if (
        settings == null || appearance == null || backup == null || weighIn == null ||
        profile == null || emergency == null || calendar == null
    ) {
        ScreenHeader(title = stringResource(R.string.settings), onBack = onBack)
        return
    }

    SettingsContent(
        settings = settings,
        appearance = appearance,
        onBack = onBack,
        onThemeModeChange = viewModel::setThemeMode,
        onPaletteChange = viewModel::setThemePalette,
        onReminderEnabled = viewModel::setReminderEnabled,
        onReminderTimeChanged = viewModel::setReminderTime,
        onSendTestNotification = viewModel::sendTestNotification,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsContent(
    settings: NotificationSettings,
    appearance: Appearance,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (ThemePalette) -> Unit,
    onReminderEnabled: (Boolean) -> Unit,
    onReminderTimeChanged: (Int, Int) -> Unit,
    onSendTestNotification: () -> Unit,
) {
    val context = LocalContext.current
    var showTimePicker by remember { mutableStateOf(false) }

    // On Android 12+, without "alarms and exact reminders" the reminder may arrive late.
    var exactAlarmsAllowed by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    var batteryExempt by remember { mutableStateOf(isBatteryExempt(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                exactAlarmsAllowed = canScheduleExactAlarms(context)
                batteryExempt = isBatteryExempt(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var isPermissionGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        isPermissionGranted = isGranted
    }

    val requestNotificationPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(settings.enabled) {
        if (settings.enabled && !isPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.settings), onBack = onBack)
        Column(
            modifier = Modifier.padding(horizontal = SCREEN_MARGIN),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProfileSection()
            AppearanceSection(
                appearance = appearance,
                onModeChange = onThemeModeChange,
                onPaletteChange = onPaletteChange,
            )
            LanguageSection()
            SecuritySection()
            EmergencySection()

            Section(title = stringResource(R.string.notifications)) {
                if (settings.enabled && !isPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    WarningCard(
                        icon = Icons.Outlined.NotificationsActive,
                        messageRes = R.string.notification_permission_warning,
                        actionRes = R.string.notification_permission_grant,
                        onAction = { requestNotificationPermission() },
                    )
                }

                if (settings.enabled && !exactAlarmsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    WarningCard(
                        icon = Icons.Outlined.Alarm,
                        messageRes = R.string.exact_alarm_warning,
                        actionRes = R.string.exact_alarm_grant,
                        onAction = { openExactAlarmSettings(context) },
                    )
                }

                if (settings.enabled && !batteryExempt) {
                    WarningCard(
                        icon = Icons.Outlined.NotificationsActive,
                        messageRes = R.string.battery_warning,
                        actionRes = R.string.battery_grant,
                        onAction = { requestBatteryExemption(context) },
                    )
                }

                ListItem(
                    headlineContent = { Text(stringResource(R.string.daily_reminder)) },
                    supportingContent = { Text(stringResource(R.string.daily_reminder_desc)) },
                    trailingContent = {
                        Switch(
                            checked = settings.enabled,
                            onCheckedChange = { enabled ->
                                if (enabled && !isPermissionGranted) {
                                    requestNotificationPermission()
                                }
                                onReminderEnabled(enabled)
                            },
                        )
                    },
                    colors = settingsRowColors(),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.reminder_time)) },
                    supportingContent = { Text(DateFormats.time(settings.hour, settings.minute)) },
                    trailingContent = {
                        TextButton(onClick = { showTimePicker = true }) {
                            Text(stringResource(R.string.modify))
                        }
                    },
                    colors = settingsRowColors(),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.last_reminder)) },
                    supportingContent = {
                        Text(
                            text = settings.lastReminderAt?.let { formatReminderMoment(it) }
                                ?: stringResource(R.string.last_reminder_never)
                        )
                    },
                    colors = settingsRowColors(),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.test_notification)) },
                    supportingContent = { Text(stringResource(R.string.test_notification_desc)) },
                    leadingContent = { Icon(Icons.Outlined.Notifications, contentDescription = null) },
                    modifier = Modifier.clickable {
                        if (!isPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            requestNotificationPermission()
                        } else {
                            onSendTestNotification()
                        }
                    },
                    colors = settingsRowColors(),
                )

                WeighInRows()
            }

            CalendarSection()

            BackupSection()
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = settings.hour,
            initialMinute = settings.minute,
            is24Hour = DateFormat.is24HourFormat(context),
        )
        AppAlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReminderTimeChanged(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    }
                ) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.reminder_time),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    TimePicker(state = timePickerState)
                }
            },
        )
    }
}

private fun isBatteryExempt(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}

private fun requestBatteryExemption(context: Context) {
    val packageUri = Uri.parse("package:${context.packageName}")
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri)
        )
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }
}

@Composable
private fun formatReminderMoment(epochMillis: Long): String {
    val date = localDateTimeAt(epochMillis).date
    val time = DateFormats.time(epochMillis)
    return when (date) {
        today() -> stringResource(R.string.today_at, time)
        today().minus(1, DateTimeUnit.DAY) -> stringResource(R.string.yesterday_at, time)
        else -> stringResource(R.string.date_at, DateFormats.dayMonth(date), time)
    }
}

private fun canScheduleExactAlarms(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
}

/** Opens the system "Alarms and reminders" screen; some manufacturers don't expose the dedicated screen. */
private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val packageUri = Uri.parse("package:${context.packageName}")
    runCatching {
        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri))
        }
    }
}

private const val MIN_PASSWORD_LENGTH = 8

/** Export is always password-encrypted; import handles encrypted backups and old plain JSON. */
@Composable
private fun BackupSection(viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.backupState.collectAsStateWithLifecycle()
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
        viewModel::exportTo,
    )
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
        viewModel::importFrom,
    )
    val csvExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
        viewModel::exportCsvTo,
    )

    val backup = viewModel.backupSettings.collectAsStateWithLifecycle().value ?: return
    val lastBackup = backup.lastBackup
    val overdue = isBackupOverdue(lastBackup, today())
    Section(title = stringResource(R.string.data_management)) {
        ListItem(
            headlineContent = { Text(stringResource(R.string.backup_status_title)) },
            supportingContent = {
                Text(
                    text = if (lastBackup == null) {
                        stringResource(R.string.backup_status_never)
                    } else {
                        stringResource(R.string.backup_status_last, DateFormats.dayMonthYear(lastBackup))
                    },
                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            leadingContent = {
                Icon(
                    Icons.Outlined.Backup,
                    contentDescription = null,
                    tint = if (overdue) MaterialTheme.colorScheme.error else LocalContentColor.current,
                )
            },
            colors = settingsRowColors(),
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.backup_reminder_switch)) },
            supportingContent = { Text(stringResource(R.string.backup_reminder_desc)) },
            trailingContent = {
                Switch(checked = backup.reminderEnabled, onCheckedChange = viewModel::setBackupReminderEnabled)
            },
            colors = settingsRowColors(),
        )
        SettingsActionRow(R.string.export_data, R.string.backup_export_desc, Icons.Outlined.Download) {
            viewModel.startExport()
        }
        // Any file type: .ibdj files have no recognized MIME type.
        SettingsActionRow(R.string.import_data, R.string.backup_import_desc, Icons.Outlined.Upload) {
            importLauncher.launch(arrayOf("*/*"))
        }
        SettingsActionRow(R.string.csv_export_title, R.string.csv_export_desc, Icons.Outlined.TableChart) {
            viewModel.startCsvExport()
        }
    }

    when (val current = state) {
        BackupState.Idle -> Unit
        BackupState.CsvWarning -> AppAlertDialog(
            onDismissRequest = viewModel::dismissBackup,
            title = { Text(stringResource(R.string.csv_warning_title)) },
            text = { Text(stringResource(R.string.csv_warning_text)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmCsvWarning) { Text(stringResource(R.string.csv_warning_continue)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissBackup) { Text(stringResource(R.string.cancel)) }
            },
        )
        is BackupState.ExportPassword -> PasswordDialog(
            titleRes = if (current.csv) R.string.csv_password_title else R.string.backup_export_title,
            messageRes = if (current.csv) R.string.csv_password_message else R.string.backup_export_message,
            warningRes = if (current.csv) R.string.csv_password_warning else R.string.backup_password_warning,
            confirmRes = R.string.backup_export_choose_file,
            photos = current.photos,
            onConfirm = { password, withPhotos ->
                viewModel.setExportPassword(password, withPhotos)
                if (current.csv) {
                    csvExportLauncher.launch("ibd-journal-data-${today()}.zip")
                } else {
                    exportLauncher.launch("ibd-journal-backup-${today()}.ibdj")
                }
            },
            onDismiss = viewModel::dismissBackup,
        )
        is BackupState.Working -> {
            // Photos can take minutes: a screen that turns off would lock the journal meanwhile.
            val view = LocalView.current
            DisposableEffect(view) {
                view.keepScreenOn = true
                onDispose { view.keepScreenOn = false }
            }
            AppAlertDialog(
                onDismissRequest = {},
                confirmButton = {},
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(24.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(
                            stringResource(
                                if (current.exporting) R.string.backup_exporting else R.string.backup_importing
                            )
                        )
                    }
                },
            )
        }
        is BackupState.ImportPassword -> PasswordDialog(
            titleRes = R.string.backup_import_title,
            messageRes = R.string.backup_import_message,
            warningRes = null,
            confirmRes = R.string.backup_import_button,
            wrongPassword = current.wrongPassword,
            onConfirm = { password, _ -> viewModel.importWithPassword(password) },
            onDismiss = viewModel::dismissBackup,
        )
        is BackupState.Finished -> AppAlertDialog(
            onDismissRequest = viewModel::dismissBackup,
            text = { Text(stringResource(current.message)) },
            confirmButton = {
                TextButton(onClick = viewModel::dismissBackup) { Text(stringResource(R.string.ok)) }
            },
        )
    }
}

/**
 * Password dialog: two fields with confirmation and a warning for exports, a single field
 * for imports ([warningRes] null). With [photos], a box to check to include them.
 */
@Composable
private fun PasswordDialog(
    titleRes: Int,
    messageRes: Int,
    warningRes: Int?,
    confirmRes: Int,
    wrongPassword: Boolean = false,
    photos: PhotoSummary? = null,
    onConfirm: (password: String, withPhotos: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var withPhotos by remember { mutableStateOf(false) }
    val twoFields = warningRes != null
    val tooShort = password.length < MIN_PASSWORD_LENGTH
    val mismatch = confirmation.isNotEmpty() && confirmation != password
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(messageRes))
                Spacer(Modifier.height(12.dp))
                if (photos != null) {
                    PhotosOption(photos, checked = withPhotos, onCheckedChange = { withPhotos = it })
                    Spacer(Modifier.height(12.dp))
                }
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.backup_password),
                    isError = if (twoFields) password.isNotEmpty() && tooShort else wrongPassword,
                    supportingText = when {
                        wrongPassword -> stringResource(R.string.backup_import_wrong_password)
                        twoFields -> stringResource(R.string.backup_password_min_length, MIN_PASSWORD_LENGTH)
                        else -> null
                    },
                )
                if (twoFields) {
                    PasswordField(
                        value = confirmation,
                        onValueChange = { confirmation = it },
                        label = stringResource(R.string.backup_password_confirm),
                        isError = mismatch,
                        supportingText = if (mismatch) stringResource(R.string.backup_password_mismatch) else null,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(warningRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(password, withPhotos) },
                enabled = if (twoFields) !tooShort && confirmation == password else password.isNotEmpty(),
            ) {
                Text(stringResource(confirmRes))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun PhotosOption(photos: PhotoSummary, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The whole row reacts to the tap.
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
        Column {
            Text(stringResource(R.string.backup_photos_include), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = pluralStringResource(
                    R.plurals.backup_photos_detail,
                    photos.count,
                    photos.count,
                    Formatter.formatShortFileSize(LocalContext.current, photos.bytes),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Tappable row with an icon, for the export, import and CSV actions. */
@Composable
private fun SettingsActionRow(titleRes: Int, descRes: Int, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(stringResource(titleRes)) },
        supportingContent = { Text(stringResource(descRes)) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = settingsRowColors(),
    )
}

/** Error card with an icon, a message and a grant button. */
@Composable
private fun WarningCard(icon: ImageVector, messageRes: Int, actionRes: Int, onAction: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            TextButton(onClick = onAction) { Text(stringResource(actionRes)) }
        }
    }
}

/** Masked password field, with a show/hide button. */
@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    supportingText: String?,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        supportingText = if (supportingText != null) {
            { Text(supportingText) }
        } else {
            null
        },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = stringResource(
                        if (visible) R.string.backup_password_hide else R.string.backup_password_show
                    ),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    IBDJournalTheme {
        SettingsContent(
            settings = NotificationSettings(),
            appearance = Appearance(),
            onBack = {},
            onThemeModeChange = {},
            onPaletteChange = {},
            onReminderEnabled = {},
            onReminderTimeChanged = { _, _ -> },
            onSendTestNotification = {},
        )
    }
}

/** Weekly weigh-in reminder: a switch, and the weekday once on. */
@Composable
private fun WeighInRows(viewModel: SettingsViewModel = hiltViewModel()) {
    val weighIn = viewModel.weighIn.collectAsStateWithLifecycle().value ?: return
    var menuOpen by remember { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(R.string.weigh_in_switch)) },
        supportingContent = { Text(stringResource(R.string.weigh_in_switch_desc)) },
        leadingContent = { Icon(Icons.Outlined.MonitorWeight, contentDescription = null) },
        trailingContent = {
            Switch(checked = weighIn.enabled, onCheckedChange = { viewModel.setWeighIn(it, weighIn.day) })
        },
        colors = settingsRowColors(),
    )
    if (weighIn.enabled) {
        Box {
            ListItem(
                headlineContent = { Text(stringResource(R.string.weigh_in_day)) },
                supportingContent = { Text(weighIn.day.localName()) },
                modifier = Modifier.clickable { menuOpen = true },
                colors = settingsRowColors(),
            )
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DayOfWeek.entries.forEach { day ->
                    DropdownMenuItem(
                        text = { Text(day.localName()) },
                        onClick = {
                            menuOpen = false
                            viewModel.setWeighIn(true, day)
                        },
                    )
                }
            }
        }
    }
}

private fun DayOfWeek.localName(): String =
    toJavaDayOfWeek().getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
