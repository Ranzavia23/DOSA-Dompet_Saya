package id.dosa.app.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.repository.LedgerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CategoryItemUi(
    val category: Category,
    val isUsed: Boolean,
)

data class CategoryListUiState(
    val selectedType: CategoryType = CategoryType.EXPENSE,
    val activeCategories: List<CategoryItemUi> = emptyList(),
    val archivedCategories: List<CategoryItemUi> = emptyList(),
    val formError: String? = null,
    val actionMessage: String? = null,
)

class CategoryViewModel(
    private val repository: LedgerRepository,
) : ViewModel() {

    private val selectedType = MutableStateFlow(CategoryType.EXPENSE)
    private val formError = MutableStateFlow<String?>(null)
    private val actionMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<CategoryListUiState> = combine(
        repository.observeCategories(),
        repository.observeTransactions(),
        selectedType,
        combine(formError, actionMessage) { err, msg -> err to msg },
    ) { categories, transactions, typeFilter, feedback ->
        val usedCategoryIds = transactions.mapNotNull { it.categoryId }.toSet()
        val filtered = categories
            .filter { it.type == typeFilter }
            .map { CategoryItemUi(category = it, isUsed = it.id in usedCategoryIds) }

        CategoryListUiState(
            selectedType = typeFilter,
            activeCategories = filtered.filter { !it.category.archived },
            archivedCategories = filtered.filter { it.category.archived },
            formError = feedback.first,
            actionMessage = feedback.second,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CategoryListUiState(),
    )

    fun selectType(type: CategoryType) {
        selectedType.value = type
    }

    fun clearFormError() {
        formError.value = null
    }

    fun clearActionMessage() {
        actionMessage.value = null
    }

    fun createCategory(name: String, type: CategoryType, onSuccess: () -> Unit) {
        viewModelScope.launch {
            try {
                repository.createCategory(name = name, type = type)
                formError.value = null
                actionMessage.value = "Kategori ditambahkan"
                onSuccess()
            } catch (e: DomainValidationException) {
                formError.value = e.message ?: "Gagal menambahkan kategori"
            }
        }
    }

    fun updateCategory(id: String, name: String, type: CategoryType, onSuccess: () -> Unit) {
        viewModelScope.launch {
            try {
                repository.updateCategory(id = id, name = name, type = type)
                formError.value = null
                actionMessage.value = "Kategori diperbarui"
                onSuccess()
            } catch (e: DomainValidationException) {
                formError.value = e.message ?: "Gagal memperbarui kategori"
            }
        }
    }

    fun setArchived(id: String, archived: Boolean) {
        viewModelScope.launch {
            try {
                repository.setCategoryArchived(id = id, archived = archived)
                actionMessage.value = if (archived) "Kategori diarsipkan" else "Kategori diaktifkan kembali"
            } catch (e: DomainValidationException) {
                actionMessage.value = e.message ?: "Gagal mengubah status kategori"
            }
        }
    }

    fun deleteCategory(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteCategory(id)
                actionMessage.value = "Kategori dihapus"
            } catch (e: DomainValidationException) {
                actionMessage.value = e.message ?: "Kategori tidak dapat dihapus"
            }
        }
    }

    companion object {
        fun factory(repository: LedgerRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    CategoryViewModel(repository) as T
            }
    }
}
