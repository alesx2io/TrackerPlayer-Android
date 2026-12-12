package com.lostf1sh.pixelplayeross.presentation.yetracker

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.update.AppUpdateManager
import com.lostf1sh.pixelplayeross.data.update.UpdateMode
import com.lostf1sh.pixelplayeross.data.update.UpdateStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class YeUpdatePromptViewModel @Inject constructor(
    val manager: AppUpdateManager,
) : ViewModel()

/**
 * Ye Player: all'apertura controlla gli aggiornamenti (se non è in Manuale). In "Chiedi"
 * propone l'aggiornamento; dopo "Aggiorna" mostra l'avanzamento fino alla richiesta di sistema.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun YeUpdatePrompt(viewModel: YeUpdatePromptViewModel = hiltViewModel()) {
    val manager = viewModel.manager
    val status by manager.status.collectAsStateWithLifecycle()
    val mode by manager.updateMode.collectAsStateWithLifecycle(initialValue = null)
    val context = LocalContext.current
    var following by remember { mutableStateOf(false) }

    LaunchedEffect(mode) {
        if (mode != null && mode != UpdateMode.MANUAL) manager.checkOnLaunch()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (manager.status.value is UpdateStatus.AwaitingInstallPermission && manager.canRequestPackageInstalls()) {
            manager.resumeInstall()
        }
    }

    val current = status
    when {
        current is UpdateStatus.Available && !current.requiresReinstall && mode == UpdateMode.ASK &&
            manager.launchPromptHandled != current.release.versionName && !following -> {
            val dismiss = { manager.launchPromptHandled = current.release.versionName }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(stringResource(R.string.ye_update_dialog_title)) },
                text = {
                    Text(
                        stringResource(
                            R.string.ye_update_dialog_text,
                            current.release.versionName,
                            manager.installedVersionName
                        )
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        manager.launchPromptHandled = current.release.versionName
                        following = true
                        manager.downloadAndInstall()
                    }) { Text(stringResource(R.string.ye_update_dialog_install)) }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = dismiss) { Text(stringResource(R.string.ye_update_dialog_later)) }
                        TextButton(onClick = {
                            dismiss()
                            val ok = manager.downloadOnly(current.release)
                            android.widget.Toast.makeText(
                                context,
                                if (ok) R.string.ye_update_download_only_started else R.string.updates_error_download,
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }) { Text(stringResource(R.string.ye_update_download_only)) }
                    }
                }
            )
        }

        following && (current is UpdateStatus.Downloading || current is UpdateStatus.Installing ||
            current is UpdateStatus.AwaitingInstallPermission) -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(stringResource(R.string.ye_update_dialog_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        val text = when (current) {
                            is UpdateStatus.Downloading -> current.progress?.let {
                                stringResource(R.string.updates_status_downloading_progress, current.release.versionName, (it * 100).toInt())
                            } ?: stringResource(R.string.updates_status_downloading, current.release.versionName)
                            is UpdateStatus.Installing -> stringResource(R.string.updates_status_installing, current.release.versionName)
                            is UpdateStatus.AwaitingInstallPermission -> stringResource(R.string.updates_status_permission, current.release.versionName)
                            else -> ""
                        }
                        Text(text)
                        if (current is UpdateStatus.Downloading) {
                            val p = current.progress
                            if (p != null) LinearWavyProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                            else LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                },
                confirmButton = {
                    if (current is UpdateStatus.AwaitingInstallPermission) {
                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        }) { Text(stringResource(R.string.updates_action_allow_installs)) }
                    }
                },
                dismissButton = {
                    if (current !is UpdateStatus.Installing) {
                        TextButton(onClick = {
                            manager.cancel()
                            following = false
                        }) { Text(stringResource(R.string.updates_action_cancel)) }
                    }
                }
            )
        }

        following && current is UpdateStatus.Failed -> {
            AlertDialog(
                onDismissRequest = { following = false; manager.dismiss() },
                title = { Text(stringResource(R.string.ye_update_dialog_title)) },
                text = { Text(stringResource(R.string.updates_error_download)) },
                confirmButton = {
                    TextButton(onClick = { following = false; manager.dismiss() }) {
                        Text(stringResource(R.string.updates_action_dismiss))
                    }
                }
            )
        }
    }
}
