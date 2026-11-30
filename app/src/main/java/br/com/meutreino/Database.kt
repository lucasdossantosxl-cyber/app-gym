package br.com.meutreino

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity
data class Routine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val exercises: String
)

@Entity
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long?,
    val name: String,
    val date: Long,
    val entries: String,
    /** Duração em segundos. Zero em registros anteriores à versão 2. */
    @ColumnInfo(defaultValue = "0") val duration: Long = 0,
    /** Avaliação de 1 a 5 dada ao concluir o treino. Zero quando não houve avaliação. */
    @ColumnInfo(defaultValue = "0") val rating: Int = 0,
    @ColumnInfo(defaultValue = "") val note: String = ""
)

/** Medidas do corpo em um dia. [day] é o dia em LocalDate.toEpochDay; [data] é um JSON campo → valor. */
@Entity
data class Measure(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val data: String
)

/** Compromisso do calendário, com lembrete opcional. [repeat] é o intervalo em dias (0 não repete). */
@Entity
data class CalendarEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val time: Long,
    val repeat: Int = 0,
    val notify: Boolean = true,
    val note: String = ""
)

/**
 * Exercício criado pelo usuário, ou ajustes dele em um exercício da biblioteca. Quando [id] é o id de um
 * exercício embutido, só [video] e [how] (anotações) valem e o resto fica vazio.
 */
@Entity
data class UserExercise(
    @PrimaryKey val id: String,
    val name: String = "",
    val muscle: String = "",
    val equipment: String = "",
    val cardio: Boolean = false,
    val how: String = "",
    val video: String = "",
    val photo: String = ""
)

@Dao
interface TrainingDao {
    @Query("SELECT * FROM Routine ORDER BY name COLLATE NOCASE, id")
    fun routines(): Flow<List<Routine>>

    @Query("SELECT * FROM Workout ORDER BY date DESC, id DESC")
    fun workouts(): Flow<List<Workout>>

    @Query("SELECT * FROM Routine ORDER BY id")
    suspend fun allRoutines(): List<Routine>

    @Query("SELECT * FROM Workout ORDER BY date, id")
    suspend fun allWorkouts(): List<Workout>

    @Query("SELECT * FROM Measure ORDER BY day DESC, id DESC")
    fun measures(): Flow<List<Measure>>

    @Query("SELECT * FROM CalendarEvent ORDER BY time, id")
    fun events(): Flow<List<CalendarEvent>>

    @Query("SELECT * FROM UserExercise ORDER BY name COLLATE NOCASE, id")
    fun userExercises(): Flow<List<UserExercise>>

    @Query("SELECT * FROM Measure ORDER BY day, id")
    suspend fun allMeasures(): List<Measure>

    @Query("SELECT * FROM CalendarEvent ORDER BY time, id")
    suspend fun allEvents(): List<CalendarEvent>

    @Query("SELECT * FROM UserExercise ORDER BY id")
    suspend fun allUserExercises(): List<UserExercise>

    @Upsert suspend fun save(measure: Measure)
    @Upsert suspend fun save(event: CalendarEvent)
    @Upsert suspend fun save(exercise: UserExercise)
    @Insert suspend fun add(measure: Measure): Long
    @Insert suspend fun add(event: CalendarEvent): Long
    @Delete suspend fun delete(measure: Measure)
    @Delete suspend fun delete(event: CalendarEvent)
    @Delete suspend fun delete(exercise: UserExercise)

    @Upsert suspend fun save(routine: Routine)
    @Upsert suspend fun save(workout: Workout)
    @Insert suspend fun add(routine: Routine): Long
    @Insert suspend fun add(workout: Workout): Long
    @Delete suspend fun delete(routine: Routine)
    @Delete suspend fun delete(workout: Workout)
}

@Database(entities = [Routine::class, Workout::class, Measure::class, CalendarEvent::class, UserExercise::class],
    version = 4, exportSchema = false)
abstract class TrainingDatabase : RoomDatabase() {
    abstract fun trainingDao(): TrainingDao

    companion object {
        /** A versão 2 guarda a duração do treino. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Workout ADD COLUMN duration INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** A versão 3 guarda a avaliação e a anotação do treino. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Workout ADD COLUMN rating INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE Workout ADD COLUMN note TEXT NOT NULL DEFAULT ''")
            }
        }

        /** A versão 4 cria as tabelas de medidas, compromissos e exercícios do usuário. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `Measure` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`day` INTEGER NOT NULL, `data` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `CalendarEvent` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`title` TEXT NOT NULL, `time` INTEGER NOT NULL, `repeat` INTEGER NOT NULL, `notify` INTEGER NOT NULL, " +
                    "`note` TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `UserExercise` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                    "`muscle` TEXT NOT NULL, `equipment` TEXT NOT NULL, `cardio` INTEGER NOT NULL, `how` TEXT NOT NULL, " +
                    "`video` TEXT NOT NULL, `photo` TEXT NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)

        @Volatile private var instance: TrainingDatabase? = null

        /** Uma única conexão para o app inteiro: a tela e os avisos agendados leem o mesmo banco. */
        fun get(context: android.content.Context): TrainingDatabase = instance ?: synchronized(this) {
            instance ?: androidx.room.Room.databaseBuilder(context.applicationContext, TrainingDatabase::class.java, "training.db")
                .addMigrations(*MIGRATIONS).build().also { instance = it }
        }
    }
}
