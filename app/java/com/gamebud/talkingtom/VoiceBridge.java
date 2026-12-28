package com.gamebud.talkingtom;

import android.content.Context;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.webkit.JavascriptInterface;

import org.json.JSONObject;

import java.util.Locale;

/**
 * VoiceBridge · 系统 TextToSpeech 朗读桥
 * 前端 window.AndroidVoice.getInfo() / speak(text, langTag, pitch, rate, id) / stop()
 * 语速、音高由前端传入；缺失语音包的语言由前端自动退回 WebAudio 合成音。
 */
public class VoiceBridge {

    public interface Callback { void onJs(String script); }

    private static final String[] CODES = {"zh-CN", "en-US", "ja-JP", "ko-KR", "fr-FR", "de-DE", "es-ES", "ru-RU"};

    private final Callback cb;
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private String engineName = "系统语音引擎";

    public VoiceBridge(Context ctx, Callback cb) {
        this.cb = cb;
        try {
            tts = new TextToSpeech(ctx.getApplicationContext(), new TextToSpeech.OnInitListener() {
                @Override public void onInit(int status) {
                    if (status == TextToSpeech.SUCCESS && tts != null) {
                        ready = true;
                        try {
                            String eng = tts.getDefaultEngine();
                            if (eng != null) engineName = prettyEngine(eng);
                        } catch (Throwable ignored) {}
                        try {
                            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                                @Override public void onStart(String utteranceId) {}
                                @Override public void onDone(String utteranceId) { emit(utteranceId, "done"); }
                                @Override public void onError(String utteranceId) { emit(utteranceId, "error"); }
                                @Override public void onStop(String utteranceId, boolean interrupted) { emit(utteranceId, "stop"); }
                            });
                        } catch (Throwable ignored) {}
                    }
                }
            });
        } catch (Throwable t) {
            tts = null;
            ready = false;
        }
    }

    private static String prettyEngine(String pkg) {
        String p = pkg.toLowerCase(Locale.US);
        if (p.contains("google")) return "Google 语音引擎";
        if (p.contains("xiaomi") || p.contains("miui")) return "小爱语音引擎";
        if (p.contains("iflytek") || p.contains("speech")) return "讯飞语音引擎";
        if (p.contains("samsung")) return "三星语音引擎";
        if (p.contains("oppo") || p.contains("heytap")) return "OPPO 语音引擎";
        if (p.contains("vivo") || p.contains("bbk")) return "vivo 语音引擎";
        if (p.contains("baidu")) return "百度语音引擎";
        if (p.contains("huawei")) return "华为语音引擎";
        return "系统语音引擎（" + pkg + "）";
    }

    private void emit(String id, String ev) {
        if (id == null) return;
        String safe = id.replace("'", "");
        cb.onJs("window.__voiceEvent && window.__voiceEvent('" + safe + "','" + ev + "')");
    }

    @JavascriptInterface
    public String getInfo() {
        JSONObject o = new JSONObject();
        try {
            o.put("ready", ready);
            o.put("engine", engineName);
            JSONObject langs = new JSONObject();
            if (ready && tts != null) {
                for (String c : CODES) {
                    boolean ok = false;
                    try {
                        ok = tts.isLanguageAvailable(Locale.forLanguageTag(c)) >= TextToSpeech.LANG_AVAILABLE;
                    } catch (Throwable ignored) {}
                    langs.put(c, ok);
                }
            }
            o.put("langs", langs);
        } catch (Throwable ignored) {}
        return o.toString();
    }

    @JavascriptInterface
    public boolean speak(String text, String langTag, float pitch, float rate, String id) {
        if (!ready || tts == null || text == null || text.trim().isEmpty()) return false;
        try {
            Locale loc = Locale.forLanguageTag(langTag == null ? "zh-CN" : langTag);
            if (tts.isLanguageAvailable(loc) < TextToSpeech.LANG_AVAILABLE) return false;
            tts.setLanguage(loc);
            tts.setPitch(pitch <= 0 ? 1.0f : pitch);
            tts.setSpeechRate(rate <= 0 ? 1.0f : rate);
            Bundle params = new Bundle();
            return tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, id) == TextToSpeech.SUCCESS;
        } catch (Throwable t) {
            return false;
        }
    }

    @JavascriptInterface
    public void stop() {
        try { if (tts != null) tts.stop(); } catch (Throwable ignored) {}
    }

    public void shutdown() {
        try {
            if (tts != null) { tts.stop(); tts.shutdown(); }
        } catch (Throwable ignored) {}
        tts = null;
        ready = false;
    }
}
