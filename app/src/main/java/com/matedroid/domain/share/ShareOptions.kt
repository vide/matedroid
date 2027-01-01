package com.matedroid.domain.share

import android.content.Context
import androidx.annotation.Keep
import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.matedroid.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** What a share image is about. Kept by name: it travels in a navigation route. */
@Keep
enum class ShareKind {
    DRIVE, TRIP, YEAR, ALL_TIME, FILTERED;

    /**
     * A summary shows the car instead of a map. Most of a year happens around home, so its map
     * is a tangle that points there, and it would take hundreds of downloads to draw.
     */
    val isSummary: Boolean get() = this == YEAR || this == ALL_TIME
}

enum class ShareFormat(val widthPx: Int, val heightPx: Int, val ratio: String) {
    PORTRAIT(1080, 1350, "4:5"),
    SQUARE(1080, 1080, "1:1"),
    STORY(1080, 1920, "9:16"),
    LANDSCAPE(1920, 1080, "16:9")
}

/** Everything that can be switched on or off in a share image, in the order it is offered. */
enum class ShareItem(@get:StringRes val labelRes: Int, val onByDefault: Boolean = true) {
    DISTANCE(R.string.share_item_distance),
    DRIVES(R.string.share_item_drives),
    DURATION(R.string.share_item_duration),
    EFFICIENCY(R.string.share_item_efficiency),
    ENERGY(R.string.share_item_energy, onByDefault = false),
    DC_CHARGES(R.string.share_item_dc_charges),
    COUNTRIES(R.string.share_item_countries),
    BATTERY(R.string.share_item_battery),
    TOP_SPEED(R.string.share_item_top_speed, onByDefault = false),
    COST(R.string.share_item_cost, onByDefault = false),
    COST_PER_100(R.string.share_item_cost_per_100, onByDefault = false),
    CHART(R.string.share_item_chart),
    DATES(R.string.share_item_dates),
    PLACES(R.string.share_item_places),
    CAR(R.string.share_item_car),
    APP_NAME(R.string.share_item_app_name);

    /** Shown as a figure, as opposed to being the chart or part of the title or the map. */
    val isFigure: Boolean get() = this < CHART
}

data class ShareOptions(
    val format: ShareFormat = ShareFormat.PORTRAIT,
    val items: Set<ShareItem> = ShareItem.entries.filter { it.onByDefault }.toSet(),
    val hideRouteEnds: Boolean = true
)

private val Context.shareDataStore: DataStore<Preferences> by preferencesDataStore(name = "share_image")

/** Remembers the last options used, so sharing again takes one tap. */
@Singleton
class ShareOptionsStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val formatKey = stringPreferencesKey("format")
    private val hideEndsKey = booleanPreferencesKey("hide_route_ends")

    // Only what differs from the defaults is stored, so an item added in a later version
    // starts out the way that version intends.
    private val changedKey = stringSetPreferencesKey("changed_items")

    val options: Flow<ShareOptions> = context.shareDataStore.data.map { prefs ->
        val changed = prefs[changedKey].orEmpty()
        ShareOptions(
            format = ShareFormat.entries.firstOrNull { it.name == prefs[formatKey] } ?: ShareFormat.PORTRAIT,
            items = ShareItem.entries.filter { it.onByDefault != (it.name in changed) }.toSet(),
            hideRouteEnds = prefs[hideEndsKey] ?: true
        )
    }

    suspend fun save(options: ShareOptions) {
        context.shareDataStore.edit { prefs ->
            prefs[formatKey] = options.format.name
            prefs[hideEndsKey] = options.hideRouteEnds
            prefs[changedKey] = ShareItem.entries
                .filter { (it in options.items) != it.onByDefault }
                .map { it.name }
                .toSet()
        }
    }
}
