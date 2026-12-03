package com.simplelists.app.ui.lists

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.simplelists.app.LanguageManager
import com.simplelists.app.R
import com.simplelists.app.data.db.DbProvider
import com.simplelists.app.data.db.ItemEntity
import com.simplelists.app.data.db.ItemWithTags
import com.simplelists.app.data.db.ListTypeEntity
import com.simplelists.app.data.db.TabEntity
import com.simplelists.app.data.db.TagEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private data class ParsedListItem(val name: String, val description: String)

private fun parseClipboardLine(line: String): ParsedListItem? {
    val text = line.trim()
    if (text.isEmpty()) return null
    val descriptionStart = descriptionStartIndex(text)
    if (descriptionStart != null) {
        val name = text.substring(0, descriptionStart).trim()
        val description = text.substring(descriptionStart + 2, text.lastIndex).trim()
        if (name.isNotEmpty()) return ParsedListItem(name, description)
    }
    return ParsedListItem(text, "")
}

private fun descriptionStartIndex(text: String): Int? {
    if (!text.endsWith(")")) return null
    var depth = 0
    for (index in text.lastIndex downTo 0) {
        when (text[index]) {
            ')' -> depth++
            '(' -> {
                depth--
                if (depth == 0) {
                    return if (index > 0 && text[index - 1] == ' ') index - 1 else null
                }
            }
        }
    }
    return null
}

@OptIn(ExperimentalCoroutinesApi::class)
class ListsViewModel(app: Application) : AndroidViewModel(app) {

    private val db = DbProvider.get(app)

    val tabs: StateFlow<List<TabEntity>> = db.tabDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val showPrivateTabs = MutableStateFlow(false)

