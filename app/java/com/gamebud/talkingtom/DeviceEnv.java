package com.gamebud.talkingtom;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Display;
import android.webkit.WebView;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Locale;

/**
 * DeviceEnv · 启动时读取系统版本 / 机型 / ROM / 硬件信息，
 * 并按「系统版本等级 + 机型画像」计算液态玻璃适配方案（与 assets/js/env.js 规则一致）。
 */
public final class DeviceEnv {

    private DeviceEnv() {}

    public static String detect(Context ctx) {
        try {
            JSONObject env = build(ctx);
            return env.toString();
        } catch (Throwable t) {
            return fallbackJson();
        }
    }

    private static JSONObject build(Context ctx) throws Exception {
        int sdk = Build.VERSION.SDK_INT;
        String release = Build.VERSION.RELEASE == null ? String.valueOf(sdk) : Build.VERSION.RELEASE;
        String manufacturer = safe(Build.MANUFACTURER);
        String brand = safe(Build.BRAND);
        String model = safe(Build.MODEL);
        String device = safe(Build.DEVICE);
        String hardware = safe(Build.HARDWARE);

        String rom = detectRom(release);
        String socRaw = "";
        try { socRaw = Build.SOC_MODEL == null ? "" : Build.SOC_MODEL; } catch (Throwable ignored) {}
        if (socRaw == null || socRaw.trim().isEmpty() || "unknown".equalsIgnoreCase(socRaw)) {
            socRaw = hardware;
        }

        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        String ramText = "";
        int ramGB = 8;
        boolean lowRam = false;
        if (am != null) {
            am.getMemoryInfo(mi);
            lowRam = am.isLowRamDevice();
            double gb = mi.totalMem / 1024.0 / 1024.0 / 1024.0;
            ramGB = (int) Math.round(gb);
            ramText = String.format(Locale.US, "%.1f", gb);
        }

        float refresh = 60f;
        int w = 1080, h = 2400, dpi = 440;
        try {
            DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
            if (d != null) {
                refresh = d.getRefreshRate();
                Point p = new Point();
                d.getRealSize(p);
                if (p.x > 0 && p.y > 0) { w = p.x; h = p.y; }
            }
        } catch (Throwable ignored) {}
        try {
            DisplayMetrics metrics = ctx.getResources().getDisplayMetrics();
            dpi = metrics.densityDpi;
        } catch (Throwable ignored) {}

        String abi = Build.SUPPORTED_ABIS != null && Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "";
        String webview = detectWebView(ctx);
        String appVersion = "1.0.0";
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (pi.versionName != null) appVersion = pi.versionName;
        } catch (Throwable ignored) {}

        /* ---------- 机型画像 ---------- */
        String upModel = model.toUpperCase(Locale.US);
        String[] profile = matchProfile(upModel, device);
        String profileKey, profileName, cls, soc, note;
        int maxLevel = 5;
        double refractScale = 1.0, elasticScale = 1.0;
        int blurMax = 99, fpsCap = 60;
        boolean dispZero = false;

        if (profile != null) {
            profileKey = profile[0]; profileName = profile[1]; cls = profile[2]; soc = profile[3];
            note = profile[4]; maxLevel = Integer.parseInt(profile[5]);
            blurMax = Integer.parseInt(profile[6]);
            refractScale = Double.parseDouble(profile[7]);
            elasticScale = Double.parseDouble(profile[8]);
            fpsCap = Integer.parseInt(profile[9]);
            dispZero = "1".equals(profile[10]);
        } else {
            profileKey = "generic";
            profileName = (manufacturer.isEmpty() ? "" : (brand.isEmpty() ? manufacturer : brand) + " ") + model;
            soc = socRaw;
            if (ramGB <= 3 || lowRam) {
                cls = "入门"; maxLevel = 2; blurMax = 8; fpsCap = 30; elasticScale = 0.8; refractScale = 1.0; dispZero = true;
                note = "通用入门画像（内存 ≤3GB）：液态玻璃上限 L2，模糊降至 8px，关闭色散，帧率上限 30fps。";
            } else if (ramGB <= 6) {
                cls = "中端"; maxLevel = 3; refractScale = 0.85;
                note = "通用中端画像（内存 " + ramText + "GB）：液态玻璃上限 L3，折射强度 ×0.85，60fps。";
            } else {
                cls = "旗舰"; maxLevel = 5;
                note = "通用旗舰画像（内存 " + ramText + "GB）：按系统版本启用液态玻璃，60fps。";
            }
        }

