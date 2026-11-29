package de.hellerhoff.webshelf.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
  entities = [ContainerEntity::class, WebAppEntity::class, SitePermissionEntity::class],
  version = 5,
  exportSchema = true,
  autoMigrations =
    [
      AutoMigration(from = 1, to = 2),
      AutoMigration(from = 2, to = 3),
      AutoMigration(from = 3, to = 4),
      AutoMigration(from = 4, to = 5),
    ],
)
abstract class WebshelfDatabase : RoomDatabase() {
  abstract fun containerDao(): ContainerDao

  abstract fun webAppDao(): WebAppDao

  abstract fun sitePermissionDao(): SitePermissionDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
  @Provides
  @Singleton
  fun database(@ApplicationContext context: Context): WebshelfDatabase =
    Room.databaseBuilder(context, WebshelfDatabase::class.java, "webshelf.db").build()

  @Provides fun containerDao(db: WebshelfDatabase): ContainerDao = db.containerDao()

  @Provides fun webAppDao(db: WebshelfDatabase): WebAppDao = db.webAppDao()

  @Provides fun sitePermissionDao(db: WebshelfDatabase): SitePermissionDao = db.sitePermissionDao()
}
