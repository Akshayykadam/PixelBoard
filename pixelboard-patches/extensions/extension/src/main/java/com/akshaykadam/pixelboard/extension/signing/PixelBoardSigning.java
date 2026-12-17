package com.akshaykadam.pixelboard.extension.signing;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class PixelBoardSigning {
    private PixelBoardSigning() {}

    public static boolean matchesCurrentSigner(Context context, String expectedSha256) {
        try {
            SigningInfo signingInfo = context.getPackageManager().getPackageInfo(
                    context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES).signingInfo;
            if (signingInfo == null) {
                return false;
            }
            Signature[] signers = signingInfo.getApkContentsSigners();
            if (signers == null || signers.length != 1) {
                return false;
            }
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray());
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                hex.append(Character.forDigit((value & 0xff) >>> 4, 16));
                hex.append(Character.forDigit(value & 0xf, 16));
            }
            return expectedSha256.equalsIgnoreCase(hex.toString());
        } catch (PackageManager.NameNotFoundException | NoSuchAlgorithmException exception) {
            return false;
        }
    }
}
