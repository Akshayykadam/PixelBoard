package com.akshaykadam.pixelboard.extension.ocr;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class OcrScriptTest {
    private static final Pattern SHA256_HEX = Pattern.compile("^[0-9a-f]{64}$");

    @Test
    public void detectorAndAllDownloadableScriptsHaveValidSpecsAndChecksums() {
        Assert.assertNotNull(OcrScript.DETECTOR);
        Assert.assertEquals("det", OcrScript.DETECTOR.key);
        Assert.assertEquals("PaddlePaddle/PP-OCRv5_mobile_det_onnx", OcrScript.DETECTOR.repoId);
        Assert.assertEquals(4826518L, OcrScript.DETECTOR.expectedBytes);
        Assert.assertFalse(OcrScript.DETECTOR.hasYamlDict);
        Assert.assertTrue(SHA256_HEX.matcher(OcrScript.DETECTOR.expectedSha256).matches());
        Assert.assertEquals(
                "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx/resolve/main/inference.onnx",
                OcrScript.DETECTOR.onnxUrl());
        Assert.assertEquals(
                "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx/resolve/main/inference.yml",
                OcrScript.DETECTOR.ymlUrl());

        Assert.assertNull(OcrScript.AUTO.modelSpec());

        List<OcrScript> downloadable = OcrScript.downloadableScripts();
        Assert.assertEquals(12, downloadable.size());
        Assert.assertFalse(downloadable.contains(OcrScript.AUTO));

        List<OcrScript> expected = Arrays.asList(
                OcrScript.CYRILLIC,
                OcrScript.ESLAV,
                OcrScript.LATIN,
                OcrScript.EN,
                OcrScript.CJK,
                OcrScript.KOREAN,
                OcrScript.ARABIC,
                OcrScript.DEVANAGARI,
                OcrScript.GREEK,
                OcrScript.THAI,
                OcrScript.TAMIL,
                OcrScript.TELUGU);
        Assert.assertEquals(expected, downloadable);

        for (OcrScript script : downloadable) {
            OcrScript.ModelSpec spec = script.modelSpec();
            Assert.assertNotNull(script.name(), spec);
            Assert.assertFalse(spec.key.isEmpty());
            Assert.assertFalse(spec.repoId.isEmpty());
            Assert.assertTrue(spec.expectedBytes > 0L);
            Assert.assertTrue(script.name(), SHA256_HEX.matcher(spec.expectedSha256).matches());
            Assert.assertTrue(spec.hasYamlDict);
            Assert.assertEquals(
                    "https://huggingface.co/" + spec.repoId + "/resolve/main/inference.onnx",
                    spec.onnxUrl());
            Assert.assertEquals(
                    "https://huggingface.co/" + spec.repoId + "/resolve/main/inference.yml",
                    spec.ymlUrl());
            Assert.assertFalse(script.shortLabel().isEmpty());
        }
    }

    @Test
    public void wireValuesAndModesRoundTripWithSafeDefaults() {
        for (OcrScript script : OcrScript.values()) {
            Assert.assertEquals(script, OcrScript.fromWireValue(script.wireValue()));
            Assert.assertEquals(
                    script,
                    OcrScript.fromWireValue(script.wireValue().toUpperCase(Locale.ROOT)));
        }
        Assert.assertEquals(OcrScript.AUTO, OcrScript.fromWireValue(null));
        Assert.assertEquals(OcrScript.AUTO, OcrScript.fromWireValue(""));
        Assert.assertEquals(OcrScript.AUTO, OcrScript.fromWireValue("unknown_script"));
        Assert.assertEquals(OcrScript.GREEK, OcrScript.fromWireValue("el"));
        Assert.assertEquals(OcrScript.THAI, OcrScript.fromWireValue("th"));
        Assert.assertEquals(OcrScript.TAMIL, OcrScript.fromWireValue("ta"));
        Assert.assertEquals(OcrScript.TELUGU, OcrScript.fromWireValue("te"));

        for (OcrMode mode : OcrMode.values()) {
            Assert.assertEquals(mode, OcrMode.fromWireValue(mode.wireValue()));
        }
        Assert.assertEquals(OcrMode.OFFLINE_PPOCR, OcrMode.fromWireValue(null));
        Assert.assertEquals(OcrMode.OFFLINE_PPOCR, OcrMode.fromWireValue("invalid"));
    }

    @Test
    public void resolvesBcp47LanguageTagsToExpectedScripts() {
        Assert.assertEquals(OcrScript.CYRILLIC, OcrScript.resolveFromLanguageTag("ru-RU"));
        Assert.assertEquals(OcrScript.CYRILLIC, OcrScript.resolveFromLanguageTag("uk-UA"));
        Assert.assertEquals(OcrScript.CYRILLIC, OcrScript.resolveFromLanguageTag("sr-Cyrl-RS"));
        Assert.assertEquals(OcrScript.CYRILLIC, OcrScript.resolveFromLanguageTag("uz-Cyrl"));
        Assert.assertEquals(OcrScript.EN, OcrScript.resolveFromLanguageTag("en-US"));
        Assert.assertEquals(OcrScript.LATIN, OcrScript.resolveFromLanguageTag("fr"));
        Assert.assertEquals(OcrScript.CJK, OcrScript.resolveFromLanguageTag("zh-Hans-CN"));
        Assert.assertEquals(OcrScript.CJK, OcrScript.resolveFromLanguageTag("ja-JP"));
        Assert.assertEquals(OcrScript.KOREAN, OcrScript.resolveFromLanguageTag("ko-KR"));
        Assert.assertEquals(OcrScript.ARABIC, OcrScript.resolveFromLanguageTag("ar-EG"));
        Assert.assertEquals(OcrScript.ARABIC, OcrScript.resolveFromLanguageTag("fa-IR"));
        Assert.assertEquals(OcrScript.DEVANAGARI, OcrScript.resolveFromLanguageTag("hi-IN"));
        Assert.assertEquals(OcrScript.GREEK, OcrScript.resolveFromLanguageTag("el-GR"));
        Assert.assertEquals(OcrScript.THAI, OcrScript.resolveFromLanguageTag("th-TH"));
        Assert.assertEquals(OcrScript.TAMIL, OcrScript.resolveFromLanguageTag("ta-IN"));
        Assert.assertEquals(OcrScript.TELUGU, OcrScript.resolveFromLanguageTag("te-IN"));
    }

    @Test
    public void nullOrBlankLanguageTagFallsBackToDefaultLocale() {
        Locale previous = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            Assert.assertEquals(OcrScript.EN, OcrScript.resolveFromLanguageTag(null));
            Assert.assertEquals(OcrScript.EN, OcrScript.resolveFromLanguageTag("   "));
            Assert.assertEquals(OcrScript.EN, OcrScript.resolveFromLanguageTag("und"));

            Locale.setDefault(Locale.forLanguageTag("ru-RU"));
            Assert.assertEquals(OcrScript.CYRILLIC, OcrScript.resolveFromLanguageTag(null));
            Assert.assertEquals(OcrScript.CYRILLIC, OcrScript.resolveFromLanguageTag(""));
        } finally {
            Locale.setDefault(previous);
        }
    }
}
