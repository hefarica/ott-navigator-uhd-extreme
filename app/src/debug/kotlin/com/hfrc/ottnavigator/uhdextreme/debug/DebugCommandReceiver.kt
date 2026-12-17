package com.hfrc.ottnavigator.uhdextreme.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.hfrc.ottnavigator.uhdextreme.AppGraph
import com.hfrc.ottnavigator.uhdextreme.MainActivity
import com.hfrc.ottnavigator.uhdextreme.PlaybackService
import com.hfrc.ottnavigator.uhdextreme.playback.FixtureChannels
import com.hfrc.ottnavigator.uhdextreme.playback.TestHooks
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat

/**
 * Debug-only receiver for the documented alternative control path:
 *
 * ```
 * adb shell am broadcast -a com.hfrc.ottnavigator.uhdextreme.DEBUG_COMMAND \
 *   --es cmd play|zap|quit --es url <url> --es format ts|hls
 * adb shell am broadcast -a com.hfrc.ottnavigator.uhdextreme.TEST_SNAPSHOT
 * ```
 *
 * It is declared in `src/debug/AndroidManifest.xml`, so a release APK has no exported receiver
 * and ignores the extras. When a live controller exists (the app was launched and playback
 * started) the command is delivered to it directly; otherwise `play`/`zap` bring the activity up
 * with the same launch extras the harness normally passes, so the deterministic session still
 * starts without manual navigation.
 */
class DebugCommandReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        when (intent.action) {
            TestHooks.ACTION_DEBUG_COMMAND -> handleCommand(context, intent)
            TestHooks.ACTION_TEST_SNAPSHOT -> AppGraph.writeDebugSnapshot()
        }
    }

    private fun handleCommand(context: Context, intent: Intent) {
        val command = TestHooks.parseDebugCommand(
            intent.getStringExtra(TestHooks.EXTRA_CMD),
            intent.getStringExtra(TestHooks.EXTRA_URL),
            intent.getStringExtra(TestHooks.EXTRA_FORMAT),
        )
        if (command == null) {
            Log.i(TAG, "command ignored: not a recognised DEBUG_COMMAND")
            return
        }
        Log.i(TAG, "command=" + command.javaClass.simpleName)
        if (command is TestHooks.DebugCommand.Crash) {
            // Debug-only crash-reporting verification: the default handler must write a redacted
            // local report before the process dies.
            throw IllegalStateException("intentional crash-reporting test")
        }
        val live = AppGraph.debugCommandHandler
        if (live != null) {
            live(command)
            return
        }
        when (command) {
            is TestHooks.DebugCommand.Play -> {
                val launch = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(TestHooks.EXTRA_TEST_URL, command.url)
                if (command.format != null) {
                    launch.putExtra(
                        TestHooks.EXTRA_FORMAT,
                        if (command.format == StreamFormat.HLS) "hls" else "ts",
                    )
                }
                context.startActivity(launch)
            }
            is TestHooks.DebugCommand.Zap -> {
                val launch = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(TestHooks.EXTRA_TEST_CHANNELS, FixtureChannels.DIRECTORY)
                context.startActivity(launch)
            }
            is TestHooks.DebugCommand.Quit -> {
                try {
                    PlaybackService.command(context, PlaybackService.ACTION_DEBUG_QUIT)
                } catch (t: Throwable) {
                    Log.i(TAG, "quit with no live service")
                }
            }
            is TestHooks.DebugCommand.Crash -> Unit
            is TestHooks.DebugCommand.Quality -> Unit
        }
    }

    private companion object {
        const val TAG: String = "UHDDEBUG"
    }
}
