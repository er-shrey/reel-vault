package com.shrey.reelvault.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun NotesDialog(initial: String?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    // Cursor at the end, so editing a note continues it instead of typing in front of it.
    var text by remember { mutableStateOf(initial.orEmpty().let { TextFieldValue(it, TextRange(it.length)) }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Why did I save this?") },
        text = {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp),
                placeholder = { Text("Good UI animation, try this recipe, business idea…") })
        },
        confirmButton = { TextButton({ onSave(text.text); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun TextInputDialog(title: String, label: String, initial: String = "", confirm: String = "Save",
                    onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton({ if (text.text.isNotBlank()) { onConfirm(text.text.trim()); onDismiss() } }) { Text(confirm) } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** Pick the custom collections a reel belongs to; can create one inline. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionsSheet(reelId: String, onDismiss: () -> Unit) {
    val app = appContext()
    val repo = app.repository
    val scope = rememberCoroutineScope()
    val collections by repo.dao.observeCollections().collectAsState(emptyList())
    val memberOf by repo.dao.observeReelCollectionIds(reelId).collectAsState(emptyList())
    var creating by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Palette.surface) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Add to collections", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(collections, key = { it.id }) { c ->
                    val checked = c.id in memberOf
                    Row(
                        Modifier.fillMaxWidth().clickable { scope.launch { repo.setInCollection(c.id, reelId, !checked) } }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked, { scope.launch { repo.setInCollection(c.id, reelId, it) } })
                        Text(c.name)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clickable { creating = true }.padding(horizontal = 24.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Filled.Add, null, tint = Palette.accent)
                Text("New collection", color = Palette.accent)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    if (creating) {
        TextInputDialog("New collection", "Name", confirm = "Create", onDismiss = { creating = false }) { name ->
            scope.launch {
                val id = repo.createCollection(name, null)
                repo.setInCollection(id, reelId, true)
            }
        }
    }
}
