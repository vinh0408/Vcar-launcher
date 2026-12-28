package com.lamslab.launcher;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.io.File;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 2.1.37: tiện ích mở rộng – đường dẫn tệp, bản đã cài, kiểm chữ ký trùng chính launcher. */
final class Addons {
    private Addons() { }

    static File dir(Context c) { File d = new File(c.getFilesDir(), "addons"); d.mkdirs(); return d; }

    static File file(Context c, String pkg, int vc) { return new File(dir(c), pkg.replaceAll("[^A-Za-z0-9._]", "_") + "-" + vc + ".apk"); }

    /** Xoá mọi bản của pkg trừ keepVc (keepVc<0: xoá hết). */
    static void prune(Context c, String pkg, int keepVc) {
        String pre = pkg.replaceAll("[^A-Za-z0-9._]", "_") + "-";
        File[] fs = dir(c).listFiles();
        if (fs == null) return;
        File keep = keepVc >= 0 ? file(c, pkg, keepVc) : null;
        for (File f : fs) if (f.getName().startsWith(pre) && (keep == null || !f.equals(keep))) f.delete();
    }

    /** Bản đang cài (versionCode); -1 nếu hệ thống không cho thấy (chưa cài hoặc gói không nằm trong queries). */
    static long installedVc(Context c, String pkg) {
        try { PackageInfo pi = c.getPackageManager().getPackageInfo(pkg, 0); return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode; }
        catch (Throwable t) { return -1; }
    }

    static String installedName(Context c, String pkg) {
        try { String n = c.getPackageManager().getPackageInfo(pkg, 0).versionName; return n == null ? "" : n; }
        catch (Throwable t) { return ""; }
    }

    private static List<String> certs(PackageInfo pi) {
        List<String> out = new ArrayList<String>();
        try {
            Signature[] sg = null;
            if (Build.VERSION.SDK_INT >= 28 && pi.signingInfo != null) {
                sg = pi.signingInfo.hasMultipleSigners() ? pi.signingInfo.getApkContentsSigners() : pi.signingInfo.getSigningCertificateHistory();
                if (sg == null || sg.length == 0) sg = pi.signingInfo.getApkContentsSigners();
            }
            if ((sg == null || sg.length == 0)) sg = pi.signatures;
            if (sg != null) for (Signature s : sg) {
                byte[] h = MessageDigest.getInstance("SHA-256").digest(s.toByteArray());
                StringBuilder b = new StringBuilder();
                for (byte x : h) b.append(String.format("%02x", x & 0xff));
                out.add(b.toString());
            }
        } catch (Throwable ignored) { }
        Collections.sort(out);
        return out;
    }

    private static int flags() { return Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES; }

    /** null = chữ ký APK trùng launcher; ngược lại thông báo lỗi. */
    static String checkSigner(Context c, File apk) {
        try {
            PackageManager pm = c.getPackageManager();
            PackageInfo mine = pm.getPackageInfo(c.getPackageName(), flags());
            PackageInfo theirs = pm.getPackageArchiveInfo(apk.getAbsolutePath(), flags());
            if (theirs == null) return "Tệp APK hỏng hoặc không đọc được";
            List<String> a = certs(mine), b = certs(theirs);
            if (a.isEmpty() || b.isEmpty()) return "Không đọc được chữ ký APK";
            // chấp nhận khi có chứng chỉ chung (APK có thể mang cả lịch sử xoay khoá)
            for (String s : b) if (a.contains(s)) return null;
            return "Chữ ký không trùng Vcar Launcher – đã xoá tệp";
        } catch (Throwable t) { return "Không kiểm được chữ ký: " + t.getClass().getSimpleName(); }
    }
}
