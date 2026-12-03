package com.simplelists.app.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.simplelists.app.LanguageManager
import com.simplelists.app.R
import com.simplelists.app.data.db.DbProvider
import com.simplelists.app.data.db.ListTypeEntity
import com.simplelists.app.data.db.TagEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private fun isValidSearchUrl(url: String): Boolean =
    url.contains("{query}", ignoreCase = true) &&
        (url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true))

class SettingsViewModel(app: Application) : AndroidViewModel(app) {

    private val db = DbProvider.get(app)

    val tags: StateFlow<List<TagEntity>> = db.tagDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val listTypes: StateFlow<List<ListTypeEntity>> = db.listTypeDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun addTag(name: String) = viewModelScope.launch {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return@launch
        if (db.tagDao().findByName(trimmed) != null) {
            _message.value = localizedString(R.string.tag_exists)
            return@launch
        }
        db.tagDao().insert(TagEntity(name = trimmed))
    }

    fun renameTag(tag: TagEntity, newName: String) = viewModelScope.launch {
        val trimmed = newName.trim()
        if (trimmed.isEmpty() || trimmed == tag.name) return@launch
        if (db.tagDao().findByName(trimmed) != null) {
            _message.value = localizedString(R.string.tag_exists)
            return@launch
        }
        db.tagDao().update(tag.copy(name = trimmed))
    }

    fun deleteTag(tag: TagEntity) = viewModelScope.launch {
        db.tagDao().delete(tag)
        _message.value = localizedString(R.string.tag_deleted, tag.name)
    }

    fun addListType(name: String, description: String, searchUrl: String) = viewModelScope.launch {
        val trimmedName = name.trim()
        val trimmedUrl = searchUrl.trim()
        if (trimmedName.isEmpty() || !isValidSearchUrl(trimmedUrl)) {
            _message.value = localizedString(R.string.list_type_invalid)
            return@launch
        }
        if (db.listTypeDao().findByName(trimmedName) != null) {
            _message.value = localizedString(R.string.list_type_exists)
            return@launch
        }
        db.listTypeDao().insert(
            ListTypeEntity(
                name = trimmedName,
                description = description.trim(),
                searchUrl = trimmedUrl
            )
        )
    }

    fun updateListType(
        type: ListTypeEntity,
        newName: String,
        newDescription: String,
        newSearchUrl: String
    ) = viewModelScope.launch {
        val trimmedName = newName.trim()
        val trimmedUrl = newSearchUrl.trim()
        if (trimmedName.isEmpty() || !isValidSearchUrl(trimmedUrl)) {
            _message.value = localizedString(R.string.list_type_invalid)
            return@launch
        }
        val existing = db.listTypeDao().findByName(trimmedName)
        if (existing != null && existing.id != type.id) {
            _message.value = localizedString(R.string.list_type_exists)
            return@launch
        }
        db.withTransaction {
            db.listTypeDao().update(
                type.copy(
                    name = trimmedName,
                    description = newDescription.trim(),
                    searchUrl = trimmedUrl
                )
            )
            if (trimmedName != type.name) {
                db.tabDao().renameType(type.name, trimmedName)
            }
        }
    }

    fun deleteListType(type: ListTypeEntity) = viewModelScope.launch {
        db.withTransaction {
            db.tabDao().clearType(type.name)
            db.listTypeDao().delete(type)
        }
        _message.value = localizedString(R.string.list_type_deleted, type.name)
    }

    fun consumeMessage() {
        _message.value = null
    }

    private fun localizedString(resId: Int, vararg formatArgs: Any): String =
        LanguageManager.wrapContext(getApplication()).getString(resId, *formatArgs)
}
