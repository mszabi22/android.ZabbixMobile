package hu.sleepy.zbxmobile

import android.app.Application

/** Az alkalmazás-szintű Context elérése ott is, ahol nincs Activity (pl. a hálózati réteg). */
class ZbxApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: ZbxApp
            private set
    }
}
