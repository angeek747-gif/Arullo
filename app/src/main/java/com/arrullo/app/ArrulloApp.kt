package com.arrullo.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.arrullo.app.data.AppDatabase
import com.arrullo.app.data.Prefs
import com.arrullo.app.data.Repository
import com.arrullo.app.growth.WhoGrowth
import com.arrullo.app.notify.TimerNotifier
import com.arrullo.app.sync.SyncManager

/** Contenedor manual de dependencias (sin librerías extra). */
class AppContainer(context: Context) {
    val db: AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, "arrullo.db").build()
    val prefs = Prefs(context)
    val repo = Repository(context, db, prefs)
    val sync = SyncManager(context, repo, prefs)
    val who: WhoGrowth by lazy { WhoGrowth(context) }
}

class ArrulloApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        TimerNotifier.createChannel(this)
    }
}

val Context.container: AppContainer
    get() = (applicationContext as ArrulloApp).container
