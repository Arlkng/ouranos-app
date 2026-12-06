package com.ouranos.app.flashcards

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ouranos.app.MainActivity
import com.ouranos.app.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime
import java.time.ZoneId

/** Réglages des cartes envoyées en notification (stockés sur le téléphone). */
data class NotifSettings(
    val enabled: Boolean = false,
    /** Délai entre deux cartes, en minutes. */
    val everyMin: Int = 60,
    val startHour: Int = 9,
    val endHour: Int = 21,
    /** Paquets concernés ; vide = tous. */
    val deckIds: Set<Long> = emptySet(),
    /** Boutons d'espacement proposés dans la notification (3 au maximum). Vide = choix automatique. */
    val buttons: List<Long> = emptyList(),
)

object FlashNotif {
    const val PREFS = "flash_notif"
    private const val CHANNEL = "cartes"
    private const val NOTIF_ID = 4242
    const val ACTION_TICK = "com.ouranos.app.flash.TICK"
    const val ACTION_REVEAL = "com.ouranos.app.flash.REVEAL"
    const val ACTION_ANSWER = "com.ouranos.app.flash.ANSWER"
    const val ACTION_DISMISS = "com.ouranos.app.flash.DISMISS"
    private const val EXTRA_CARD = "card"
    private const val EXTRA_MIN = "min"

    private val _settings = MutableStateFlow(NotifSettings())
    val settings: StateFlow<NotifSettings> = _settings
    private var loaded = false

    fun load(context: Context): NotifSettings {
        if (!loaded) {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            _settings.value = NotifSettings(
                enabled = p.getBoolean("enabled", false),
                everyMin = p.getInt("every", 60),
                startHour = p.getInt("start", 9),
                endHour = p.getInt("end", 21),
                deckIds = p.getString("decks", "")!!.split(",").mapNotNull { it.toLongOrNull() }.toSet(),
                buttons = p.getString("buttons", "")!!.split(",").mapNotNull { it.toLongOrNull() },
            )
            loaded = true
        }
        return _settings.value
    }

    fun save(context: Context, s: NotifSettings) {
        _settings.value = s
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", s.enabled)
            .putInt("every", s.everyMin)
            .putInt("start", s.startHour)
            .putInt("end", s.endHour)
            .putString("decks", s.deckIds.joinToString(","))
            .putString("buttons", s.buttons.joinToString(","))
            .apply()
        if (s.enabled) scheduleNext(context, firstRun = true) else {
            cancelAlarm(context)
            NotificationManagerCompat.from(context).cancel(NOTIF_ID)
        }
    }

    // ---------- Planification ----------

    private fun inRange(hour: Int, s: NotifSettings) =
        if (s.startHour <= s.endHour) hour >= s.startHour && hour < s.endHour
        else hour >= s.startHour || hour < s.endHour // plage qui passe minuit

    /** Prochain moment autorisé à partir de [from] (décalé au début de la plage si besoin). */
    private fun adjust(from: LocalDateTime, s: NotifSettings): LocalDateTime {
        if (s.startHour == s.endHour || inRange(from.hour, s)) return from
        var t = from.withHour(s.startHour).withMinute(0).withSecond(0).withNano(0)
        if (!t.isAfter(from)) t = t.plusDays(1)
        return t
    }

