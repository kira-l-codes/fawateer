package lb.kiral.fatura.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.provider.Settings
import lb.kiral.fatura.R

/**
 * The short sounds the app makes when a tap does something that matters: saving, deleting, opening a
 * sheet, moving between destinations.
 *
 * Three rules decide whether a sound is heard, and any of them can say no:
 *  - his own switch in الإعدادات, saved with the rest of the settings;
 *  - the phone's ringer mode, so a silent or vibrating phone stays silent;
 *  - the system's touch-sound setting, which is the other place he turns this kind of thing off.
 *
 * Playing is a [SoundPool.play] call on a preloaded 3KB clip, so it never waits on the action it
 * accompanies and never blocks the tap.
 */
object Sounds {
    private var pool: SoundPool? = null
    private var app: Context? = null
    private var tapId = 0
    private var doneId = 0
    private var enabled = true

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
        tapId = built.load(context, R.raw.tap, 1)
        doneId = built.load(context, R.raw.done, 1)
        pool = built
    }

    /** Follows his switch in the settings. */
    fun setEnabled(value: Boolean) {
        enabled = value
    }

    /** Moving between destinations, opening a sheet: the light one. */
    fun tap() = play(tapId)

    /** Something was saved or deleted: the slightly longer one. */
    fun done() = play(doneId)

    private fun play(id: Int) {
        if (!enabled || id == 0) return
        val context = app ?: return
        val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (manager.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val touchSounds = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED)
        }.getOrDefault(1)
        if (touchSounds != 1) return
        runCatching { pool?.play(id, 0.6f, 0.6f, 1, 0, 1f) }
    }
}
