package com.akshaykadam.pixelboard.extension.phenotype;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class GboardPhenotypeRuntimeTest {

    private static final class FakeFlagReceiver {
        @SuppressWarnings("unused")
        final String a;

        FakeFlagReceiver(String name) {
            this.a = name;
        }
    }

    @Before
    public void setUp() {
        GboardPhenotypeRuntime.resetForTesting();
    }

    @After
    public void tearDown() {
        GboardPhenotypeRuntime.resetForTesting();
    }

    @Test
    public void catalogsHaveNoOverlappingKeysAndExpectedSize() {
        Map<String, Object> manifests = new HashMap<String, Object>();
        Map<String, Object> baselines = new HashMap<String, Object>();
        GboardPhenotypeManifestCatalog.populateInto(manifests);
        GboardPhenotypeBaselineCatalog.populateInto(baselines);

        for (String key : manifests.keySet()) {
            assertFalse("Duplicate key across catalogs: " + key, baselines.containsKey(key));
        }
        assertEquals(manifests.size() + baselines.size(), GboardPhenotypeRuntime.baselineEntryCount());
    }

    @Test
    public void restoresMultilingualAndTransliterationBaselineFlags() {
        assertEquals(
                Long.valueOf(2L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("max_latin_in_t13n_multilingual"),
                        Long.valueOf(0L)));
        assertEquals(
                Boolean.TRUE,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("enable_crank_for_primary_locale_in_multilingual"),
                        Boolean.FALSE));
        assertEquals(
                Boolean.TRUE,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("allow_mixed_language_and_digits"),
                        Boolean.FALSE));
        assertEquals(
                Boolean.TRUE,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("enable_adaptive_language_switching_cost"),
                        Boolean.FALSE));
        assertEquals(
                Double.valueOf(0.5d),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("adaptive_language_switching_cost_scale"),
                        Double.valueOf(1.0d)));
    }

    @Test
    public void upgradesOlderDelightManifestButNeverDowngradesNewerApks() {
        assertEquals(
                Long.valueOf(2026110200L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("delight_latest_metadata_version"),
                        Long.valueOf(2026092900L)));
        assertEquals(
                Long.valueOf(2027031500L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("delight_latest_metadata_version"),
                        Long.valueOf(2027031500L)));

        String olderUrl =
                "https://www.gstatic.com/android/keyboard/dictionarypack/2026082418/metadata.json";
        String expectedUrl =
                "https://www.gstatic.com/android/keyboard/dictionarypack/2026102122/metadata.json";
        String newerUrl =
                "https://www.gstatic.com/android/keyboard/dictionarypack/2027050112/metadata.json";

        assertEquals(
                expectedUrl,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("delight_metadata_uri"),
                        olderUrl));
        assertEquals(
                expectedUrl,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("delight_metadata_uri"),
                        ""));
        assertEquals(
                newerUrl,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("delight_metadata_uri"),
                        newerUrl));
    }

    @Test
    public void upgradesMixedDigitDateVersionsWithoutDowngradingFutureVersions() {
        assertEquals(
                Long.valueOf(20211120L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("ranking_model_superpacks_manifest_version"),
                        Long.valueOf(2021100801L)));
        assertEquals(
                Long.valueOf(2027010101L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("ranking_model_superpacks_manifest_version"),
                        Long.valueOf(2027010101L)));
        assertEquals(
                Long.valueOf(94L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("handwriting_superpacks_manifest_version_v2"),
                        Long.valueOf(80L)));
        assertEquals(
                Long.valueOf(120L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("handwriting_superpacks_manifest_version_v2"),
                        Long.valueOf(120L)));
    }

    @Test
    public void preservesIntentionalNwpRollbackOverride() {
        assertEquals(
                Boolean.FALSE,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("enable_nwp_tflite_engine"),
                        Boolean.TRUE));
        assertEquals(
                Long.valueOf(20180920L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("nwp_manifest_version"),
                        Long.valueOf(20210507L)));
        assertEquals(
                "https://www.gstatic.com/android/keyboard/next_word_predictor/prod/superpacks-manifest-20180920.json",
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("nwp_superpacks_manifest_uri"),
                        "https://www.gstatic.com/android/keyboard/next_word_predictor/prod/superpacks-manifest-20210413_163718.json"));
    }

    @Test
    public void keepsServerEmojiSearchDisabledWhenGmsPhenotypeIsUnavailable() {
        assertEquals(
                "-",
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("supported_languages_for_emoji_search_from_server"),
                        "en"));
        assertEquals(
                "-",
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("supported_languages_for_emoji_search_from_server"),
                        "-"));
    }

    @Test
    public void restoresGlobalCjkJapaneseAndVoiceBaselines() {
        assertEquals(
                Long.valueOf(2026111711L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("hmm_superpacks_manifest_version"),
                        Long.valueOf(2025110701L)));
        assertEquals(
                "\u3001\u3002\uff01\uff1f!?",
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("mozc_ngram_nwp_singleton_chars"),
                        ""));
        assertEquals(
                Long.valueOf(2000L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("asr_start_timeout_ms"),
                        Long.valueOf(0L)));
        assertEquals(
                Boolean.TRUE,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("enable_ondevice_recognizer"),
                        Boolean.FALSE));
        assertEquals(
                "\ud83d\ude02,\ud83d\ude18,\ud83d\ude00,\u2764\ufe0f,\ud83d\ude0e,\ud83d\udd25,\ud83c\udf89,\ud83d\udc4d",
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("emojify_popular_emojis_for_fallback_pattern"),
                        ""));
    }

    @Test
    public void decodesBytesWithDefensiveCopyAndProtectsNewerMddPayloads() {
        Object first = GboardPhenotypeRuntime.applyBaselineFlagValue(
                new FakeFlagReceiver("language_pack_download_debounce_interval"),
                new byte[0]);
        Object second = GboardPhenotypeRuntime.applyBaselineFlagValue(
                new FakeFlagReceiver("language_pack_download_debounce_interval"),
                new byte[0]);

        byte[] expected = Base64.getDecoder().decode("CJAc");
        assertArrayEquals(expected, (byte[]) first);
        assertArrayEquals(expected, (byte[]) second);
        assertNotSame(first, second);
        ((byte[]) first)[0] ^= 0xFF;
        assertArrayEquals(
                expected,
                (byte[]) GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("language_pack_download_debounce_interval"),
                        new byte[0]));

        byte[] emptyMdd = new byte[0];
        byte[] upgradedMdd = (byte[]) GboardPhenotypeRuntime.applyBaselineFlagValue(
                new FakeFlagReceiver("emoji_kitchen_mdd_data_file_group"),
                emptyMdd);
        assertTrue(upgradedMdd.length > 0);
        assertTrue(new String(upgradedMdd, StandardCharsets.ISO_8859_1).contains("2026100922"));

        byte[] olderMdd = "https://www.gstatic.com/emoji_kitchen/2025090100/data.zlib"
                .getBytes(StandardCharsets.ISO_8859_1);
        byte[] upgradedFromOlder = (byte[]) GboardPhenotypeRuntime.applyBaselineFlagValue(
                new FakeFlagReceiver("emoji_kitchen_mdd_data_file_group"),
                olderMdd);
        assertTrue(new String(upgradedFromOlder, StandardCharsets.ISO_8859_1).contains("2026100922"));

        byte[] newerMdd = "https://www.gstatic.com/emoji_kitchen/2027040100/data.zlib"
                .getBytes(StandardCharsets.ISO_8859_1);
        assertArrayEquals(
                newerMdd,
                (byte[]) GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("emoji_kitchen_mdd_data_file_group"),
                        newerMdd));
    }

    @Test
    public void stepsAsideWhenLiveGmsPhenotypeIsActive() {
        assertFalse(GboardPhenotypeRuntime.isLivePhenotypeActive());
        assertEquals(
                Boolean.TRUE,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("ph_flags_detector"),
                        Boolean.TRUE));
        assertTrue(GboardPhenotypeRuntime.isLivePhenotypeActive());

        assertEquals(
                Long.valueOf(0L),
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("max_latin_in_t13n_multilingual"),
                        Long.valueOf(0L)));
        assertEquals(
                Boolean.FALSE,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("enable_crank_for_primary_locale_in_multilingual"),
                        Boolean.FALSE));
    }

    @Test
    public void passesThroughUnknownAndTypeMismatchedFlagsSafely() {
        assertEquals(
                "unchanged",
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("unknown_flag_name"),
                        "unchanged"));
        assertEquals(
                "wrong_type",
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new FakeFlagReceiver("max_latin_in_t13n_multilingual"),
                        "wrong_type"));
        assertEquals(
                Boolean.FALSE,
                GboardPhenotypeRuntime.applyBaselineFlagValue(
                        new Object(),
                        Boolean.FALSE));
    }
}
