package com.example.telecom

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Notes
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.prefs.InCallExtraField
import com.example.data.prefs.PreferencesRepository
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.UserPreferences
import com.example.designsystem.InkBadge
import com.example.designsystem.InkDashedDivider
import com.example.designsystem.InkDesignTheme
import com.example.designsystem.InkOutlinedButton
import com.example.designsystem.InkPrimaryButton
import com.example.designsystem.InkTheme
import kotlinx.coroutines.delay
import java.util.Locale

class InCallActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenVisibility()

        val prefsRepo = PreferencesRepository(applicationContext)

        setContent {
            val prefs by prefsRepo.preferencesFlow.collectAsStateWithLifecycle(initialValue = UserPreferences())
            val callState by ActiveCallManager.callState.collectAsStateWithLifecycle()

            LaunchedEffect(callState) {
                if (callState == null || callState?.phase == CallPhase.DISCONNECTED) {
                    delay(350)
                    finish()
                }
            }

            val darkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            InkDesignTheme(
                darkTheme = darkTheme,
                fontFamily = prefs.fontOption.toFontFamily(),
                baseFontSizeSp = prefs.baseFontSizeSp,
                shapeStyle = prefs.shapeStyle
            ) {
                callState?.let { state ->
                    InCallScreenContent(
                        state = state,
                        showPhoto = prefs.showInCallPhoto,
                        extraFields = prefs.inCallExtraFields,
                        onAnswer = { ActiveCallManager.answer() },
                        onHangup = { ActiveCallManager.hangup() },
                        onToggleMute = { ActiveCallManager.toggleMute() },
                        onToggleSpeaker = { ActiveCallManager.toggleSpeaker() },
                        onPlayDtmf = { ActiveCallManager.playDtmf(it) }
                    )
                }
            }
        }
    }

    private fun configureLockScreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val km = getSystemService(KeyguardManager::class.java)
            km?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }
    }
}

