package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RecentDocumentEntity
import com.example.ui.components.DocumentListItemCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.SecondaryTeal
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TertiaryIndigo
import com.example.ui.theme.WarningAmber

private data class QuickActionItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val onClick: () -> Unit
)

@Composable
fun HomeDashboardScreen(
    recentDocuments: List<RecentDocumentEntity>,
    hasActiveDocument: Boolean,
    activeDocumentName: String?,
    onOpenPdfPicker: () -> Unit,
    onCreateSamplePdf: () -> Unit,
    onResumeActiveEditor: () -> Unit,
    onOpenRecentInEditor: (RecentDocumentEntity) -> Unit,
    onOpenRecentInViewer: (RecentDocumentEntity) -> Unit,
    onTogglePinRecent: (RecentDocumentEntity) -> Unit,
    onDeleteRecent: (RecentDocumentEntity) -> Unit,
    onNavigateAllRecent: () -> Unit,
    onNavigateMerge: () -> Unit,
    onNavigateSplit: () -> Unit,
    onNavigateCompress: () -> Unit,
    onNavigateSignature: () -> Unit,
    onPickImagesToPdf: () -> Unit,
    onNavigateOcr: () -> Unit,
    onNavigateSettings: () -> Unit
) {
    val quickActions = listOf(
        QuickActionItem(
            id = "qa_edit_pdf",
            title = stringResource(R.string.qa_edit_pdf),
            subtitle = "Text & fonts",
            icon = Icons.Filled.EditNote,
            accent = PrimaryBlue,
            onClick = if (hasActiveDocument) onResumeActiveEditor else onOpenPdfPicker
        ),
        QuickActionItem(
            id = "qa_merge_pdf",
            title = stringResource(R.string.qa_merge_pdf),
            subtitle = "Combine files",
            icon = Icons.Filled.MergeType,
            accent = SecondaryTeal,
            onClick = onNavigateMerge
        ),
        QuickActionItem(
            id = "qa_split_pdf",
            title = stringResource(R.string.qa_split_pdf),
            subtitle = "Extract pages",
            icon = Icons.Filled.CallSplit,
            accent = TertiaryIndigo,
            onClick = onNavigateSplit
        ),
        QuickActionItem(
            id = "qa_compress_pdf",
            title = stringResource(R.string.qa_compress_pdf),
            subtitle = "Shrink size",
            icon = Icons.Filled.Compress,
            accent = WarningAmber,
            onClick = onNavigateCompress
        ),
        QuickActionItem(
            id = "qa_sign_pdf",
            title = stringResource(R.string.qa_sign_pdf),
            subtitle = "Draw & place",
            icon = Icons.Filled.Draw,
            accent = SuccessGreen,
            onClick = onNavigateSignature
        ),
        QuickActionItem(
            id = "qa_image_to_pdf",
            title = stringResource(R.string.qa_image_to_pdf),
            subtitle = "Photos to PDF",
            icon = Icons.Filled.Image,
            accent = PrimaryBlue,
            onClick = onPickImagesToPdf
        ),
        QuickActionItem(
            id = "qa_ocr_scan",
            title = stringResource(R.string.qa_ocr_scan),
            subtitle = "Bengali & Eng",
            icon = Icons.Filled.DocumentScanner,
            accent = SecondaryTeal,
            onClick = onNavigateOcr
        ),
        QuickActionItem(
            id = "qa_settings",
            title = stringResource(R.string.nav_settings),
            subtitle = "Theme & fonts",
            icon = Icons.Outlined.Settings,
            accent = MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onNavigateSettings
        )
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .testTag("home_dashboard_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Brand Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.img_app_icon_1795785983367),
                            contentDescription = "PDF Editor App Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(11.dp))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.OfflinePin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "100% Offline • Free • Bengali & English",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onNavigateSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Open Settings"
                        )
                    }
                }
            }

            // Primary Hero Workspace Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Edit Real PDF Content Offline",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Preserve original embedded fonts, edit English & Bengali Unicode text directly, sign cleanly, and manage pages without any cloud upload.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onOpenPdfPicker,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_pdf_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.action_open_pdf))
                            }
                            OutlinedButton(
                                onClick = onCreateSamplePdf,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("create_sample_pdf_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sample PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (hasActiveDocument && activeDocumentName != null) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onResumeActiveEditor)
                                    .testTag("resume_active_doc_banner"),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Filled.EditNote,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Resume: $activeDocumentName",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "Open →",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick Actions Grid (2 columns, crisp cards)
            item {
                SectionHeader(title = "Quick Actions")
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    quickActions.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { item ->
                                QuickActionCard(
                                    item = item,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            // Recent Documents Section
            item {
                SectionHeader(
                    title = "Recent Documents",
                    actionText = if (recentDocuments.isNotEmpty()) "See All" else null,
                    onActionClick = onNavigateAllRecent
                )
            }

            if (recentDocuments.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_documents_1795785984070),
                                contentDescription = "No recent PDF documents illustration",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "No recent PDFs yet",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Open any PDF from your device or tap Sample PDF to explore genuine Bengali & English text editing.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(recentDocuments.take(5), key = { it.id }) { doc ->
                    DocumentListItemCard(
                        doc = doc,
                        onEditClick = { onOpenRecentInEditor(doc) },
                        onViewClick = { onOpenRecentInViewer(doc) },
                        onTogglePin = { onTogglePinRecent(doc) },
                        onDelete = { onDeleteRecent(doc) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun QuickActionCard(
    item: QuickActionItem,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clickable(onClick = item.onClick)
            .testTag(item.id),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(10.dp),
                color = item.accent.copy(alpha = 0.12f)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = item.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
