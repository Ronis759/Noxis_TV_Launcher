package tv.noxis.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Проверка и установка обновлений из GitHub Releases (репозиторий Ronis759/Noxis_TV_Launcher).
 * У CI-сборок versionCode равен номеру запуска GitHub Actions, тег релиза — v<номер>: обновление предлагается,
 * если номер последнего релиза больше установленного versionCode. APK перед установкой сверяется
 * с контрольной суммой SHA-256 из релиза (поле digest ассета или файл *.sha256 рядом с APK).
 */
public final class Updater {
    private Updater() {}

    public static final String REPO = "Ronis759/Noxis_TV_Launcher";

    private static final String UA = "NoxisTVLauncher (Android TV)";
    private static final int MAX_JSON = 1024 * 1024;
    private static final long MAX_APK = 200L * 1024 * 1024;
    private static final int MAX_SUM = 4096;

    /** Данные последнего релиза: номер сборки из тега, ссылка на APK и его контрольная сумма. */
    public static class Info {
        public final long code;         // номер сборки из тега релиза (v5 -> 5)
        public final String tag;        // тег релиза (v5)
        public final String name;       // название релиза
        public final String url;        // ссылка на скачивание APK
        public final long size;         // размер APK, байт
        public final String sha256;     // контрольная сумма APK

        Info(long code, String tag, String name, String url, long size, String sha256) {
            this.code = code; this.tag = tag; this.name = name; this.url = url; this.size = size; this.sha256 = sha256;
        }

        /** Одна строка для хранения найденного обновления в настройках: статус «доступна сборка» переживает перезапуск. */
        public String encode() { return tag + "\n" + name + "\n" + url + "\n" + size + "\n" + sha256 + "\n" + code; }

        /** Обратное к encode; null — строка повреждена или ссылка не https. */
        public static Info decode(String s) {
            if (s == null) return null;
            String[] p = s.split("\n");
            if (p.length != 6) return null;
            try {
                long code = Long.parseLong(p[5].trim());
                long size = Long.parseLong(p[3].trim());
                if (!p[2].startsWith("https://") || p[4].length() != 64) return null;
                return new Info(code, p[0], p[1], p[2], size, p[4]);
            } catch (NumberFormatException e) { return null; }
        }
    }

    /** versionCode установленного приложения; при ошибке — максимум, чтобы обновление не предлагалось. */
    public static long installedCode(Context c) {
        try { return (long) c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; }
        catch (Throwable t) { return Long.MAX_VALUE; }
    }