    val visibleTabs: StateFlow<List<TabEntity>> =
        combine(tabs, showPrivateTabs) { list, showPrivate ->
            if (showPrivate) list else list.filterNot { it.isPrivate }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allTags: StateFlow<List<TagEntity>> = db.tagDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val listTypes: StateFlow<List<ListTypeEntity>> = db.listTypeDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val selectedTabId = MutableStateFlow<Long?>(null)
    val selectedFilterTags = MutableStateFlow<Set<Long>>(emptySet())
    val searchQuery = MutableStateFlow("")

    val tabCounts: StateFlow<Map<Long, Int>> = db.tabDao().observeItemCounts()
        .map { list -> list.associate { it.tabId to it.count } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun consumeMessage() {
        _message.value = null
    }

    fun showMessage(text: String) {
        _message.value = text
    }

    fun importItems(text: String) = viewModelScope.launch {
        val tabId = selectedTabId.value
        if (tabId == null) {
            _message.value = localizedString(R.string.no_list_selected)
            return@launch
        }
        val parsedItems = text.lineSequence()
            .mapNotNull { parseClipboardLine(it) }
            .toList()
        if (parsedItems.isEmpty()) {
            _message.value = localizedString(R.string.no_valid_items)
            return@launch
        }
        val (imported, skipped) = db.withTransaction {
            var importedCount = 0
            var skippedCount = 0
            var position = db.itemDao().nextPosition(tabId) ?: 0
            parsedItems.forEach { parsed ->
                val duplicate = db.itemDao().findIdByName(
                    tabId = tabId,
                    name = parsed.name,
                    excludeId = -1L
                )
                if (duplicate != null) {
                    skippedCount++
                } else {
                    db.itemDao().insert(
                        ItemEntity(
                            tabId = tabId,
                            name = parsed.name,
                            description = parsed.description,
                            createdAt = System.currentTimeMillis(),
                            position = position
                        )
                    )
                    position++
                    importedCount++
                }
            }
            importedCount to skippedCount
        }
        _message.value = buildImportMessage(imported, skipped)
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    init {
        viewModelScope.launch {
            combine(db.tabDao().observeAll(), showPrivateTabs) { list, showPrivate ->
                list to showPrivate
            }.collect { (list, showPrivate) ->
                val visible = if (showPrivate) list else list.filterNot { it.isPrivate }
                if (selectedTabId.value == null || visible.none { it.id == selectedTabId.value }) {
                    selectedTabId.value = visible.firstOrNull()?.id
                }
            }
        }
    }

    private val rawItems = selectedTabId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else db.itemDao().observeByTab(id)
    }

    val items: StateFlow<List<ItemWithTags>> =
        combine(rawItems, selectedFilterTags, searchQuery) { list, filter, query ->
            val byTag = if (filter.isEmpty()) list else list.filter { row ->
                row.tags.any { it.id in filter }
            }
            if (query.isBlank()) byTag
            else byTag.filter { row ->
                row.item.name.contains(query, ignoreCase = true) ||
                    row.item.description.contains(query, ignoreCase = true)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun selectTab(id: Long) {
        selectedTabId.value = id
        selectedFilterTags.value = emptySet()
        searchQuery.value = ""
    }

    fun toggleTagFilter(tagId: Long) {
        selectedFilterTags.value = selectedFilterTags.value.toMutableSet().apply {
            if (!add(tagId)) remove(tagId)
        }
    }

    fun clearFilter() {
        selectedFilterTags.value = emptySet()
    }

    fun clearSearch() {
        searchQuery.value = ""
    }

    fun addTab(name: String, type: ListTypeEntity?, isPrivate: Boolean) = viewModelScope.launch {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@launch
        val position = db.tabDao().nextPosition() ?: 0
        val newId = db.tabDao().insert(
            TabEntity(
                name = trimmed,
                position = position,
                type = type?.name,
                isPrivate = isPrivate
            )
        )
        if (!isPrivate || showPrivateTabs.value) {
            selectedTabId.value = newId
            selectedFilterTags.value = emptySet()
            searchQuery.value = ""
        }
    }

    fun updateTab(
        tab: TabEntity,
        newName: String,
        type: ListTypeEntity?,
        isPrivate: Boolean
    ) = viewModelScope.launch {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return@launch
        db.tabDao().update(tab.copy(name = trimmed, type = type?.name, isPrivate = isPrivate))
    }

    fun togglePrivateTabs() {
        showPrivateTabs.value = !showPrivateTabs.value
    }

    fun deleteTab(tab: TabEntity) = viewModelScope.launch {
        db.tabDao().delete(tab)
    }

    fun persistTabOrder(orderedIds: List<Long>) = viewModelScope.launch {
        db.tabDao().saveOrder(orderedIds)
    }

    fun saveItem(
        existing: ItemWithTags?,
        tabId: Long,
        name: String,
        description: String,
        tagIds: List<Long>
    ) = viewModelScope.launch {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return@launch
        val conflict = db.withTransaction {
            val duplicate = db.itemDao().findIdByName(
                tabId = tabId,
                name = trimmedName,
                excludeId = existing?.item?.id ?: -1L
            )
            if (duplicate != null) {
                true
            } else {
                if (existing == null) {
                    val position = db.itemDao().nextPosition(tabId) ?: 0
                    val id = db.itemDao().insert(
                        ItemEntity(
                            tabId = tabId,
                            name = trimmedName,
                            description = description.trim(),
                            createdAt = System.currentTimeMillis(),
                            position = position
                        )
                    )
                    db.itemDao().setTags(id, tagIds)
                } else {
                    db.itemDao().update(
                        existing.item.copy(name = trimmedName, description = description.trim())
                    )
                    db.itemDao().setTags(existing.item.id, tagIds)
                }
                false
            }
        }
        if (conflict) {
            _message.value = localizedString(
                R.string.duplicate_item,
                trimmedName
            )
        }
    }

    fun toggleItemDone(item: ItemEntity) = viewModelScope.launch {
        db.itemDao().update(item.copy(done = !item.done))
    }

    fun deleteItem(item: ItemEntity) = viewModelScope.launch {
        db.itemDao().delete(item)
    }

    fun persistOrder(orderedIds: List<Long>) = viewModelScope.launch {
        db.itemDao().saveOrder(orderedIds)
    }

    private fun localizedString(resId: Int, vararg formatArgs: Any): String =
        LanguageManager.wrapContext(getApplication()).getString(resId, *formatArgs)

    private fun buildImportMessage(imported: Int, skipped: Int): String {
        val resources = LanguageManager.wrapContext(getApplication()).resources
        val importedText = if (imported == 0) {
            resources.getString(R.string.import_none)
        } else {
            resources.getQuantityString(R.plurals.imported_items, imported, imported)
        }
        if (skipped == 0) return importedText
        val skippedText = resources.getQuantityString(
            R.plurals.skipped_duplicates,
            skipped,
            skipped
        )
        return resources.getString(R.string.import_summary, importedText, skippedText)
    }
}
