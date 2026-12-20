package tv.retwitch.mod;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.loader.ResourcesLoader;
import android.content.res.loader.ResourcesProvider;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.OsConstants;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.DataInputStream;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.Set;
import java.util.Locale;
import java.util.WeakHashMap;

/** The system's wallpaper tones for the ordinary light/dark Twitch interface on Android 12+. */
public final class SystemPalette {
    private static final String TAG = "RTPalette";

    private SystemPalette() { }

    static final String SEED = "settings_palette_seed";
    private static volatile boolean initialized;
    private static boolean active;
    private static boolean pitchBlack;
    private static PaletteTones fixed;

    static String savedSeed(Context context) {
        try {
            String seed = Toggles.prefs(context).getString(SEED, "");
            return PaletteTones.parse(seed) == 0 ? "" : seed.toUpperCase(Locale.ROOT);
        } catch (ClassCastException invalidBackup) {
            return "";
        }
    }

    static boolean enabled() {
        if (Build.VERSION.SDK_INT < 30) return false;
        if (!initialized) {
            synchronized (SystemPalette.class) {
                Context context = AppContext.get();
                if (context == null) return false;
                if (!initialized) {
                    active = Build.VERSION.SDK_INT >= 31 && Toggles.on(Toggles.SYSTEM_PALETTE);
                    pitchBlack = Toggles.on(Toggles.BLACK_BACKGROUND);
                    try {
                        int seed = active ? PaletteTones.parse(savedSeed(context)) : 0;
                        if (seed != 0) fixed = new PaletteTones(seed);
                    } catch (Throwable t) {
                        CrashReporter.report(TAG, "custom palette unavailable", t);
                    }
                    initialized = true;
                }
            }
        }
        return active;
    }

    static boolean black() {
        enabled();
        return pitchBlack;
    }

    static int tone(Context context, int id) {
        return fixed == null ? context.getColor(id) : fixed.framework(id);
    }

    /** Android ARGB in the low 32 bits. Used by Compose's light and dark theme constructors. */
    private static long color(long argb, int theme) {
        if (theme == 2 && black() && (argb == 0xff0e0e10L || argb == 0xff18181bL || argb == 0xff1f1f23L))
            return 0xff000000L;
        if (!enabled()) return argb;
        int id;
        switch ((int) argb) {
            case 0xff040109: case 0xff0d031c: case 0xff15052e: case 0xff23094e:
                id = android.R.color.system_accent1_900; break;
            case 0xff330c6e: case 0xff451093: id = android.R.color.system_accent1_800; break;
            case 0xff5c16c5: case 0xff772ce8: id = android.R.color.system_accent1_700; break;
            case 0xff9147ff: id = android.R.color.system_accent1_600; break;
            case 0xffa970ff: id = android.R.color.system_accent1_400; break;
            case 0xffbf94ff: case 0xffc0adff: id = android.R.color.system_accent1_300; break;
            case 0xffff75e6: case 0xffd1b3ff: id = android.R.color.system_accent1_200; break;
            case 0xffe3d1ff: id = android.R.color.system_accent1_100; break;
            case 0xffede0ff: case 0xfff3ebff: id = android.R.color.system_accent1_50; break;

            case 0xff0e0e10: id = android.R.color.system_neutral1_900; break;
            case 0xff18181b: case 0xff1f1f23: id = android.R.color.system_neutral2_900; break;
            case 0xff26262c: case 0xff323239: id = android.R.color.system_neutral2_800; break;
            case 0xff3b3b44: case 0xff53535f: id = android.R.color.system_neutral2_700; break;
            case 0xff848494: id = android.R.color.system_neutral2_500; break;
            case 0xffadadb8: id = android.R.color.system_neutral2_300; break;
            case 0xffc8c8d0: case 0xffd3d3d9: id = android.R.color.system_neutral2_200; break;
            case 0xffdedee3: case 0xffe6e6ea: id = android.R.color.system_neutral1_100; break;
            case 0xffefeff1: id = android.R.color.system_neutral1_50; break;
            case 0xfff7f7f8: id = android.R.color.system_neutral1_10; break;
            default: return argb;
        }
        // Video overlays keep their translucent surfaces and neutral controls; only brand accents follow the palette.
        if (theme == 0 && id < android.R.color.system_accent1_0) return argb;
        try {
            Context context = AppContext.get();
            return context == null ? argb : Integer.toUnsignedLong(tone(context, id));
        } catch (Throwable e) {
            Log.w(TAG, "system colour unavailable", e);
            CrashReporter.report(TAG, "system colour unavailable", e);
            return argb;
        }
    }

    /** The first token of the verified light/dark theme constructors. Overlay themes have translucent first tokens. */
    public static int composeTheme(long first) {
        int argb = (int) (first >>> 32);
        if (argb == 0xffa970ff || argb == 0xff0e0e10) return 2;
        if (argb == 0xff772ce8 || argb == 0xfff7f7f8) return 1;
        return 0;
    }

    public static long composeColor(int theme, long packed) {
        return (int) packed == 0 ? color(packed >>> 32, theme) << 32 : packed;
    }

