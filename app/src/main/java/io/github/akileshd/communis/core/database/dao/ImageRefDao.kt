package io.github.akileshd.communis.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.akileshd.communis.core.database.entity.ImageRefEntity

@Dao
interface ImageRefDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(image: ImageRefEntity)

    @Query("SELECT * FROM image_refs WHERE id = :id")
    suspend fun getById(id: String): ImageRefEntity?

    /** Deletes the ref only if no entry uses it. Returns the number of rows deleted (0 or 1). */
    @Query(
        """
        DELETE FROM image_refs WHERE id = :id
        AND NOT EXISTS (SELECT 1 FROM entries WHERE coverImageId = :id)
        """,
    )
    suspend fun deleteIfUnreferenced(id: String): Int
}
