package com.matedroid.domain.share

import com.matedroid.data.api.models.Units
import com.matedroid.data.local.entity.ChargeSummary
import com.matedroid.data.local.entity.DriveSummary
import com.matedroid.util.parseIsoDate
import java.time.LocalDate

/** The figures behind a share image. Null where there is nothing to show. */
data class ShareContent(
    val kind: ShareKind,
    val drives: List<DriveSummary>,
    val year: Int? = null,
    /** The name the user gave a trip. */
    val customName: String? = null,
    val carModel: String? = null,
    val units: Units? = null,
    val currencySymbol: String = "€",
    val distance: Double,
    val durationMin: Int,
    val energyKwh: Double?,
    val efficiency: Double?,
    val topSpeed: Int?,
    val batteryStart: Int?,
    val batteryEnd: Int?,
    val cost: Double?,
    val dcCharges: Int?,
    val countries: Int?,
    val firstDay: LocalDate?,
    val lastDay: LocalDate?,
    /** What only Stats for Nerds knows, already formatted. Empty for the other kinds. */
    val stats: Map<ShareItem, String> = emptyMap()
) {
    val costPer100: Double? get() = cost?.takeIf { distance > 0 }?.let { it / distance * 100 }

    /** The options worth offering: a switch for a figure that does not exist would do nothing. */
    val availableItems: Set<ShareItem>
        get() = ShareItem.entries.filter { item ->
            when (item) {
                ShareItem.DISTANCE, ShareItem.DURATION, ShareItem.APP_NAME -> true
                ShareItem.PLACES -> !kind.isSummary
                ShareItem.DRIVES -> kind != ShareKind.DRIVE
                ShareItem.EFFICIENCY -> efficiency != null
                ShareItem.ENERGY -> energyKwh != null
                ShareItem.DC_CHARGES -> dcCharges != null
                ShareItem.COUNTRIES -> countries != null
                ShareItem.BATTERY -> batteryStart != null && batteryEnd != null
                ShareItem.TOP_SPEED -> topSpeed != null
                ShareItem.COST, ShareItem.COST_PER_100 -> cost != null && distance > 0
                ShareItem.DATES -> firstDay != null
                ShareItem.CAR -> carModel != null
                else -> item in stats
            }
        }.toSet()

    companion object {
        /**
         * [charges] is null when the charges do not belong to exactly these drives — a single
         * drive, or a list filtered by distance — since their cost would then be misleading.
         */
        fun from(
            kind: ShareKind,
            drives: List<DriveSummary>,
            charges: List<ChargeSummary>?,
            dcChargeIds: Set<Int>,
            countries: Int?,
            year: Int? = null,
            customName: String? = null,
            carModel: String? = null,
            units: Units? = null,
            currencySymbol: String = "€",
            stats: Map<ShareItem, String> = emptyMap()
        ): ShareContent {
            val sorted = drives.sortedBy { it.startDate }
            val distance = sorted.sumOf { it.distance }
            // Same formula as Stats: the two screens must not disagree about the same year.
            val energy = sorted.mapNotNull { it.energyConsumed }.sum().takeIf { it > 0 }
            val single = kind == ShareKind.DRIVE || kind == ShareKind.TRIP
            return ShareContent(
                kind = kind,
                drives = sorted,
                year = year,
                customName = customName?.takeIf { it.isNotBlank() },
                carModel = carModel,
                units = units,
                currencySymbol = currencySymbol,
                distance = distance,
                durationMin = sorted.sumOf { it.durationMin },
                energyKwh = energy,
                efficiency = energy?.takeIf { distance > 0 }?.let { it * 1000 / distance },
                topSpeed = sorted.maxOfOrNull { it.speedMax }?.takeIf { it > 0 },
                batteryStart = sorted.firstOrNull()?.startBatteryLevel?.takeIf { single && it > 0 },
                batteryEnd = sorted.lastOrNull()?.endBatteryLevel?.takeIf { single },
                cost = charges?.mapNotNull { it.cost }?.sum()?.takeIf { it > 0 },
                dcCharges = charges?.count { it.chargeId in dcChargeIds }?.takeIf { it > 0 },
                countries = countries?.takeIf { it > 0 && kind != ShareKind.DRIVE },
                firstDay = parseIsoDate(sorted.firstOrNull()?.startDate),
                lastDay = parseIsoDate(sorted.lastOrNull()?.startDate),
                stats = stats
            )
        }
    }
}
