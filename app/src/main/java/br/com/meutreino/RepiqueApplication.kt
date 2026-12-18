package br.com.meutreino

import android.app.Application
import androidx.room.withTransaction
import br.com.meutreino.bridge.RepiquePlugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/** Called on Capacitor's plugin thread. Read a consistent snapshot without changing the Room database. */
class RepiqueApplication : Application(), RepiquePlugin.Source {
    /** A busca diária por versão nova vale para o app todo, mesmo que a versão clássica nunca abra. */
    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("meutreino", MODE_PRIVATE)
        runCatching { Updates.schedule(this, prefs.getBoolean("updateAlerts", true)) }
    }

    override fun trainingSnapshot(): JSONObject = runBlocking(Dispatchers.IO) {
        val prefs = getSharedPreferences("meutreino", MODE_PRIVATE)
        val db = TrainingDatabase.get(this@RepiqueApplication)
        db.withTransaction {
            val dao = db.trainingDao()
            val workouts = dao.allWorkouts()
            val data = Backup.Data(dao.allRoutines(), workouts, dao.allMeasures(), dao.allEvents(),
                dao.allUserExercises(), prefs.getString("profile", "").orEmpty())
            JSONObject(Backup.encode(data, pretty = false)).apply {
                val rows = getJSONArray("workouts")
                workouts.forEachIndexed { i, workout -> rows.getJSONObject(i).put("id", workout.id) }
                put("restSec", prefs.getInt("rest", 90))
                prefs.getString("draft", null)?.let { put("draft", JSONObject(it)) }
            }
        }
    }
}
