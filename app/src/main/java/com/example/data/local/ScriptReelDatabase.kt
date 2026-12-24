package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val headerSubtitle: String = "",
    val script: String,
    val creationModeName: String = "SCRIPT_TO_MOTION",
    val aspectRatioName: String,
    val visualStyleName: String,
    val voiceLanguageName: String,
    val voicePersonaName: String = "KORE",
    val speechRate: Float,
    val speechPitch: Float,
    val detectedLocaleTag: String,
    val customVoiceAudioPath: String? = null,
    val customVoiceModeName: String = "MATCH_VOICE_STYLE",
    val showCaptions: Boolean = true,
    val enableAmbientMusic: Boolean = false,
    val directorNotes: String = "",
    val isPower48Theme: Boolean = false,
    val qcSummary: String = "",
    val voiceVolume: Float = 1.0f,
    val videoCategoryName: String = "DOCUMENTARY",
    val exportedMp4Path: String?,
    val createdAtMs: Long,
)

@Entity(
    tableName = "scenes",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("projectId")],
)
data class SceneEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val sceneIndex: Int,
    val narrationText: String,
    val motionHeadline: String,
    val captionSubtitle: String,
    val motionTemplateName: String,
    val transitionTypeName: String,
    val clipSearchQuery: String,
    val fallbackClipQuery: String = "",
    val aiImagePrompt: String,
    val accentHex: Long,
    val durationMs: Long,
    val clipLocalPath: String?,
    val clipThumbnailUrl: String?,
    val clipIsVideo: Boolean,
    val voiceoverWavPath: String?,
    val userPickedUri: String?,
    val recommendedVisualTypeName: String = "AI_ART",
    val beatRoleName: String = "BUILDUP",
    val energyLevel: Int = 5,
    val visualReason: String = "",
    val psychologyAnimationName: String = "NONE",
    val visualDescription: String = "",
    val cameraMovementName: String = "SLOW_ZOOM_IN",
    val backgroundSoundCueName: String = "DARK_DRONE",
    val qcPassed: Boolean = true,
    val narrationEmotionName: String = "SERIOUS",
    val photoBeatsJson: String = "",
)

data class ProjectWithScenes(
    @Embedded val project: ProjectEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "projectId",
    )
    val scenes: List<SceneEntity>,
)

@Dao
interface ScriptReelDao {
    @Transaction
    @Query("SELECT * FROM projects ORDER BY createdAtMs DESC")
    fun observeAllProjects(): Flow<List<ProjectWithScenes>>

    @Transaction
    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    fun observeProject(projectId: String): Flow<ProjectWithScenes?>

    @Transaction
    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: String): ProjectWithScenes?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScenes(scenes: List<SceneEntity>)

    @Query("DELETE FROM scenes WHERE projectId = :projectId")
    suspend fun deleteScenesForProject(projectId: String)

    @Transaction
    suspend fun saveProjectWithScenes(project: ProjectEntity, scenes: List<SceneEntity>) {
        insertProject(project)
        deleteScenesForProject(project.id)
        insertScenes(scenes)
    }

    @Query("UPDATE projects SET exportedMp4Path = :mp4Path WHERE id = :projectId")
    suspend fun updateExportedMp4Path(projectId: String, mp4Path: String?)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProject(projectId: String)
}

@Entity(tableName = "vault_photos")
data class VaultPhotoEntity(
    @PrimaryKey val id: String,
    val localPath: String,
    val title: String,
    val caption: String,
    val tagsCsv: String,
    val mood: String,
    val width: Int = 0,
    val height: Int = 0,
    val analysisStatusName: String = "ANALYZING",
    val errorMessage: String? = null,
    val createdAtMs: Long,
)

@Dao
interface VaultPhotoDao {
    @Query("SELECT * FROM vault_photos ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<VaultPhotoEntity>>

    @Query("SELECT * FROM vault_photos ORDER BY createdAtMs DESC")
    suspend fun getAll(): List<VaultPhotoEntity>

    @Query("SELECT * FROM vault_photos WHERE id = :photoId LIMIT 1")
    suspend fun getById(photoId: String): VaultPhotoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(photo: VaultPhotoEntity)

    @Query("DELETE FROM vault_photos WHERE id = :photoId")
    suspend fun deleteById(photoId: String)
}

@Database(
    entities = [ProjectEntity::class, SceneEntity::class, VaultPhotoEntity::class],
    version = 11,
    exportSchema = false,
)
abstract class ScriptReelDatabase : RoomDatabase() {
    abstract fun dao(): ScriptReelDao
    abstract fun vaultPhotoDao(): VaultPhotoDao

    companion object {
        @Volatile
        private var INSTANCE: ScriptReelDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN creationModeName TEXT NOT NULL DEFAULT 'SCRIPT_TO_MOTION'"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN fallbackClipQuery TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN voicePersonaName TEXT NOT NULL DEFAULT 'KORE'"
                )
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN customVoiceAudioPath TEXT"
                )
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN customVoiceModeName TEXT NOT NULL DEFAULT 'MATCH_VOICE_STYLE'"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN headerSubtitle TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN showCaptions INTEGER NOT NULL DEFAULT 1"
                )
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN enableAmbientMusic INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN recommendedVisualTypeName TEXT NOT NULL DEFAULT 'AI_ART'"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN beatRoleName TEXT NOT NULL DEFAULT 'BUILDUP'"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN energyLevel INTEGER NOT NULL DEFAULT 5"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN visualReason TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN psychologyAnimationName TEXT NOT NULL DEFAULT 'NONE'"
                )
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN directorNotes TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN isPower48Theme INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN qcSummary TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN visualDescription TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN cameraMovementName TEXT NOT NULL DEFAULT 'SLOW_ZOOM_IN'"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN backgroundSoundCueName TEXT NOT NULL DEFAULT 'DARK_DRONE'"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN qcPassed INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN voiceVolume REAL NOT NULL DEFAULT 1.0"
                )
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN narrationEmotionName TEXT NOT NULL DEFAULT 'SERIOUS'"
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE projects ADD COLUMN videoCategoryName TEXT NOT NULL DEFAULT 'DOCUMENTARY'"
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS vault_photos (
                        id TEXT NOT NULL PRIMARY KEY,
                        localPath TEXT NOT NULL,
                        title TEXT NOT NULL,
                        caption TEXT NOT NULL,
                        tagsCsv TEXT NOT NULL,
                        mood TEXT NOT NULL,
                        width INTEGER NOT NULL DEFAULT 0,
                        height INTEGER NOT NULL DEFAULT 0,
                        analysisStatusName TEXT NOT NULL DEFAULT 'ANALYZING',
                        errorMessage TEXT,
                        createdAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE scenes ADD COLUMN photoBeatsJson TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): ScriptReelDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ScriptReelDatabase::class.java,
                    "scriptreel.db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
