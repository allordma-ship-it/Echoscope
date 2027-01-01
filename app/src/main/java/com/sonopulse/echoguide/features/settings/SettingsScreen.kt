package com.sonopulse.echoguide.features.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sonopulse.echoguide.R
import com.sonopulse.echoguide.core.data.AppLanguage
import com.sonopulse.echoguide.core.data.EchoProtocol
import com.sonopulse.echoguide.core.data.ProtocolState
import com.sonopulse.echoguide.core.data.ThemeMode
import com.sonopulse.echoguide.core.media.MediaRegistry
import com.sonopulse.echoguide.core.ui.EchoBackground
import com.sonopulse.echoguide.core.ui.EchoCaution
import com.sonopulse.echoguide.core.ui.EchoCritical
import com.sonopulse.echoguide.core.ui.EchoMuted
import com.sonopulse.echoguide.core.ui.EchoNormal
import com.sonopulse.echoguide.core.ui.EchoOutline
import com.sonopulse.echoguide.core.ui.EchoPalette
import com.sonopulse.echoguide.core.ui.EchoPrimary
import com.sonopulse.echoguide.core.ui.EchoPrimaryFill
import com.sonopulse.echoguide.core.ui.EchoScopeLogo
import com.sonopulse.echoguide.core.ui.EchoSurface
import com.sonopulse.echoguide.core.ui.EchoSurfaceHigh
import com.sonopulse.echoguide.core.ui.EchoText
import com.sonopulse.echoguide.core.ui.ltr
import com.sonopulse.echoguide.core.ui.tabularNumbers
import com.sonopulse.echoguide.rememberProtocolState
import java.text.DateFormat
import java.util.Date

/**
 * Full-screen settings route opened from the gear in the Top App Bar (Back closes it).
 */
@Composable
fun SettingsRoute(
    state: SettingsUiState,
    language: AppLanguage,
    onThemeMode: (ThemeMode) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onVerifyDatabase: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    Column(modifier = Modifier.fillMaxSize().background(EchoBackground).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cockpit_back), tint = EchoText)
            }
            Text(stringResource(R.string.settings_settings), style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = EchoText, modifier = Modifier.weight(1f))
            EchoScopeLogo(size = 30.dp)
        }
        SettingsScreen(state, language, onThemeMode, onLanguage, onVerifyDatabase, Modifier.weight(1f))
    }
}

