package tv.retwitch.mod;

import android.app.Application;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.SeekBar;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowCanvas;
import org.robolectric.Shadows;
import tv.retwitch.mod.ads.SsaiSwapEngine;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,manifest=Config.NONE)
public class VodCheck {
    private static View find(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View result = find(group.getChildAt(i), text);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static void tap(View root, String text) {
        View target = find(root, text);
        assertNotNull(text, target);
        while (!target.isClickable() && target.getParent() instanceof View) target = (View) target.getParent();
        assertTrue(text, target.performClick());
    }

    @Test public void continuousMarksNeverOverdrawSharedPixels() throws Exception {
        VodTimeline timeline = new VodTimeline();
        // 10 parts per pixel. Leave a gap, then two parts sharing the last pixel.
        for (int i = 0; i < 1000; i++) {
            timeline.append(10000L, i >= 100 && i < 400 || i >= 998 ? "part" : null);
        }
        for (VodTimeline.Part p : timeline.marked.values()) {
            p.restored = p.start >= 2000000 && p.start < 3000000 || p.start == 9980000;
        }
        VodTimeline.publish("987", timeline, null, null);
        SeekBar bar = new SeekBar(RuntimeEnvironment.getApplication());
        bar.setThumb(null);
        bar.setPadding(5,0,5,0);
        bar.layout(0,0,110,40);
        VodSeekMarks.attach(bar,"987");
        try {
            Field active = VodSeekMarks.class.getDeclaredField("active");
            active.setAccessible(true);
            VodSeekMarks marks = (VodSeekMarks) ((java.lang.ref.WeakReference<?>)active.get(null)).get();
            marks.setAlpha(128);
            Canvas c = new Canvas();
            marks.draw(c);
            ShadowCanvas canvas = Shadows.shadowOf(c);
            assertEquals(4, canvas.getRectPaintHistoryCount());
            int[] starts = {15,25,35,104}, ends = {25,35,45,105};
            for (int i = 0; i < starts.length; i++) {
                assertEquals(starts[i],canvas.getDrawnRect(i).rect.left,0f);
                assertEquals(ends[i],canvas.getDrawnRect(i).rect.right,0f);
                int rgb = i % 2 == 0 ? VodSeekMarks.MUTED : VodSeekMarks.AVAILABLE;
                assertEquals((rgb & 0xFFFFFF) | 0x80000000,canvas.getDrawnRect(i).paint.getColor());
            }
            // Completion of the audio check must merge runs and clear the previous colors.
            for (VodTimeline.Part p : timeline.marked.values()) p.restored = true;
            c = new Canvas();
            marks.draw(c);
            canvas = Shadows.shadowOf(c);
            assertEquals(2,canvas.getRectPaintHistoryCount());
            assertEquals(15f,canvas.getDrawnRect(0).rect.left,0f);
            assertEquals(45f,canvas.getDrawnRect(0).rect.right,0f);
        } finally {
            VodSeekMarks.attach(null,null);
            VodTimeline.stop();
        }
    }

    @Test public void beforeAndAfterSwitchTheSetting() {
        android.app.Activity activity = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        AppContext.attach(activity.getApplication());
        Toggles.set(activity, Toggles.VOD_UNMUTE, false);
        SettingsScreen.show(activity, Strings.playerMenuItem(), s -> s.toggle(Toggles.VOD_UNMUTE), false, null);
        android.app.Dialog dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        View root = dialog.getWindow().getDecorView();
        tap(root, Toggles.VOD_UNMUTE.label());
        assertEquals(SettingsPreview.P_VOD_UNMUTE, Toggles.VOD_UNMUTE.focus);
        tap(root, Strings.previewAfter());
        assertTrue(Toggles.on(Toggles.VOD_UNMUTE));
        tap(root, Strings.previewBefore());
        assertFalse(Toggles.on(Toggles.VOD_UNMUTE));
        dialog.dismiss();
    }

    public static final class FakePlayer {
        final String path;
        FakePlayer(String path) { this.path = path; }
        public String getPath() { return path; }
    }

    @Test public void playbackRouteAndNativeBar() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        AppContext.attach(app);
        Uri vod = Uri.parse("https://usher.ttvnw.net/vod/123.m3u8?x=1");
        Toggles.set(app, Toggles.SUB_VODS, false);
        Toggles.set(app, Toggles.VOD_UNMUTE, false);
        assertEquals("usher.ttvnw.net", UsherHook.forceVodSourceQuality(vod).getHost());
        Uri live = Uri.parse("https://usher.ttvnw.net/api/channel/hls/example.m3u8");
        String liveHost = UsherHook.forceSourceQuality(live).getHost();
        Toggles.set(app, Toggles.VOD_MUTED_MARKS, true);
        assertEquals(liveHost, UsherHook.forceSourceQuality(live).getHost());
        String cdn = "https://edge.cloudfront.net/video/720p60/";
        String variant = cdn + "index-dvr.m3u8";
        List<String> seen = new ArrayList<>();
        CountDownLatch checked = new CountDownLatch(1);
        OkHttpClient fake = new OkHttpClient.Builder().addInterceptor(chain -> {
            String url = chain.request().url().toString();
            if (url.endsWith("/1-unmuted.mp4")) {
                assertEquals("bytes=0-7", chain.request().header("Range"));
                checked.countDown();
                return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                        .code(206).message("Partial Content").header("Content-Range", "bytes 0-7/800")
                        .body(ResponseBody.create(null, "1234moof")).build();
            }
            seen.add(url);
            String body = url.equals(variant) ? "#EXTM3U\n#EXTINF:4,\n0.mp4\n#EXTINF:6,\n1-muted.mp4\n#EXT-X-ENDLIST"
                    : "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=4000000\n" + variant;
            return new Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("OK").body(ResponseBody.create(null, body)).build();
        }).build();
        Field field = SsaiSwapEngine.class.getDeclaredField("httpClient");
        field.setAccessible(true);
        Object previous = field.get(null);
        try {
            field.set(null, fake);
            Uri route = UsherHook.forceVodSourceQuality(vod);
            assertEquals("127.0.0.1", route.getHost());
            String master = VodDownload.fetch(VodDownload.HTTP, route.toString());
            assertEquals("123", VodSeekMarks.playerId(new FakePlayer(route.toString())));
            assertEquals("123", VodSeekMarks.playerId(new FakePlayer(master)));
            String playlist = master.split("\n")[2];
            assertTrue(playlist.contains("/sound-123?"));
            String[] redOnly = VodDownload.fetch(VodDownload.HTTP, playlist).split("\n");
            assertEquals(cdn + "1-muted.mp4", redOnly[4]);
            assertFalse(VodTimeline.get("123").marked.get(4000L).restored);
            assertEquals(1, checked.getCount());
            Toggles.set(app, Toggles.VOD_UNMUTE, true);
            String[] media = VodDownload.fetch(VodDownload.HTTP, playlist).split("\n");
            assertEquals(cdn + "0.mp4", media[2]);
            Uri part = Uri.parse(media[4]);
            assertEquals("123", part.getQueryParameter("v"));
            assertEquals("4000", part.getQueryParameter("t"));
            assertEquals(cdn + "1-unmuted.mp4", part.getQueryParameter("u"));
            assertEquals(3, seen.size());
            assertTrue(checked.await(3, TimeUnit.SECONDS));
            VodTimeline.Part marker = VodTimeline.get("123").marked.get(4000L);
            for (int i = 0; i < 100 && !marker.restored; i++) Thread.sleep(10);
            assertTrue("green before the first playback request", marker.restored);
            SeekBar bar = new SeekBar(app);
            bar.setThumb(null);
            bar.setPadding(10,0,10,0);
            bar.layout(0,0,220,40);
            bar.setProgress(25);
            VodSeekMarks.attach(bar,"123");
            Field active = VodSeekMarks.class.getDeclaredField("active");
            active.setAccessible(true);
            VodSeekMarks marks = (VodSeekMarks) ((java.lang.ref.WeakReference<?>)active.get(null)).get();
            for (boolean restored : new boolean[]{false,true,false}) {
                VodTimeline.received("123", "4000", part.getQueryParameter("u"), restored);
                Canvas c = new Canvas();
                marks.draw(c);
                ShadowCanvas canvas = Shadows.shadowOf(c);
                assertEquals(1, canvas.getRectPaintHistoryCount());
                assertEquals(restored ? 0xFF31D889 : 0xFFFF4655, canvas.getDrawnRect(0).paint.getColor());
                assertEquals(90f, canvas.getDrawnRect(0).rect.left, 0.1f);
                assertEquals(210f, canvas.getDrawnRect(0).rect.right, 0.1f);
            }
            assertEquals(25, bar.getProgress());
        } finally {
            VodSeekMarks.attach(null,null);
            field.set(null, previous);
            Toggles.set(app, Toggles.VOD_UNMUTE, false);
            Toggles.set(app, Toggles.VOD_MUTED_MARKS, false);
        }
    }
}
