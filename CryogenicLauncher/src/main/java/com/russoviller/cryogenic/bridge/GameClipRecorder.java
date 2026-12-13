package com.russoviller.cryogenic.bridge;

import android.content.ContentResolver;
import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Surface;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Launcher-owned AVC/MP4 encoder.
 *
 * The input Surface is intended to be consumed by the launcher-native EGL
 * renderer bridge. This class deliberately does not capture the Android
 * display or read Minecraft pixels back to the CPU.
 */
public final class GameClipRecorder implements AutoCloseable {
    private static final String PROVIDER_AUTHORITY = "io.gameclip.companion.clipstore";
    private static final String PROVIDER_METHOD_CREATE = "createClip";
    private static final String EXTRA_DISPLAY_NAME = "displayName";
    private static final String EXTRA_CLIP_URI = "clipUri";
    private static final long DRAIN_TIMEOUT_US = 10_000L;
    private static final long STOP_TIMEOUT_MS = 15_000L;

    private final MediaCodec encoder;
    private final MediaMuxer muxer;
    private final ParcelFileDescriptor destination;
    private final Surface inputSurface;
    private final Thread drainThread;
    private final AtomicBoolean stopRequested = new AtomicBoolean(false);
    private final AtomicBoolean resourcesReleased = new AtomicBoolean(false);
    private final Object muxerLock = new Object();

    private volatile RuntimeException drainFailure;
    private volatile boolean outputEos;
    private boolean muxerStarted;
    private int videoTrack = -1;

    private GameClipRecorder(MediaCodec encoder, MediaMuxer muxer,
                             ParcelFileDescriptor destination, Surface inputSurface) {
        this.encoder = encoder;
        this.muxer = muxer;
        this.destination = destination;
        this.inputSurface = inputSurface;
        this.drainThread = new Thread(this::drainLoop, "GameClip-AVC-Drain");
        this.drainThread.start();
    }

