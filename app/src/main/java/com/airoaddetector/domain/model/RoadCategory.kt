package com.airoaddetector.domain.model

import kotlinx.serialization.Serializable

/**
 * High-level object groups with distinct visual color coding on the detection overlay.
 */
@Serializable
enum class CategoryGroup(
    val displayName: String,
    val colorArgb: Long
) {
    ROAD_USERS("Road Users", 0xFF00E5FF),             // Cyan
    VEHICLES("Vehicles", 0xFF4CAF50),                 // Emerald Green
    TRAFFIC_INFRASTRUCTURE("Traffic Infrastructure", 0xFFFFC107), // Amber
    ROAD_HAZARDS("Road Hazards & Obstacles", 0xFFFF5252),         // Alert Red
    OTHER_OBJECTS("Other Objects", 0xFFB388FF)        // Violet
}

/**
 * Counting dashboard buckets (Section 7).
 */
@Serializable
enum class CounterBucket(val displayName: String) {
    CARS("Cars"),
    MOTORCYCLES("Motorcycles"),
    BICYCLES("Bicycles"),
    PEDESTRIANS("Pedestrians"),
    VANS("Vans"),
    MPVS("MPVs"),
    SUVS("SUVs"),
    PICKUP_TRUCKS("Pickup Trucks"),
    LORRIES("Lorries"),
    BUSES("Buses"),
    OTHER_VEHICLES("Other Vehicles"),
    NONE("Non-Counted")
}

/**
 * Configurable road object class loaded from JSON taxonomy or custom model metadata.
 */
@Serializable
data class RoadObjectClass(
    val id: Int,
    val key: String,
    val label: String,
    val group: CategoryGroup,
    val counterBucket: CounterBucket = CounterBucket.NONE,
    val cocoSupported: Boolean = false,
    val enabled: Boolean = true
)

@Serializable
data class RoadTaxonomyConfig(
    val schemaVersion: String,
    val datasetName: String,
    val description: String,
    val classes: List<RoadObjectClass>
)

@Serializable
data class CocoMappingConfig(
    val description: String,
    val cocoToRoadKey: Map<String, String>
)