    fun scheduleNext(context: Context, firstRun: Boolean = false) {
        val s = load(context)
        if (!s.enabled) return
        val now = LocalDateTime.now()
        val next = adjust(if (firstRun) now.plusMinutes(1) else now.plusMinutes(s.everyMin.toLong()), s)
        val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val am = context.getSystemService(AlarmManager::class.java)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, tickIntent(context))
    }

    /** Relance la planification si elle a été perdue (appli forcée à l'arrêt, etc.). */
    fun ensureScheduled(context: Context) {
        if (!load(context).enabled) return
        val existing = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, FlashNotifReceiver::class.java).setAction(ACTION_TICK),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (existing == null) scheduleNext(context, firstRun = true)
    }

    private fun cancelAlarm(context: Context) {
        val pi = tickIntent(context)
        context.getSystemService(AlarmManager::class.java).cancel(pi)
        pi.cancel()
    }

    private fun tickIntent(context: Context) = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, FlashNotifReceiver::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    // ---------- Affichage ----------

    private fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            val ch = NotificationChannel(CHANNEL, "Cartes à réviser", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Cartes Flashcards envoyées sans son ni vibration"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    /** Carte la plus en retard parmi les paquets choisis, ou null. */
    fun pickCard(context: Context): Card? {
        FlashcardStore.init(context)
        val s = load(context)
        val data = FlashcardStore.state.value
        return data.dueCards(null).firstOrNull { s.deckIds.isEmpty() || it.deckId in s.deckIds }
    }

    private fun buttonsFor(s: NotifSettings, intervals: List<Interval>): List<Interval> {
        val chosen = s.buttons.map { Interval(it) }.filter { it in intervals }
        if (chosen.isNotEmpty()) return chosen.take(3)
        if (intervals.size <= 3) return intervals
        return listOf(intervals.first(), intervals[intervals.size / 2], intervals.last())
    }

    private fun canNotify(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun open(context: Context) = PendingIntent.getActivity(
        context, 2, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun broadcast(context: Context, code: Int, action: String, cardId: Long, minutes: Long = 0) =
        PendingIntent.getBroadcast(
            context, code,
            Intent(context, FlashNotifReceiver::class.java).setAction(action)
                .putExtra(EXTRA_CARD, cardId).putExtra(EXTRA_MIN, minutes),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun base(context: Context, deckName: String) =
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setSubText(deckName)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notif)
                    .setContentTitle("Carte à réviser")
                    .setSilent(true)
                    .build()
            )
            .setContentIntent(open(context))
            .setAutoCancel(false)

    /** Affiche le recto d'une carte. Renvoie false s'il n'y avait rien à montrer. */
    fun showFront(context: Context, card: Card? = pickCard(context)): Boolean {
        if (card == null || !canNotify(context)) return false
        ensureChannel(context)
        val deck = FlashcardStore.state.value.decks.find { it.id == card.deckId }?.name ?: "Flashcards"
        val n = base(context, deck)
            .setContentTitle(card.front)
            .setStyle(NotificationCompat.BigTextStyle().bigText(card.front))
            .addAction(0, "Voir la réponse", broadcast(context, 10, ACTION_REVEAL, card.id))
            .addAction(0, "Plus tard", broadcast(context, 11, ACTION_DISMISS, card.id))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID, n) }
        return true
    }

    private fun showBack(context: Context, cardId: Long) {
        FlashcardStore.init(context)
        val data = FlashcardStore.state.value
        val card = data.cards.find { it.id == cardId } ?: return dismiss(context)
        if (!canNotify(context)) return
        ensureChannel(context)
        val deck = data.decks.find { it.id == card.deckId }?.name ?: "Flashcards"
        val b = base(context, deck)
            .setContentTitle(card.front)
            .setContentText(card.back)
            .setStyle(NotificationCompat.BigTextStyle().bigText(card.front + "\n\n" + card.back))
        buttonsFor(load(context), data.intervals).forEachIndexed { i, interval ->
            b.addAction(0, interval.label, broadcast(context, 20 + i, ACTION_ANSWER, card.id, interval.minutes))
        }
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID, b.build()) }
    }

    private fun dismiss(context: Context) = NotificationManagerCompat.from(context).cancel(NOTIF_ID)

    fun handle(context: Context, intent: Intent) {
        FlashcardStore.init(context)
        when (intent.action) {
            ACTION_TICK -> {
                val s = load(context)
                if (s.enabled && (s.startHour == s.endHour || inRange(LocalDateTime.now().hour, s))) showFront(context)
                scheduleNext(context)
            }
            ACTION_REVEAL -> showBack(context, intent.getLongExtra(EXTRA_CARD, -1))
            ACTION_ANSWER -> {
                val id = intent.getLongExtra(EXTRA_CARD, -1)
                val min = intent.getLongExtra(EXTRA_MIN, 0)
                FlashcardStore.reschedule(id, System.currentTimeMillis() + min * 60_000L)
                dismiss(context)
            }
            ACTION_DISMISS -> dismiss(context)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> scheduleNext(context, firstRun = true)
        }
    }

    val needsPermission get() = Build.VERSION.SDK_INT >= 33
}

class FlashNotifReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        FlashNotif.handle(context.applicationContext, intent)
    }
}
