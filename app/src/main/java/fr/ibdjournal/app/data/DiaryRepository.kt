package fr.ibdjournal.app.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.ibdjournal.app.data.local.toMeal
import fr.ibdjournal.app.data.local.toMealEntity
import fr.ibdjournal.app.data.local.toProduct
import fr.ibdjournal.app.data.local.toProductEntity
import fr.ibdjournal.app.data.local.toStool
import fr.ibdjournal.app.data.local.toStoolEntity
import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.Product
import fr.ibdjournal.app.data.model.ProductLookup
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.data.remote.OpenFoodFactsApi
import fr.ibdjournal.app.security.Vault
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** Deleted meal with its photo, still encrypted, kept in memory while the deletion can be undone. */
class DeletedMeal(val meal: Meal, val encryptedPhoto: ByteArray?)

@Singleton
class DiaryRepository @Inject constructor(
    private val vault: Vault,
    private val api: OpenFoodFactsApi,
    @ApplicationContext private val context: Context,
) {
    private val mealDao get() = vault.requireDatabase().mealDao()
    private val stoolDao get() = vault.requireDatabase().stoolDao()
    private val productDao get() = vault.requireDatabase().productDao()

    // --- Reading ---

    fun observeMeals(from: LocalDate, to: LocalDate): Flow<List<Meal>> =
        vault.observe { it.mealDao().observeBetween(from.toEpochDays(), to.toEpochDays()) }
            .map { list -> list.map { it.toMeal() } }

    fun observeStools(from: LocalDate, to: LocalDate): Flow<List<Stool>> =
        vault.observe { it.stoolDao().observeBetween(from.toEpochDays(), to.toEpochDays()) }
            .map { list -> list.map { it.toStool() } }

    fun observeAllStools(): Flow<List<Stool>> =
        vault.observe { it.stoolDao().observeAll() }.map { list -> list.map { it.toStool() } }

    // --- Meals ---

    suspend fun saveMeal(meal: Meal) = mealDao.upsert(meal.toMealEntity())

    /** Deletes the meal and its photo; the result is enough for [restoreMeal]. */
    suspend fun deleteMeal(meal: Meal): DeletedMeal {
        val photo = meal.photoUri?.let { path ->
            withContext(Dispatchers.IO) { runCatching { File(context.filesDir, path).readBytes() }.getOrNull() }
        }
        meal.photoUri?.let { deletePhoto(it) }
        mealDao.delete(meal.toMealEntity())
        return DeletedMeal(meal, photo)
    }

    suspend fun restoreMeal(deleted: DeletedMeal) {
        val path = deleted.meal.photoUri
        if (path != null && deleted.encryptedPhoto != null) {
            withContext(Dispatchers.IO) {
                runCatching { File(context.filesDir, path).writeBytes(deleted.encryptedPhoto) }
            }
        }
        mealDao.upsert(deleted.meal.toMealEntity())
    }

    // --- Photos (copied into the app's internal storage, encrypted) ---

    /** Copies a chosen photo, reduced and encrypted, into internal storage and returns its relative path. */
    suspend fun importPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            // A format this phone cannot read is kept as is.
            val plain = reducedPhoto(uri)
                ?: context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext null
            val dir = File(context.filesDir, Vault.PHOTOS_DIR).apply { mkdirs() }
            val file = File(dir, "${UUID.randomUUID()}.jpg")
            file.writeBytes(vault.photos().encrypt(plain))
            file.relativeTo(context.filesDir).path
        }.getOrNull()
    }

    /**
     * The photo as a JPEG of at most [PHOTO_MAX_PIXELS] a side: a few hundred kilobytes instead of
     * several megabytes, on the phone and in backups. Written upright, without the details the
     * camera adds to it, such as the place. Null if it cannot be read.
     */
    private suspend fun reducedPhoto(uri: Uri): ByteArray? {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(PHOTO_MAX_PIXELS)
            .scale(Scale.FIT)
            // Never enlarged.
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
        val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return null
        val output = ByteArrayOutputStream()
        val written = image.toBitmap().compress(Bitmap.CompressFormat.JPEG, PHOTO_QUALITY, output)
        return if (written) output.toByteArray() else null
    }

    /** Decrypted photo (relative path), null if missing or unreadable. */
    suspend fun readPhoto(relativePath: String): ByteArray? = withContext(Dispatchers.IO) {
        runCatching { vault.photos().decrypt(File(context.filesDir, relativePath).readBytes()) }.getOrNull()
    }

    /** Deletes a photo from internal storage (relative path). */
    suspend fun deletePhoto(relativePath: String) = withContext(Dispatchers.IO) {
        runCatching { File(context.filesDir, relativePath).delete() }
    }

    // --- Stools ---

    /** Saves (or replaces) the stool and returns its identifier. */
    suspend fun saveStool(stool: Stool): Long = stoolDao.upsert(stool.toStoolEntity())

    suspend fun getStool(id: Long): Stool? = stoolDao.get(id)?.toStool()

    suspend fun deleteStool(stool: Stool) = stoolDao.deleteById(stool.id)

    // --- Open Food Facts products (with local cache) ---

    suspend fun lookupProduct(barcode: String): ProductLookup {
        productDao.get(barcode)?.let { cached ->
            return ProductLookup.Found(cached.toProduct())
        }
        return try {
            val response = api.getProduct(barcode)
            val off = response.product
            if (response.status == 1 && off != null && !off.productName.isNullOrBlank()) {
                val product = Product(
                    barcode = barcode,
                    name = off.productName,
                    brand = off.brands,
                    nutriscore = off.nutriscoreGrade,
                    imageUrl = off.imageFrontUrl,
                    ingredients = off.ingredientsTextFr,
                )
                productDao.upsert(product.toProductEntity())
                ProductLookup.Found(product)
            } else {
                ProductLookup.NotFound(barcode)
            }
        } catch (_: Exception) {
            ProductLookup.NotFound(barcode)
        }
    }

    private companion object {
        /** Longest side of a stored photo. */
        const val PHOTO_MAX_PIXELS = 1600
        const val PHOTO_QUALITY = 85
    }
}
