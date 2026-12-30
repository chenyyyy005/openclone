package dev.bill.openclone.spoof;

import android.os.Build;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Updates public {@link android.os.Build} string fields and JVM {@code http.agent}
 * without native code or touching crash-prone fields like {@code SDK_INT} / ABIs.
 */
final class BuildSpoofer {

    private BuildSpoofer() {
    }

    static int apply(SpoofConfig config) {
        if (config == null || !config.hasDeviceSpoof()) {
            return 0;
        }
        String previousModel = null;
        try {
            previousModel = Build.MODEL;
        } catch (Throwable ignored) {
        }

        int updated = 0;
        updated += setStaticStringField(Build.class, "BRAND", config.brand);
        updated += setStaticStringField(Build.class, "MANUFACTURER", config.manufacturer);
        updated += setStaticStringField(Build.class, "MODEL", config.model);
        updated += setStaticStringField(Build.class, "DEVICE", config.device);
        updated += setStaticStringField(Build.class, "PRODUCT", config.product);
        updated += setStaticStringField(Build.class, "BOARD", config.board);
        updated += setStaticStringField(Build.class, "HARDWARE", config.hardware);
        updated += setStaticStringField(Build.class, "FINGERPRINT", config.fingerprint);
        updated += setStaticStringField(Build.class, "DISPLAY", config.display);
        updated += setStaticStringField(Build.class, "ID", config.buildId);
        updated += setStaticStringField(Build.class, "BOOTLOADER", config.bootloader);
        updated += setStaticStringField(Build.class, "TAGS", config.tags);
        updated += setStaticStringField(Build.class, "TYPE", config.type);

        if (config.model != null && !config.model.isEmpty()) {
            syncHttpAgent(previousModel, config.model);
        }
        return updated;
    }

    static void syncHttpAgent(String previousModel, String newModel) {
        if (newModel == null || newModel.isEmpty()) {
            return;
        }
        try {
            String agent = System.getProperty("http.agent");
            if (agent == null || agent.isEmpty()) {
                return;
            }
            if (previousModel != null && !previousModel.isEmpty() && agent.contains(previousModel)) {
                String replaced = agent.replace(previousModel, newModel);
                System.setProperty("http.agent", replaced);
            }
        } catch (Throwable ignored) {
        }
    }

    private static int setStaticStringField(Class<?> target, String fieldName, String value) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        try {
            Field field = target.getDeclaredField(fieldName);
            field.setAccessible(true);
            clearFinalModifierBestEffort(field);
            field.set(null, value);
            return 1;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void clearFinalModifierBestEffort(Field field) {
        try {
            Field modifiersField = Field.class.getDeclaredField("modifiers");
            modifiersField.setAccessible(true);
            modifiersField.setInt(field, field.getModifiers() & ~Modifier.FINAL);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Field accessFlagsField = Field.class.getDeclaredField("accessFlags");
            accessFlagsField.setAccessible(true);
            int flags = accessFlagsField.getInt(field);
            accessFlagsField.setInt(field, flags & ~Modifier.FINAL);
        } catch (Throwable ignored) {
        }
    }
}
