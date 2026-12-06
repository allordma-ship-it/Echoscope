package com.sonopulse.echoguide.core.data

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Writes that must finish even when the screen that started them closes (a tick right before the
 * dialog is dismissed): DataStore edits are short and idempotent.
 */
internal object PersistenceScope : CoroutineScope by CoroutineScope(
    SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, err ->
        Log.w("PersistenceScope", "Checklist persistence write failed", err)
    }
)

/**
 * A view's or a valve's checklist, persisted in DataStore: ticks survive tab switches, closing the
 * dialog and app restarts. Item keys are stored as "[prefix][item]".
 */
@Stable
class ChecklistState internal constructor(
    private val prefix: String,
    private val stored: Set<String>,
    private val repository: SettingsRepository
) {
    fun isChecked(item: String): Boolean = "$prefix$item" in stored

    /** Number of ticked items of this checklist. */
    val checkedCount: Int get() = stored.count { it.startsWith(prefix) }

    fun setChecked(item: String, checked: Boolean) {
        PersistenceScope.launch { repository.setChecked("$prefix$item", checked) }
    }

    /** Unticks every item of this checklist (other views / valves keep theirs). */
    fun reset() {
        PersistenceScope.launch { repository.clearChecklist(prefix) }
    }
}

/** Checklist keys: one namespace per view ("view:<id>#") and per valve ("valve:<id>#"). */
object ChecklistKeys {
    fun view(viewId: String) = "view:$viewId#"
    fun valve(valveId: String) = "valve:$valveId#"
}

/** Shared [SettingsRepository] provided at the app root to avoid per-screen instantiation. */
val LocalSettingsRepository = staticCompositionLocalOf<SettingsRepository?> { null }

@Composable
fun rememberChecklist(prefix: String): ChecklistState {
    val context = LocalContext.current
    val repository = LocalSettingsRepository.current ?: remember(context) { SettingsRepository(context) }
    val stored by repository.checklist.collectAsStateWithLifecycle(initialValue = emptySet())
    return remember(prefix, stored, repository) { ChecklistState(prefix, stored, repository) }
}
