package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DocumentEntity
import com.example.ui.components.DocumentGridCard
import com.example.ui.components.DocumentMenuAction
import com.example.ui.theme.DocPointTheme
import com.example.ui.theme.ThemeMode

private data class QuickActionItem(
    val label: String,
    val icon: ImageVector,
    val tag: String,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    documents: List<DocumentEntity>,
    searchQuery: String,
    hideThumbnails: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onScanClick: () -> Unit,
    onImageToTextClick: () -> Unit,
    onExamPhotoClick: () -> Unit,
    onImportPdfUri: (android.net.Uri) -> Unit,
    onUnlockPdfClick: () -> Unit,
    onMergePdfClick: () -> Unit,
    onCompressPdfClick: () -> Unit,
    onOpenDocument: (DocumentEntity) -> Unit,
    onDocumentMenuAction: (DocumentEntity, DocumentMenuAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchFocused by remember { mutableStateOf(false) }

    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(onImportPdfUri)
    }

    val quickActions = listOf(
        QuickActionItem("Scan", Icons.Rounded.DocumentScanner, "qa_scan", onScanClick),
        QuickActionItem("Image to Text", Icons.Rounded.TextFields, "qa_ocr", onImageToTextClick),
        QuickActionItem("Exam Photo", Icons.Rounded.Badge, "qa_exam", onExamPhotoClick),
        QuickActionItem("Import PDF", Icons.Rounded.FileOpen, "qa_import") {
            importPdfLauncher.launch(arrayOf("application/pdf"))
        },
        QuickActionItem("Unlock PDF", Icons.Rounded.LockOpen, "qa_unlock", onUnlockPdfClick),
        QuickActionItem("Merge PDF", Icons.Rounded.MergeType, "qa_merge", onMergePdfClick),
        QuickActionItem("Compress", Icons.Rounded.Compress, "qa_compress", onCompressPdfClick)
    )

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "DocPoint",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Offline Document Toolbox",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = { searchFocused = !searchFocused },
                    modifier = Modifier.testTag("home_search_icon")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search documents")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 165.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text("Search file names or OCR text…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_bar")
                )
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickActions.forEach { action ->
                        AssistChip(
                            onClick = action.onClick,
                            label = { Text(action.label) },
                            leadingIcon = {
                                Icon(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            shape = CircleShape,
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                leadingIconContentColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag(action.tag)
                        )
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) "Recent files" else "Search results (${documents.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (documents.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${documents.size} items",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (documents.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_documents),
                            contentDescription = "No documents yet",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .widthIn(max = 300.dp)
                                .fillMaxWidth()
                                .aspectRatio(4f / 3f)
                                .clip(RoundedCornerShape(24.dp))
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = if (searchQuery.isBlank()) "Your workspace is ready" else "No matching documents",
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (searchQuery.isBlank()) {
                                "Scan a page, import a PDF, or resize exam photos completely offline."
                            } else {
                                "Try a different keyword across file names or extracted OCR text."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.widthIn(max = 320.dp)
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = onScanClick,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("empty_scan_button")
                        ) {
                            Icon(Icons.Rounded.DocumentScanner, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Scan your first document")
                        }
                    }
                }
            } else {
                items(documents, key = { it.id }) { doc ->
                    DocumentGridCard(
                        document = doc,
                        isSelected = false,
                        hideThumbnails = hideThumbnails,
                        onClick = { onOpenDocument(doc) },
                        onLongClick = { onOpenDocument(doc) },
                        onMenuAction = { action -> onDocumentMenuAction(doc, action) }
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeEmptyLightPreview() {
    DocPointTheme(themeMode = ThemeMode.LIGHT) {
        HomeScreen(
            documents = emptyList(),
            searchQuery = "",
            hideThumbnails = false,
            onSearchQueryChange = {},
            onScanClick = {},
            onImageToTextClick = {},
            onExamPhotoClick = {},
            onImportPdfUri = {},
            onUnlockPdfClick = {},
            onMergePdfClick = {},
            onCompressPdfClick = {},
            onOpenDocument = {},
            onDocumentMenuAction = { _, _ -> }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeDarkPreview() {
    DocPointTheme(themeMode = ThemeMode.DARK) {
        HomeScreen(
            documents = listOf(
                DocumentEntity(
                    id = 1L,
                    name = "Kerala_PSC_Form.pdf",
                    filePath = "",
                    type = "PDF",
                    mimeType = "application/pdf",
                    sizeBytes = 245760L,
                    pageCount = 4
                )
            ),
            searchQuery = "",
            hideThumbnails = false,
            onSearchQueryChange = {},
            onScanClick = {},
            onImageToTextClick = {},
            onExamPhotoClick = {},
            onImportPdfUri = {},
            onUnlockPdfClick = {},
            onMergePdfClick = {},
            onCompressPdfClick = {},
            onOpenDocument = {},
            onDocumentMenuAction = { _, _ -> }
        )
    }
}