/**
 * Settings: quick controls (language, appearance) always visible at the top; about & credits,
 * medical disclaimer, clinical references and contact in collapsible cards (all closed at start).
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    language: AppLanguage,
    onThemeMode: (ThemeMode) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onVerifyDatabase: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var systemInfoOpen by rememberSaveable { mutableStateOf(false) }
    val version = remember(context) { appVersion(context) }
    val protocol = (rememberProtocolState() as? ProtocolState.Ready)?.protocol
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(EchoBackground)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---- A: quick controls -------------------------------------------------------------
        QuickControl(Icons.Filled.Translate, stringResource(R.string.settings_language)) {
            val options = listOf(AppLanguage.DE, AppLanguage.EN, AppLanguage.AR)
            Segmented(options.map { it.nativeName }, options.indexOf(language)) { onLanguage(options[it]) }
        }
        QuickControl(Icons.Filled.BrightnessAuto, stringResource(R.string.settings_theme)) {
            val modes = listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM)
            val icons = listOf(Icons.Filled.DarkMode, Icons.Filled.LightMode, Icons.Filled.BrightnessAuto)
            val labels = listOf(stringResource(R.string.settings_dark), stringResource(R.string.settings_light), stringResource(R.string.settings_system))
            Segmented(labels, modes.indexOf(state.settings.themeMode), icons) { onThemeMode(modes[it]) }
        }

        // ---- B: collapsible cards ---------------------------------------------------------
        val db = state.database
        val dbLabel = when (db) {
            is DatabaseStatus.Active -> stringResource(R.string.settings_offline_database_active)
            is DatabaseStatus.Error -> stringResource(R.string.settings_offline_database_error)
            DatabaseStatus.Checking -> stringResource(R.string.settings_checking_database)
        }
        ExpandableSettingsCard(
            icon = Icons.Filled.Info,
            iconTint = EchoPrimary,
            title = stringResource(R.string.settings_about_echoscope_image_credits),
            subtitle = "${stringResource(R.string.settings_version)} ${ltr(version.first)} • $dbLabel"
        ) {
            DatabaseBlock(db, language, onVerifyDatabase)
            Divider()
            InfoRow(stringResource(R.string.settings_version), ltr("${version.first} (Build ${version.second})"))
            InfoRow(stringResource(R.string.settings_package), ltr(context.packageName))
            Divider()
            Credit(stringResource(R.string.about_illustrations_title), stringResource(R.string.about_illustrations_credit),
                stringResource(R.string.about_illustrations_detail))
            Credit(stringResource(R.string.about_clips_title), clipCredits(protocol, language), null)
            Credit(stringResource(R.string.about_echoorg_title), stringResource(R.string.about_echoorg_credit),
                stringResource(R.string.about_echoorg_detail))
            Credit(stringResource(R.string.about_commons_title), stringResource(R.string.about_commons_credit),
                stringResource(R.string.about_commons_detail))
            Credit(stringResource(R.string.about_reference_title), stringResource(R.string.about_reference_credit), null)
            Credit(stringResource(R.string.settings_app_icon),
                stringResource(R.string.settings_echoscope_brand_artwork_heart_transducer), null)
        }

        ExpandableSettingsCard(
            icon = Icons.Filled.WarningAmber,
            iconTint = EchoPalette.Crimson,
            title = stringResource(R.string.settings_medical_disclaimer)
        ) {
            Text(
                stringResource(R.string.settings_echoscope_is_a_reference_and),
                color = EchoText,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(EchoPalette.Crimson.copy(alpha = 0.08f))
                    .border(1.dp, EchoCritical.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            )
        }

        val references = (protocol?.references.orEmpty() + GUIDELINE_REFERENCES).distinct()
        ExpandableSettingsCard(
            icon = Icons.AutoMirrored.Filled.MenuBook,
            iconTint = EchoPrimary,
            title = stringResource(R.string.settings_clinical_references),
            badge = "${ltr(references.size.toString())} ${stringResource(R.string.settings_guidelines)}"
        ) {
            references.forEachIndexed { i, ref ->
                Row(modifier = Modifier.padding(vertical = 3.dp)) {
                    Text(ltr("${i + 1}."), color = EchoPrimary, style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 26.dp))
                    Text(ref, color = EchoText, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        ExpandableSettingsCard(
            icon = Icons.Filled.Email,
            iconTint = EchoPrimary,
            title = stringResource(R.string.settings_contact_feedback_system_information)
        ) {
            val support = stringResource(R.string.support_email)
            NavRow(Icons.Filled.SupportAgent, stringResource(R.string.settings_support),
                subtitle = support.ifBlank { stringResource(R.string.settings_choose_the_recipient_in_your) }) {
                sendMail(context, support, "EchoScope ${version.first} – Support", "")
            }
            NavRow(Icons.Filled.RateReview, stringResource(R.string.settings_send_feedback)) {
                sendMail(context, support, "EchoScope ${version.first} – Feedback", "")
            }
            val reviewTemplate = stringResource(R.string.settings_view_step_what_is_wrong)
            NavRow(Icons.Filled.MedicalServices, stringResource(R.string.settings_clinical_peer_review),
                subtitle = stringResource(R.string.settings_report_a_content_error_with)) {
                sendMail(context, support, "EchoScope ${version.first} – Clinical review",
                    reviewTemplate)
            }
            // Device details stay hidden until explicitly requested.
            NavRow(Icons.Filled.PhoneAndroid, stringResource(R.string.settings_show_system_information)) {
                systemInfoOpen = true
            }
        }
    }

    if (systemInfoOpen) {
        val info = systemInfo(context, language, state)
        // Resolved here, in the app language (the dialog window has the device configuration).
        val infoTitle = stringResource(R.string.settings_system_information)
        val copy = stringResource(R.string.settings_copy)
        val close = stringResource(R.string.about_close)
        AlertDialog(
            onDismissRequest = { systemInfoOpen = false },
            title = { Text(infoTitle) },
            text = { Text(ltr(info), fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = EchoText) },
            confirmButton = {
                TextButton(onClick = {
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("EchoScope", info))
                    systemInfoOpen = false
                }) { Text(copy) }
            },
            dismissButton = { TextButton(onClick = { systemInfoOpen = false }) { Text(close) } },
            containerColor = EchoSurface
        )
    }
}

/**
 * Collapsible settings card: header (icon, title, optional subtitle / badge, rotating chevron);
 * the body opens with [AnimatedVisibility]. Collapsed by default.
 */
