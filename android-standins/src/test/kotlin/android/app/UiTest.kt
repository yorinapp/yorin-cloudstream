package android.app

import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Extensions build dialogs and views (a captcha prompt, a WebView in a frame), and R8 merges that code into classes
 * that also run for ordinary calls, which then need these classes to link. They are built quietly; showing one fails
 * with a clear message, and there is never an activity.
 */
class UiTest {
    private val context = Application()

    @Test
    fun aDialogIsBuiltButNotShown() {
        val input = EditText(context).apply { setHint("code"); selectAll() }
        val builder = AlertDialog.Builder(context)
            .setTitle("Captcha")
            .setView(input)
            .setPositiveButton("OK") { _, _ -> }
            .setNegativeButton("Cancel", null as DialogInterface.OnClickListener?)
        val dialog = builder.create()
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).isEnabled = false
        assertFalse(dialog.isShowing)
        dialog.window.attributes.dimAmount = 0.5f
        for (show in listOf({ builder.show(); Unit }, { dialog.show() })) {
            try {
                show()
                fail("no UI here")
            } catch (e: UnsupportedOperationException) {
                assertTrue(e.message!!, "does not have" in e.message!!)
            }
        }
    }

    @Test
    fun viewsNest() {
        val frame = FrameLayout(context)
        val child = View(context)
        frame.addView(child, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 10))
        assertSame(frame, child.parent)
        assertSame(frame, child.rootView)
        child.measure(View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY), 0)
        assertEquals(100, View.MeasureSpec.getSize(View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY)))
        assertFalse(child.post { fail("never runs") })
        frame.removeView(child)
        assertNull(child.parent)
        assertTrue(Resources.getSystem().displayMetrics.widthPixels > 0)
    }

    @Test
    fun thereAreNoActivities() {
        context.registerActivityLifecycleCallbacks(null)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.org/")).putExtra("query", "x")
        assertEquals("x", intent.getStringExtra("query"))
        try {
            context.startActivity(intent)
            fail("no activities here")
        } catch (e: ActivityNotFoundException) {
            assertTrue(e.message!!, "no activities" in e.message!!)
        }
    }
}