@Composable
fun InCallScreenContent(
    state: ActiveCallUiState,
    showPhoto: Boolean = true,
    extraFields: List<InCallExtraField> = listOf(
        InCallExtraField.ORGANIZATION,
        InCallExtraField.JOB_TITLE,
        InCallExtraField.CATEGORY
    ),
    onAnswer: () -> Unit,
    onHangup: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onPlayDtmf: (Char) -> Unit
) {
    val colors = InkTheme.colors
    var showDtmfPad by remember { mutableStateOf(false) }
    var dtmfDigits by remember { mutableStateOf("") }
    var elapsedSec by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.phase, state.connectedAtMillis) {
        if (state.phase == CallPhase.ACTIVE && state.connectedAtMillis != null) {
            while (true) {
                elapsedSec = ((System.currentTimeMillis() - state.connectedAtMillis) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        } else {
            elapsedSec = 0L
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.paper)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                .padding(horizontal = InkTheme.spacing.screenHorizontal, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // TOP: Account in large bold editorial style (as specified by user)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                val accountShape = InkTheme.shapes.container()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(accountShape)
                        .background(if (state.isSpamFlagged) colors.error else colors.ink, accountShape)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = state.accountName.uppercase(Locale.getDefault()),
                        style = InkTheme.typography.display.copy(
                            fontSize = 26.sp,
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = colors.paper,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("incall_account_header")
                    )
                }

                if (!state.simLabel.isNullOrBlank() || state.isSpamFlagged) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!state.simLabel.isNullOrBlank()) {
                            InkBadge(text = state.simLabel, inverted = false)
                        }
                        if (state.isSpamFlagged) {
                            InkBadge(text = "NÚMERO BLOQUEADO / SPAM", inverted = true, isError = true)
                        }
                    }
                }
            }

            // CENTER: Optional photo + Contact Name + Phone number + Configurable extra fields + Live status/timer
            val showExpandedIdentity = !showDtmfPad || state.phase == CallPhase.RINGING
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp)
            ) {
                val statusLabel = when (state.phase) {
                    CallPhase.RINGING -> "LLAMADA ENTRANTE"
                    CallPhase.DIALING -> "LLAMANDO…"
                    CallPhase.ACTIVE -> String.format(Locale.US, "%02d:%02d", elapsedSec / 60, elapsedSec % 60)
                    CallPhase.HOLDING -> "EN ESPERA"
                    CallPhase.DISCONNECTING -> "FINALIZANDO…"
                    CallPhase.DISCONNECTED -> "LLAMADA FINALIZADA"
                }

                Text(
                    text = statusLabel,
                    style = InkTheme.typography.sectionHeader.copy(letterSpacing = 1.6.sp),
                    color = colors.inkMuted,
                    modifier = Modifier.testTag("incall_status_text")
                )

                if (showExpandedIdentity && showPhoto && !state.photoUri.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    val photoShape = InkTheme.shapes.iconFrame(roundedRadius = 18.dp)
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(photoShape)
                            .border(InkTheme.spacing.strokeStrong, colors.borderStrong, photoShape)
                            .testTag("incall_contact_photo")
                    ) {
                        AsyncImage(
                            model = state.photoUri,
                            contentDescription = "Foto de ${state.contactName}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = state.contactName,
                    style = InkTheme.typography.display.copy(
                        fontSize = if (showExpandedIdentity) 34.sp else 28.sp,
                        lineHeight = if (showExpandedIdentity) 40.sp else 34.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.ink,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("incall_contact_name")
                )

                if (state.phoneNumber.isNotBlank() && state.phoneNumber != state.contactName) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.phoneNumber,
                        style = InkTheme.typography.title,
                        color = colors.inkSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                // Configurable extra fields (up to 3 selected in Settings)
                if (showExpandedIdentity && extraFields.isNotEmpty()) {
                    val resolvedExtras = remember(state, extraFields) {
                        extraFields.take(UserPreferences.MAX_INCALL_EXTRA_FIELDS).mapNotNull { field ->
                            val value = when (field) {
                                InCallExtraField.ORGANIZATION -> state.organization.trim()
                                InCallExtraField.JOB_TITLE -> state.jobTitle.trim()
                                InCallExtraField.CATEGORY -> state.categoryLabel.trim()
                                InCallExtraField.NOTES -> state.notes.trim()
                                InCallExtraField.EMAIL -> state.email.trim()
                                InCallExtraField.ADDRESS -> state.address.trim()
                            }
                            if (value.isBlank()) null else field to value
                        }
                    }

                    if (resolvedExtras.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("incall_extra_fields")
                        ) {
                            resolvedExtras.forEach { (field, value) ->
                                InCallExtraFieldRow(field = field, value = value)
                            }
                        }
                    }
                }

                // Inline DTMF pad during active call
                AnimatedVisibility(visible = showDtmfPad && state.phase != CallPhase.RINGING) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp)
                    ) {
                        InkDashedDivider()
                        if (dtmfDigits.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = dtmfDigits,
                                style = InkTheme.typography.title.copy(letterSpacing = 2.sp),
                                color = colors.ink
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        val rows = listOf(
                            listOf('1', '2', '3'),
                            listOf('4', '5', '6'),
                            listOf('7', '8', '9'),
                            listOf('*', '0', '#')
                        )
                        rows.forEach { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { digit ->
                                    val shape = InkTheme.shapes.control()
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(shape)
                                            .border(InkTheme.spacing.strokeDefault, colors.borderStrong, shape)
                                            .clickable {
                                                dtmfDigits += digit
                                                onPlayDtmf(digit)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = digit.toString(),
                                            style = InkTheme.typography.title.copy(fontWeight = FontWeight.Bold),
                                            color = colors.ink
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // BOTTOM: Ringing = 2 big buttons (Colgar & Contestar); Active/Dialing = Essential controls + Hangup
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.phase == CallPhase.RINGING) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        InkOutlinedButton(
                            text = "Colgar",
                            icon = Icons.Rounded.CallEnd,
                            isError = true,
                            onClick = onHangup,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .testTag("incall_reject_button")
                        )
                        InkPrimaryButton(
                            text = "Contestar",
                            icon = Icons.Rounded.Call,
                            onClick = onAnswer,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp)
                                .testTag("incall_answer_button")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InCallToggleAction(
                            icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = if (state.isMuted) "Silenciado" else "Silenciar",
                            active = state.isMuted,
                            onClick = onToggleMute,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("incall_mute_button")
                        )
                        InCallToggleAction(
                            icon = Icons.Rounded.VolumeUp,
                            label = "Altavoz",
                            active = state.isSpeakerOn,
                            onClick = onToggleSpeaker,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("incall_speaker_button")
                        )
                        InCallToggleAction(
                            icon = Icons.Rounded.Dialpad,
                            label = "Teclado",
                            active = showDtmfPad,
                            onClick = { showDtmfPad = !showDtmfPad },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("incall_dtmf_button")
                        )
                    }

                    InkOutlinedButton(
                        text = "Colgar",
                        icon = Icons.Rounded.CallEnd,
                        isError = true,
                        onClick = onHangup,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(60.dp)
                            .testTag("incall_hangup_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun InCallToggleAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = InkTheme.colors
    val shape = InkTheme.shapes.control()
    val bg = if (active) colors.ink else colors.paper
    val fg = if (active) colors.paper else colors.ink

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 68.dp)
            .clip(shape)
            .background(bg, shape)
            .border(InkTheme.spacing.strokeStrong, colors.borderStrong, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = InkTheme.typography.caption.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InCallExtraFieldRow(
    field: InCallExtraField,
    value: String
) {
    val colors = InkTheme.colors
    if (field == InCallExtraField.CATEGORY) {
        InkBadge(text = value, inverted = false)
        return
    }
    val icon = when (field) {
        InCallExtraField.ORGANIZATION -> Icons.Rounded.Business
        InCallExtraField.JOB_TITLE -> Icons.Rounded.WorkOutline
        InCallExtraField.NOTES -> Icons.Rounded.Notes
        InCallExtraField.EMAIL -> Icons.Rounded.Email
        InCallExtraField.ADDRESS -> Icons.Rounded.LocationOn
        InCallExtraField.CATEGORY -> Icons.Rounded.Business
    }
    val shape = InkTheme.shapes.control()
    Row(
        modifier = Modifier
            .clip(shape)
            .border(InkTheme.spacing.strokeDefault, colors.borderStrong, shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = field.label,
            tint = colors.ink,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = value,
            style = InkTheme.typography.subtitle.copy(
                fontWeight = if (field == InCallExtraField.ORGANIZATION) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = colors.ink,
            textAlign = TextAlign.Center,
            maxLines = if (field == InCallExtraField.NOTES) 2 else 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
