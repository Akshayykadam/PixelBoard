package com.akshaykadam.pixelboard.extension.updater;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.pm.Signature;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class UpdateApkVerifierTest {
    @Test
    public void requireSamePackageAndSingleCurrentSigner() {
        Signature[] installed = {new Signature("0123")};
        Signature[] same = {new Signature("0123")};
        Signature[] other = {new Signature("4567")};
        assertTrue(UpdateApkVerifier.sameIdentity("app", installed, "app", same));
        assertFalse(UpdateApkVerifier.sameIdentity("app", installed, "other", same));
        assertFalse(UpdateApkVerifier.sameIdentity("app", installed, "app", other));
        assertFalse(UpdateApkVerifier.sameIdentity("app", installed, "app", null));
        assertFalse(UpdateApkVerifier.sameIdentity("app", installed, "app", new Signature[0]));
        assertFalse(UpdateApkVerifier.sameIdentity("app", installed, "app",
                new Signature[] {same[0], other[0]}));
    }
}
