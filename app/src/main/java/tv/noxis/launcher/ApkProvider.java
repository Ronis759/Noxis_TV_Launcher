package tv.noxis.launcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Раздаёт скачанный APK системному установщику — аналог FileProvider, но без AndroidX.
 * Отдаёт только файлы из внутренней папки updates/ и только по имени из безопасных символов.
 */
public class ApkProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }

    /** content://<package>.apkprovider/updates/<имя файла> */
    public static Uri uriFor(Context c, File f) {
        return new Uri.Builder()
                .scheme("content")
                .authority(c.getPackageName() + ".apkprovider")
                .appendPath("updates")
                .appendPath(f.getName())
                .build();
    }

    @Override public String getType(Uri uri) {
        String p = uri.getPath();
        return p != null && p.endsWith(".apk") ? "application/vnd.android.package-archive" : "application/octet-stream";
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || !name.matches("[A-Za-z0-9._-]{1,64}")) throw new FileNotFoundException(uri.toString());
        File f = new File(new File(getContext().getFilesDir(), "updates"), name);
        if (!f.isFile()) throw new FileNotFoundException(name);
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
