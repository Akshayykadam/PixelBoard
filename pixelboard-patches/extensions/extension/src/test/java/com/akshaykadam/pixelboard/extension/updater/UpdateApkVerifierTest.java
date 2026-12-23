package com.akshaykadam.pixelboard.extension.updater;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class UpdateApkVerifierTest {
    @Test
    public void requireSamePackageAndNonEmptyMatchingSigner() {
        byte[] installed = {1, 2};
        byte[] same = {1, 2};
        byte[] other = {3, 4};
        assertTrue(UpdateApkVerifier.sameIdentity("app", installed, "app", same));
        assertFalse(UpdateApkVerifier.sameIdentity("app", installed, "other", same));
        assertFalse(UpdateApkVerifier.sameIdentity("app", installed, "app", other));
        assertFalse(UpdateApkVerifier.sameIdentity("app", installed, "app", null));
        assertFalse(UpdateApkVerifier.sameIdentity("app", null, "app", null));
        assertFalse(UpdateApkVerifier.sameIdentity("app", new byte[0], "app", new byte[0]));
    }
}
