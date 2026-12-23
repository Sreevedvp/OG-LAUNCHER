package app.oglauncher.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** What the person decides about their recorded history. */
class History @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val usage: UsageRepository,
    private val settings: SettingsRepository,
) {
    suspend fun deleteAll() {
        usage.forgetAll()
        DataCare.deleteCopy(context)
    }

    suspend fun prune() {
        val months = settings.settings.first().keepMonths
        if (months > 0) usage.prune(LocalDate.now().minusMonths(months.toLong()))
    }
}
