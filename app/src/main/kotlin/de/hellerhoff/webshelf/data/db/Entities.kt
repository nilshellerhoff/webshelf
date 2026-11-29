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
  /** FR-53 */
  @ColumnInfo(defaultValue = "SYSTEM") val userAgentMode: UserAgentMode = UserAgentMode.SYSTEM,
  val customUserAgent: String? = null,
  /** FR-56: always render dark, darkening sites without their own dark theme. */
  @ColumnInfo(defaultValue = "0") val forceDark: Boolean = false,
  /** FR-24 / FR-55 */
  @ColumnInfo(defaultValue = "POPOVER") val externalLinkMode: ExternalLinkMode = ExternalLinkMode.POPOVER,
  /** FR-55: additional in-scope domains, separated by commas/whitespace. */
  @ColumnInfo(defaultValue = "") val extraAllowedDomains: String = "",
  /** FR-57: host-based tracker/ad blocking. */
  @ColumnInfo(defaultValue = "1") val blockTrackers: Boolean = true,
)

/** What happens with links leaving the web app's domain (FR-24). */
enum class ExternalLinkMode {
  POPOVER,
  BROWSER,
  IN_APP,
}

/** A remembered site permission decision per web app and origin (FR-23). */
@Entity(
  tableName = "site_permissions",
  primaryKeys = ["webAppId", "origin", "permission"],
  foreignKeys =
    [
      ForeignKey(
        entity = WebAppEntity::class,
        parentColumns = ["id"],
        childColumns = ["webAppId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
)
data class SitePermissionEntity(
  val webAppId: Long,
  val origin: String,
  val permission: SitePermission,
  val granted: Boolean,
)

enum class SitePermission {
  CAMERA,
  MICROPHONE,
  LOCATION,
}

/** User agent choice per web app (FR-53). */
enum class UserAgentMode {
  /** WebView default. */
  SYSTEM,
  /** Mobile Chrome (WebView markers removed). */
  MOBILE,
  /** Desktop Chrome, with desktop viewport. */
  DESKTOP,
  CUSTOM,
}

data class WebAppWithContainer(
  @Embedded val webApp: WebAppEntity,
  @Relation(parentColumn = "containerId", entityColumn = "id") val container: ContainerEntity,
)

data class ContainerWithApps(
  @Embedded val container: ContainerEntity,
  @Relation(parentColumn = "id", entityColumn = "containerId") val webApps: List<WebAppEntity>,
)
