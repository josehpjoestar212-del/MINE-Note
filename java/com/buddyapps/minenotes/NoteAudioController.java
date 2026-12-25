package com.buddyapps.minenotes;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.widget.EditText;

import java.io.File;
import java.util.ArrayList;
import java.util.Locale;

/** Mikrofon, sesli yazma, kayıt ve oynatma işlemlerini tek yerde yönetir. */
public final class NoteAudioController {
    public interface RecordingCallback {
        void onRecordingStarted(Models.Block block);
        void onRecordingFinished(Models.Block block, File file, long durationMs);
        void onRecordingError(Models.Block block, String message, boolean cancelled);
        void onRecordingProgress(long elapsedMs, float amplitude);
    }

    public interface PlaybackCallback {
        void onPlaybackState(Models.Block block, String state, String error);
        void onPlaybackProgress(Models.Block block, int positionMs, int durationMs);
    }

    public interface ValidationCallback {
        void onValid(File file, int durationMs);
        void onInvalid(String message);
    }

    public interface SpeechCallback {
        void onError(String message);
        void onInfo(String message);
    }

    public static final String STATE_IDLE = "idle";
    public static final String STATE_PREPARING = "preparing";
    public static final String STATE_PLAYING = "playing";
    public static final String STATE_PAUSED = "paused";

    private static final int REQ_MICROPHONE = 7301;

    private final Activity activity;
    private final Store store;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MediaInspector mediaInspector = new MediaInspector();

    private MediaRecorder recorder;
    private File recordingTemp;
    private Models.Block recordingBlock;
    private RecordingCallback recordingCallback;
    private long recordingStartedAt;
    private Exception recordingError;

    private MediaPlayer player;
    private Models.Block playbackBlock;
    private PlaybackCallback playbackCallback;
    private boolean playbackPrepared;
    private int playbackSession;

    private SpeechRecognizer speechRecognizer;
    private EditText speechTarget;
    private SpeechCallback speechCallback;
    private boolean speechListening;
    private boolean speechOfflineAttempt;
    private boolean speechOnlineAttempt;
    private int speechSession;
    private boolean hostPaused;

    private Runnable recordingTicker;
    private Runnable playbackTicker;

    private Runnable pendingPermissionAction;
    private PermissionError pendingPermissionError;
    private boolean released;

    private interface PermissionError {
        void onError(String message);
    }

    public NoteAudioController(Activity activity, Store store) {
        this.activity = activity;
        this.store = store;
    }

    // --- Mikrofon izni ---

