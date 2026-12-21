package com.buddyapps.minenotes;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cihazın gerçek medya yeteneklerini ve bir dosyanın oynatılabilirliğini inceler.
 * Uzantı yalnızca container raporunda kullanılır; kabul MediaExtractor ve
 * MediaPlayer sonuçlarına dayanır. FFmpeg veya harici codec içermez.
 */
public final class MediaInspector {
    public static final String CANCELLED = "CANCELLED";
    private static final long VALIDATION_TIMEOUT_MS = 20000L;

    public static final class Track {
        public String mime = "";
        public String codec = "";
        public boolean audio;
        public boolean video;
        public boolean decoderReported;
        public long durationUs;
        public int width;
        public int height;
        public int sampleRate;
        public int channelCount;
        public int profile = -1;
        public int level = -1;
        public final List<String> decoders = new ArrayList<String>();
    }

    public static final class Info {
        public File file;
        public String container = "Bilinmiyor";
        public long sizeBytes;
        public int durationMs;
        public int width;
        public int height;
        public boolean hasAudio;
        public boolean hasVideo;
        public boolean playbackPrepared;
        public final List<Track> tracks = new ArrayList<Track>();

        public String codecSummary() {
            Set<String> names = new LinkedHashSet<String>();
            for (Track track : tracks) {
                if (track.codec != null && !track.codec.isEmpty()) names.add(track.codec);
            }
            if (names.isEmpty()) return "bilinmiyor";
            StringBuilder out = new StringBuilder();
            for (String name : names) {
                if (out.length() > 0) out.append(", ");
                out.append(name);
            }
            return out.toString();
        }

        public String unsupportedCodecSummary() {
            Set<String> names = new LinkedHashSet<String>();
            for (Track track : tracks) {
                if (!track.decoderReported && track.codec != null && !track.codec.isEmpty()) {
                    names.add(track.codec);
                }
            }
            if (names.isEmpty()) return "";
            StringBuilder out = new StringBuilder();
            for (String name : names) {
                if (out.length() > 0) out.append(", ");
                out.append(name);
            }
            return out.toString();
        }

        public JSONObject toJson() {
            JSONObject object = new JSONObject();
            try {
                object.put("container", container);
                object.put("durationMs", durationMs);
                object.put("width", width);
                object.put("height", height);
                object.put("hasAudio", hasAudio);
                object.put("hasVideo", hasVideo);
                object.put("playbackPrepared", playbackPrepared);
                JSONArray array = new JSONArray();
                for (Track track : tracks) {
                    JSONObject item = new JSONObject();
                    item.put("mime", track.mime);
                    item.put("codec", track.codec);
                    item.put("decoderReported", track.decoderReported);
                    if (track.width > 0) item.put("width", track.width);
                    if (track.height > 0) item.put("height", track.height);
                    if (track.sampleRate > 0) item.put("sampleRate", track.sampleRate);
                    if (track.channelCount > 0) item.put("channelCount", track.channelCount);
                    array.put(item);
                }
                object.put("tracks", array);
            } catch (JSONException ignored) {}
            return object;
        }
    }

    public interface ValidationCallback {
        void onValid(Info info);
        void onInvalid(String message);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private MediaPlayer validationPlayer;
    private Runnable validationTimeout;
    private ValidationCallback activeCallback;
    private volatile int validationSession;
    private volatile boolean released;

    /** Metadata ve decoder listesini okur; çağıranın arka planda çalıştırması gerekir. */
    public static Info inspect(File file) throws IOException {
        if (file == null || !file.exists()) throw new IOException("Medya dosyası bulunamadı");
        Info info = new Info();
        info.file = file;
        info.sizeBytes = file.length();
        info.container = detectContainer(file);
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(file.getAbsolutePath());
            int count = extractor.getTrackCount();
            if (count <= 0) throw new IOException("Dosyada medya izi bulunamadı");
            long durationUs = 0L;
            for (int index = 0; index < count; index++) {
                MediaFormat format = extractor.getTrackFormat(index);
                Track track = readTrack(format);
                if (track == null) continue;
                info.tracks.add(track);
                info.hasAudio = info.hasAudio || track.audio;
                info.hasVideo = info.hasVideo || track.video;
                durationUs = Math.max(durationUs, track.durationUs);
                info.width = Math.max(info.width, track.width);
                info.height = Math.max(info.height, track.height);
            }
            if (!info.hasAudio && !info.hasVideo) {
                throw new IOException("Desteklenen ses veya video izi bulunamadı");
            }
            if (durationUs > 0L) info.durationMs = (int) Math.min(Integer.MAX_VALUE, durationUs / 1000L);
        } finally {
            try { extractor.release(); } catch (Exception ignored) {}
        }
        return info;
    }