@Composable
fun ExpandableSettingsCard(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    iconTint: Color = EchoPrimary,
    subtitle: String? = null,
    badge: String? = null,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EchoSurface)
            .border(1.dp, EchoOutline.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = EchoText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                subtitle?.let { Text(it, color = EchoMuted, style = MaterialTheme.typography.bodySmall) }
            }
            badge?.let {
                Text(it, color = EchoPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(EchoPrimary.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 3.dp))
            }
            Icon(Icons.Filled.ExpandMore, contentDescription = null, tint = EchoMuted, modifier = Modifier.rotate(chevron))
        }
        AnimatedVisibility(visible = expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}

@Composable
private fun QuickControl(icon: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(EchoSurface)
            .border(1.dp, EchoOutline.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = EchoPrimary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, color = EchoText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable
private fun Segmented(labels: List<String>, selected: Int, icons: List<ImageVector>? = null, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        labels.forEachIndexed { i, label ->
            SegmentedButton(
                selected = i == selected,
                onClick = { onSelect(i) },
                shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                icon = { icons?.getOrNull(i)?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = EchoPrimaryFill,
                    activeContentColor = Color.White,
                    activeBorderColor = EchoPrimaryFill,
                    inactiveContainerColor = Color.Transparent,
                    inactiveContentColor = EchoText,
                    inactiveBorderColor = EchoOutline
                )
            ) { Text(label, maxLines = 1) }
        }
    }
}

@Composable
private fun DatabaseBlock(db: DatabaseStatus, language: AppLanguage, onVerify: () -> Unit) {
    val (color, title) = when (db) {
        is DatabaseStatus.Active -> EchoNormal to stringResource(R.string.settings_offline_database_synced_active)
        is DatabaseStatus.Error -> EchoCritical to stringResource(R.string.settings_error_reinstall_the_app)
        DatabaseStatus.Checking -> EchoCaution to stringResource(R.string.settings_checking)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(title, color = color, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f))
        TextButton(onClick = onVerify) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.settings_check))
        }
    }
    when (db) {
        is DatabaseStatus.Active -> {
            InfoRow(stringResource(R.string.settings_views_guided_steps), ltr("${db.views} / ${db.steps}"))
            InfoRow(stringResource(R.string.settings_real_cine_loops), ltr("${db.loops}"))
            InfoRow(stringResource(R.string.settings_valves_pathology_cases), ltr("${db.valves} / ${db.pathologyCases}"))
            InfoRow(stringResource(R.string.settings_last_check),
                ltr(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, language.locale).format(Date(db.verifiedAt))))
        }
        is DatabaseStatus.Error -> Text(db.message, color = EchoCritical, style = MaterialTheme.typography.bodySmall)
        DatabaseStatus.Checking -> Unit
    }
}

