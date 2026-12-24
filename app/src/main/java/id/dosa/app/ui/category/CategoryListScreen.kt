package id.dosa.app.ui.category

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.EmptyStateSection
import id.dosa.app.ui.components.LedgerSurfaceGroup
import id.dosa.app.ui.components.SegmentedControl
import id.dosa.app.ui.theme.LocalDosaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryListScreen(
    viewModel: CategoryViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val extended = LocalDosaColors.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<CategoryItemUi?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<CategoryItemUi?>(null) }

    LaunchedEffect(state.actionMessage) {
        val msg = state.actionMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Kategori",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    viewModel.clearFormError()
                    showCreateDialog = true
                },
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah kategori")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "type_selector") {
                SegmentedControl(
                    options = listOf(CategoryType.EXPENSE, CategoryType.INCOME),
                    selectedOption = state.selectedType,
                    optionLabel = { it.label },
                    onSelect = { viewModel.selectType(it) },
                )
            }

            item(key = "active_categories") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Aktif",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.activeCategories.isEmpty()) {
                        EmptyStateSection(
                            title = "Belum ada kategori ${state.selectedType.label.lowercase()}",
                            description = "Tambahkan kategori untuk mengelompokkan catatan transaksi dan diagram di Beranda.",
                            actionLabel = "Tambah Kategori",
                            onAction = {
                                viewModel.clearFormError()
                                showCreateDialog = true
                            },
                        )
                    } else {
                        LedgerSurfaceGroup {
                            state.activeCategories.forEachIndexed { index, item ->
                                CategoryManageRow(
                                    item = item,
                                    onEdit = {
                                        viewModel.clearFormError()
                                        editingItem = item
                                    },
                                    onToggleArchive = {
                                        viewModel.setArchived(item.category.id, archived = true)
                                    },
                                    onDelete = { pendingDeleteItem = item },
                                )
                                if (index < state.activeCategories.lastIndex) {
                                    HorizontalDivider(
                                        color = extended.hairline,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.archivedCategories.isNotEmpty()) {
                item(key = "archived_categories") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Diarsipkan",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LedgerSurfaceGroup {
                            state.archivedCategories.forEachIndexed { index, item ->
                                CategoryManageRow(
                                    item = item,
                                    onEdit = {
                                        viewModel.clearFormError()
                                        editingItem = item
                                    },
                                    onToggleArchive = {
                                        viewModel.setArchived(item.category.id, archived = false)
                                    },
                                    onDelete = { pendingDeleteItem = item },
                                )
                                if (index < state.archivedCategories.lastIndex) {
                                    HorizontalDivider(
                                        color = extended.hairline,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CategoryEditorDialog(
            title = "Tambah Kategori",
            initialName = "",
            initialType = state.selectedType,
            canChangeType = true,
            errorMessage = state.formError,
            onDismiss = {
                viewModel.clearFormError()
                showCreateDialog = false
            },
            onConfirm = { name, type ->
                viewModel.createCategory(
                    name = name,
                    type = type,
                    onSuccess = { showCreateDialog = false },
                )
            },
        )
    }

    val toEdit = editingItem
    if (toEdit != null) {
        CategoryEditorDialog(
            title = "Edit Kategori",
            initialName = toEdit.category.name,
            initialType = toEdit.category.type,
            canChangeType = !toEdit.isUsed,
            errorMessage = state.formError,
            onDismiss = {
                viewModel.clearFormError()
                editingItem = null
            },
            onConfirm = { name, type ->
                viewModel.updateCategory(
                    id = toEdit.category.id,
                    name = name,
                    type = type,
                    onSuccess = { editingItem = null },
                )
            },
        )
    }

    val toDelete = pendingDeleteItem
    if (toDelete != null) {
        ConfirmActionDialog(
            title = "Hapus kategori?",
            message = "Kategori \"${toDelete.category.name}\" belum pernah dipakai transaksi dan akan dihapus permanen.",
            confirmText = "Hapus",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteCategory(toDelete.category.id)
                pendingDeleteItem = null
            },
            onDismiss = { pendingDeleteItem = null },
        )
    }
}

@Composable
private fun CategoryManageRow(
    item: CategoryItemUi,
    onEdit: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
    ) {
        Text(
            text = item.category.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (item.isUsed) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Sudah dipakai transaksi (hanya bisa diarsipkan)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onEdit) {
                Text("Edit")
            }
            TextButton(onClick = onToggleArchive) {
                Text(if (item.category.archived) "Aktifkan" else "Arsipkan")
            }
            if (!item.isUsed) {
                TextButton(onClick = onDelete) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun CategoryEditorDialog(
    title: String,
    initialName: String,
    initialType: CategoryType,
    canChangeType: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, type: CategoryType) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedType by remember(initialType) { mutableStateOf(initialType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Kategori") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Tipe Kategori",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryType.entries.forEach { categoryType ->
                        FilterChip(
                            selected = selectedType == categoryType,
                            enabled = canChangeType,
                            onClick = { selectedType = categoryType },
                            shape = RoundedCornerShape(10.dp),
                            label = { Text(categoryType.label) },
                        )
                    }
                }

                if (!canChangeType) {
                    Text(
                        text = "Tipe tidak dapat diubah karena kategori sudah dipakai transaksi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, selectedType) }) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}
