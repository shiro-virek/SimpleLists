package com.simplelists.app.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.simplelists.app.LanguageManager
import com.simplelists.app.R
import com.simplelists.app.data.db.DbProvider
import com.simplelists.app.data.db.ListTypeEntity
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    dbEpoch: Int,
    onBack: () -> Unit,
    onDbReplaced: () -> Unit
) {
    val vm: SettingsViewModel = viewModel(key = "settings_$dbEpoch")
    val tags by vm.tags.collectAsStateWithLifecycle()
    val listTypes by vm.listTypes.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var newTagName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<com.simplelists.app.data.db.TagEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<com.simplelists.app.data.db.TagEntity?>(null) }
    var showAddTypeDialog by remember { mutableStateOf(false) }
    var editTypeTarget by remember { mutableStateOf<ListTypeEntity?>(null) }
    var deleteTypeTarget by remember { mutableStateOf<ListTypeEntity?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var selectedLanguage by remember { mutableStateOf(LanguageManager.getLanguage(context)) }

    fun changeLanguage(language: String) {
        if (language == selectedLanguage) return
        selectedLanguage = language
        LanguageManager.setLanguage(context, language)
        context.findActivity()?.recreate()
    }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                val ok = DbProvider.export(context, uri)
                busy = false
                snackbarHostState.showSnackbar(
                    context.getString(
                        if (ok) R.string.backup_export_success
                        else R.string.backup_export_error
                    )
                )
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) pendingImportUri = uri
    }

    pendingImportUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImportUri = null },
            title = { Text(stringResource(R.string.import_db_title)) },
            text = { Text(stringResource(R.string.import_db_message)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingImportUri = null
                    scope.launch {
                        busy = true
                        val ok = DbProvider.import(context, uri)
                        busy = false
                        if (ok) {
                            onDbReplaced()
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.database_imported)
                            )
                        } else {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.invalid_database)
                            )
                        }
                    }
                }) { Text(stringResource(R.string.import_action)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportUri = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "language_header") {
                Text(
                    stringResource(R.string.language),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(R.string.language_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item(key = "language_options") {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedLanguage == LanguageManager.ENGLISH,
                            onClick = { changeLanguage(LanguageManager.ENGLISH) }
                        )
                        Text(stringResource(R.string.english))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(
                            selected = selectedLanguage == LanguageManager.SPANISH,
                            onClick = { changeLanguage(LanguageManager.SPANISH) }
                        )
                        Text(stringResource(R.string.spanish))
                    }
                }
            }

            item(key = "tags_header") {
                Text(
                    stringResource(R.string.tags),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(R.string.tags_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item(key = "tag_input") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newTagName,
                        onValueChange = { newTagName = it },
                        label = { Text(stringResource(R.string.new_tag)) },
                        singleLine = true,
                        isError = tags.any { it.name.equals(newTagName.trim(), ignoreCase = true) },
                        supportingText = {
                            if (tags.any { it.name.equals(newTagName.trim(), ignoreCase = true) }) {
                                Text(stringResource(R.string.already_exists))
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.height(0.dp))
                    Button(
                        onClick = {
                            vm.addTag(newTagName)
                            newTagName = ""
                        },
                        enabled = newTagName.isNotBlank() &&
                            !tags.any { it.name.equals(newTagName.trim(), ignoreCase = true) },
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.add_tag)
                        )
                    }
                }
            }

            items(tags, key = { "tag_${it.id}" }) { tag ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Text(tag.name, Modifier.weight(1f))
                        IconButton(onClick = { renameTarget = tag }) {
                            Text(
                                stringResource(R.string.rename),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { deleteTarget = tag }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.delete_tag),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item(key = "types_header") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.list_types),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            stringResource(R.string.list_types_description),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { showAddTypeDialog = true },
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.add_type)
                        )
                        Text(
                            stringResource(R.string.new_action),
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }

            if (listTypes.isEmpty()) {
                item(key = "types_empty") {
                    Text(
                        stringResource(R.string.no_list_types),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(listTypes, key = { "list_type_${it.id}" }) { type ->
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(type.name, style = MaterialTheme.typography.bodyLarge)
                            if (type.description.isNotBlank()) {
                                Text(
                                    type.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                type.searchUrl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { editTypeTarget = type }) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.edit_list_type),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { deleteTypeTarget = type }) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.delete_list_type),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item(key = "backup_header") {
                Text(
                    stringResource(R.string.backup),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(R.string.backup_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item(key = "backup_buttons") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(
                        onClick = {
                            exportLauncher.launch("simplelists-backup-${LocalDate.now()}.db")
                        },
                        enabled = !busy
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null)
                        Text(
                            stringResource(R.string.export),
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("*/*"))
                        },
                        enabled = !busy
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Text(
                            stringResource(R.string.import_action),
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }
                }
            }
        }
    }

    renameTarget?.let { tag ->
        TextEntryDialog(
            title = stringResource(R.string.rename_tag),
            label = stringResource(R.string.name),
            initialValue = tag.name,
            onDismiss = { renameTarget = null },
            onConfirm = {
                vm.renameTag(tag, it)
                renameTarget = null
            }
        )
    }

    deleteTarget?.let { tag ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_tag)) },
            text = { Text(stringResource(R.string.delete_tag_message, tag.name)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteTag(tag)
                    deleteTarget = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAddTypeDialog) {
        ListTypeEditorDialog(
            title = stringResource(R.string.new_list_type),
            onDismiss = { showAddTypeDialog = false },
            onConfirm = { name, description, searchUrl ->
                vm.addListType(name, description, searchUrl)
                showAddTypeDialog = false
            }
        )
    }

    editTypeTarget?.let { type ->
        ListTypeEditorDialog(
            title = stringResource(R.string.edit_list_type),
            initialType = type,
            onDismiss = { editTypeTarget = null },
            onConfirm = { name, description, searchUrl ->
                vm.updateListType(type, name, description, searchUrl)
                editTypeTarget = null
            }
        )
    }

    deleteTypeTarget?.let { type ->
        AlertDialog(
            onDismissRequest = { deleteTypeTarget = null },
            title = { Text(stringResource(R.string.delete_list_type)) },
            text = { Text(stringResource(R.string.delete_list_type_message, type.name)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteListType(type)
                    deleteTypeTarget = null
                }) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTypeTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

private fun isValidSearchUrl(url: String): Boolean =
    url.contains("{query}", ignoreCase = true) &&
        (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true))

@Composable
private fun ListTypeEditorDialog(
    title: String,
    initialType: ListTypeEntity? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(initialType?.name ?: "") }
    var description by remember { mutableStateOf(initialType?.description ?: "") }
    var searchUrl by remember { mutableStateOf(initialType?.searchUrl ?: "") }
    val urlValid = isValidSearchUrl(searchUrl.trim())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true,
                    isError = name.isBlank()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.description_optional)) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = searchUrl,
                    onValueChange = { searchUrl = it },
                    label = { Text(stringResource(R.string.search_url)) },
                    minLines = 2,
                    maxLines = 4,
                    isError = searchUrl.isNotBlank() && !urlValid,
                    supportingText = {
                        Text(stringResource(R.string.query_hint))
                    }
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && urlValid,
                onClick = { onConfirm(name.trim(), description.trim(), searchUrl.trim()) }
            ) { Text(stringResource(R.string.accept)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun TextEntryDialog(
    title: String,
    label: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label) },
                singleLine = true,
                isError = value.isBlank()
            )
        },
        confirmButton = {
            TextButton(enabled = value.isNotBlank(), onClick = { onConfirm(value.trim()) }) {
                Text(stringResource(R.string.accept))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

private fun Context.findActivity(): Activity? {
    var current = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
