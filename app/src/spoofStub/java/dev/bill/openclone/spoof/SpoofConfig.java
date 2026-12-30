package dev.bill.openclone.spoof;

import android.content.Context;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Loads per-clone spoof parameters bundled under {@code assets/openclone_spoof.properties}.
 * Pure Android SDK + JDK 8 code; never throws into the host app.
 */
final class SpoofConfig {

    static final String ASSET_PATH = "openclone_spoof.properties";

    final String brand;
    final String manufacturer;
    final String model;
    final String device;
    final String product;
    final String board;
    final String hardware;
    final String fingerprint;
    final String display;
    final String buildId;
    final String bootloader;
    final String tags;
    final String type;
    final boolean spoofSignature;
    final String[] originalSignatures;

    SpoofConfig(
            String brand,
            String manufacturer,
            String model,
            String device,
            String product,
            String board,
            String hardware,
            String fingerprint,
            String display,
            String buildId,
            String bootloader,
            String tags,
            String type,
            boolean spoofSignature,
            String[] originalSignatures
    ) {
        this.brand = brand;
        this.manufacturer = manufacturer;
        this.model = model;
        this.device = device;
        this.product = product;
        this.board = board;
        this.hardware = hardware;
        this.fingerprint = fingerprint;
        this.display = display;
        this.buildId = buildId;
        this.bootloader = bootloader;
        this.tags = tags;
        this.type = type;
        this.spoofSignature = spoofSignature;
        this.originalSignatures = originalSignatures != null ? originalSignatures : new String[0];
    }

    boolean hasDeviceSpoof() {
        return !isEmpty(brand)
                || !isEmpty(manufacturer)
                || !isEmpty(model)
                || !isEmpty(device)
                || !isEmpty(product)
                || !isEmpty(board)
                || !isEmpty(hardware)
                || !isEmpty(fingerprint)
                || !isEmpty(display)
                || !isEmpty(buildId)
                || !isEmpty(bootloader)
                || !isEmpty(tags)
                || !isEmpty(type);
    }

    static SpoofConfig load(Context context) {
        if (context == null) {
            return null;
        }
        InputStream in = null;
        try {
            in = context.getAssets().open(ASSET_PATH);
            Properties props = new Properties();
            props.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return fromProperties(props);
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    static SpoofConfig fromProperties(Properties props) {
        if (props == null) {
            return null;
        }
        String rawSigs = trimToNull(props.getProperty("original_signatures"));
        String[] sigs = parseSignatures(rawSigs);
        boolean spoofSig = "true".equalsIgnoreCase(trimToNull(props.getProperty("spoof_signature")));
        return new SpoofConfig(
                trimToNull(props.getProperty("brand")),
                trimToNull(props.getProperty("manufacturer")),
                trimToNull(props.getProperty("model")),
                trimToNull(props.getProperty("device")),
                trimToNull(props.getProperty("product")),
                trimToNull(props.getProperty("board")),
                trimToNull(props.getProperty("hardware")),
                trimToNull(props.getProperty("fingerprint")),
                trimToNull(props.getProperty("display")),
                trimToNull(props.getProperty("build_id")),
                trimToNull(props.getProperty("bootloader")),
                trimToNull(props.getProperty("tags")),
                trimToNull(props.getProperty("type")),
                spoofSig,
                sigs
        );
    }

    private static String[] parseSignatures(String raw) {
        if (raw == null || raw.isEmpty()) {
            return new String[0];
        }
        String[] parts = raw.split(",");
        List<String> cleaned = new ArrayList<String>(parts.length);
        for (int i = 0; i < parts.length; i++) {
            String item = trimToNull(parts[i]);
            if (item != null) {
                cleaned.add(item);
            }
        }
        return cleaned.toArray(new String[0]);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isEmpty(String value) {
        return value == null || value.isEmpty();
    }
}
