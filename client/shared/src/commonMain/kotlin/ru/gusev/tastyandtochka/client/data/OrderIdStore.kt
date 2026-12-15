package ru.gusev.tastyandtochka.client.data

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val KEY = "order_ids"
private const val MAX_STORED = 30

/**
 * The backend has no "list my orders" call and no accounts, so the app remembers the ids of orders
 * it placed (newest first) in platform storage: SharedPreferences on Android, UserDefaults on iOS.
 */
class OrderIdStore(
    private val settings: Settings = Settings(),
) {
    private val mutableIds = MutableStateFlow(read())
    val ids: StateFlow<List<String>> = mutableIds.asStateFlow()

    fun add(id: String) = write((listOf(id) + mutableIds.value.filter { it != id }).take(MAX_STORED))

    fun remove(id: String) = write(mutableIds.value.filter { it != id })

    private fun read(): List<String> = settings.getString(KEY, "").split(',').filter { it.isNotBlank() }

    private fun write(ids: List<String>) {
        settings.putString(KEY, ids.joinToString(","))
        mutableIds.value = ids
    }
}
