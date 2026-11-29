package de.hellerhoff.webshelf.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ContainerDao {
  @Insert suspend fun insert(container: ContainerEntity): Long

  @Query("SELECT * FROM containers WHERE id = :id") suspend fun get(id: Long): ContainerEntity?

  @Query("SELECT * FROM containers") suspend fun getAll(): List<ContainerEntity>

  @Query("SELECT * FROM containers ORDER BY name COLLATE NOCASE")
  fun observeAll(): Flow<List<ContainerEntity>>

  @Transaction
  @Query("SELECT * FROM containers ORDER BY name COLLATE NOCASE")
  fun observeAllWithApps(): Flow<List<ContainerWithApps>>

  @Query("UPDATE containers SET name = :name WHERE id = :id")
  suspend fun rename(id: Long, name: String)

  @Query("UPDATE containers SET profileName = :profileName WHERE id = :id")
  suspend fun setProfileName(id: Long, profileName: String)

  @Query("DELETE FROM containers WHERE id = :id") suspend fun delete(id: Long)

  @Query("SELECT profileName FROM containers") suspend fun allProfileNames(): List<String>
}

@Dao
interface SitePermissionDao {
  @Query(
    "SELECT granted FROM site_permissions WHERE webAppId = :webAppId AND origin = :origin AND permission = :permission"
  )
  suspend fun get(webAppId: Long, origin: String, permission: SitePermission): Boolean?

  @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(entity: SitePermissionEntity)

  @Query("DELETE FROM site_permissions WHERE webAppId = :webAppId") suspend fun clear(webAppId: Long)

  @Query("SELECT COUNT(*) FROM site_permissions WHERE webAppId = :webAppId")
  fun observeCount(webAppId: Long): Flow<Int>
}

@Dao
interface WebAppDao {
  @Query("SELECT * FROM web_apps ORDER BY title COLLATE NOCASE")
  fun observeAll(): Flow<List<WebAppEntity>>

  @Query("SELECT * FROM web_apps WHERE id = :id") suspend fun get(id: Long): WebAppEntity?

  @Query("SELECT * FROM web_apps ORDER BY title COLLATE NOCASE") suspend fun getAll(): List<WebAppEntity>

  @Transaction
  @Query("SELECT * FROM web_apps WHERE id = :id")
  suspend fun getWithContainer(id: Long): WebAppWithContainer?

  @Query("SELECT * FROM web_apps WHERE containerId = :containerId")
  suspend fun getInContainer(containerId: Long): List<WebAppEntity>

  @Insert suspend fun insert(webApp: WebAppEntity): Long

  @Update suspend fun update(webApp: WebAppEntity)

  @Query("DELETE FROM web_apps WHERE id = :id") suspend fun delete(id: Long)

  @Query("SELECT COUNT(*) FROM web_apps WHERE containerId = :containerId")
  suspend fun countInContainer(containerId: Long): Int
}
