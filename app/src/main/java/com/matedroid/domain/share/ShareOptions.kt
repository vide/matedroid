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
    DRIVE, TRIP, YEAR, ALL_TIME, FILTERED,

    /** The totals and records of Stats for Nerds, for a year or for all time. */
    STATS;

    /**
     * A summary shows the car instead of a map. Most of a year happens around home, so its map
     * is a tangle that points there, and it would take hundreds of downloads to draw.
     */
    val isSummary: Boolean get() = this == YEAR || this == ALL_TIME || this == STATS
}

enum class ShareFormat(val widthPx: Int, val heightPx: Int, val ratio: String) {
    PORTRAIT(1080, 1350, "4:5"),
    SQUARE(1080, 1080, "1:1"),
    STORY(1080, 1920, "9:16"),
    LANDSCAPE(1920, 1080, "16:9")
}

/**
 * Everything that can be switched on or off in a share image, in the order it is offered.
 * The records carry the [sectionRes] they are listed under, as in Stats for Nerds.
 */
enum class ShareItem(
    @get:StringRes val labelRes: Int,
    private val onByDefault: Boolean = true,
    @get:StringRes val sectionRes: Int? = null
) {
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
    DRIVING_DAYS(R.string.stats_driving_days),
    ENERGY_ADDED(R.string.energy_added_header),
    COST_PER_KWH(R.string.share_item_cost_per_kwh),
    AC_DC(R.string.share_item_ac_dc),
    LONGEST_DRIVE(R.string.record_longest_drive, sectionRes = R.string.stats_category_drives),
    MOST_EFFICIENT(R.string.share_record_most_efficient, sectionRes = R.string.stats_category_drives),
    LONGEST_STREAK(R.string.record_longest_streak, sectionRes = R.string.stats_category_drives),
    BUSIEST_DAY(R.string.record_busiest_day, sectionRes = R.string.stats_category_drives),
    BIGGEST_GAIN(R.string.share_record_biggest_gain, sectionRes = R.string.stats_category_battery),
    BIGGEST_DRAIN(R.string.share_record_biggest_drain, sectionRes = R.string.stats_category_battery),
    BIGGEST_CHARGE(R.string.record_biggest_charge, sectionRes = R.string.stats_category_battery),
    PEAK_POWER(R.string.record_peak_power, sectionRes = R.string.stats_category_battery),
    MOST_EXPENSIVE(R.string.share_record_most_expensive, sectionRes = R.string.stats_category_battery),
    PRICIEST_KWH(R.string.share_record_priciest_kwh, sectionRes = R.string.stats_category_battery),
    HIGHEST_POINT(R.string.record_highest_point, sectionRes = R.string.stats_category_weather),
    MOST_CLIMBING(R.string.record_most_climbing, sectionRes = R.string.stats_category_weather),
    HOTTEST_DRIVE(R.string.record_hottest_drive, sectionRes = R.string.stats_category_weather),
    COLDEST_DRIVE(R.string.record_coldest_drive, sectionRes = R.string.stats_category_weather),
    HOTTEST_CHARGE(R.string.record_hottest_charge, sectionRes = R.string.stats_category_weather),
    COLDEST_CHARGE(R.string.record_coldest_charge, sectionRes = R.string.stats_category_weather),
    HOTTEST_CABIN(R.string.record_hottest_cabin, sectionRes = R.string.stats_category_weather),
    COLDEST_CABIN(R.string.record_coldest_cabin, sectionRes = R.string.stats_category_weather),
    LONGEST_RANGE(R.string.record_longest_range, sectionRes = R.string.stats_category_misc),
    NO_CHARGING(R.string.record_longest_no_charging, sectionRes = R.string.stats_category_misc),
    NO_DRIVING(R.string.record_longest_no_driving, sectionRes = R.string.stats_category_misc),
    MOST_DISTANCE_DAY(R.string.record_most_distance_day, sectionRes = R.string.stats_category_misc),
    CHART(R.string.share_item_chart),
    DATES(R.string.share_item_dates),
    PLACES(R.string.share_item_places),
    CAR(R.string.share_item_car),
    APP_NAME(R.string.share_item_app_name);

    /** Shown as a figure, as opposed to being the chart or part of the title or the map. */
    val isFigure: Boolean get() = this < CHART

    companion object {
        /** More than this and the figures leave no room for the map or the car. */
        const val MAX_FIGURES = 12

        private val STATS_DEFAULTS = setOf(
            DISTANCE, LONGEST_DRIVE, MOST_EFFICIENT, LONGEST_STREAK, BIGGEST_CHARGE, PEAK_POWER,
            HIGHEST_POINT, HOTTEST_DRIVE, COLDEST_DRIVE, MOST_DISTANCE_DAY, DATES, CAR, APP_NAME
        )

        fun defaultsFor(kind: ShareKind): Set<ShareItem> =
            if (kind == ShareKind.STATS) STATS_DEFAULTS else entries.filter { it.onByDefault }.toSet()
    }
}

data class ShareOptions(
    val format: ShareFormat = ShareFormat.PORTRAIT,
    val items: Set<ShareItem> = ShareItem.defaultsFor(ShareKind.DRIVE),
    val hideRouteEnds: Boolean = true
)

private val Context.shareDataStore: DataStore<Preferences> by preferencesDataStore(name = "share_image")

/**
 * Remembers the last options used, so sharing again takes one tap. The items are remembered for
 * each [ShareKind] apart: what someone leaves out of their year, they may want in a drive.
 */
@Singleton
class ShareOptionsStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val formatKey = stringPreferencesKey("format")
    private val hideEndsKey = booleanPreferencesKey("hide_route_ends")

    // Only what differs from the defaults is stored, so an item added in a later version
    // starts out the way that version intends.
    private fun changedKey(kind: ShareKind) = stringSetPreferencesKey("changed_items_${kind.name}")

    fun options(kind: ShareKind): Flow<ShareOptions> = context.shareDataStore.data.map { prefs ->
        val changed = prefs[changedKey(kind)].orEmpty()
        val defaults = ShareItem.defaultsFor(kind)
        ShareOptions(
            format = ShareFormat.entries.firstOrNull { it.name == prefs[formatKey] } ?: ShareFormat.PORTRAIT,
            items = ShareItem.entries.filter { (it in defaults) != (it.name in changed) }.toSet(),
            hideRouteEnds = prefs[hideEndsKey] ?: true
        )
    }

    suspend fun save(kind: ShareKind, options: ShareOptions) {
        val defaults = ShareItem.defaultsFor(kind)
        context.shareDataStore.edit { prefs ->
            prefs[formatKey] = options.format.name
            prefs[hideEndsKey] = options.hideRouteEnds
            prefs[changedKey(kind)] = ShareItem.entries
                .filter { (it in options.items) != (it in defaults) }
                .map { it.name }
                .toSet()
        }
    }
}
