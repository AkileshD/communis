package io.github.akileshd.communis.feature.share;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import io.github.akileshd.communis.testaudio.TestAudioFiles;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * Test-only "other app" that shares audio (androidTest manifest), like {@link TestImageProvider}.
 * Java on purpose: it runs in the test APK's own process, which has no Kotlin stdlib. Files are
 * generated on first request by {@link TestAudioFiles}; one path per case.
 */
public final class TestAudioProvider extends ContentProvider {
    public static final String AUTHORITY = "test.foreign.audio";
    public static final String M4A = "voice.m4a";
    public static final String MP3 = "song.mp3";
    public static final String TEXT = "fake.mp3";
    public static final String VIDEO = "clip.mp4";
    public static final String LONG = "long.mp3";
    public static final String EMPTY = "empty.m4a";
    public static final String BROKEN = "broken.m4a";

    public static Uri uri(String name) {
        return Uri.parse("content://" + AUTHORITY + "/" + name);
    }

    @Override public boolean onCreate() {
        return true;
    }

    @Override public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null) return null;
        if (name.endsWith(".mp3")) return "audio/mpeg";
        return "audio/mp4";
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || getContext() == null) throw new FileNotFoundException();
        File file = new File(getContext().getCacheDir(), "served-" + name);
        try {
            if (!file.isFile()) write(name, file);
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        } catch (IOException e) {
            file.delete();
            throw new FileNotFoundException(e.getMessage());
        }
    }

    private static synchronized void write(String name, File file) throws IOException {
        File tmp = new File(file.getPath() + ".tmp");
        switch (name) {
            case M4A: TestAudioFiles.m4a(tmp, 3_000, 48_000, 2, true); break;
            case MP3: TestAudioFiles.mp3(tmp, 4_000, 128, true); break;
            case TEXT: bytes(tmp, TestAudioFiles.textBytes()); break;
            case VIDEO: TestAudioFiles.videoWithAudio(tmp); break;
            case LONG: TestAudioFiles.mp3(tmp, 32 * 60 * 1000, 32, false); break;
            case EMPTY: bytes(tmp, new byte[0]); break;
            case BROKEN: bytes(tmp, TestAudioFiles.truncatedMp4()); break;
            default: throw new FileNotFoundException(name);
        }
        if (!tmp.renameTo(file)) throw new IOException("rename");
    }

    private static void bytes(File f, byte[] b) throws IOException {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(b);
        }
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
