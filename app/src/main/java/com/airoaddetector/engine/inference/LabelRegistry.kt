package com.airoaddetector.engine.inference

import android.content.Context
import com.airoaddetector.domain.model.CocoMappingConfig
import com.airoaddetector.domain.model.RoadObjectClass
import com.airoaddetector.domain.model.RoadTaxonomyConfig
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Loads and manages the configurable road object taxonomy (64 classes across 5 groups)
 * and maps pretrained COCO-80 class IDs to road categories when running standard YOLO weights.
 * Also supports loading custom-trained JSON taxonomies at runtime.
 */
class LabelRegistry(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private var taxonomy: RoadTaxonomyConfig? = null
    private var cocoMapping: CocoMappingConfig? = null
    private var classesByKey: Map<String, RoadObjectClass> = emptyMap()
    private var classesById: Map<Int, RoadObjectClass> = emptyMap()

    fun loadDefaults() {
        val taxonomyText = context.assets
            .open("labels/road_taxonomy_64.json")
            .bufferedReader()
            .use { it.readText() }
        val loadedTaxonomy = json.decodeFromString<RoadTaxonomyConfig>(taxonomyText)
        applyTaxonomy(loadedTaxonomy)

        val cocoText = context.assets
            .open("labels/coco80_to_road_map.json")
            .bufferedReader()
            .use { it.readText() }
        cocoMapping = json.decodeFromString<CocoMappingConfig>(cocoText)
    }

    fun loadCustomTaxonomy(file: File): Result<RoadTaxonomyConfig> = runCatching {
        val custom = json.decodeFromString<RoadTaxonomyConfig>(file.readText())
        applyTaxonomy(custom)
        custom
    }

    private fun applyTaxonomy(config: RoadTaxonomyConfig) {
        taxonomy = config
        classesByKey = config.classes.associateBy { it.key }
        classesById = config.classes.associateBy { it.id }
    }

    fun getAllClasses(): List<RoadObjectClass> = taxonomy?.classes.orEmpty()

    fun getDatasetName(): String = taxonomy?.datasetName ?: "Unloaded"

    fun resolveCustomClass(classId: Int): RoadObjectClass? = classesById[classId]

    fun resolveCocoClass(cocoClassId: Int): RoadObjectClass? {
        val key = cocoMapping?.cocoToRoadKey?.get(cocoClassId.toString()) ?: return null
        return classesByKey[key]
    }
}
