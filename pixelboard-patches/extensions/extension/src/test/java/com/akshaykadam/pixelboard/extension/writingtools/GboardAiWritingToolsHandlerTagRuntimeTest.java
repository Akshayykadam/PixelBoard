package com.akshaykadam.pixelboard.extension.writingtools;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.After;
import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardAiWritingToolsHandlerTagRuntimeTest {

    @After
    public void tearDown() {
        GboardAiWritingToolsHandlerTagRuntime.setApplicationContextForTesting(null);
        GboardAiWritingToolsDeviceSupport.setForcedDeviceSupportForTesting(null);
        Context context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences(GboardAiWritingToolsSettings.PREF_FILE, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit();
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
