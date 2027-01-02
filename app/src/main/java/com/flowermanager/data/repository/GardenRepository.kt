package com.flowermanager.data.repository

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import com.flowermanager.data.db.GardenDatabase
import com.flowermanager.data.db.PhotoInsertInput
import com.flowermanager.data.media.MediaStoreManager
import com.flowermanager.domain.CareLog
import com.flowermanager.domain.DateUtils
import com.flowermanager.domain.Fertilizer
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSettings
import com.flowermanager.domain.GardenSnapshot
import com.flowermanager.domain.Photo
import com.flowermanager.domain.Plant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

data class DraftPhotoItem(
    val id: String,
    val file: File,
    val isPng: Boolean = false,
    val stage: String = "",
    val caption: String = "",
    val isMatted: Boolean = false,
)

class GardenRepository(
    val database: GardenDatabase,
    val mediaStore: MediaStoreManager,
    loadEagerly: Boolean = true,
) {
    private val aspectRatioCache = ConcurrentHashMap<String, Float>()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _snapshot = MutableStateFlow(
        if (loadEagerly) loadSnapshotSync() else GardenSnapshot(isLoaded = false),
    )
    val snapshot: StateFlow<GardenSnapshot> = _snapshot.asStateFlow()

    init {
        if (!loadEagerly) {
            ioScope.launch {
                _snapshot.value = loadSnapshotSync()
            }
        }
    }

    private fun loadSnapshotSync(): GardenSnapshot {
        val plants = database.listPlants()
        val careLogs = database.listCareLogs()
        val photos = database.listPhotos()
        val fertilizers = database.listFertilizers()
        val settings = database.getSettings()

        val diskImages = mediaStore.imagesDir.listFiles()
            ?.asSequence()
            ?.filter { it.isFile && !it.name.startsWith(".") }
            ?.associateBy { "images/${it.name}" }
            .orEmpty()

        val ratios = HashMap<String, Float>(photos.size)
        for (photo in photos) {
            val file = diskImages[photo.filePath] ?: continue
            val ratio = aspectRatioCache.getOrPut(photo.filePath) {
                mediaStore.readClampedAspectRatio(file)
            }
            ratios[photo.filePath] = ratio
        }

        return GardenSnapshot(
            plants = plants,
            careLogs = careLogs,
            photos = photos,
            fertilizers = fertilizers,
            settings = settings,
            imageAspectRatios = ratios,
            existingImages = diskImages.keys,
            isLoaded = true,
        )
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        aspectRatioCache.clear()
        _snapshot.value = loadSnapshotSync()
    }

    suspend fun createPlant(
        name: String,
        species: String,
        purchaseDate: String?,
        source: String,
        initialState: String,
        location: String,
        notes: String,
        healthStatus: String = GardenConstants.HEALTH_HEALTHY,
        draftPhotos: List<DraftPhotoItem> = emptyList(),
    ): Plant = withContext(Dispatchers.IO) {
        val trimmedName = name.trim()
        require(trimmedName.isNotEmpty()) { "植物名称不能为空" }
        val now = DateUtils.nowIsoTimestamp()
        val resolvedPurchase = purchaseDate?.takeIf { it.isNotBlank() } ?: DateUtils.formatDate(LocalDate.now())

        val created = database.createPlant(
            Plant(
                name = trimmedName,
                species = species.trim(),
                purchaseDate = resolvedPurchase,
                healthStatus = healthStatus.ifBlank { GardenConstants.HEALTH_HEALTHY },
                source = source.trim(),
                initialState = initialState.trim(),
                location = location.trim(),
                notes = notes.trim(),
                createdAt = now,
                updatedAt = now,
            ),
        )

        if (draftPhotos.isNotEmpty()) {
            savePhotosForPlantInternal(created.id, draftPhotos)
        }
        _snapshot.value = loadSnapshotSync()
        created
    }

    suspend fun updatePlant(
        id: Long,
        transform: (Plant) -> Plant,
    ): Plant = withContext(Dispatchers.IO) {
        val current = database.getPlant(id) ?: throw IllegalArgumentException("植物不存在")
        val updated = transform(current).copy(
            id = id,
            updatedAt = DateUtils.nowIsoTimestamp(),
        )
        require(updated.name.trim().isNotEmpty()) { "植物名称不能为空" }
        val saved = database.updatePlant(id, updated) ?: throw IllegalArgumentException("植物不存在")
        _snapshot.value = loadSnapshotSync()
        saved
    }

    suspend fun setCoverPhoto(plantId: Long, photoId: Long?) = withContext(Dispatchers.IO) {
        val current = database.getPlant(plantId) ?: return@withContext
        database.updatePlant(
            plantId,
            current.copy(
                coverPhotoId = photoId,
                updatedAt = DateUtils.nowIsoTimestamp(),
            ),
        )
        _snapshot.value = loadSnapshotSync()
    }

    suspend fun deletePlant(id: Long) = withContext(Dispatchers.IO) {
        val paths = database.deletePlant(id)
        paths.forEach(mediaStore::deleteRelativeFile)
        _snapshot.value = loadSnapshotSync()
    }

    suspend fun deleteAllPlants() = withContext(Dispatchers.IO) {
        val paths = database.deleteAllPlants()
        paths.forEach(mediaStore::deleteRelativeFile)
        _snapshot.value = loadSnapshotSync()
    }

    suspend fun logCare(
        plantIds: List<Long>,
        careType: String,
        date: LocalDate = LocalDate.now(),
        notes: String = "",
        fertilizerTypes: List<String> = emptyList(),
    ): List<CareLog> = withContext(Dispatchers.IO) {
        require(plantIds.isNotEmpty()) { "请至少选择一盆植物" }
        val now = DateUtils.nowIsoTimestamp()
        val dateStr = DateUtils.formatDate(date)
        val intervalDays = if (careType == GardenConstants.CARE_FERTILIZE) {
            GardenConstants.FERTILIZE_INTERVAL_DAYS
        } else {
            GardenConstants.WATER_INTERVAL_DAYS
        }
        val nextDateIso = DateUtils.addDaysReminderIso(date, intervalDays)
        val cleanedFertTypes = fertilizerTypes.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val logs = database.createCareLogs(
            plantIds = plantIds,
            careType = careType,
            date = dateStr,
            notes = notes.trim(),
            fertilizerTypes = cleanedFertTypes,
            createdAt = now,
            nextReminderDate = nextDateIso,
            nowIso = now,
        )
        _snapshot.value = loadSnapshotSync()
        logs
    }

    suspend fun deleteCareLog(id: Long) = withContext(Dispatchers.IO) {
        database.deleteCareLog(id)
        _snapshot.value = loadSnapshotSync()
    }

    suspend fun addPhotos(plantId: Long, draftPhotos: List<DraftPhotoItem>): List<Photo> =
        withContext(Dispatchers.IO) {
            val saved = savePhotosForPlantInternal(plantId, draftPhotos)
            _snapshot.value = loadSnapshotSync()
            saved
        }

    private fun savePhotosForPlantInternal(
        plantId: Long,
        draftPhotos: List<DraftPhotoItem>,
    ): List<Photo> {
        val now = DateUtils.nowIsoTimestamp()
        val today = DateUtils.formatDate(LocalDate.now())
        val savedPaths = mutableListOf<String>()
        return try {
            val inputs = draftPhotos.map { draft ->
                val relPath = mediaStore.importFileToImages(
                    sourceFile = draft.file,
                    prefix = "plant_${plantId}",
                    keepPng = draft.isPng,
                )
                savedPaths += relPath
                PhotoInsertInput(
                    filePath = relPath,
                    caption = draft.caption.trim(),
                    stage = draft.stage.trim(),
                    takenAt = today,
                    createdAt = now,
                )
            }
            database.createPhotos(plantId, inputs)
        } catch (t: Throwable) {
            savedPaths.forEach(mediaStore::deleteRelativeFile)
            throw t
        }
    }

    suspend fun deletePhoto(id: Long) = withContext(Dispatchers.IO) {
        val path = database.deletePhoto(id)
        mediaStore.deleteRelativeFile(path)
        _snapshot.value = loadSnapshotSync()
    }

    suspend fun addFertilizer(
        name: String,
        tags: List<String> = emptyList(),
        dilutionRatio: String = "",
        notes: String = "",
        draftPhoto: DraftPhotoItem? = null,
    ): Fertilizer = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "肥料名称不能为空" }
        val existing = database.listFertilizers()
        require(existing.none { it.name == trimmed }) { "该肥料已存在" }

        val cleanedTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val photoPath = draftPhoto?.let {
            mediaStore.importFileToImages(
                sourceFile = it.file,
                prefix = "fertilizer",
                keepPng = it.isPng,
            )
        }
        val created = try {
            database.createFertilizer(
                name = trimmed,
                photoPath = photoPath,
                tags = cleanedTags,
                dilutionRatio = dilutionRatio.trim(),
                notes = notes.trim(),
                createdAt = DateUtils.nowIsoTimestamp(),
            )
        } catch (t: Throwable) {
            mediaStore.deleteRelativeFile(photoPath)
            throw t
        }
        _snapshot.value = loadSnapshotSync()
        created
    }

    suspend fun updateFertilizer(
        id: Long,
        name: String,
        tags: List<String> = emptyList(),
        dilutionRatio: String = "",
        notes: String = "",
        draftPhoto: DraftPhotoItem? = null,
        removeExistingPhoto: Boolean = false,
    ): Fertilizer = withContext(Dispatchers.IO) {
        val current = database.getFertilizer(id) ?: throw IllegalArgumentException("肥料不存在")
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "肥料名称不能为空" }
        val existing = database.listFertilizers()
        require(existing.none { it.id != id && it.name == trimmed }) { "该肥料已存在" }

        val cleanedTags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val importedPath = draftPhoto?.let {
            mediaStore.importFileToImages(
                sourceFile = it.file,
                prefix = "fertilizer",
                keepPng = it.isPng,
            )
        }
        val nextPhotoPath = when {
            importedPath != null -> importedPath
            removeExistingPhoto -> null
            else -> current.photoPath
        }
        val updated = try {
            database.updateFertilizer(
                id = id,
                name = trimmed,
                photoPath = nextPhotoPath,
                tags = cleanedTags,
                dilutionRatio = dilutionRatio.trim(),
                notes = notes.trim(),
            ) ?: throw IllegalArgumentException("肥料不存在")
        } catch (t: Throwable) {
            mediaStore.deleteRelativeFile(importedPath)
            throw t
        }
        if (current.photoPath != null && current.photoPath != nextPhotoPath) {
            mediaStore.deleteRelativeFile(current.photoPath)
        }
        _snapshot.value = loadSnapshotSync()
        updated
    }

    suspend fun deleteFertilizer(id: Long) = withContext(Dispatchers.IO) {
        val path = database.deleteFertilizer(id)
        mediaStore.deleteRelativeFile(path)
        _snapshot.value = loadSnapshotSync()
    }

    suspend fun savePhotoStages(stages: List<String>): GardenSettings = withContext(Dispatchers.IO) {
        val cleaned = stages.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        require(cleaned.isNotEmpty()) { "至少保留一个标签" }
        val updated = database.updatePhotoStages(cleaned)
        _snapshot.value = loadSnapshotSync()
        updated
    }

    suspend fun prepareDraftFromUri(
        contentResolver: ContentResolver,
        cacheDir: File,
        uri: Uri,
        defaultStage: String = "",
    ): DraftPhotoItem = withContext(Dispatchers.IO) {
        val bitmap = mediaStore.decodeOrientedBitmap(contentResolver, uri)
        try {
            val file = mediaStore.saveDraftBitmap(cacheDir, bitmap, asPng = false)
            DraftPhotoItem(
                id = "draft_${System.nanoTime()}",
                file = file,
                isPng = false,
                stage = defaultStage,
            )
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun prepareDraftFromFile(
        cacheDir: File,
        sourceFile: File,
        defaultStage: String = "",
    ): DraftPhotoItem = withContext(Dispatchers.IO) {
        val bitmap = mediaStore.decodeFileBitmap(sourceFile)
        try {
            val file = mediaStore.saveDraftBitmap(cacheDir, bitmap, asPng = false)
            DraftPhotoItem(
                id = "draft_${System.nanoTime()}",
                file = file,
                isPng = false,
                stage = defaultStage,
            )
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun replaceDraftWithBitmap(
        cacheDir: File,
        draft: DraftPhotoItem,
        bitmap: Bitmap,
        asPng: Boolean,
        isMatted: Boolean,
    ): DraftPhotoItem = withContext(Dispatchers.IO) {
        val file = mediaStore.saveDraftBitmap(cacheDir, bitmap, asPng = asPng)
        draft.copy(file = file, isPng = asPng, isMatted = isMatted)
    }
}
