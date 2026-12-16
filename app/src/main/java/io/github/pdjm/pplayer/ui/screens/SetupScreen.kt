package io.github.pdjm.pplayer.ui.screens

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.pdjm.pplayer.R
import io.github.pdjm.pplayer.ui.AppViewModel
import io.github.pdjm.pplayer.ui.SetupMode
import io.github.pdjm.pplayer.ui.components.AppIcons
import io.github.pdjm.pplayer.ui.message

/** Source setup: the app mark and the Xtream account form on one card. */
@Composable
fun SetupScreen(app: AppViewModel, mode: SetupMode) {
    val state by app.setup.collectAsStateWithLifecycle()
    // Editing: server and username filled in; an empty password keeps the current one
    val editing = mode == SetupMode.EDIT
    var server by rememberSaveable { mutableStateOf(if (editing) app.currentAccount?.server.orEmpty() else "") }
    var username by rememberSaveable { mutableStateOf(if (editing) app.currentAccount?.username.orEmpty() else "") }
    // Secrets stay in memory only, out of the state Android saves
    var password by remember { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val submit = { app.connect(server, username, password) }

    Box(
        Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(Modifier.widthIn(max = 416.dp).fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val problem = state.inputError
                val error = state.error
                if (problem != null || error != null) {
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(AppIcons.Warning, null, Modifier.size(20.dp))
                            Text(stringResource(problem?.message() ?: error!!.message()), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(AppIcons.Live, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(80.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        stringResource(if (mode == SetupMode.FIRST) R.string.setup_intro else R.string.setup_replace_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                OutlinedTextField(
                    server, { server = it }, label = { Text(stringResource(R.string.setup_server)) },
                    placeholder = { Text(stringResource(R.string.setup_server_hint)) },
                    singleLine = true, keyboardOptions = fieldKeys(KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    username, { username = it }, label = { Text(stringResource(R.string.setup_username)) },
                    singleLine = true, keyboardOptions = fieldKeys(KeyboardType.Text), modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    password, { password = it }, label = { Text(stringResource(R.string.setup_password)) },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = fieldKeys(KeyboardType.Password, ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    supportingText = if (editing) { { Text(stringResource(R.string.setup_keep_password)) } } else null,
                    trailingIcon = {
                        TextButton(onClick = { showPassword = !showPassword }) {
                            Text(stringResource(if (showPassword) R.string.setup_hide else R.string.setup_show))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (state.busy) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(stringResource(R.string.setup_loading), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                        Text(stringResource(R.string.setup_wait), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                } else {
                    Button(onClick = submit, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.setup_connect)) }
                    if (mode != SetupMode.FIRST) {
                        TextButton(onClick = { app.back() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }
                }
            }
        }
    }
    // The password must not show in the recent apps screen (Android 13 and later)
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        if (Build.VERSION.SDK_INT >= 33) activity?.setRecentsScreenshotEnabled(false)
        onDispose { if (Build.VERSION.SDK_INT >= 33) activity?.setRecentsScreenshotEnabled(true) }
    }
}

private fun fieldKeys(type: KeyboardType, ime: ImeAction = ImeAction.Next) =
    KeyboardOptions(keyboardType = type, imeAction = ime, autoCorrectEnabled = false)