    private static Track readTrack(MediaFormat format) {
        if (format == null) return null;
        String mime = format.getString(MediaFormat.KEY_MIME);
        if (mime == null || mime.trim().isEmpty()) return null;
        Track track = new Track();
        track.mime = mime;
        track.codec = codecLabel(mime);
        track.audio = mime.startsWith("audio/");
        track.video = mime.startsWith("video/");
        track.durationUs = getLong(format, MediaFormat.KEY_DURATION, 0L);
        track.width = getInt(format, MediaFormat.KEY_WIDTH, 0);
        track.height = getInt(format, MediaFormat.KEY_HEIGHT, 0);
        track.sampleRate = getInt(format, MediaFormat.KEY_SAMPLE_RATE, 0);
        track.channelCount = getInt(format, MediaFormat.KEY_CHANNEL_COUNT, 0);
        track.profile = getInt(format, MediaFormat.KEY_PROFILE, -1);
        track.level = getInt(format, MediaFormat.KEY_LEVEL, -1);
        track.decoders.addAll(decodersFor(mime));
        track.decoderReported = !track.decoders.isEmpty();
        return track;
    }

    private static int getInt(MediaFormat format, String key, int fallback) {
        try {
            return format.containsKey(key) ? format.getInteger(key) : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static long getLong(MediaFormat format, String key, long fallback) {
        try {
            return format.containsKey(key) ? format.getLong(key) : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    /** Belirtilen MIME türü için cihazda kayıtlı decoder adlarını verir. */
    public static List<String> decodersFor(String mime) {
        Set<String> names = new LinkedHashSet<String>();
        if (mime == null || mime.trim().isEmpty()) return new ArrayList<String>(names);
        try {
            int count = MediaCodecList.getCodecCount();
            for (int index = 0; index < count; index++) {
                try {
                    MediaCodecInfo codec = MediaCodecList.getCodecInfoAt(index);
                    if (codec == null || codec.isEncoder()) continue;
                    try {
                        codec.getCapabilitiesForType(mime);
                        names.add(codec.getName());
                    } catch (IllegalArgumentException ignored) {
                        // Bu codec belirtilen türü desteklemiyor.
                    }
                } catch (RuntimeException ignored) {
                    // Bazı vendor codec'leri sorgu sırasında hata verebilir.
                } catch (LinkageError ignored) {
                    // Eski/vendor ROM'larda eksik sınıf olabilir.
                }
            }
        } catch (RuntimeException ignored) {
            // Aşağıda boş liste döndürülür; MediaPlayer asıl kararı verecektir.
        } catch (LinkageError ignored) {
            // Eski cihaz uyumluluğu için sessizce devam et.
        }
        return new ArrayList<String>(names);
    }

    /** Ayarlar ekranında gösterilecek cihaz decoder raporu. */
    public static String decoderReport() {
        Map<String, Set<String>> byMime = new TreeMap<String, Set<String>>();
        try {
            int count = MediaCodecList.getCodecCount();
            for (int index = 0; index < count; index++) {
                try {
                    MediaCodecInfo codec = MediaCodecList.getCodecInfoAt(index);
                    if (codec == null || codec.isEncoder()) continue;
                    String[] types = codec.getSupportedTypes();
                    if (types == null) continue;
                    for (String type : types) {
                        if (type == null) continue;
                        Set<String> names = byMime.get(type);
                        if (names == null) {
                            names = new LinkedHashSet<String>();
                            byMime.put(type, names);
                        }
                        names.add(codec.getName());
                    }
                } catch (RuntimeException ignored) {
                    // Vendor codec'i atla.
                } catch (LinkageError ignored) {
                    // Eski ROM uyumluluğu.
                }
            }
        } catch (RuntimeException e) {
            return "Codec listesi okunamadı: " + errorMessage(e);
        } catch (LinkageError e) {
            return "Codec listesi bu cihazda okunamadı.";
        }
        if (byMime.isEmpty()) return "Cihazda decoder listesi bulunamadı.";
        StringBuilder out = new StringBuilder();
        out.append("Cihazın kayıtlı decoder'ları (dosya oynatma ayrıca MediaPlayer ile doğrulanır):\n\n");
        for (Map.Entry<String, Set<String>> entry : byMime.entrySet()) {
            out.append(codecLabel(entry.getKey())).append(" [").append(entry.getKey()).append("]\n");
            out.append(join(entry.getValue())).append("\n\n");
        }
        return out.toString().trim();
    }

    private static String join(Set<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append(", ");
            out.append(value);
        }
        return out.toString();
    }

    /** Async validation; callback her zaman main thread üzerinde çağrılır. */
    public void validate(final File file, final boolean expectVideo, final ValidationCallback callback) {
        if (callback == null) return;
        if (released) {
            mainHandler.post(new Runnable() {
                @Override public void run() { callback.onInvalid(CANCELLED); }
            });
            return;
        }
        final ValidationCallback previous = activeCallback;
        activeCallback = callback;
        final int session = ++validationSession;
        releasePlayer();
        if (previous != null && previous != callback) {
            mainHandler.post(new Runnable() {
                @Override public void run() { previous.onInvalid(CANCELLED); }
            });
        }
        executor.execute(new Runnable() {
            @Override public void run() {
                if (released || session != validationSession) return;
                final Info info;
                try {
                    info = inspect(file);
                    if (expectVideo && !info.hasVideo) {
                        throw new IOException("Dosyada video izi bulunamadı");
                    }
                    if (!expectVideo && !info.hasAudio) {
                        throw new IOException("Dosyada ses izi bulunamadı");
                    }
                } catch (final Exception e) {
                    postInvalid(session, callback, message(e));
                    return;
                }
                mainHandler.post(new Runnable() {
                    @Override public void run() {
                        if (!isCurrent(session)) return;
                        preparePlayer(info, expectVideo, callback, session);
                    }
                });
            }
        });
    }

    private void preparePlayer(final Info info, final boolean expectVideo,
                               final ValidationCallback callback, final int session) {
        if (!isCurrent(session)) return;
        try {
            validationPlayer = new MediaPlayer();
            validationPlayer.setDataSource(info.file.getAbsolutePath());
            validationPlayer.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer mp) {
                    if (!isCurrent(session)) {
                        try { mp.release(); } catch (Exception ignored) {}
                        return;
                    }
                    try {
                        if (expectVideo && (mp.getVideoWidth() <= 0 || mp.getVideoHeight() <= 0)) {
                            finishInvalid(session, callback, "Dosyada oynatılabilir video bulunamadı");
                            return;
                        }
                        int duration = mp.getDuration();
                        if (duration > 0) info.durationMs = duration;
                        info.playbackPrepared = true;
                        releasePlayer();
                        clearActive(session, callback);
                        callback.onValid(info);
                    } catch (Exception e) {
                        finishInvalid(session, callback, "Medya hazırlığı doğrulanamadı: " + message(e));
                    }
                }
            });
            validationPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer mp, int what, int extra) {
                    if (!isCurrent(session)) return true;
                    String detail = playbackError(what, extra);
                    String unsupported = info.unsupportedCodecSummary();
                    if (unsupported.length() > 0) detail += "; decoder listesinde bulunamayan: " + unsupported;
                    finishInvalid(session, callback, detail);
                    return true;
                }
            });
            validationTimeout = new Runnable() {
                @Override public void run() {
                    if (isCurrent(session)) {
                        finishInvalid(session, callback, "Medya hazırlığı zaman aşımına uğradı; dosya bozuk veya codec desteklenmiyor olabilir");
                    }
                }
            };
            mainHandler.postDelayed(validationTimeout, VALIDATION_TIMEOUT_MS);
            validationPlayer.prepareAsync();
        } catch (Exception e) {
            finishInvalid(session, callback, "Medya açılamadı: " + message(e));
        }
    }

    private void postInvalid(final int session, final ValidationCallback callback, final String message) {
        mainHandler.post(new Runnable() {
            @Override public void run() {
                if (isCurrent(session)) finishInvalid(session, callback, message);
            }
        });
    }

    private void finishInvalid(int session, ValidationCallback callback, String message) {
        if (!isCurrent(session)) return;
        releasePlayer();
        clearActive(session, callback);
        callback.onInvalid(message);
    }

    private void clearActive(int session, ValidationCallback callback) {
        if (session == validationSession && activeCallback == callback) activeCallback = null;
    }

    private boolean isCurrent(int session) {
        return !released && session == validationSession;
    }

    private void releasePlayer() {
        if (validationTimeout != null) {
            mainHandler.removeCallbacks(validationTimeout);
            validationTimeout = null;
        }
        MediaPlayer current = validationPlayer;
        validationPlayer = null;
        if (current != null) {
            try { current.release(); } catch (Exception ignored) {}
        }
    }

    public void release() {
        if (released) return;
        final ValidationCallback callback = activeCallback;
        activeCallback = null;
        released = true;
        validationSession++;
        releasePlayer();
        executor.shutdownNow();
        if (callback != null) {
            mainHandler.post(new Runnable() {
                @Override public void run() { callback.onInvalid(CANCELLED); }
            });
        }
    }

    /** Görüntüyü gerçekten decode eder; uzantıya göre destek varsaymaz. */
    public static String validateImage(File file) {
        if (file == null || !file.exists()) return "Görsel dosyası bulunamadı";
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return "Görsel çözülemedi veya biçim desteklenmiyor";
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= 1600 || bounds.outHeight / (sample * 2) >= 1600) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (bitmap == null) return "Görsel decode edilemedi; codec veya biçim desteklenmiyor olabilir";
            bitmap.recycle();
            return null;
        } catch (OutOfMemoryError error) {
            return "Görsel belleğe sığmadığı için açılamadı";
        } catch (Exception e) {
            return "Görsel açılamadı: " + errorMessage(e);
        }
    }

    public static String playbackError(int what, int extra) {
        String message;
        switch (what) {
            case MediaPlayer.MEDIA_ERROR_UNKNOWN:
                message = "Bilinmeyen medya hatası";
                break;
            case MediaPlayer.MEDIA_ERROR_SERVER_DIED:
                message = "Medya servisi kapandı";
                break;
            case MediaPlayer.MEDIA_ERROR_NOT_VALID_FOR_PROGRESSIVE_PLAYBACK:
                message = "Dosya ilerlemeli oynatma için uygun değil";
                break;
            default:
                message = "Medya oynatılamadı";
        }
        return message + " (what=" + what + ", extra=" + extra + ")";
    }

    public static String codecLabel(String mime) {
        if (mime == null) return "Bilinmiyor";
        String value = mime.toLowerCase(Locale.ROOT);
        if ("video/avc".equals(value)) return "H.264/AVC";
        if ("video/hevc".equals(value) || "video/h265".equals(value)) return "H.265/HEVC";
        if ("video/x-vnd.on2.vp8".equals(value)) return "VP8";
        if ("video/x-vnd.on2.vp9".equals(value)) return "VP9";
        if ("video/av01".equals(value)) return "AV1";
        if ("video/mp4v-es".equals(value)) return "MPEG-4 Visual";
        if ("audio/mpeg".equals(value)) return "MP3";
        if ("audio/mp4a-latm".equals(value)) return "AAC";
        if ("audio/flac".equals(value)) return "FLAC";
        if ("audio/vorbis".equals(value)) return "OGG Vorbis";
        if ("audio/opus".equals(value)) return "Opus";
        if ("audio/raw".equals(value)) return "PCM/WAV";
        if ("audio/g711-alaw".equals(value)) return "G.711 A-law";
        if ("audio/g711-mlaw".equals(value)) return "G.711 μ-law";
        if ("audio/ac3".equals(value)) return "AC-3";
        if ("audio/eac3".equals(value)) return "E-AC-3";
        if ("audio/dts".equals(value)) return "DTS";
        if ("audio/amr".equals(value)) return "AMR";
        return mime;
    }

    /** Container etiketi için magic bytes kullanır; destek kararı burada verilmez. */
    private static String detectContainer(File file) {
        String extension = extensionOf(file.getName());
        byte[] header = new byte[16];
        int count = 0;
        FileInputStream input = null;
        try {
            input = new FileInputStream(file);
            while (count < header.length) {
                int read = input.read(header, count, header.length - count);
                if (read < 0) break;
                count += read;
            }
        } catch (Exception ignored) {
            return extension.toUpperCase(Locale.ROOT);
        } finally {
            if (input != null) {
                try { input.close(); } catch (Exception ignored) {}
            }
        }
        if (count >= 4 && (header[0] & 0xff) == 0x1a && (header[1] & 0xff) == 0x45
                && (header[2] & 0xff) == 0xdf && (header[3] & 0xff) == 0xa3) {
            return "webm".equals(extension) ? "WebM" : "MKV";
        }
        if (count >= 12 && header[4] == 'f' && header[5] == 't' && header[6] == 'y' && header[7] == 'p') {
            if ("3gp".equals(extension) || "3g2".equals(extension)) return "3GP";
            if ("mov".equals(extension)) return "MOV";
            if ("m4a".equals(extension)) return "M4A";
            return "MP4";
        }
        if (count >= 12 && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F') {
            if (header[8] == 'A' && header[9] == 'V' && header[10] == 'I' && header[11] == ' ') return "AVI";
            if (header[8] == 'W' && header[9] == 'A' && header[10] == 'V' && header[11] == 'E') return "WAV";
        }
        if (count >= 4 && header[0] == 'O' && header[1] == 'g' && header[2] == 'g' && header[3] == 'S') return "OGG";
        if (count >= 4 && header[0] == 'f' && header[1] == 'L' && header[2] == 'a' && header[3] == 'C') return "FLAC";
        if (count >= 3 && header[0] == 'I' && header[1] == 'D' && header[2] == '3') return "MP3";
        if (count >= 2 && (header[0] & 0xff) == 0xff && (header[1] & 0xe0) == 0xe0) return "MP3";
        return extension.length() == 0 ? "Bilinmiyor" : extension.toUpperCase(Locale.ROOT);
    }

    private static String extensionOf(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot + 1 >= name.length()) return "";
        return name.substring(dot + 1).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static String message(Throwable error) {
        return errorMessage(error);
    }

    private static String errorMessage(Throwable error) {
        if (error == null) return "bilinmeyen hata";
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
