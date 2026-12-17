package fr.cellule.app.projet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import fr.cellule.app.MainActivity
import fr.cellule.app.R

/**
 * Le réseau du projet reste ouvert écran éteint : un téléphone dans la poche
 * continue de recevoir, et de relayer pour les autres. Une notification le
 * dit, avec de quoi se déconnecter.
 */
class ServiceReseau : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DECONNECTER) {
            Reseau.passerHorsLigne()
            stopSelf()
            return START_NOT_STICKY
        }
        if (!Reseau.enLigne) {
            stopSelf()
            return START_NOT_STICKY
        }
        val n = notification(this)
        runCatching {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NOTIFICATION, n)
        }
        actif = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        actif = false
        super.onDestroy()
    }

    companion object {
        private const val CANAL = "reseau"
        private const val NOTIFICATION = 8
        private const val ACTION_DECONNECTER = "fr.cellule.reseau.DECONNECTER"
        @Volatile private var actif = false

        private fun notification(contexte: Context): Notification {
            val gestionnaire = contexte.getSystemService(NotificationManager::class.java)
            if (gestionnaire.getNotificationChannel(CANAL) == null) {
                gestionnaire.createNotificationChannel(
                    NotificationChannel(CANAL, "Réseau du projet", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Le projet reste relié aux autres téléphones, écran éteint."
                    }
                )
            }
            val ouvrir = PendingIntent.getActivity(
                contexte, 1, Intent(contexte, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val deconnecter = PendingIntent.getService(
                contexte, 2, Intent(contexte, ServiceReseau::class.java).setAction(ACTION_DECONNECTER),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = Reseau.liens.count { it.etabli }
            val presents = Reseau.presences.size
            return NotificationCompat.Builder(contexte, CANAL)
                .setSmallIcon(R.drawable.ic_reseau)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setContentIntent(ouvrir)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setContentTitle("Projet « ${Reseau.nomProjet} » en ligne")
                .setContentText(
                    when {
                        presents == 0 && n == 0 -> "En attente des autres téléphones"
                        else -> "$presents sur le plateau · $n relié${if (n > 1) "s" else ""} directement"
                    }
                )
                .addAction(0, "Se déconnecter", deconnecter)
                .build()
        }

        /** Démarre, met à jour ou arrête le service selon l'état du réseau. */
        fun mettreAJour(contexte: Context) {
            val c = contexte.applicationContext
            if (!Reseau.enLigne) {
                if (actif) c.stopService(Intent(c, ServiceReseau::class.java))
                return
            }
            if (actif) {
                runCatching { c.getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(c)) }
            } else {
                runCatching { ContextCompat.startForegroundService(c, Intent(c, ServiceReseau::class.java)) }
            }
        }
    }
}
