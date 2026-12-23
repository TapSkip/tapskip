package io.github.tapskip.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.tapskip.R

private enum class Step {
    WELCOME,
    RESTRICTED_SETTINGS,
    ACCESSIBILITY,
    NOTIFICATIONS,
    DONE,
}

/**
 * The onboarding of the first launch (PRD §5.1): what TapSkip reads, the restricted settings, the
 * service activation, the notification permission, and a final check.
 *
 * @param serviceEnabled Whether the service is enabled in the accessibility settings.
 * @param onOpenAppInfo Opens the App info screen of TapSkip.
 * @param onOpenAccessibilitySettings Opens the accessibility settings of the system.
 * @param onFinish Called when the user leaves the onboarding.
 */
@Composable
internal fun OnboardingScreen(
    serviceEnabled: Boolean,
    onOpenAppInfo: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onFinish: () -> Unit,
) {
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    // Whether the user went to the accessibility settings at least once: only then does a
    // disabled service mean that the step failed.
    var activationTried by rememberSaveable { mutableStateOf(false) }
    val step = Step.entries[stepIndex]
    val next = { stepIndex = (stepIndex + 1).coerceAtMost(Step.entries.lastIndex) }

    val context = LocalContext.current
    val notificationsGranted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    // A refusal is accepted as is: TapSkip works without notifications.
    val permissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { next() }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.onboarding_step, stepIndex + 1, Step.entries.size),
                style = MaterialTheme.typography.labelLarge,
            )
            when (step) {
                Step.WELCOME ->
                    StepContent(R.string.onboarding_welcome_title) {
                        Paragraph(R.string.onboarding_welcome_text)
                        Paragraph(R.string.onboarding_welcome_reads)
                        Paragraph(R.string.onboarding_welcome_keeps)
                        Paragraph(R.string.onboarding_welcome_network)
                        Button(onClick = next) { Text(stringResource(R.string.onboarding_next)) }
                    }

                Step.RESTRICTED_SETTINGS ->
                    StepContent(R.string.onboarding_restricted_title) {
                        Paragraph(R.string.onboarding_restricted_text)
                        Paragraph(R.string.onboarding_restricted_how)
                        OutlinedButton(onClick = onOpenAppInfo) {
                            Text(stringResource(R.string.onboarding_restricted_open))
                        }
                        Button(onClick = next) { Text(stringResource(R.string.onboarding_next)) }
                    }

                Step.ACCESSIBILITY ->
                    StepContent(R.string.onboarding_accessibility_title) {
                        Paragraph(R.string.onboarding_accessibility_text)
                        when {
                            serviceEnabled -> Paragraph(R.string.onboarding_accessibility_done)
                            activationTried ->
                                Paragraph(R.string.onboarding_accessibility_failed)
                        }
                        if (serviceEnabled) {
                            Button(onClick = next) {
                                Text(stringResource(R.string.onboarding_next))
                            }
                        } else {
                            Button(
                                onClick = {
                                    activationTried = true
                                    onOpenAccessibilitySettings()
                                },
                            ) {
                                Text(
                                    stringResource(
                                        if (activationTried) {
                                            R.string.onboarding_retry
                                        } else {
                                            R.string.onboarding_accessibility_open
                                        },
                                    ),
                                )
                            }
                            TextButton(onClick = next) {
                                Text(stringResource(R.string.onboarding_later))
                            }
                        }
                    }

                Step.NOTIFICATIONS ->
                    StepContent(R.string.onboarding_notifications_title) {
                        Paragraph(R.string.onboarding_notifications_text)
                        if (notificationsGranted) {
                            Paragraph(R.string.onboarding_notifications_done)
                            Button(onClick = next) {
                                Text(stringResource(R.string.onboarding_next))
                            }
                        } else {
                            Button(
                                onClick = {
                                    permissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    )
                                },
                            ) {
                                Text(stringResource(R.string.onboarding_notifications_allow))
                            }
                            TextButton(onClick = next) {
                                Text(stringResource(R.string.onboarding_notifications_skip))
                            }
                        }
                    }

                Step.DONE ->
                    if (serviceEnabled) {
                        StepContent(R.string.onboarding_done_title) {
                            Paragraph(R.string.onboarding_done_text)
                            Button(onClick = onFinish) {
                                Text(stringResource(R.string.onboarding_finish))
                            }
                        }
                    } else {
                        StepContent(R.string.onboarding_not_done_title) {
                            Paragraph(R.string.onboarding_not_done_text)
                            Button(onClick = { stepIndex = Step.ACCESSIBILITY.ordinal }) {
                                Text(stringResource(R.string.onboarding_retry))
                            }
                            TextButton(onClick = onFinish) {
                                Text(stringResource(R.string.onboarding_finish_anyway))
                            }
                        }
                    }
            }
            if (stepIndex > 0) {
                Row {
                    TextButton(onClick = { stepIndex-- }) {
                        Text(stringResource(R.string.onboarding_back))
                    }
                }
            }
        }
    }
}

@Composable
private fun StepContent(
    @StringRes title: Int,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun Paragraph(
    @StringRes text: Int,
) {
    Text(text = stringResource(text), style = MaterialTheme.typography.bodyLarge)
}
