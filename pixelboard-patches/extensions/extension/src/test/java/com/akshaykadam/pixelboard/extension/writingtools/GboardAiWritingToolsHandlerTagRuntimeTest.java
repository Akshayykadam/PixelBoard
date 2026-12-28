package com.akshaykadam.pixelboard.extension.writingtools;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserManager;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardAiWritingToolsHandlerTagRuntimeTest {
    private static int refreshCount;

    @After
    public void tearDown() {
        Context context = RuntimeEnvironment.getApplication();
        Shadows.shadowOf(context.getSystemService(UserManager.class)).setUserUnlocked(true);
        GboardAiWritingToolsHandlerTagRuntime.refreshAfterUnlock();
        refreshCount = 0;
        GboardAiWritingToolsHandlerTagRuntime.setApplicationContextForTesting(null);
        GboardAiWritingToolsDeviceSupport.setForcedDeviceSupportForTesting(null);
        context.getSharedPreferences(GboardAiWritingToolsSettings.PREF_FILE, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit();
    }

    @Test
    public void nativeTagUpdateRunsOnceAfterTheUserUnlocks() {
        Context context = RuntimeEnvironment.getApplication();
        var userManager = Shadows.shadowOf(context.getSystemService(UserManager.class));
        userManager.setUserUnlocked(false);

        GboardAiWritingToolsHandlerTagRuntime.trackHandlerTagUpdate(
                context, GboardAiWritingToolsHandlerTagRuntimeTest.class, "recordNativeTagUpdate");
        GboardAiWritingToolsHandlerTagRuntime.trackHandlerTagUpdate(
                context, GboardAiWritingToolsHandlerTagRuntimeTest.class, "recordNativeTagUpdate");
        Assert.assertFalse(GboardAiWritingToolsHandlerTagRuntime.shouldUseServerHandlerFallback(context));
        Assert.assertEquals(0, refreshCount);

        userManager.setUserUnlocked(true);
        GboardAiWritingToolsHandlerTagRuntime.refreshAfterUnlock();
        Assert.assertTrue(GboardAiWritingToolsHandlerTagRuntime.shouldUseServerHandlerFallback(context));
        Assert.assertEquals(1, refreshCount);

        GboardAiWritingToolsHandlerTagRuntime.trackHandlerTagUpdate(
                context, GboardAiWritingToolsHandlerTagRuntimeTest.class, "recordNativeTagUpdate");
        GboardAiWritingToolsHandlerTagRuntime.refreshAfterUnlock();
        Assert.assertEquals(1, refreshCount);
    }

    private static void recordNativeTagUpdate() {
        refreshCount++;
    }

    @Test
    public void resolvesUnsetHandlerToImagenServerForServerBackend() {
        Context context = RuntimeEnvironment.getApplication();
        GboardAiWritingToolsHandlerTagRuntime.setApplicationContextForTesting(context);
        SharedPreferences preferences = context.getSharedPreferences(
                GboardAiWritingToolsSettings.PREF_FILE, Context.MODE_PRIVATE);
        GboardAiWritingToolsSettings.ensureDefaults(preferences);
        GboardAiWritingToolsDeviceSupport.setForcedDeviceSupportForTesting(true);

        Assert.assertTrue(
                GboardAiWritingToolsHandlerTagRuntime.shouldUseServerHandlerFallback(context));
        Assert.assertEquals(
                GboardAiWritingToolsHandlerTagRuntime.HANDLER_TYPE_IMAGEN_SERVER,
                GboardAiWritingToolsHandlerTagRuntime.resolveCurrentHandlerType(
                        GboardAiWritingToolsHandlerTagRuntime.HANDLER_TYPE_UNSET));
        Assert.assertTrue(
                GboardAiWritingToolsHandlerTagRuntime.shouldPreserveHandlerEverProvisioned());
    }

    @Test
    public void preservesActiveOnDeviceAndHybridHandlerTypes() {
        Context context = RuntimeEnvironment.getApplication();
        GboardAiWritingToolsHandlerTagRuntime.setApplicationContextForTesting(context);
        SharedPreferences preferences = context.getSharedPreferences(
                GboardAiWritingToolsSettings.PREF_FILE, Context.MODE_PRIVATE);
        GboardAiWritingToolsSettings.ensureDefaults(preferences);

        Assert.assertEquals(
                3,
                GboardAiWritingToolsHandlerTagRuntime.resolveCurrentHandlerType(3));
        Assert.assertEquals(
                4,
                GboardAiWritingToolsHandlerTagRuntime.resolveCurrentHandlerType(4));
    }

    @Test
    public void preservesUnsetWhenWritingToolsDisabledOrPrivateInferenceSupported() {
        Context context = RuntimeEnvironment.getApplication();
        SharedPreferences preferences = context.getSharedPreferences(
                GboardAiWritingToolsSettings.PREF_FILE, Context.MODE_PRIVATE);
        GboardAiWritingToolsSettings.ensureDefaults(preferences);
        GboardAiWritingToolsDeviceSupport.setForcedDeviceSupportForTesting(true);

        GboardAiWritingToolsSettings.writeBackendType(
                preferences,
                GboardAiWritingToolsSettings.BACKEND_PRIVATE_INFERENCE_AICORE);
        Assert.assertFalse(
                GboardAiWritingToolsHandlerTagRuntime.shouldUseServerHandlerFallback(context));

        GboardAiWritingToolsDeviceSupport.setForcedDeviceSupportForTesting(false);
        Assert.assertTrue(
                GboardAiWritingToolsHandlerTagRuntime.shouldUseServerHandlerFallback(context));

        GboardAiWritingToolsSettings.writeBackendType(
                preferences,
                GboardAiWritingToolsSettings.BACKEND_GBOARD_SERVER);
        GboardAiWritingToolsSettings.writeEnabled(preferences, false);
        Assert.assertFalse(
                GboardAiWritingToolsHandlerTagRuntime.shouldUseServerHandlerFallback(context));
        Assert.assertFalse(
                GboardAiWritingToolsHandlerTagRuntime.shouldUseServerHandlerFallback(null));
    }
}
