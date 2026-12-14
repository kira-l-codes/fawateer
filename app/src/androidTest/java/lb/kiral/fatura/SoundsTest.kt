package lb.kiral.fatura

import android.content.Context
import android.media.AudioManager
import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import lb.kiral.fatura.ui.Sounds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * What decides whether a tap makes a sound, on a real device.
 *
 * The bug this guards against: the app used to stay silent whenever the phone's own touch-sound
 * setting was off, which is the default on many phones, so the person who turned the app's switch on
 * heard nothing. That setting must not be a veto. His switch and the phone's silent mode are the two
 * that count.
 */
@RunWith(AndroidJUnit4::class)
class SoundsTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val audio get() = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private fun shell(command: String) {
        val fd: ParcelFileDescriptor = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(fd).use { it.readBytes() }
    }

    @Before
    fun putThePhoneInTheStateThatBrokeIt() {
        // The emulator gives the app no WRITE_SETTINGS, but the shell identity has it.
        shell("settings put system sound_effects_enabled 0")
        shell("settings put global zen_mode 0")
        Sounds.load(context)
        Sounds.setEnabled(true)
    }

    @After
    fun leaveThePhoneAsItWas() {
        Sounds.setEnabled(true)
        shell("settings put system sound_effects_enabled 1")
    }

    @Test
    fun thePhonesOwnTouchSoundsAreReallyOff() {
        val touch = Settings.System.getInt(context.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1)
        assertEquals("this test means nothing unless the phone's touch sounds are off", 0, touch)
    }

    @Test
    fun touchSoundsOffOnThePhoneDoesNotSilenceTheApp() {
        assumeTrue("needs a phone that is not silent", audio.ringerMode == AudioManager.RINGER_MODE_NORMAL)
        assertEquals(
            "a phone with its own touch sounds off must not veto the app's switch",
            Sounds.Held.NONE,
            Sounds.held()
        )
    }

    @Test
    fun hisSwitchStillWins() {
        Sounds.setEnabled(false)
        assertEquals(Sounds.Held.SWITCH_OFF, Sounds.held())
        Sounds.setEnabled(true)
    }

    @Test
    fun aTapWithEveryGateOpenReachesThePool() {
        assumeTrue("needs a phone that is not silent", audio.ringerMode == AudioManager.RINGER_MODE_NORMAL)
        // The clip loads asynchronously; a play before it lands is remembered and played on arrival,
        // so give the load a moment and then ask for the sound twice: the second one has a stream.
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline && Sounds.tap() == 0) Thread.sleep(100)
        val stream = Sounds.tap()
        // 0 here means the pool refused to start a stream: either it never finished loading, or the
        // machine has no audio output. Both are worth a red run rather than a silent build.
        org.junit.Assert.assertTrue("a tap with every gate open should start a stream, got $stream", stream > 0)
    }
}