        /* ---------- 系统版本 → 液态玻璃等级 ---------- */
        int level = levelForSdk(sdk);
        if (level > maxLevel) level = maxLevel;

        double blur = new double[]{0, 6, 10, 14, 18, 22}[level];
        double sat = new double[]{1.0, 1.15, 1.3, 1.45, 1.6, 1.8}[level];
        double refract = new double[]{0, 0, 0.25, 0.55, 0.85, 1.0}[level];
        double disp = new double[]{0, 0, 0, 0.25, 0.65, 1.0}[level];
        double spec = new double[]{0.25, 0.4, 0.55, 0.75, 0.9, 1.0}[level];
        double elastic = new double[]{0.2, 0.45, 0.65, 0.8, 0.9, 1.0}[level];
        int fps = level <= 1 ? 30 : 60;

        if (blur > blurMax) blur = blurMax;
        refract = round2(refract * refractScale);
        elastic = round2(elastic * elasticScale);
        if (fpsCap < fps) fps = fpsCap;
        if (dispZero) disp = 0;
        if (refresh < 50 && fps > 30) fps = 30;

        String androidName = androidName(sdk, release);
        String levelName = new String[]{"兼容玻璃", "轻量玻璃", "标准液态玻璃", "进阶液态玻璃", "完整液态玻璃", "原生液态玻璃 · 满血版"}[level];
        String levelDesc = new String[]{
                "Android 8 以下：无实时模糊，采用半透明渐变 + 描边兜底",
                "Android 8–9：低半径模糊 + 静态高光，帧率上限 30",
                "Android 10–11：中等模糊 + 透镜高光，关闭色散",
                "Android 12：实时模糊 + 轻量折射，色散减弱",
                "Android 13–15：实时模糊 + 折射波纹 + 色散（标准强度）",
                "Android 16 旗舰适配：实时光学模糊 + 折射波纹 + 色散 + 流动高光全部开启"}[level];

        JSONObject params = new JSONObject();
        params.put("blur", (int) Math.round(blur));
        params.put("sat", sat);
        params.put("refract", refract);
        params.put("disp", disp);
        params.put("spec", spec);
        params.put("elastic", elastic);
        params.put("fps", fps);

