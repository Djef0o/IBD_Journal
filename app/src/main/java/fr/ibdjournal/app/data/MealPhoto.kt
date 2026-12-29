package fr.ibdjournal.app.data

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import okio.Buffer

/** Encrypted photo of a meal, to display with Coil; [path] is relative to the app's files. */
data class MealPhoto(val path: String)

/**
 * Decrypts a [MealPhoto] in memory, only while it is displayed: without a key for this type, Coil
 * keeps no copy in its caches, so none outlives the locking of the journal.
 */
class MealPhotoFetcher(
    private val photo: MealPhoto,
    private val options: Options,
    private val repository: DiaryRepository,
) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val bytes = checkNotNull(repository.readPhoto(photo.path)) { "Missing or unreadable photo" }
        return SourceFetchResult(
            source = ImageSource(Buffer().write(bytes), options.fileSystem),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val repository: DiaryRepository) : Fetcher.Factory<MealPhoto> {
        override fun create(data: MealPhoto, options: Options, imageLoader: ImageLoader): Fetcher =
            MealPhotoFetcher(data, options, repository)
    }
}
