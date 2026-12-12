package io.github.akileshd.communis.feature.editor;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import java.io.IOException;
import java.io.OutputStream;

/**
 * Test-only camera app (DECISIONS.md #141): answers {@code IMAGE_CAPTURE} by writing a generated JPEG
 * to the URI it was given, from the test APK's own process and uid, so it depends on the real
 * per-URI grant. Started by name; it has no intent filter, so it never shows up as a camera on the
 * phone. {@code path} in {@link #EXTRA_PROBE} asks it to try a second URI it was never granted.
 */
public final class TestCameraActivity extends Activity {
    public static final String EXTRA_PROBE = "probe";
    public static final String RESULT_PROBE_DENIED = "probeDenied";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent intent = getIntent();
        Uri out = intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT, Uri.class);
        Intent result = new Intent();
        int code = RESULT_CANCELED;
        if (MediaStore.ACTION_IMAGE_CAPTURE.equals(intent.getAction()) && out != null) {
            try (OutputStream stream = getContentResolver().openOutputStream(out)) {
                Bitmap b = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888);
                b.eraseColor(Color.rgb(40, 90, 120));
                b.compress(Bitmap.CompressFormat.JPEG, 85, stream);
                code = RESULT_OK;
            } catch (IOException | SecurityException e) {
                code = RESULT_CANCELED;
            }
            String probe = intent.getStringExtra(EXTRA_PROBE);
            if (probe != null) {
                boolean denied;
                try {
                    getContentResolver().openInputStream(Uri.parse(probe)).close();
                    denied = false;
                } catch (IOException | SecurityException e) {
                    denied = e instanceof SecurityException;
                }
                result.putExtra(RESULT_PROBE_DENIED, denied);
            }
        }
        setResult(code, result);
        finish();
    }
}
