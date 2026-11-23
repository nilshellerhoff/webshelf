package de.hellerhoff.webshelf.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** An isolated storage container, backed by a WebView profile (FR-40). */
@Entity(tableName = "containers", indices = [Index(value = ["profileName"], unique = true)])
data class ContainerEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  /** Name of the androidx.webkit Profile that holds this container's data. */
  val profileName: String,
  val createdAt: Long,
)

@Entity(
  tableName = "web_apps",
  foreignKeys =
    [
      ForeignKey(
        entity = ContainerEntity::class,
        parentColumns = ["id"],
        childColumns = ["containerId"],
        onDelete = ForeignKey.RESTRICT,
      )
    ],
  indices = [Index("containerId")],
)
data class WebAppEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val startUrl: String,
  val containerId: Long,
  val createdAt: Long,
  /** Absolute path of the stored icon PNG, or null to show a letter icon (FR-2, FR-51). */
  val iconPath: String? = null,
  /** Whether the icon is a maskable (full-bleed, safe-zone) icon from the web app manifest. */
  @ColumnInfo(defaultValue = "0") val iconMaskable: Boolean = false,
  /** Opaque ARGB theme color from the site, used for system bars (FR-26). */
  val themeColor: Int? = null,
)

data class WebAppWithContainer(
  @Embedded val webApp: WebAppEntity,
  @Relation(parentColumn = "containerId", entityColumn = "id") val container: ContainerEntity,
)