    /**
     * Opens a private MP4 destination in the companion app, then starts an
     * AVC surface-input encoder. Requires the GameClip companion app installed.
     */
    public static GameClipRecorder start(Context context, String displayName,
                                         int width, int height, int framesPerSecond,
                                         int bitRate) throws IOException {
        if (context == null) throw new IllegalArgumentException("Context is required");
        if (width <= 0 || height <= 0 || framesPerSecond <= 0 || bitRate <= 0) {
            throw new IllegalArgumentException("Invalid recording configuration");
        }
        if ((width & 1) != 0 || (height & 1) != 0) {
            throw new IllegalArgumentException("AVC dimensions must be even");
        }

        ContentResolver resolver = context.getApplicationContext().getContentResolver();
        Uri provider = new Uri.Builder().scheme("content")
                .authority(PROVIDER_AUTHORITY).build();
        Bundle request = new Bundle();
        request.putString(EXTRA_DISPLAY_NAME, displayName);
        Bundle response = resolver.call(provider, PROVIDER_METHOD_CREATE, null, request);
        if (response == null) throw new IOException("GameClip did not create a clip destination");
        String uriText = response.getString(EXTRA_CLIP_URI);
        if (uriText == null || uriText.isEmpty()) {
            throw new IOException("GameClip returned no clip destination");
        }

        ParcelFileDescriptor descriptor = resolver.openFileDescriptor(Uri.parse(uriText), "w");
        if (descriptor == null) throw new IOException("Could not open the GameClip clip destination");

        MediaCodec codec = null;
        MediaMuxer mediaMuxer = null;
        Surface surface = null;
        try {
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
            MediaFormat format = MediaFormat.createVideoFormat(
                    MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            format.setInteger(MediaFormat.KEY_BIT_RATE, bitRate);
            format.setInteger(MediaFormat.KEY_FRAME_RATE, framesPerSecond);
            format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            surface = codec.createInputSurface();
            mediaMuxer = new MediaMuxer(descriptor.getFileDescriptor(),
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            codec.start();
            // Publish the native window only after the encoder is fully started.
            // The render thread may observe it immediately and create an EGL surface.
            ZLBridge.setGameClipInputSurface(surface);
            return new GameClipRecorder(codec, mediaMuxer, descriptor, surface);
        } catch (Exception failure) {
            if (surface != null) {
                try { ZLBridge.setGameClipInputSurface(null); } catch (Exception ignored) {}
                surface.release();
            }
            if (mediaMuxer != null) {
                try { mediaMuxer.release(); } catch (Exception ignored) {}
            }
            if (codec != null) {
                try { codec.stop(); } catch (Exception ignored) {}
                try { codec.release(); } catch (Exception ignored) {}
            }
            try { descriptor.close(); } catch (Exception ignored) {}
            if (failure instanceof IOException) throw (IOException) failure;
            throw new IOException("Could not start the GameClip AVC encoder", failure);
        }
    }

    /** Surface to which the native renderer must submit Minecraft-only frames. */
    public Surface getInputSurface() {
        return inputSurface;
    }

    public boolean isRecording() {
        return !stopRequested.get() && drainFailure == null;
    }

    public void stop() throws IOException {
        if (stopRequested.compareAndSet(false, true)) {
            try {
                encoder.signalEndOfInputStream();
            } catch (Exception failure) {
                drainFailure = new RuntimeException("Could not signal encoder EOS", failure);
            }
        }

        try {
            drainThread.join(STOP_TIMEOUT_MS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while finalizing GameClip MP4", interrupted);
        }
        if (drainThread.isAlive()) {
            throw new IOException("Timed out while finalizing GameClip MP4; resources kept alive");
        }

        RuntimeException failure = drainFailure;
        releaseResources();
        if (failure != null) throw new IOException("GameClip encoder failed", failure);
        if (!outputEos) throw new IOException("Encoder stopped without writing MP4 EOS");
    }

    private void drainLoop() {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try {
            while (!outputEos) {
                int index = encoder.dequeueOutputBuffer(info, DRAIN_TIMEOUT_US);
                if (index == MediaCodec.INFO_TRY_AGAIN_LATER) continue;
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    synchronized (muxerLock) {
                        if (muxerStarted) throw new IllegalStateException("Encoder format changed twice");
                        videoTrack = muxer.addTrack(encoder.getOutputFormat());
                        muxer.start();
                        muxerStarted = true;
                    }
                    continue;
                }
                if (index < 0) continue;

                java.nio.ByteBuffer encoded = encoder.getOutputBuffer(index);
                if (encoded == null) {
                    encoder.releaseOutputBuffer(index, false);
                    continue;
                }

                boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                if (info.size > 0) {
                    if (!muxerStarted) throw new IllegalStateException("Encoded data arrived before output format");
                    encoded.position(info.offset);
                    encoded.limit(info.offset + info.size);
                    synchronized (muxerLock) {
                        muxer.writeSampleData(videoTrack, encoded, info);
                    }
                }
                encoder.releaseOutputBuffer(index, false);
                if (eos) outputEos = true;
            }
        } catch (Exception failure) {
            drainFailure = new RuntimeException("GameClip output drain failed", failure);
        }
    }

    private void releaseResources() {
        if (!resourcesReleased.compareAndSet(false, true)) return;
        try { ZLBridge.setGameClipInputSurface(null); } catch (Exception ignored) {}
        try { inputSurface.release(); } catch (Exception ignored) {}
        try { encoder.stop(); } catch (Exception ignored) {}
        try { encoder.release(); } catch (Exception ignored) {}
        synchronized (muxerLock) {
            if (muxerStarted) {
                try { muxer.stop(); } catch (Exception ignored) {}
            }
            try { muxer.release(); } catch (Exception ignored) {}
        }
        try { destination.close(); } catch (Exception ignored) {}
    }

    @Override
    public void close() throws IOException {
        stop();
    }
}
