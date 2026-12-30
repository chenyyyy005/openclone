package dev.bill.openclone.spoof;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.util.Base64;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * Safe Java-only L2 PackageManager proxy: when the cloned app queries its own
 * signing certificates via {@code PackageManager.getPackageInfo(...)}, returns
 * the original APK's signing certificates. Every reflective step is guarded so
 * hidden-API restrictions degrade silently without crashing the app.
 */
final class SignatureSpoofer {

    private static final long FLAG_GET_SIGNATURES = 0x00000040L;
    private static final long FLAG_GET_SIGNING_CERTIFICATES = 0x08000000L;
    private static final long SIGNATURE_FLAGS_MASK = FLAG_GET_SIGNATURES | FLAG_GET_SIGNING_CERTIFICATES;

    private SignatureSpoofer() {
    }

    static boolean apply(Context context, String[] base64Certs) {
        if (context == null || base64Certs == null || base64Certs.length == 0) {
            return false;
        }
        Signature[] spoofSignatures = decodeSignatures(base64Certs);
        if (spoofSignatures.length == 0) {
            return false;
        }
        String myPackageName;
        try {
            myPackageName = context.getPackageName();
        } catch (Throwable ignored) {
            return false;
        }
        if (myPackageName == null || myPackageName.isEmpty()) {
            return false;
        }

        try {
            Class<?> activityThreadClass = Class.forName("android.app.ActivityThread");
            Method currentThreadMethod = activityThreadClass.getDeclaredMethod("currentActivityThread");
            currentThreadMethod.setAccessible(true);
            Object currentThread = currentThreadMethod.invoke(null);
            if (currentThread == null) {
                return false;
            }

            Field sPackageManagerField = activityThreadClass.getDeclaredField("sPackageManager");
            sPackageManagerField.setAccessible(true);
            Object originalPm = sPackageManagerField.get(currentThread);
            if (originalPm == null) {
                return false;
            }

            Class<?> iPackageManagerInterface = Class.forName("android.content.pm.IPackageManager");
            if (!iPackageManagerInterface.isInstance(originalPm)) {
                return false;
            }

            if (Proxy.isProxyClass(originalPm.getClass())
                    && Proxy.getInvocationHandler(originalPm) instanceof PackageManagerHandler) {
                return true;
            }

            Object proxy = Proxy.newProxyInstance(
                    iPackageManagerInterface.getClassLoader(),
                    new Class<?>[]{iPackageManagerInterface},
                    new PackageManagerHandler(originalPm, myPackageName, spoofSignatures)
            );

            sPackageManagerField.set(currentThread, proxy);
            patchContextPackageManagerBestEffort(context, proxy, iPackageManagerInterface);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void patchContextPackageManagerBestEffort(
            Context context,
            Object proxy,
            Class<?> iPackageManagerInterface
    ) {
        try {
            PackageManager pm = context.getPackageManager();
            if (pm == null) {
                return;
            }
            Field mPmField = findFieldInHierarchy(pm.getClass(), "mPM");
            if (mPmField == null) {
                return;
            }
            mPmField.setAccessible(true);
            Object current = mPmField.get(pm);
            if (current == null || iPackageManagerInterface.isInstance(current)) {
                mPmField.set(pm, proxy);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Field findFieldInHierarchy(Class<?> clazz, String name) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    static Signature[] decodeSignatures(String[] base64Certs) {
        List<Signature> decoded = new ArrayList<Signature>(base64Certs.length);
        for (int i = 0; i < base64Certs.length; i++) {
            String encoded = base64Certs[i];
            if (encoded == null || encoded.isEmpty()) {
                continue;
            }
            try {
                byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                if (bytes != null && bytes.length > 0) {
                    decoded.add(new Signature(bytes));
                }
            } catch (Throwable ignored) {
            }
        }
        return decoded.toArray(new Signature[0]);
    }

    @SuppressWarnings("deprecation")
    static void patchPackageInfo(PackageInfo info, long flags, Signature[] spoofSignatures) {
        if (info == null || spoofSignatures == null || spoofSignatures.length == 0) {
            return;
        }
        if ((flags & SIGNATURE_FLAGS_MASK) == 0L) {
            return;
        }
        try {
            if ((flags & FLAG_GET_SIGNATURES) != 0L || info.signatures != null) {
                info.signatures = spoofSignatures.clone();
            }
        } catch (Throwable ignored) {
        }
        if (Build.VERSION.SDK_INT >= 28 && info.signingInfo != null) {
            patchSigningInfoBestEffort(info.signingInfo, spoofSignatures);
        }
    }

    private static void patchSigningInfoBestEffort(Object signingInfo, Signature[] spoofSignatures) {
        try {
            Field detailsField = findFieldInHierarchy(signingInfo.getClass(), "mSigningDetails");
            if (detailsField == null) {
                return;
            }
            detailsField.setAccessible(true);
            Object details = detailsField.get(signingInfo);
            if (details == null) {
                return;
            }
            Field sigsField = findFieldInHierarchy(details.getClass(), "signatures");
            if (sigsField == null) {
                sigsField = findFieldInHierarchy(details.getClass(), "mSignatures");
            }
            if (sigsField != null) {
                sigsField.setAccessible(true);
                sigsField.set(details, spoofSignatures.clone());
            }
            Field pastField = findFieldInHierarchy(details.getClass(), "pastSigningCertificates");
            if (pastField == null) {
                pastField = findFieldInHierarchy(details.getClass(), "mPastSigningCertificates");
            }
            if (pastField != null) {
                pastField.setAccessible(true);
                pastField.set(details, null);
            }
        } catch (Throwable ignored) {
        }
    }

    static final class PackageManagerHandler implements InvocationHandler {
        private final Object original;
        private final String targetPackage;
        private final Signature[] spoofSignatures;

        PackageManagerHandler(Object original, String targetPackage, Signature[] spoofSignatures) {
            this.original = original;
            this.targetPackage = targetPackage;
            this.spoofSignatures = spoofSignatures;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            Object result;
            try {
                result = method.invoke(original, args);
            } catch (InvocationTargetException e) {
                Throwable target = e.getTargetException();
                throw target != null ? target : e;
            }

            try {
                if (result instanceof PackageInfo
                        && args != null
                        && args.length >= 2
                        && isGetPackageInfoMethod(method.getName())) {
                    PackageInfo info = (PackageInfo) result;
                    if (targetPackage.equals(info.packageName)) {
                        long flags = extractFlags(args[1]);
                        patchPackageInfo(info, flags, spoofSignatures);
                    }
                }
            } catch (Throwable ignored) {
            }
            return result;
        }

        private static boolean isGetPackageInfoMethod(String name) {
            return "getPackageInfo".equals(name) || "getPackageInfoVersioned".equals(name);
        }

        private static long extractFlags(Object arg) {
            if (arg instanceof Number) {
                return ((Number) arg).longValue();
            }
            return 0L;
        }
    }
}
