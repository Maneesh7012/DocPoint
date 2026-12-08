package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.data.local.DocumentEntity
import com.example.data.local.FolderEntity
import com.example.ui.components.DocumentGridCard
import com.example.ui.components.DocumentListRow
import com.example.ui.components.DocumentMenuAction
import com.example.ui.theme.DocPointTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.FilesTab
import com.example.ui.viewmodel.SortOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(
    documents: List<DocumentEntity>,
    folders: List<FolderEntity>,
    activeTab: FilesTab,
    sortOption: SortOption,
    isGridView: Boolean,
    selectedFolderId: Long?,
    selectedIds: Set<Long>,
    hideThumbnails: Boolean,
    onSelectTab: (FilesTab) -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onToggleGridView: () -> Unit,
    onSelectFolder: (Long?) -> Unit,
    onCreateFolder: (String) -> Unit,
    onImportFileUri: (android.net.Uri) -> Unit,
    onToggleSelection: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onShareSelected: () -> Unit,
    onMergeSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onMoveSelectedToFolder: (Long?) -> Unit,
    onSwipeDelete: (DocumentEntity) -> Unit,
    onOpenDocument: (DocumentEntity) -> Unit,
    onDocumentMenuAction: (DocumentEntity, DocumentMenuAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showMoveFolderDialog by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let(onImportFileUri)
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (selectedIds.isNotEmpty()) {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClearSelection) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel selection")
                    }
                },
                title = { Text("${selectedIds.size} selected") },
                actions = {
                    IconButton(onClick = onShareSelected) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share selected")
                    }
                    IconButton(onClick = onMergeSelected) {
                        Icon(Icons.Rounded.MergeType, contentDescription = "Merge selected PDFs")
                    }
                    IconButton(onClick = { showMoveFolderDialog = true }) {
                        Icon(Icons.Rounded.DriveFileMove, contentDescription = "Move to folder")
                    }
                    IconButton(onClick = onDeleteSelected) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete selected", tint = MaterialTheme.colorScheme.error)
                    }
                }
            )
        } else {
            TopAppBar(
                title = {
                    Text(
                        text = "Files",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    IconButton(onClick = { importLauncher.launch(arrayOf("application/pdf", "image/*", "text/plain")) }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Import file")
                    }
                    IconButton(onClick = { showNewFolderDialog = true }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New folder")
                    }
                    Box {
                        IconButton(onClick = { sortMenuOpen = true }) {
                            Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort files")
                        }
                        DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                            SortOption.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text("Sort by ${option.label}${if (option == sortOption) " ✓" else ""}") },
                                    onClick = {
                                        onSelectSort(option)
                                        sortMenuOpen = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = onToggleGridView,
                        modifier = Modifier.testTag("files_toggle_view")
                    ) {
                        Icon(
                            imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view"
                        )
                    }
                }
            )
        }

        PrimaryTabRow(selectedTabIndex = activeTab.ordinal) {
            FilesTab.entries.forEach { tab ->
                Tab(
                    selected = tab == activeTab,
                    onClick = { onSelectTab(tab) },
                    text = { Text(tab.label) }
                )
            }
        }

        if (folders.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedFolderId == null,
                    onClick = { onSelectFolder(null) },
                    label = { Text("All folders") },
                    shape = CircleShape
                )
                folders.forEach { folder ->
                    FilterChip(
                        selected = selectedFolderId == folder.id,
                        onClick = { onSelectFolder(folder.id) },
                        label = { Text(folder.name) },
                        shape = CircleShape
                    )
                }
            }
        }

        if (documents.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "No files in ${activeTab.label}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Import a PDF, scan pages, or pick an image to populate your library.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 165.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(documents, key = { it.id }) { doc ->
                    val isSelected = doc.id in selectedIds
                    DocumentGridCard(
                        document = doc,
                        isSelected = isSelected,
                        hideThumbnails = hideThumbnails,
                        onClick = {
                            if (selectedIds.isNotEmpty()) onToggleSelection(doc.id)
                            else onOpenDocument(doc)
                        },
                        onLongClick = { onToggleSelection(doc.id) },
                        onMenuAction = { action -> onDocumentMenuAction(doc, action) }
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(documents, key = { it.id }) { doc ->
                    val dismissState = rememberSwipeToDismissBoxState(
                        confirmValueChange = { value ->
                            if (value == SwipeToDismissBoxValue.EndToStart) {
                                onSwipeDelete(doc)
                                true
                            } else false
                        }
                    )
                    SwipeToDismissBox(
                        state = dismissState,
                        enableDismissFromStartToEnd = false,
                        backgroundContent = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(20.dp))
                                    .padding(end = 20.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    ) {
                        val isSelected = doc.id in selectedIds
                        DocumentListRow(
                            document = doc,
                            isSelected = isSelected,
                            hideThumbnails = hideThumbnails,
                            onClick = {
                                if (selectedIds.isNotEmpty()) onToggleSelection(doc.id)
                                else onOpenDocument(doc)
                            },
                            onLongClick = { onToggleSelection(doc.id) },
                            onMenuAction = { action -> onDocumentMenuAction(doc, action) }
                        )
                    }
                }
            }
        }
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("New folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFolder(folderName)
                        showNewFolderDialog = false
                    },
                    enabled = folderName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showMoveFolderDialog) {
        AlertDialog(
            onDismissRequest = { showMoveFolderDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Move to folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        onMoveSelectedToFolder(null)
                        showMoveFolderDialog = false
                    }) { Text("Root (No folder)") }
                    folders.forEach { folder ->
                        TextButton(onClick = {
                            onMoveSelectedToFolder(folder.id)
                            showMoveFolderDialog = false
                        }) { Text(folder.name) }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoveFolderDialog = false }) { Text("Close") }
            }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FilesLightPreview() {
    DocPointTheme(themeMode = ThemeMode.LIGHT) {
        FilesScreen(
            documents = emptyList(),
            folders = listOf(FolderEntity(1L, "Exams"), FolderEntity(2L, "Receipts")),
            activeTab = FilesTab.ALL,
            sortOption = SortOption.DATE,
            isGridView = true,
            selectedFolderId = null,
            selectedIds = emptySet(),
            hideThumbnails = false,
            onSelectTab = {},
            onSelectSort = {},
            onToggleGridView = {},
            onSelectFolder = {},
            onCreateFolder = {},
            onImportFileUri = {},
            onToggleSelection = {},
            onClearSelection = {},
            onShareSelected = {},
            onMergeSelected = {},
            onDeleteSelected = {},
            onMoveSelectedToFolder = {},
            onSwipeDelete = {},
            onOpenDocument = {},
            onDocumentMenuAction = { _, _ -> }
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FilesDarkPreview() {
    DocPointTheme(themeMode = ThemeMode.DARK) {
        FilesScreen(
            documents = emptyList(),
            folders = emptyList(),
            activeTab = FilesTab.PDFS,
            sortOption = SortOption.NAME,
            isGridView = false,
            selectedFolderId = null,
            selectedIds = emptySet(),
            hideThumbnails = false,
            onSelectTab = {},
            onSelectSort = {},
            onToggleGridView = {},
            onSelectFolder = {},
            onCreateFolder = {},
            onImportFileUri = {},
            onToggleSelection = {},
            onClearSelection = {},
            onShareSelected = {},
            onMergeSelected = {},
            onDeleteSelected = {},
            onMoveSelectedToFolder = {},
            onSwipeDelete = {},
            onOpenDocument = {},
            onDocumentMenuAction = { _, _ -> }
        )
    }
}