@Composable
private fun Credit(title: String, body: String, detail: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = EchoPrimary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        Text(body, color = EchoText, style = MaterialTheme.typography.bodySmall)
        detail?.let { Text(it, color = EchoMuted, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(EchoSurfaceHigh))
}

/** One line per view loop and per replaced pathology loop: author, licence and platform of the clip shown. */
private fun clipCredits(protocol: EchoProtocol?, language: AppLanguage): String =
    (protocol?.allViews.orEmpty().map { v ->
        val s = v.videoSource
        "• ${v.title.get(language)}: ${s.author.orEmpty()} · ${s.license.orEmpty()} · ${s.platform}"
    } + protocol?.pathology.orEmpty().flatMap { it.media }.filter { MediaRegistry.replacementEntry(it.asset) != null }.map {
        val m = it.displayed()
        "• ${m.caption.get(language)}: ${m.credit} · ${m.license}"
    }).joinToString("\n")

/** Guideline sources of the calculators and the valve / pathology modules (with the protocol's own six). */
private val GUIDELINE_REFERENCES = listOf(
    "Baumgartner H et al. Recommendations on the Echocardiographic Assessment of Aortic Valve Stenosis: A Focused Update from the EACVI and the ASE. J Am Soc Echocardiogr 2017;30:372-392.",
    "Baumgartner H et al. Echocardiographic Assessment of Valve Stenosis: EAE/ASE Recommendations for Clinical Practice. J Am Soc Echocardiogr 2009;22:1-23.",
    "Zoghbi WA et al. Recommendations for Noninvasive Evaluation of Native Valvular Regurgitation. J Am Soc Echocardiogr 2017;30:303-371.",
    "Lancellotti P et al. Recommendations for the echocardiographic assessment of native valvular regurgitation: an executive summary from the EACVI. Eur Heart J Cardiovasc Imaging 2013;14:611-644.",
    "Otto CM et al. 2020 ACC/AHA Guideline for the Management of Patients With Valvular Heart Disease. Circulation 2021;143:e72-e227.",
    "Vahanian A et al. 2021 ESC/EACTS Guidelines for the management of valvular heart disease. Eur Heart J 2022;43:561-632.",
    "Humbert M et al. 2022 ESC/ERS Guidelines for the diagnosis and treatment of pulmonary hypertension. Eur Heart J 2022;43:3618-3731."
)

private fun appVersion(context: Context): Pair<String, Long> = runCatching {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    }
    info.versionName.orEmpty() to code
}.getOrDefault("?" to 0L)

/** Device / app details, shown or copied only on request (no personal or patient data). */
private fun systemInfo(context: Context, language: AppLanguage, state: SettingsUiState): String {
    val (name, code) = appVersion(context)
    return buildString {
        appendLine("EchoScope $name ($code)")
        appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Language: ${language.tag} · Theme: ${state.settings.themeMode.name.lowercase()}")
        append("Database: ")
        append(
            when (val db = state.database) {
                is DatabaseStatus.Active -> "active, ${db.views} views / ${db.steps} steps / ${db.loops} loops / ${db.pathologyCases} cases"
                is DatabaseStatus.Error -> "error (${db.message})"
                DatabaseStatus.Checking -> "checking"
            }
        )
    }
}

private fun sendMail(context: Context, to: String, subject: String, body: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(to))).apply {
        putExtra(Intent.EXTRA_SUBJECT, subject)
        if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
        if (to.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
    }
    runCatching { context.startActivity(Intent.createChooser(intent, subject).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = EchoMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, color = EchoText, style = MaterialTheme.typography.bodyMedium.tabularNumbers(), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NavRow(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = EchoMuted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = EchoText, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let { Text(it, color = EchoMuted, style = MaterialTheme.typography.bodySmall) }
        }
        // AutoMirrored: points left in Arabic (RTL), right in German / English.
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = EchoMuted)
    }
}