        JSONObject o = new JSONObject();
        o.put("sdkInt", sdk);
        o.put("release", release);
        o.put("androidName", androidName);
        o.put("manufacturer", manufacturer);
        o.put("brand", brand);
        o.put("model", model);
        o.put("device", device);
        o.put("rom", rom);
        o.put("soc", soc);
        o.put("ramGB", ramGB);
        o.put("isLowRam", lowRam);
        o.put("abi", abi);
        o.put("refreshRate", Math.round(refresh));
        o.put("widthPx", w);
        o.put("heightPx", h);
        o.put("dpi", dpi);
        o.put("webview", webview);
        o.put("appVersion", appVersion);
        o.put("profileKey", profileKey);
        o.put("profileName", profileName);
        o.put("deviceClass", cls);
        o.put("glassLevel", level);
        o.put("glassBadge", "L" + level);
        o.put("glassName", levelName);
        o.put("glassShort", new String[]{"兼容", "轻量", "标准", "进阶", "完整", "原生满血"}[level]);
        o.put("glassDesc", levelDesc);
        o.put("params", params);
        o.put("note", note);
        o.put("reason", androidName + "（API " + sdk + "）→ 匹配「" + profileName + "」→ 启用 " + levelName);
        o.put("mock", "native");
        return o;
    }

    private static int levelForSdk(int sdk) {
        if (sdk >= 36) return 5;
        if (sdk >= 33) return 4;
        if (sdk >= 31) return 3;
        if (sdk >= 29) return 2;
        if (sdk >= 26) return 1;
        return 0;
    }

    private static double round2(double v) { return Math.round(v * 100) / 100.0; }

    private static String androidName(int sdk, String release) {
        switch (sdk) {
            case 24: return "Android 7.0";
            case 25: return "Android 7.1";
            case 26: return "Android 8.0";
            case 27: return "Android 8.1";
            case 28: return "Android 9";
            case 29: return "Android 10";
            case 30: return "Android 11";
            case 31: return "Android 12";
            case 32: return "Android 12L";
            case 33: return "Android 13";
            case 34: return "Android 14";
            case 35: return "Android 15";
            case 36: return "Android 16";
            case 37: return "Android 17";
            default: return "Android " + release;
        }
    }

    /* 机型专属画像：{key, name, class, soc, note, maxLevel, blurMax, refractScale, elasticScale, fpsCap, dispZero} */
    private static String[] matchProfile(String upModel, String device) {
        String dev = device == null ? "" : device.toLowerCase(Locale.US);
        if (startsWithAny(upModel, "2211133C", "2211133G", "22127RK46C") || dev.equals("fuxi")) {
            return new String[]{"xiaomi13", "小米13", "旗舰", "骁龙 8 Gen 2",
                    "旗舰平台（骁龙 8 Gen 2 · 12GB）：满血液态玻璃，模糊 22px，折射 / 色散 / 高光全开，60fps。",
                    "5", "99", "1.0", "1.0", "60", "0"};
        }
        if (startsWithAny(upModel, "23117RK66C", "23117RK66G") || dev.equals("manet")) {
            return new String[]{"k70pro", "Redmi K70 Pro", "旗舰", "骁龙 8 Gen 3",
                    "旗舰平台（骁龙 8 Gen 3）：满血液态玻璃，模糊 22px，折射 / 色散 / 高光全开，60fps。",
                    "5", "99", "1.0", "1.0", "60", "0"};
        }
        if (startsWithAny(upModel, "M2011K2C", "M2011K2G") || dev.equals("venus")) {
            return new String[]{"mi11", "小米11", "旗舰", "骁龙 888",
                    "旗舰平台（骁龙 888）：完整液态玻璃，按系统版本启用折射与色散。",
                    "5", "99", "1.0", "1.0", "60", "0"};
        }
        if (startsWithAny(upModel, "M2101K6C", "M2101K6G")) {
            return new String[]{"mi11pro", "小米11 Pro", "旗舰", "骁龙 888",
                    "旗舰平台（骁龙 888）：完整液态玻璃，按系统版本启用折射与色散。",
                    "5", "99", "1.0", "1.0", "60", "0"};
        }
        if (startsWithAny(upModel, "M2102K1C", "M2102K1G") || dev.equals("star")) {
            return new String[]{"mi11ultra", "小米11 Ultra", "旗舰", "骁龙 888",
                    "旗舰平台（骁龙 888）：完整液态玻璃，按系统版本启用折射与色散。",
                    "5", "99", "1.0", "1.0", "60", "0"};
        }
        if (startsWithAny(upModel, "M2101K9C", "M2101K9G", "2109119DG") || dev.equals("lisa")) {
            return new String[]{"mi11lite", "小米11青春版", "轻旗舰", "骁龙 780G",
                    "轻旗舰平台（骁龙 780G）：液态玻璃上限 L4，折射强度 ×0.85，色散保留 65%，60fps。",
                    "4", "99", "0.85", "1.0", "60", "0"};
        }
        if (startsWithAny(upModel, "PBAM00", "PBAC00", "PBAT00", "PBBT00") || dev.contains("a5")) {
            return new String[]{"oppoa5", "OPPO A5", "入门", "骁龙 450",
                    "入门机型（骁龙 450）：液态玻璃上限 L2，模糊半径降至 8px，关闭色散，帧率上限 30fps。",
                    "2", "8", "1.0", "0.8", "30", "1"};
        }
        if (startsWithAny(upModel, "SM-N9300", "SM-N930F", "SM-N930K", "SM-N930S") || dev.equals("grace")) {
            return new String[]{"galaxynote7", "三星 Galaxy Note7", "经典旗舰", "Exynos 8890",
                    "老机型（Exynos 8890）：液态玻璃上限 L1，低半径模糊，帧率上限 30fps。",
                    "1", "99", "1.0", "0.8", "30", "0"};
        }
        return null;
    }

    private static boolean startsWithAny(String s, String... prefixes) {
        for (String p : prefixes) { if (s.startsWith(p.toUpperCase(Locale.US))) return true; }
        return false;
    }

    private static String detectRom(String release) {
        String miOs = prop("ro.mi.os.version.name");
        if (!miOs.isEmpty()) {
            String v = "澎湃OS " + miOs.replaceAll("^OS", "");
            return v;
        }
        String miui = prop("ro.miui.ui.version.name");
        if (!miui.isEmpty()) return "MIUI " + miui;
        String color = prop("ro.build.version.oplusrom.display");
        if (!color.isEmpty()) return "ColorOS " + color;
        String oppo = prop("ro.build.version.opporom");
        if (!oppo.isEmpty()) return "ColorOS " + oppo;
        String oneui = prop("ro.build.version.oneui");
        if (!oneui.isEmpty()) return "One UI " + oneui;
        String vivo = prop("ro.vivo.os.name");
        if (!vivo.isEmpty()) return vivo + " " + prop("ro.vivo.os.version");
        String emui = prop("ro.build.version.emui");
        if (!emui.isEmpty()) return "EMUI " + emui;
        String harmony = prop("ro.harmony.version");
        if (!harmony.isEmpty()) return "HarmonyOS " + harmony;
        String disp = prop("ro.build.display.id");
        if (!disp.isEmpty()) return disp;
        return "Android " + release;
    }

    private static String prop(String key) {
        String v = "";
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"getprop", key});
            BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line;
            StringBuilder sb = new StringBuilder();
            while ((line = br.readLine()) != null) sb.append(line.trim());
            br.close();
            v = sb.toString().trim();
        } catch (Throwable ignored) {}
        if (v == null) v = "";
        if ("unknown".equalsIgnoreCase(v)) v = "";
        return v;
    }

    private static String detectWebView(Context ctx) {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                android.content.pm.PackageInfo pi = WebView.getCurrentWebViewPackage();
                if (pi != null) {
                    String ver = pi.versionName == null ? "" : pi.versionName;
                    int idx = ver.indexOf(' ');
                    if (idx > 0) ver = ver.substring(0, idx);
                    return "Android System WebView " + ver;
                }
            }
        } catch (Throwable ignored) {}
        return "Android System WebView";
    }

    private static String safe(String s) { return s == null ? "" : s.trim(); }

    private static String fallbackJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("sdkInt", Build.VERSION.SDK_INT);
            o.put("release", Build.VERSION.RELEASE);
            o.put("androidName", androidName(Build.VERSION.SDK_INT, Build.VERSION.RELEASE));
            o.put("manufacturer", safe(Build.MANUFACTURER));
            o.put("brand", safe(Build.BRAND));
            o.put("model", safe(Build.MODEL));
            o.put("device", safe(Build.DEVICE));
            o.put("rom", "Android " + Build.VERSION.RELEASE);
            o.put("soc", "未知");
            o.put("ramGB", 8);
            o.put("refreshRate", 60);
            o.put("widthPx", 1080);
            o.put("heightPx", 2400);
            o.put("dpi", 440);
            o.put("webview", "Android System WebView");
            o.put("appVersion", "1.0.0");
            o.put("profileKey", "generic");
            o.put("profileName", safe(Build.MODEL));
            o.put("deviceClass", "旗舰");
            int lv = levelForSdk(Build.VERSION.SDK_INT);
            o.put("glassLevel", lv);
            o.put("glassBadge", "L" + lv);
            o.put("glassName", "液态玻璃");
            o.put("glassShort", "自动");
            o.put("glassDesc", "按系统版本自动适配");
            JSONObject p = new JSONObject();
            p.put("blur", 14); p.put("sat", 1.45); p.put("refract", 0.55); p.put("disp", 0.25);
            p.put("spec", 0.75); p.put("elastic", 0.8); p.put("fps", 60);
            o.put("params", p);
            o.put("note", "已启用兼容适配。");
            o.put("reason", "兜底适配");
            o.put("mock", "fallback");
            return o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }
}
