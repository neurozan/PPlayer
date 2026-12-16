package io.github.pdjm.pplayer.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.ui.AppViewModel
import io.github.pdjm.pplayer.ui.HomeViewModel
import io.github.pdjm.pplayer.ui.SettingsViewModel
import io.github.pdjm.pplayer.ui.components.AppIcons

private enum class Confirm { CHANGE_SOURCE, ERASE }

/** Settings, with Back in the top bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(app: AppViewModel, home: HomeViewModel, settings: SettingsViewModel = viewModel()) {
    var confirm by rememberSaveable { mutableStateOf<Confirm?>(null) }

    Scaffold(
        // The camera too, not only the system bars (in landscape it is on a side); the keyboard as well
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.action_settings)) },
                navigationIcon = { IconButton(onClick = { app.back() }) { Icon(AppIcons.Back, stringResource(R.string.action_back)) } },
                // The camera too, not only the system bars (in landscape it is on a side)
                windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SourceSection(settings, home, onEditSource = { confirm = Confirm.CHANGE_SOURCE })
            GuideSection(settings)
            PlaybackSection(settings)
            DataSection(onErase = { confirm = Confirm.ERASE })
            AboutSection()
        }
    }

    when (confirm) {
        Confirm.CHANGE_SOURCE -> ConfirmDialog(
            icon = AppIcons.Sources,
            title = stringResource(R.string.confirm_change_source_title),
            message = stringResource(R.string.confirm_change_source_text),
            confirmText = stringResource(R.string.action_continue),
            onConfirm = {
                confirm = null
                app.editSource()
            },
            onDismiss = { confirm = null },
        )
        Confirm.ERASE -> ConfirmDialog(
            icon = AppIcons.Warning,
            title = stringResource(R.string.confirm_erase_title),
            message = stringResource(R.string.confirm_erase_text),
            confirmText = stringResource(R.string.settings_erase_button),
            danger = true,
            onConfirm = {
                confirm = null
                app.eraseAll()
            },
            onDismiss = { confirm = null },
        )
        null -> Unit
    }
}

@Composable
private fun ConfirmDialog(
    icon: ImageVector,
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(icon, null) },
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (danger) ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error) else ButtonDefaults.textButtonColors(),
            ) { Text(confirmText) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
