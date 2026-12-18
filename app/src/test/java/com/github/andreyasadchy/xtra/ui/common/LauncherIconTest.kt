package com.github.andreyasadchy.xtra.ui.common

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.VectorDrawable
import android.widget.ImageView
import android.widget.LinearLayout
import com.github.andreyasadchy.xtra.R
import com.github.andreyasadchy.xtra.ui.UiTestRender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [28], qualifiers = "xxxhdpi")
class LauncherIconTest {
    private val context get() = RuntimeEnvironment.getApplication()

    private fun render(drawable: Drawable): Bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also {
        drawable.setBounds(0, 0, SIZE, SIZE)
        drawable.draw(Canvas(it))
    }

    @Test fun `adaptive and round launcher share the artwork on its dark background`() {
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val adaptive = context.getDrawable(id) as AdaptiveIconDrawable
            assertEquals(Color.rgb(16, 16, 17), (adaptive.background as ColorDrawable).color)
            val foreground = render(adaptive.foreground)
            assertEquals(255, Color.alpha(foreground.getPixel(SIZE / 2, SIZE / 2)))
            assertEquals(0, Color.alpha(foreground.getPixel(0, 0)))
            foreground.recycle()
        }
    }

    @Test fun `the artwork stays inside the visible 72dp of the adaptive canvas`() {
        val foreground = render((context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable).foreground)
        val visible = SIZE * 72f / 108
        val start = (SIZE - visible) / 2
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            if (Color.alpha(foreground.getPixel(x, y)) > 16) {
                assertTrue("outside the visible area at $x,$y", x + 1 >= start && x <= start + visible && y + 1 >= start && y <= start + visible)
            }
        }
        foreground.recycle()
    }

    @Test fun `render packaged launcher icons`() {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.rgb(38, 38, 43))
        }
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            row.addView(ImageView(context).apply {
                setPadding(24, 24, 24, 24)
                setImageDrawable(context.getDrawable(id))
            }, LinearLayout.LayoutParams(256, 256))
        }
        row.measure(android.view.View.MeasureSpec.makeMeasureSpec(512, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(256, android.view.View.MeasureSpec.EXACTLY))
        row.layout(0, 0, 512, 256)
        UiTestRender.save(row, "launcher-svagaplus")
    }

    @Test fun `notification icon resolves to monochrome vector with negative-space cutouts`() {
        val drawable = context.getDrawable(R.drawable.notification_icon)
        assertTrue("expected VectorDrawable, got ${drawable?.javaClass?.name}", drawable is VectorDrawable)

        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).also {
            drawable!!.setBounds(0, 0, 100, 100)
            drawable.draw(Canvas(it))
        }
        try {
            assertEquals(0, Color.alpha(bitmap.getPixel(0, 0)))
            assertEquals(Color.WHITE, bitmap.getPixel(25, 25))
            assertEquals(0, Color.alpha(bitmap.getPixel(47, 25)))
            assertEquals(Color.WHITE, bitmap.getPixel(55, 56))
            assertEquals(0, Color.alpha(bitmap.getPixel(71, 56)))
            assertEquals(Color.WHITE, bitmap.getPixel(88, 66))
        } finally {
            bitmap.recycle()
        }

        val preview = ImageView(context).apply {
            setBackgroundColor(Color.rgb(24, 24, 28))
            setPadding(24, 24, 24, 24)
            setImageDrawable(drawable)
        }
        preview.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(192, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(192, android.view.View.MeasureSpec.EXACTLY),
        )
        preview.layout(0, 0, 192, 192)
        UiTestRender.save(preview, "notification-svagaplus")
    }

    private companion object {
        const val SIZE = 432
    }
}
