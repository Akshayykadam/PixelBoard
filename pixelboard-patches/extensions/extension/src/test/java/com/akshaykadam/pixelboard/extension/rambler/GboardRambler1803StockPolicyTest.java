package com.akshaykadam.pixelboard.extension.rambler;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public final class GboardRambler1803StockPolicyTest {
    @Before
    public void setUp() {
        GboardRamblerRotationGrace.setClockForTests(() -> 1000L);
    }

    @After
    public void tearDown() {
        GboardRambler1803OfficialSelectionRuntime.resetForTests();
        GboardRamblerRotationGrace.resetForTests();
    }

    @Test
    public void formalBooleanAndLongFlagsRetainTheirTypes() {
        Assert.assertSame(Boolean.TRUE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.SHOW_RAMBLER_DICT_SETTINGS_FLAG,
                        Boolean.FALSE));
        Assert.assertEquals(Long.valueOf(2L),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AD_ACTIVATION_TYPE_FLAG,
                        Long.valueOf(0L)));
        Assert.assertEquals(Long.valueOf(GboardRamblerRotationGrace.deactivationDelayMs()),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_DEACTIVATION_DELAY_MS_FLAG,
                        Long.valueOf(5000L)));
        Integer wrongType = Integer.valueOf(2);
        Assert.assertSame(wrongType,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AD_ACTIVATION_TYPE_FLAG,
                        wrongType));
        Assert.assertSame(wrongType,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_DEACTIVATION_DELAY_MS_FLAG,
                        wrongType));
    }

    @Test
    public void agenticCapabilityFollowsOfficialSelectionAndScopes() {
        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(false);
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_AGENTIC_DICTATION_FLAG,
                        Boolean.FALSE));
        Assert.assertEquals(Long.valueOf(5000L),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_DEACTIVATION_DELAY_MS_FLAG,
                        Long.valueOf(5000L)));

        GboardRambler1803OfficialSelectionRuntime.enterVoiceSettingsScope();
        Assert.assertSame(Boolean.TRUE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_AGENTIC_DICTATION_FLAG,
                        Boolean.FALSE));
        GboardRambler1803OfficialSelectionRuntime.exitVoiceSettingsScope();

        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(true);
        Assert.assertSame(Boolean.TRUE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_AGENTIC_DICTATION_FLAG,
                        Boolean.FALSE));
        Assert.assertEquals(Long.valueOf(GboardRamblerRotationGrace.deactivationDelayMs()),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_DEACTIVATION_DELAY_MS_FLAG,
                        Long.valueOf(5000L)));

        GboardRambler1803OfficialSelectionRuntime.enterDefaultSelectionSuppression();
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_AGENTIC_DICTATION_FLAG,
                        Boolean.FALSE));
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.CONFIG_AGENTIC_DICTATION_FLAG,
                        Boolean.FALSE));
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_JETSON_IN_TOOLBAR_FLAG,
                        Boolean.FALSE));
        Assert.assertEquals(Long.valueOf(5000L),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_DEACTIVATION_DELAY_MS_FLAG,
                        Long.valueOf(5000L)));

        GboardRambler1803OfficialSelectionRuntime.exitDefaultSelectionSuppression();
        Assert.assertSame(Boolean.TRUE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.CONFIG_AGENTIC_DICTATION_FLAG,
                        Boolean.FALSE));
        Assert.assertSame(Boolean.TRUE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_JETSON_IN_TOOLBAR_FLAG,
                        Boolean.FALSE));
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.JETSON_ENABLE_CURSOR_AWARENESS_FLAG,
                        Boolean.FALSE));
        Assert.assertEquals(Long.valueOf(GboardRamblerRotationGrace.deactivationDelayMs()),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_DEACTIVATION_DELAY_MS_FLAG,
                        Long.valueOf(5000L)));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.ENABLE_JETSON_IN_TOOLBAR_FLAG));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.CONFIG_AGENTIC_DICTATION_FLAG));
        Assert.assertFalse(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.JETSON_ENABLE_CURSOR_AWARENESS_FLAG));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_DEACTIVATION_DELAY_MS_FLAG));
    }

    @Test
    public void alToolbarIsForcedOffOnlyWhileRamblerIsSelected() {
        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(true);
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_AL_TOOLBAR_FLAG,
                        Boolean.TRUE));
        Integer wrongType = Integer.valueOf(1);
        Assert.assertSame(wrongType,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_AL_TOOLBAR_FLAG,
                        wrongType));

        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(false);
        Assert.assertSame(Boolean.TRUE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_AL_TOOLBAR_FLAG,
                        Boolean.TRUE));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_AL_TOOLBAR_FLAG));
    }

    @Test
    public void experimentalAnimationAndCursorFlagsRetainStockValues() {
        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(true);
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_AL_SHOW_HIDE_NEW_ANIMATION_FLAG,
                        Boolean.FALSE));
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_AL_TELEPORTING_ANIMATION_FLAG,
                        Boolean.FALSE));
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_TOOLBAR_AT_CURSOR_POSITION_FLAG,
                        Boolean.FALSE));
        Assert.assertSame(Boolean.TRUE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.ENABLE_HIDE_RAMBLER_AL_IDLING_STATE_FLAG,
                        Boolean.FALSE));

        Assert.assertFalse(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_AL_SHOW_HIDE_NEW_ANIMATION_FLAG));
        Assert.assertFalse(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_AL_TELEPORTING_ANIMATION_FLAG));
        Assert.assertFalse(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.ENABLE_RAMBLER_TOOLBAR_AT_CURSOR_POSITION_FLAG));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.ENABLE_HIDE_RAMBLER_AL_IDLING_STATE_FLAG));
    }

    @Test
    public void proactiveAsrAndSeamlessFallbackAreDisabled() {
        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(true);
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_ENABLE_PROACTIVE_PARALLEL_ASR_FLAG,
                        Boolean.TRUE));
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_ENABLE_SEAMLESS_FALLBACK_FLAG,
                        Boolean.TRUE));
        Integer wrongType = Integer.valueOf(1);
        Assert.assertSame(wrongType,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_ENABLE_PROACTIVE_PARALLEL_ASR_FLAG,
                        wrongType));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_ENABLE_PROACTIVE_PARALLEL_ASR_FLAG));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.AGENTIC_DICTATION_ENABLE_SEAMLESS_FALLBACK_FLAG));
    }

    @Test
    public void batchRetryUsesUnaryRecognizerOnlyWhileRamblerIsSelected() {
        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(true);
        Assert.assertSame(Boolean.TRUE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.JETSON_BATCH_USE_UNARY_RECOGNIZER_FLAG,
                        Boolean.FALSE));
        Integer wrongType = Integer.valueOf(1);
        Assert.assertSame(wrongType,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.JETSON_BATCH_USE_UNARY_RECOGNIZER_FLAG,
                        wrongType));

        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(false);
        Assert.assertSame(Boolean.FALSE,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.JETSON_BATCH_USE_UNARY_RECOGNIZER_FLAG,
                        Boolean.FALSE));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.JETSON_BATCH_USE_UNARY_RECOGNIZER_FLAG));
    }

    @Test
    public void sessionCapIsLoweredOnlyWhileRamblerIsSelected() {
        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(true);
        Assert.assertEquals(Long.valueOf(290L),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.JETSON_MAX_SESSION_DURATION_SECONDS_FLAG,
                        Long.valueOf(300L)));
        Assert.assertEquals(Long.valueOf(120L),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.JETSON_MAX_SESSION_DURATION_SECONDS_FLAG,
                        Long.valueOf(120L)));
        Integer wrongType = Integer.valueOf(300);
        Assert.assertSame(wrongType,
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.JETSON_MAX_SESSION_DURATION_SECONDS_FLAG,
                        wrongType));

        GboardRambler1803OfficialSelectionRuntime.updateOfficialSelection(false);
        Assert.assertEquals(Long.valueOf(300L),
                GboardRambler1803StockPolicy.maybeForceStockRouteValue(
                        GboardRambler1803StockPolicy.JETSON_MAX_SESSION_DURATION_SECONDS_FLAG,
                        Long.valueOf(300L)));
        Assert.assertTrue(
                GboardRambler1803StockPolicy.isTargetFlagName(
                        GboardRambler1803StockPolicy.JETSON_MAX_SESSION_DURATION_SECONDS_FLAG));
    }
}