    private static String http(String url, int max) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", UA);
        int code = c.getResponseCode();
        if (code == 404) throw new Exception(L.t("релизов пока нет"));
        if (code != 200) throw new Exception("HTTP " + code);
        InputStream in = c.getInputStream();
        try {
            StringBuilder sb = new StringBuilder();
            byte[] buf = new byte[8192];
            int total = 0, n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > max) throw new Exception(L.t("ответ слишком большой"));
                sb.append(new String(buf, 0, n, "UTF-8"));
            }
            return sb.toString();
        } finally { in.close(); c.disconnect(); }
    }

    /** Последний релиз с APK. null — в релизе нет APK. Бросает Exception с понятным текстом при ошибке. */
    public static Info fetch() throws Exception {
        JSONObject j = new JSONObject(http("https://api.github.com/repos/" + REPO + "/releases/latest", MAX_JSON));
        String tag = j.optString("tag_name", "");
        String name = j.optString("name", tag);
        long code = -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+").matcher(tag);
        while (m.find()) code = Long.parseLong(m.group());       // берём последнюю цифру тега (v12 -> 12)
        if (code < 0) throw new Exception(L.t("не удалось определить номер сборки в релизе"));
        JSONArray assets = j.optJSONArray("assets");
        if (assets == null) return null;
        String apkUrl = null, sha = null, sumUrl = null;
        long apkSize = 0;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            String n = a.optString("name", "");
            String ln = n.toLowerCase(L.locale());
            if (ln.endsWith(".apk") && apkUrl == null) {
                apkUrl = a.optString("browser_download_url", "");
                apkSize = a.optLong("size", 0);
                sha = parseDigest(a.optString("digest", ""));
            } else if (ln.endsWith(".sha256") && sumUrl == null) {
                sumUrl = a.optString("browser_download_url", "");
            }
        }
        if (apkUrl == null) return null;
        if (!apkUrl.startsWith("https://")) throw new Exception(L.t("ссылка на APK не https"));
        if (sha == null && sumUrl != null && sumUrl.startsWith("https://")) {
            sha = parseDigest(http(sumUrl, MAX_SUM));            // содержимое файла суммы: 64 hex-символа
        }
        if (sha == null) throw new Exception(L.t("в релизе нет контрольной суммы SHA-256 — установка отменена"));
        return new Info(code, tag, name, apkUrl, apkSize, sha);
    }

    /** Из поля digest (sha256:ABCD…) или файла суммы берёт чистые 64 hex-символа. */
    private static String parseDigest(String s) {
        if (s == null) return null;
        s = s.trim();
        if (s.startsWith("sha256:")) s = s.substring(7).trim();
        return s.matches("[0-9a-fA-F]{64}") ? s.toLowerCase(L.locale()) : null;
    }

    /** Скачивает APK во внутреннюю папку и сверяет размер и SHA-256. Уже скачанный корректный файл используется повторно. */
    public static File download(Context ctx, Info info) throws Exception {
        File dir = new File(ctx.getFilesDir(), "updates");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, "update-" + info.code + ".apk");
        File[] old = dir.listFiles();
        if (old != null) for (File x : old) if (!x.equals(f)) x.delete();
        // уже скачанный файл годится, только если сумма совпала: кусок обрыва и испорченный файл не пропускаем
        if (f.exists() && (info.size <= 0 || f.length() == info.size) && sha256(f).equalsIgnoreCase(info.sha256)) return f;
        f.delete();
        HttpURLConnection c = (HttpURLConnection) new URL(info.url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", UA);
        c.setInstanceFollowRedirects(true);
        int code = c.getResponseCode();
        if (code != 200) throw new Exception("HTTP " + code);
        InputStream in = c.getInputStream();
        FileOutputStream out = new FileOutputStream(f);
        try {
            byte[] buf = new byte[16384];
            long total = 0; int n;
            while ((n = in.read(buf)) > 0) {
                total += n;
                if (total > MAX_APK) { out.close(); f.delete(); throw new Exception(L.t("файл слишком большой")); }
                out.write(buf, 0, n);
            }
            out.close();
        } finally { in.close(); c.disconnect(); }
        // APK — zip: у целого файла в начале PK\x03\x04; страница-заглушка прокси или обрыв так не начинаются
        boolean okHead = false;
        FileInputStream fin = new FileInputStream(f);
        try {
            byte[] head = new byte[4];
            okHead = fin.read(head) == 4 && head[0] == 'P' && head[1] == 'K' && head[2] == 3 && head[3] == 4;
        } finally { fin.close(); }
        if (!okHead) { f.delete(); throw new Exception(L.t("скачанный файл повреждён — установка отменена")); }
        if (info.size > 0 && f.length() != info.size) { f.delete(); throw new Exception(L.t("файл загружен не полностью")); }
        if (!sha256(f).equalsIgnoreCase(info.sha256)) { f.delete(); throw new Exception(L.t("контрольная сумма не совпала — файл удалён")); }
        return f;
    }

    private static String sha256(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        FileInputStream in = new FileInputStream(f);
        try {
            byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) d.update(buf, 0, n);
        } finally { in.close(); }
        StringBuilder sb = new StringBuilder();
        for (byte b : d.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    /** Запускает системный установщик. null — всё в порядке, иначе текст ошибки для пользователя. */
    public static String install(Activity a, File f) {
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
                return L.t("Разрешите установку из этого приложения и нажмите «Проверить обновление» ещё раз");
            } catch (Exception e) {
                return L.t("Разрешите установку из неизвестных источников в настройках ТВ");
            }
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(ApkProvider.uriFor(a, f), "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(i);
            return null;
        } catch (Exception e) {
            return L.t("На устройстве нет установщика приложений. Установите APK вручную");
        }
    }
}
