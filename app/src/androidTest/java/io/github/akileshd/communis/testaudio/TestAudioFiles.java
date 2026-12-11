package io.github.akileshd.communis.testaudio;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Generates audio test files on the device (no binary fixtures in the repo). Written in Java on
 * purpose: TestAudioProvider uses it from the test APK's own process, which has no Kotlin stdlib.
 *
 * <ul>
 *   <li>{@link #m4a}: an AAC-LC sine tone in MP4, optionally with a location tag (metadata).</li>
 *   <li>{@link #mp3}: an ID3v2.3 tag with a title (TIT2) and cover art (APIC) followed by silent
 *       MPEG-1 Layer III frames; CBR, so the extractor knows the duration from the size.</li>
 *   <li>{@link #videoWithAudio}: an MP4 with an AVC video track first and an AAC track second.</li>
 * </ul>
 */
public final class TestAudioFiles {
    /** The ID3 title written by {@link #mp3}; must never reach the stored file. */
    public static final String MP3_TITLE = "Secret Title From Tag";

    private TestAudioFiles() {}

    private interface Feeder {
        /** Fills [buf] and returns the byte count, or -1 at the end; writes the timestamp to pts[0]. */
        int fill(ByteBuffer buf, long[] pts);
    }

    private static final class Track {
        MediaFormat format;
        final List<byte[]> samples = new ArrayList<>();
        final List<MediaCodec.BufferInfo> infos = new ArrayList<>();
    }

    private static Track encode(MediaFormat format, Feeder feeder) throws IOException {
        MediaCodec codec = MediaCodec.createEncoderByType(format.getString(MediaFormat.KEY_MIME));
        Track track = new Track();
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false;
            long[] pts = new long[1];
            long deadline = System.currentTimeMillis() + 60_000;
            while (System.currentTimeMillis() < deadline) {
                if (!inputDone) {
                    int in = codec.dequeueInputBuffer(10_000);
                    if (in >= 0) {
                        ByteBuffer buf = codec.getInputBuffer(in);
                        if (buf == null) throw new IOException("no input buffer");
                        buf.clear();
                        int size = feeder.fill(buf, pts);
                        if (size < 0) {
                            codec.queueInputBuffer(in, 0, 0, pts[0], MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(in, 0, size, pts[0], 0);
                        }
                    }
                }
                int out = codec.dequeueOutputBuffer(info, 10_000);
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track.format = codec.getOutputFormat();
                } else if (out >= 0) {
                    ByteBuffer buf = codec.getOutputBuffer(out);
                    boolean config = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    if (buf != null && info.size > 0 && !config) {
                        byte[] data = new byte[info.size];
                        buf.position(info.offset);
                        buf.get(data);
                        MediaCodec.BufferInfo copy = new MediaCodec.BufferInfo();
                        copy.set(0, info.size, info.presentationTimeUs, info.flags & ~MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        track.samples.add(data);
                        track.infos.add(copy);
                    }
                    codec.releaseOutputBuffer(out, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return track;
                }
            }
            throw new IOException("encoder timed out");
        } finally {
            try {
                codec.stop();
            } catch (IllegalStateException ignored) {
                // Never started.
            }
            codec.release();
        }
    }

    private static Track aac(final int durationMs, final int sampleRate, final int channels) throws IOException {
        MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels);
        f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 96_000);
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384);
        final long total = (long) sampleRate * durationMs / 1000;
        final long[] fed = {0};
        return encode(f, (buf, pts) -> {
            pts[0] = fed[0] * 1_000_000L / sampleRate;
            if (fed[0] >= total) return -1;
            buf.order(ByteOrder.LITTLE_ENDIAN);
            int frames = (int) Math.min(Math.min(buf.capacity() / (2 * channels), 1024), total - fed[0]);
            for (int i = 0; i < frames; i++) {
                short s = (short) (Math.sin(2 * Math.PI * 440 * (fed[0] + i) / sampleRate) * 8000);
                for (int c = 0; c < channels; c++) buf.putShort(s);
            }
            fed[0] += frames;
            return frames * 2 * channels;
        });
    }

    private static Track avc(final int frames) throws IOException {
        final int w = 320;
        final int h = 240;
        MediaFormat f = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        f.setInteger(MediaFormat.KEY_BIT_RATE, 400_000);
        f.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
        f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        final int[] n = {0};
        return encode(f, (buf, pts) -> {
            pts[0] = n[0] * 1_000_000L / 30;
            if (n[0] >= frames) return -1;
            int size = Math.min(buf.capacity(), w * h * 3 / 2);
            for (int i = 0; i < size; i++) buf.put((byte) (i < w * h ? 90 + n[0] : 128));
            n[0]++;
            return size;
        });
    }

    private static void mux(File out, boolean location, Track... tracks) throws IOException {
        MediaMuxer muxer = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        try {
            if (location) muxer.setLocation(51.5f, -0.12f);
            int[] index = new int[tracks.length];
            for (int i = 0; i < tracks.length; i++) {
                if (tracks[i].format == null) throw new IOException("no output format");
                index[i] = muxer.addTrack(tracks[i].format);
            }
            muxer.start();
            for (int i = 0; i < tracks.length; i++) {
                Track t = tracks[i];
                for (int s = 0; s < t.samples.size(); s++) {
                    muxer.writeSampleData(index[i], ByteBuffer.wrap(t.samples.get(s)), t.infos.get(s));
                }
            }
            muxer.stop();
        } finally {
            muxer.release();
        }
    }

    /** An AAC tone in MP4, [channels] at [sampleRate]; [location] adds a location tag. */
    public static void m4a(File out, int durationMs, int sampleRate, int channels, boolean location) throws IOException {
        mux(out, location, aac(durationMs, sampleRate, channels));
    }

    /** One second of video (track 0) and audio (track 1) in MP4. */
    public static void videoWithAudio(File out) throws IOException {
        mux(out, false, avc(30), aac(2_000, 44_100, 1));
    }

    /**
     * An MP3 of silent CBR frames behind an ID3v2.3 tag with a title and a JPEG cover.
     * [kbps] 128 or 32 (MPEG-1 Layer III, 44.1 kHz, mono).
     */
    public static void mp3(File out, int durationMs, int kbps, boolean tag) throws IOException {
        int bitrateIndex;
        if (kbps == 128) bitrateIndex = 9;
        else if (kbps == 32) bitrateIndex = 1;
        else throw new IllegalArgumentException("kbps");
        int frameSize = 144 * kbps * 1000 / 44_100;
        byte[] frame = new byte[frameSize];
        frame[0] = (byte) 0xFF;
        frame[1] = (byte) 0xFB; // MPEG-1, Layer III, no CRC
        frame[2] = (byte) (bitrateIndex << 4); // 44.1 kHz, no padding
        frame[3] = (byte) 0xC0; // mono
        long frames = 44_100L * durationMs / 1000 / 1152;
        try (OutputStream o = new java.io.BufferedOutputStream(new FileOutputStream(out), 1 << 16)) {
            if (tag) o.write(id3());
            for (long i = 0; i < frames; i++) o.write(frame);
        }
    }

    private static byte[] id3() throws IOException {
        ByteArrayOutputStream frames = new ByteArrayOutputStream();
        ByteArrayOutputStream title = new ByteArrayOutputStream();
        title.write(0); // ISO-8859-1
        title.write(MP3_TITLE.getBytes(StandardCharsets.ISO_8859_1));
        id3Frame(frames, "TIT2", title.toByteArray());
        ByteArrayOutputStream apic = new ByteArrayOutputStream();
        apic.write(0);
        apic.write("image/jpeg".getBytes(StandardCharsets.ISO_8859_1));
        apic.write(0);
        apic.write(3); // front cover
        apic.write(0); // empty description
        apic.write(jpeg());
        id3Frame(frames, "APIC", apic.toByteArray());
        byte[] body = frames.toByteArray();
        ByteArrayOutputStream tag = new ByteArrayOutputStream();
        tag.write(new byte[] {'I', 'D', '3', 3, 0, 0});
        int size = body.length;
        tag.write((size >> 21) & 0x7F);
        tag.write((size >> 14) & 0x7F);
        tag.write((size >> 7) & 0x7F);
        tag.write(size & 0x7F);
        tag.write(body);
        return tag.toByteArray();
    }

    private static void id3Frame(ByteArrayOutputStream out, String id, byte[] body) throws IOException {
        out.write(id.getBytes(StandardCharsets.ISO_8859_1));
        out.write((body.length >> 24) & 0xFF);
        out.write((body.length >> 16) & 0xFF);
        out.write((body.length >> 8) & 0xFF);
        out.write(body.length & 0xFF);
        out.write(0);
        out.write(0);
        out.write(body);
    }

    private static byte[] jpeg() {
        Bitmap bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.rgb(30, 120, 90));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out);
        bmp.recycle();
        return out.toByteArray();
    }

    /** "ftyp" in the right place, then garbage: passes the magic check, fails the extractor. */
    public static byte[] truncatedMp4() {
        byte[] b = new byte[600];
        byte[] head = {0, 0, 0, 0x20, 'f', 't', 'y', 'p', 'M', '4', 'A', ' '};
        System.arraycopy(head, 0, b, 0, head.length);
        for (int i = head.length; i < b.length; i++) b[i] = (byte) (i * 37 + 11);
        return b;
    }

    public static byte[] textBytes() {
        return "this is not audio, just text pretending to be an mp3 file".getBytes(StandardCharsets.UTF_8);
    }
}
