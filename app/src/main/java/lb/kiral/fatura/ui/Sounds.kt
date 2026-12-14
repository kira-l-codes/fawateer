package lb.kiral.fatura.ui

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import lb.kiral.fatura.R

/**
 * The short sounds the app makes when a tap does something that matters: saving, deleting, opening a
 * sheet, moving between destinations.
 *
 * Two rules decide whether a sound is heard, and either of them can say no:
 *  - his own switch in الإعدادات, saved with the rest of the settings;
 *  - the phone itself: silent, vibrate, or do not disturb. A phone told to be quiet stays quiet.
 *
 * The system's own touch-sound setting is deliberately NOT one of them. It is off by default on a
 * great many phones, and gating on it made the app silent for the one person who had turned the
 * app's own switch on. His switch is the authority; the phone's silent mode still wins over it.
 *
 * Playing is a [SoundPool.play] call on a preloaded 3KB clip, so it never waits on the action it
 * accompanies and never blocks the tap. A request that arrives before the clip has finished loading
 * is remembered and played when it lands: play() on an unloaded sample is silent and says nothing.
 */
object Sounds {

    /** What would stop a sound being heard right now. */
    enum class Held { NONE, SWITCH_OFF, PHONE_QUIET, NOT_LOADED }

    private var pool: SoundPool? = null
    private var app: Context? = null
    private var tapId = 0
    private var doneId = 0
    private var enabled = true
    private val loaded = mutableSetOf<Int>()
    private var waiting = 0

    fun load(context: Context) {
        if (pool != null) return
        app = context.applicationContext
        val built = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        built.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                synchronized(loaded) { loaded += sampleId }
                synchronized(this) {
                    if (waiting == sampleId) {
                        waiting = 0
                        start(sampleId)
                    }
                }
            }
        }
        tapId = built.load(context, R.raw.tap, 1)
        doneId = built.load(context, R.raw.done, 1)
        pool = built
    }

    /** Follows his switch in the settings. */
    fun setEnabled(value: Boolean) {
        enabled = value
    }

    /** Moving between destinations, opening a sheet: the light one. */
    fun tap(): Int = play(tapId)

    /** Something was saved or deleted: the slightly longer one. */
    fun done(): Int = play(doneId)

    fun held(): Held {
        val context = app ?: return Held.NOT_LOADED
        if (!enabled) return Held.SWITCH_OFF
        if (isQuiet(context)) return Held.PHONE_QUIET
        return Held.NONE
    }

    /**
     * The same answer in his words, for the row in الإعدادات. Null when nothing is in the way.
     *
     * The volume of the stream the clips play on is said out loud rather than checked silently: a
     * phone whose system volume is at zero hears nothing, and that is worth telling him instead of
     * leaving him to guess why the app is quiet.
     */
    fun whySilentNow(): String? = when (held()) {
        Held.SWITCH_OFF -> "أصوات اللمس مسكّرة فوق"
        Held.PHONE_QUIET -> "الجهاز صامت أو على وضع عدم الإزعاج"
        Held.NOT_LOADED -> "الصوت لسا عم يحمّل، جرّب كمان مرة"
        Held.NONE -> if (streamVolume().first == 0) "صوت النظام على الصفر، ارفعه من أزرار الصوت" else null
    }

    /** Where the volume of the stream these clips use stands, and its maximum. */
    fun streamVolume(): Pair<Int, Int> {
        val context = app ?: return 0 to 0
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0 to 0
        return audio.getStreamVolume(AudioManager.STREAM_SYSTEM) to audio.getStreamMaxVolume(AudioManager.STREAM_SYSTEM)
    }

    /** Returns the stream SoundPool started, or 0 when the sound was held back or not ready yet. */
    private fun play(id: Int): Int {
        if (id == 0 || held() != Held.NONE) return 0
        val ready = synchronized(loaded) { id in loaded }
        if (!ready) {
            synchronized(this) { waiting = id }
            return 0
        }
        return start(id)
    }

    private fun start(id: Int): Int =
        runCatching { pool?.play(id, 0.6f, 0.6f, 1, 0, 1f) ?: 0 }.getOrDefault(0)

    private fun isQuiet(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
        // Do not disturb can be on while the ringer still reads normal on some phones, so it is
        // asked separately. Reading it needs no permission; if it cannot be read, the sound plays.
        val notes = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false
        val filter = runCatching { notes.currentInterruptionFilter }.getOrNull() ?: return false
        return filter != NotificationManager.INTERRUPTION_FILTER_ALL
    }
}
