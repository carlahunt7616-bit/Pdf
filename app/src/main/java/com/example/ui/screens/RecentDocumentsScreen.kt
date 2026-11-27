package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.RecentDocumentEntity
import com.example.ui.components.DocumentListItemCard

@Composable
fun RecentDocumentsScreen(
    recentDocuments: List<RecentDocumentEntity>,
    onOpenPdfPicker: () -> Unit,
    onOpenInEditor: (RecentDocumentEntity) -> Unit,
    onOpenInViewer: (RecentDocumentEntity) -> Unit,
    onTogglePin: (RecentDocumentEntity) -> Unit,
    onDelete: (RecentDocumentEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(0) } // 0=All, 1=Pinned, 2=Autosaved Drafts

    val filtered = remember(recentDocuments, query, filterMode) {
        recentDocuments.filter { doc ->
            val matchesQuery = query.isBlank() || doc.displayName.contains(query, ignoreCase = true)
            val matchesFilter = when (filterMode) {
                1 -> doc.isPinned
                2 -> doc.hasAutosaveDraft
                else -> true
            }
            matchesQuery && matchesFilter
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("recent_documents_screen")
    ) {
        Text(
            text = "Recent Documents",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search recent PDFs…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("recent_search_input")
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = filterMode == 0,
                onClick = { filterMode = 0 },
                label = { Text("All (${recentDocuments.size})") }
            )
            FilterChip(
                selected = filterMode == 1,
                onClick = { filterMode = 1 },
                label = { Text("Pinned") }
            )
            FilterChip(
                selected = filterMode == 2,
                onClick = { filterMode = 2 },
                label = { Text("Drafts") }
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (recentDocuments.isEmpty()) "No recent documents yet" else "No documents match your filter",
                    style = MaterialTheme.typography.titleMedium
                )
                Button(onClick = onOpenPdfPicker) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null)
                    Text("  Open PDF from Storage")
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { doc ->
                    DocumentListItemCard(
                        doc = doc,
                        onEditClick = { onOpenInEditor(doc) },
                        onViewClick = { onOpenInViewer(doc) },
                        onTogglePin = { onTogglePin(doc) },
                        onDelete = { onDelete(doc) }
                    )
                }
            }
        }
    }
}
