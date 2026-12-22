package com.akshaykadam.pixelboard.extension.updater;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

final class UpdateApkVerifier {
    private static final long MAX_BYTES = 256L * 1024 * 1024;

    private UpdateApkVerifier() {}

    // PackageManager requires an archive path. Inspect a temporary private copy off the UI thread.
    static boolean matchesInstalledApp(Context context, Uri uri) {
        File archive = null;
        try {
            archive = File.createTempFile("pixelboard-update-", ".apk", context.getCacheDir());
            try (InputStream in = context.getContentResolver().openInputStream(uri);
                    FileOutputStream out = new FileOutputStream(archive)) {
                if (in == null) {
                    return false;
                }
                byte[] buffer = new byte[64 * 1024];
                long total = 0;
                int count;
                while ((count = in.read(buffer)) != -1) {
                    total += count;
                    if (total > MAX_BYTES) {
                        return false;
                    }
                    out.write(buffer, 0, count);
                }
            }
            PackageManager pm = context.getPackageManager();
            PackageInfo candidate = pm.getPackageArchiveInfo(
                    archive.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            PackageInfo installed = pm.getPackageInfo(
                    context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (candidate == null || candidate.signingInfo == null || installed.signingInfo == null) {
                return false;
            }
            return sameIdentity(installed.packageName, singleSigner(installed),
                    candidate.packageName, singleSigner(candidate));
        } catch (IOException | PackageManager.NameNotFoundException | RuntimeException ignored) {
            return false;
        } finally {
            if (archive != null) {
                archive.delete();
            }
        }
    }

    // Require the current signer. A future key rotation needs explicit review.
    private static byte[] singleSigner(PackageInfo info) {
        Signature[] signers = info.signingInfo.getApkContentsSigners();
        return signers != null && signers.length == 1 && signers[0] != null
                ? signers[0].toByteArray() : null;
    }

    static boolean sameIdentity(String installedName, byte[] installed,
            String candidateName, byte[] candidate) {
        return installedName != null && installedName.equals(candidateName)
                && installed != null && installed.length > 0 && Arrays.equals(installed, candidate);
    }
}
