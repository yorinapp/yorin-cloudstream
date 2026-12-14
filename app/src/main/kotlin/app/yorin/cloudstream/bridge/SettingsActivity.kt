package app.yorin.cloudstream.bridge

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.lagradost.cloudstream3.CommonActivity
import com.lagradost.cloudstream3.plugins.Plugin
import kotlinx.coroutines.launch

/**
 * Action `app.yorin.cloudstream.SETTINGS`, extra `internalName`: hosts an extension's own settings UI. Extensions
 * expect a FragmentActivity (they show a dialog fragment on it), so this is an AppCompatActivity over a
 * transparent theme; it finishes when the extension's last fragment goes away.
 */
class SettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CommonActivity.setActivityInstance(this)
        val internalName = intent.getStringExtra(EXTRA_INTERNAL_NAME)
        if (internalName == null) {
            finish()
            return
        }
        supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentDestroyed(fm: FragmentManager, f: Fragment) {
                window.decorView.post { if (fm.fragments.isEmpty() && !isFinishing) finish() }
            }
        }, false)

        if (savedInstanceState != null) return // The system restored the extension's fragments.
        lifecycleScope.launch {
            BridgeRuntime.ensureStarted(applicationContext)
            val plugin = BridgeRuntime.engine.loadedPlugin(internalName)?.plugin as? Plugin
            val open = plugin?.openSettings
            if (open == null) {
                Toast.makeText(this@SettingsActivity, "This extension has no settings.", Toast.LENGTH_SHORT).show()
                finish()
                return@launch
            }
            try {
                open(this@SettingsActivity)
            } catch (t: Throwable) {
                Toast.makeText(this@SettingsActivity, "Settings failed: ${t.message}", Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_INTERNAL_NAME = "internalName"
    }
}