    private void ensureMicrophonePermission(Runnable action, PermissionError error) {
        if (released) return;
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            action.run();
            return;
        }
        if (pendingPermissionAction != null) {
            error.onError("Başka bir mikrofon işlemi için izin bekleniyor");
            return;
        }
        pendingPermissionAction = action;
        pendingPermissionError = error;
        activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MICROPHONE);
    }

    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode != REQ_MICROPHONE) return;
        Runnable action = pendingPermissionAction;
        PermissionError error = pendingPermissionError;
        pendingPermissionAction = null;
        pendingPermissionError = null;
        if (action == null) return;
        if (grantResults != null && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            action.run();
        } else if (error != null) {
            error.onError("Mikrofon izni verilmedi");
        }
    }

    // --- Speech-to-Text ---

    public boolean isSpeechListening() {
        return speechListening;
    }

    public void startSpeechToText(final EditText target, final SpeechCallback callback) {
        if (target == null || callback == null || released) return;
        if (recorder != null) {
            callback.onError("Ses kaydı devam ederken sesli yazma kullanılamaz");
            return;
        }
        pausePlayback();
        ensureMicrophonePermission(new Runnable() {
            @Override public void run() {
                startSpeechInternal(target, callback);
            }
        }, new PermissionError() {
            @Override public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    private void startSpeechInternal(final EditText target, final SpeechCallback callback) {
        startSpeechWithMode(target, callback, true);
    }

    private void startSpeechWithMode(final EditText target, final SpeechCallback callback, boolean offline) {
        if (speechRecognizer != null) cleanupSpeech();
        try {
            boolean onDeviceAvailable = isOnDeviceRecognitionAvailable();
            if (!SpeechRecognizer.isRecognitionAvailable(activity) && !onDeviceAvailable) {
                callback.onError("Cihazda konuşma tanıma hizmeti bulunmuyor");
                return;
            }
            speechTarget = target;
            speechCallback = callback;
            speechOfflineAttempt = offline;
            speechOnlineAttempt = !offline;
            // Her tanıma oturumu ayrıdır; eski servisin geç sonuçları yeni metne yazamaz.
            final int session = ++speechSession;
            speechRecognizer = createRecognizer(offline);
            if (speechRecognizer == null) throw new IllegalStateException("Tanıma servisi oluşturulamadı");
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onEndOfSpeech() {
                    if (session == speechSession) speechListening = false;
                }
                @Override public void onError(int error) {
                    if (session != speechSession) return;
                    SpeechCallback cb = speechCallback;
                    EditText targetField = speechTarget;
                    boolean offlineAttempt = speechOfflineAttempt && !speechOnlineAttempt;
                    boolean retryOnline = error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                            || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                            || error == SpeechRecognizer.ERROR_NETWORK
                            || error == SpeechRecognizer.ERROR_NETWORK_TIMEOUT;
                    if (offlineAttempt && retryOnline && cb != null && targetField != null) {
                        cleanupSpeech();
                        cb.onInfo(speechError(error) + " Varsayılan tanıma deneniyor; servis çevrimiçi çalışabilir.");
                        startSpeechWithMode(targetField, cb, false);
                        return;
                    }
                    String message = speechError(error);
                    cleanupSpeech();
                    if (cb != null) cb.onError(message);
                }
                @Override public void onResults(Bundle results) {
                    if (session != speechSession) return;
                    speechListening = false;
                    ArrayList<String> matches = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    EditText targetField = speechTarget;
                    SpeechCallback cb = speechCallback;
                    if (matches != null && !matches.isEmpty() && targetField != null) {
                        insertRecognizedText(targetField, matches.get(0));
                    }
                    cleanupSpeech();
                    if (cb != null && (matches == null || matches.isEmpty())) cb.onError("Konuşma tanınamadı");
                }
                @Override public void onPartialResults(Bundle partialResults) {
                    // Ara sonuçlar metne yazılmaz; böylece aynı parça iki kez eklenmez.
                }
                @Override public void onEvent(int eventType, Bundle params) {}
            });
            String language = languageTag(Locale.getDefault());
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            speechListening = true;
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            cleanupSpeech();
            callback.onError("Sesli yazma başlatılamadı: " + errorMessage(e));
        }
    }

    private SpeechRecognizer createRecognizer(boolean offline) throws Exception {
        if (offline && isOnDeviceRecognitionAvailable()) {
            try {
                return (SpeechRecognizer) SpeechRecognizer.class
                        .getMethod("createOnDeviceSpeechRecognizer", Context.class)
                        .invoke(null, activity);
            } catch (Exception ignored) {}
        }
        return SpeechRecognizer.createSpeechRecognizer(activity);
    }

    private boolean isOnDeviceRecognitionAvailable() {
        if (Build.VERSION.SDK_INT < 33) return false;
        try {
            Object value = SpeechRecognizer.class
                    .getMethod("isOnDeviceRecognitionAvailable", Context.class)
                    .invoke(null, activity);
            return Boolean.TRUE.equals(value);
        } catch (Exception ignored) {
            return false;
        }
    }

    private static String languageTag(Locale locale) {
        if (locale == null) return "en-US";
        String tag = locale.toString().replace('_', '-');
        return tag.length() == 0 ? "en-US" : tag;
    }

    public void stopSpeech() {
        if (speechRecognizer == null || !speechListening) return;
        speechListening = false;
        try {
            speechRecognizer.stopListening();
        } catch (Exception ignored) {}
    }

    public void cancelSpeech() {
        cleanupSpeech();
    }

    private void cleanupSpeech() {
        speechSession++;
        SpeechRecognizer recognizer = speechRecognizer;
        speechRecognizer = null;
        speechTarget = null;
        speechCallback = null;
        speechListening = false;
        speechOfflineAttempt = false;
        speechOnlineAttempt = false;
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception ignored) {}
        }
    }

    private void insertRecognizedText(EditText target, String recognized) {
        if (target == null || recognized == null || recognized.trim().isEmpty()) return;
        Editable editable = target.getText();
        if (editable == null) return;
        int position = target.getSelectionStart();
        if (position < 0 || position > editable.length()) position = editable.length();
        String insertion = recognized.trim();
        if (position > 0 && !Character.isWhitespace(editable.charAt(position - 1))) insertion = " " + insertion;
        if (position < editable.length() && !Character.isWhitespace(editable.charAt(position))) insertion = insertion + " ";
        editable.insert(position, insertion);
        target.setSelection(position + insertion.length());
    }

    private String speechError(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_AUDIO:
                return "Mikrofon sesini okunamadı";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "Sesli yazma için mikrofon izni gerekli";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
                return "Seçilen dil tanıma hizmetinde desteklenmiyor";
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                return "Seçilen dil için dil paketi şu an kullanılamıyor; paket indirilmemiş olabilir";
            case SpeechRecognizer.ERROR_NO_MATCH:
                return "Konuşma tanınamadı";
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return "Konuşma tanıma hizmeti meşgul";
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "Konuşma algılanamadı";
            case SpeechRecognizer.ERROR_CLIENT:
                return "Konuşma tanıma istemcisi beklenmedik şekilde kapandı";
            case SpeechRecognizer.ERROR_SERVER:
            case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:
                return "Konuşma tanıma servisi yanıt vermedi";
            case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:
                return "Konuşma tanıma servisi çok fazla isteği işleyemiyor; biraz sonra tekrar dene";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "Çevrimdışı tanıma kullanılamadı; ağ veya dil paketi gerekli olabilir";
            default:
                return "Sesli yazma hatası (" + error + ")";
        }
    }

    // --- Ses kaydı ---

    public boolean isRecording(Models.Block block) {
        return recorder != null && recordingBlock == block;
    }

    public void setRecordingCallback(RecordingCallback callback) {
        if (recordingBlock != null) recordingCallback = callback;
    }

    public long recordingElapsedMs() {
        return recorder == null ? 0L : Math.max(0L, SystemClock.elapsedRealtime() - recordingStartedAt);
    }

    public float recordingAmplitude() {
        if (recorder == null) return 0f;
        try {
            return Math.min(1f, recorder.getMaxAmplitude() / 32767f);
        } catch (Exception e) {
            return 0f;
        }
    }

    public void startRecording(final Models.Block block, final RecordingCallback callback) {
        if (block == null || callback == null || released) return;
        if (recorder != null) {
            callback.onRecordingError(block, "Başka bir ses kaydı devam ediyor", false);
            return;
        }
        if (speechRecognizer != null) {
            callback.onRecordingError(block, "Sesli yazma devam ederken kayıt başlatılamaz", false);
            return;
        }
        releasePlayback();
        ensureMicrophonePermission(new Runnable() {
            @Override public void run() {
                startRecordingInternal(block, callback);
            }
        }, new PermissionError() {
            @Override public void onError(String message) {
                callback.onRecordingError(block, message, false);
            }
        });
    }

    private void startRecordingInternal(Models.Block block, RecordingCallback callback) {
        recordingError = null;
        if (tryStartRecording(block, callback, false)) return;
        if (tryStartRecording(block, callback, true)) return;
        callback.onRecordingError(block, "Kayıt başlatılamadı: " + errorMessage(recordingError), false);
    }

    private boolean tryStartRecording(Models.Block block, RecordingCallback callback, boolean amrFallback) {
        File temp = null;
        MediaRecorder candidate = null;
        try {
            temp = store.createAttachmentTempFile(amrFallback ? "3gp" : "m4a");
            candidate = new MediaRecorder();
            candidate.setAudioSource(MediaRecorder.AudioSource.MIC);
            candidate.setOutputFormat(amrFallback ? MediaRecorder.OutputFormat.THREE_GPP : MediaRecorder.OutputFormat.MPEG_4);
            candidate.setAudioEncoder(amrFallback ? MediaRecorder.AudioEncoder.AMR_NB : MediaRecorder.AudioEncoder.AAC);
            candidate.setOutputFile(temp);
            candidate.prepare();
            candidate.start();
            recorder = candidate;
            recordingTemp = temp;
            recordingBlock = block;
            recordingCallback = callback;
            recordingStartedAt = SystemClock.elapsedRealtime();
            startRecordingTicker();
            try { callback.onRecordingStarted(block); } catch (Exception ignored) {}
            return true;
        } catch (Exception e) {
            recordingError = e;
            if (candidate != null) {
                try { candidate.reset(); } catch (Exception ignored) {}
                try { candidate.release(); } catch (Exception ignored) {}
            }
            if (temp != null) store.discardAttachment(temp);
            return false;
        }
    }

    private void startRecordingTicker() {
        stopRecordingTicker();
        recordingTicker = new Runnable() {
            @Override public void run() {
                if (recorder == null) return;
                float amplitude = recordingAmplitude();
                RecordingCallback callback = recordingCallback;
                if (callback != null) callback.onRecordingProgress(recordingElapsedMs(), amplitude);
                mainHandler.postDelayed(this, 200L);
            }
        };
        mainHandler.post(recordingTicker);
    }

    private void stopRecordingTicker() {
        if (recordingTicker != null) {
            mainHandler.removeCallbacks(recordingTicker);
            recordingTicker = null;
        }
    }

    public void stopRecording() {
        if (recorder == null) return;
        stopRecordingTicker();
        MediaRecorder current = recorder;
        File temp = recordingTemp;
        Models.Block block = recordingBlock;
        RecordingCallback callback = recordingCallback;
        long duration = Math.max(0L, SystemClock.elapsedRealtime() - recordingStartedAt);
        try {
            current.stop();
        } catch (Exception e) {
            cancelRecordingInternal(false);
            if (callback != null) callback.onRecordingError(block, "Kayıt tamamlanamadı: " + errorMessage(e), false);
            return;
        }
        try { current.release(); } catch (Exception ignored) {}
        recorder = null;
        recordingTemp = null;
        recordingBlock = null;
        recordingCallback = null;
        recordingStartedAt = 0L;
        final File output;
        try {
            output = store.commitAttachment(temp);
            try {
                block.data.put("name", output.getName());
                block.data.put("duration", duration);
                block.data.put("source", "record");
            } catch (Exception ignored) {}
        } catch (Exception e) {
            if (temp != null) store.discardAttachment(temp);
            if (callback != null) callback.onRecordingError(block, "Kayıt dosyası kaydedilemedi: " + errorMessage(e), false);
            return;
        }
        if (callback != null) {
            try { callback.onRecordingFinished(block, output, duration); } catch (Exception ignored) {}
        }
    }

    public void cancelRecording() {
        cancelRecordingInternal(true);
    }

    private void cancelRecordingInternal(boolean notify) {
        stopRecordingTicker();
        MediaRecorder current = recorder;
        File temp = recordingTemp;
        Models.Block block = recordingBlock;
        RecordingCallback callback = recordingCallback;
        recorder = null;
        recordingTemp = null;
        recordingBlock = null;
        recordingCallback = null;
        recordingStartedAt = 0L;
        if (current != null) {
            try { current.reset(); } catch (Exception ignored) {}
            try { current.release(); } catch (Exception ignored) {}
        }
        if (temp != null) store.discardAttachment(temp);
        if (notify && callback != null) callback.onRecordingError(block, "Kayıt iptal edildi", true);
    }

    // --- Oynatma ---

    public String playbackState(Models.Block block) {
        if (player == null || playbackBlock != block) return STATE_IDLE;
        if (!playbackPrepared) return STATE_PREPARING;
        try {
            return player.isPlaying() ? STATE_PLAYING : STATE_PAUSED;
        } catch (Exception e) {
            return STATE_IDLE;
        }
    }

    public void setPlaybackCallback(PlaybackCallback callback) {
        if (playbackBlock != null) playbackCallback = callback;
    }

    public int playbackPosition(Models.Block block) {
        if (player == null || playbackBlock != block || !playbackPrepared) return 0;
        try {
            return player.getCurrentPosition();
        } catch (Exception e) {
            return 0;
        }
    }

    public int playbackDuration(Models.Block block) {
        if (player == null || playbackBlock != block || !playbackPrepared) return 0;
        try {
            return player.getDuration();
        } catch (Exception e) {
            return 0;
        }
    }

    public void seekPlayback(Models.Block block, float fraction, PlaybackCallback callback) {
        if (block == null || callback == null || player == null || playbackBlock != block || !playbackPrepared) return;
        try {
            int duration = Math.max(0, player.getDuration());
            float safeFraction = Math.max(0f, Math.min(1f, fraction));
            int position = Math.round(duration * safeFraction);
            player.seekTo(position);
            callback.onPlaybackProgress(block, position, duration);
        } catch (Exception e) {
            callback.onPlaybackState(block, playbackState(block), "Oynatma konumu değiştirilemedi");
        }
    }

    public void togglePlayback(final Models.Block block, final Store store, final PlaybackCallback callback) {
        if (block == null || callback == null || released) return;
        if (playbackBlock == block && player != null) {
            if (!playbackPrepared) {
                callback.onPlaybackState(block, STATE_PREPARING, null);
                return;
            }
            try {
                if (player.isPlaying()) {
                    player.pause();
                    stopPlaybackTicker();
                    callback.onPlaybackState(block, STATE_PAUSED, null);
                } else {
                    player.start();
                    startPlaybackTicker();
                    callback.onPlaybackState(block, STATE_PLAYING, null);
                }
            } catch (Exception e) {
                callback.onPlaybackState(block, STATE_IDLE, "Oynatma denetlenemedi: " + errorMessage(e));
            }
            return;
        }
        stopPlayback();
        final int session = ++playbackSession;
        String name = BlockRegistry.attachmentName(block);
        final File file = store.attachmentFile(name);
        if (name.isEmpty() || !file.exists()) {
            callback.onPlaybackState(block, STATE_IDLE, "Ses dosyası bulunamadı");
            return;
        }
        try {
            player = new MediaPlayer();
            playbackBlock = block;
            playbackCallback = callback;
            playbackPrepared = false;
            player.setDataSource(file.getAbsolutePath());
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer mp) {
                    if (session != playbackSession) {
                        try { mp.release(); } catch (Exception ignored) {}
                        return;
                    }
                    playbackPrepared = true;
                    if (hostPaused) {
                        notifyPlayback(STATE_PAUSED, null);
                        return;
                    }
                    try {
                        mp.start();
                        startPlaybackTicker();
                        notifyPlayback(STATE_PLAYING, null);
                    } catch (Exception e) {
                        stopPlaybackTicker();
                        notifyPlayback(STATE_IDLE, "Oynatma başlatılamadı: " + errorMessage(e));
                    }
                }
            });
            player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer mp) {
                    if (session != playbackSession) return;
                    Models.Block completedBlock = playbackBlock;
                    PlaybackCallback cb = playbackCallback;
                    releasePlayback();
                    if (cb != null && completedBlock != null) cb.onPlaybackState(completedBlock, STATE_IDLE, null);
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer mp, int what, int extra) {
                    if (session != playbackSession) return true;
                    Models.Block failedBlock = playbackBlock;
                    PlaybackCallback cb = playbackCallback;
                    String error = MediaInspector.playbackError(what, extra);
                    if (failedBlock != null && failedBlock.data != null) {
                        String codecs = failedBlock.data.optString("codecSummary", "");
                        if (codecs.length() > 0) error += "; codec: " + codecs;
                    }
                    releasePlayback();
                    if (cb != null && failedBlock != null) cb.onPlaybackState(failedBlock, STATE_IDLE, error);
                    return true;
                }
            });
            player.prepareAsync();
            callback.onPlaybackState(block, STATE_PREPARING, null);
        } catch (Exception e) {
            releasePlayback();
            callback.onPlaybackState(block, STATE_IDLE, "Ses dosyası açılamadı: " + errorMessage(e));
        }
    }

    private void startPlaybackTicker() {
        stopPlaybackTicker();
        playbackTicker = new Runnable() {
            @Override public void run() {
                if (hostPaused || player == null || !playbackPrepared) return;
                try {
                    Models.Block block = playbackBlock;
                    PlaybackCallback callback = playbackCallback;
                    if (block != null && callback != null) {
                        callback.onPlaybackProgress(block, player.getCurrentPosition(), player.getDuration());
                    }
                } catch (Exception ignored) {}
                mainHandler.postDelayed(this, 250L);
            }
        };
        mainHandler.post(playbackTicker);
    }

    private void stopPlaybackTicker() {
        if (playbackTicker != null) {
            mainHandler.removeCallbacks(playbackTicker);
            playbackTicker = null;
        }
    }

    private void notifyPlayback(String state, String error) {
        Models.Block block = playbackBlock;
        PlaybackCallback callback = playbackCallback;
        if (callback != null && block != null) callback.onPlaybackState(block, state, error);
    }

    public void stopPlayback() {
        Models.Block block = playbackBlock;
        PlaybackCallback callback = playbackCallback;
        releasePlayback();
        if (callback != null && block != null) callback.onPlaybackState(block, STATE_IDLE, null);
    }

    private void pausePlayback() {
        if (player == null || !playbackPrepared) return;
        try {
            if (player.isPlaying()) {
                player.pause();
                stopPlaybackTicker();
                notifyPlayback(STATE_PAUSED, null);
            }
        } catch (Exception ignored) {}
    }

    private void releasePlayback() {
        playbackSession++;
        stopPlaybackTicker();
        MediaPlayer current = player;
        player = null;
        playbackBlock = null;
        playbackCallback = null;
        playbackPrepared = false;
        if (current != null) {
            try { current.release(); } catch (Exception ignored) {}
        }
    }

    // --- Dosya codec doğrulaması ---

    public void validateAudio(final File file, final ValidationCallback callback) {
        if (file == null || callback == null) return;
        if (released) { callback.onInvalid(MediaInspector.CANCELLED); return; }
        mediaInspector.validate(file, false, new MediaInspector.ValidationCallback() {
            @Override public void onValid(MediaInspector.Info info) {
                callback.onValid(info.file, info.durationMs);
            }
            @Override public void onInvalid(String message) {
                callback.onInvalid(message);
            }
        });
    }

    public void validateAudioDetailed(final File file, final MediaInspector.ValidationCallback callback) {
        if (file == null || callback == null) return;
        if (released) { callback.onInvalid(MediaInspector.CANCELLED); return; }
        mediaInspector.validate(file, false, callback);
    }

    public void validateVideoDetailed(final File file, final MediaInspector.ValidationCallback callback) {
        if (file == null || callback == null) return;
        if (released) { callback.onInvalid(MediaInspector.CANCELLED); return; }
        mediaInspector.validate(file, true, callback);
    }

    public void onHostPause() {
        hostPaused = true;
        if (speechRecognizer != null) cancelSpeech();
        if (recorder != null) stopRecording();
        pausePlayback();
    }

    public void onHostResume() {
        hostPaused = false;
    }

    public void release() {
        if (released) return;
        released = true;
        hostPaused = true;
        cleanupSpeech();
        cancelRecordingInternal(false);
        releasePlayback();
        pendingPermissionAction = null;
        pendingPermissionError = null;
        mediaInspector.release();
    }

    private static String errorMessage(Throwable error) {
        if (error == null) return "bilinmeyen hata";
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