    /** The landing window sets light system-bar icons in both modes, including the edge-to-edge path. */
    public static int landingBar(int original) {
        if (!enabled() && !black()) return original;
        try {
            Context context = AppContext.get();
            if (black() && context != null && (context.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) return Color.BLACK;
            if (!enabled()) return original;
            return context == null ? original : tone(context, android.R.color.system_neutral1_900);
        } catch (Throwable e) {
            Log.w(TAG, "landing bar colour unavailable", e);
            CrashReporter.report(TAG, "landing bar colour unavailable", e);
            return original;
        }
    }

    /** The subscription dialog has its own theme. Change only the bound legal-link text or indeterminate arc. */
    public static void subscriptionControl(View view) {
        if (view == null || !enabled()) return;
        try {
            Context context = view.getContext();
            install(context);
            boolean dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            int accent = tone(context, dark ? android.R.color.system_accent1_300 : android.R.color.system_accent1_700);
            if (view instanceof TextView) ((TextView) view).setLinkTextColor(accent);
            else if (view instanceof ProgressBar) ((ProgressBar) view).setIndeterminateTintList(ColorStateList.valueOf(accent));
        } catch (Throwable e) {
            Log.w(TAG, "subscription control colour unavailable", e);
            CrashReporter.report(TAG, "subscription control colour unavailable", e);
        }
    }

    private static int clipArtId;

    public static Drawable clipArt(Resources resources, int id, Resources.Theme theme) {
        Drawable original = resources.getDrawable(id, theme);
        if (!enabled() || !(original instanceof BitmapDrawable)) return original;
        try {
            Context c = AppContext.get();
            if (clipArtId == 0) clipArtId = UiHider.res(c, "uv_glow_hero_clip_medium", "drawable");
            if (id != clipArtId) return original;
            Bitmap bitmap = ((BitmapDrawable) original).getBitmap().copy(Bitmap.Config.ARGB_8888, true);
            int w = bitmap.getWidth(), h = bitmap.getHeight();
            int[] pixels = new int[w * h];
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
            int accent = tone(c, android.R.color.system_accent1_600);
            for (int i = 0; i < pixels.length; i++) {
                int pixel = pixels[i];
                // Only the purple silhouette. The clapper, its yellow outline and transparency are part of the drawing.
                if (Color.blue(pixel) - Color.red(pixel) > 25 && Color.red(pixel) - Color.green(pixel) > 15)
                    pixels[i] = (pixel & 0xff000000) | (accent & 0xffffff);
            }
            bitmap.setPixels(pixels, 0, w, 0, 0, w, h);
            return new BitmapDrawable(resources, bitmap);
        } catch (Throwable e) {
            CrashReporter.report(TAG, "clip artwork colour unavailable", e);
            return original;
        }
    }

    /** Material's fallback theme overrides annotated link spans with its own default purple. */
    public static long materialDefaultColor(long argb) {
        try {
            Context context = AppContext.get();
            if (!enabled() || context == null) return argb;
            boolean dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            int id;
            if (argb == 0xff6200eeL || argb == 0xff03dac6L)
                id = dark ? android.R.color.system_accent1_300 : android.R.color.system_accent1_700;
            else if (argb == 0xff3700b3L || argb == 0xff018786L)
                id = dark ? android.R.color.system_accent1_400 : android.R.color.system_accent1_800;
            else return argb;
            return Integer.toUnsignedLong(tone(context, id));
        } catch (Throwable t) {
            Log.w(TAG, "Material default colour unavailable", t);
            CrashReporter.report(TAG, "Material default colour unavailable", t);
            return argb;
        }
    }

    static void install(Context context) {
        if (enabled() || black()) Api30.install(context);
    }

    private static final class Api30 {
        private static ResourcesLoader loader;
        private static final Set<Resources> installed = Collections.newSetFromMap(new WeakHashMap<>());

        static synchronized void install(Context context) {
            Resources resources = context.getResources();
            if (installed.contains(resources)) return;
            try {
                if (loader == null) {
                    ResourcesLoader fresh = new ResourcesLoader();
                    if (active) add(fresh, context, fixed == null ? "retwitch-palette.arsc" : "retwitch-palette-fixed.bin", fixed);
                    if (pitchBlack) add(fresh, context, "retwitch-black.arsc", null);
                    loader = fresh;
                }
                resources.addLoaders(loader);
                installed.add(resources);
            } catch (Throwable t) {
                Log.w(TAG, "could not install native colours", t);
                CrashReporter.report(TAG, "could not install native colours", t);
            }
        }

        private static void add(ResourcesLoader loader, Context context, String asset, PaletteTones seed) throws Exception {
            // loadFromTable needs a standalone descriptor; the asset may be deflated.
            FileDescriptor fd = Os.memfd_create("retwitch-palette", 0);
            try (InputStream in = context.getAssets().open(asset); FileOutputStream out = new FileOutputStream(fd)) {
                if (seed == null) {
                    byte[] block = new byte[4096];
                    for (int n; (n = in.read(block)) != -1; ) out.write(block, 0, n);
                } else {
                    out.write(seed.readTable(new DataInputStream(in)));
                }
                Os.lseek(fd, 0, OsConstants.SEEK_SET);
                try (ParcelFileDescriptor pfd = ParcelFileDescriptor.dup(fd)) {
                    loader.addProvider(ResourcesProvider.loadFromTable(pfd, null));
                }
            } finally {
                if (fd.valid()) Os.close(fd);
            }
        }
    }
}
