package dev.bill.openclone.spoof;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * High-priority initialization provider injected into cloned APKs when device
 * or signature spoofing is enabled. Runs before the host app's
 * {@code Application.onCreate()} and catches every {@link Throwable} so it can
 * never crash the cloned app.
 */
public final class OpenCloneSpoofProvider extends ContentProvider {

    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);

    @Override
    public boolean onCreate() {
        try {
            if (INITIALIZED.compareAndSet(false, true)) {
                Context context = getContext();
                applyConfig(context, SpoofConfig.load(context));
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    static void applyConfig(Context context, SpoofConfig config) {
        if (config == null) {
            return;
        }
        try {
            if (config.hasDeviceSpoof()) {
                BuildSpoofer.apply(config);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (config.spoofSignature && config.originalSignatures.length > 0) {
                SignatureSpoofer.apply(context, config.originalSignatures);
            }
        } catch (Throwable ignored) {
        }
    }

    static void resetForTest() {
        INITIALIZED.set(false);
    }

    @Override
    public Cursor query(
            Uri uri,
            String[] projection,
            String selection,
            String[] selectionArgs,
            String sortOrder
    ) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
