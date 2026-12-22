package com.akshaykadam.pixelboard.extension.ocr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Supported PP-OCRv5 recognition scripts, Hugging Face model specs, and BCP-47 script resolution.
 */
public enum OcrScript {
    AUTO("auto", "Auto", null),
    CYRILLIC(
            "cyrillic",
            "Cyrillic",
            new ModelSpec(
                    "cyrillic",
                    "PaddlePaddle/cyrillic_PP-OCRv5_mobile_rec_onnx",
                    8048799L,
                    "5371ee1ddaa7983cc62d0818d99e982b6804638c85e4f960d59a574094e172e5",
                    true)),
    ESLAV(
            "eslav",
            "East Slavic",
            new ModelSpec(
                    "eslav",
                    "PaddlePaddle/eslav_PP-OCRv5_mobile_rec_onnx",
                    7887627L,
                    "b3018ef2b09a0250b6e0c8e871c927098363e5fd4df890cc68e8358eb0aaf1bd",
                    true)),
    LATIN(
            "latin",
            "Latin",
            new ModelSpec(
                    "latin",
                    "PaddlePaddle/latin_PP-OCRv5_mobile_rec_onnx",
                    8042023L,
                    "7888113072263cb471b93f66dd5e2ad70548dc526fa1ace760d0d973dd121498",
                    true)),
    EN(
            "en",
            "English",
            new ModelSpec(
                    "en",
                    "PaddlePaddle/en_PP-OCRv5_mobile_rec_onnx",
                    7848423L,
                    "b5f833dfc5d0eb71da397b4efa06ebeee9b431b690a47d6af40d77d8eabc557f",
                    true)),
    CJK(
            "cjk",
            "CJK",
            new ModelSpec(
                    "cjk",
                    "PaddlePaddle/PP-OCRv5_mobile_rec_onnx",
                    16534782L,
                    "da72dc72ca4dc220df0dfde68c1dedc31c58d3e76a25871122e5056227d50092",
                    true)),
    KOREAN(
            "korean",
            "Korean",
            new ModelSpec(
                    "korean",
                    "PaddlePaddle/korean_PP-OCRv5_mobile_rec_onnx",
                    13418787L,
                    "92f0b7785e64fc9090106a241cf4c1eb97472824558272751b88a2a4476d3a08",
                    true)),
    ARABIC(
            "arabic",
            "Arabic",
            new ModelSpec(
                    "arabic",
                    "PaddlePaddle/arabic_PP-OCRv5_mobile_rec_onnx",
                    7998947L,
                    "799113ebf267fbe742deb99eb36e8d42c9ddc5291ceacf92add41b4d52a59110",
                    true)),
    DEVANAGARI(
            "devanagari",
            "Devanagari",
            new ModelSpec(
                    "devanagari",
                    "PaddlePaddle/devanagari_PP-OCRv5_mobile_rec_onnx",
                    7912311L,
                    "cb789212ce96c69d3e74728ae4309d179281d68cb3945d0616b67cafab41c986",
                    true)),
    GREEK(
            "greek",
            "Greek",
            new ModelSpec(
                    "el",
                    "PaddlePaddle/el_PP-OCRv5_mobile_rec_onnx",
                    7808735L,
                    "2acf17fcaea2bc81b878e311e6263b8885f48bb03796f75f9f30ed3242bbaa6d",
                    true)),
    THAI(
            "thai",
            "Thai",
            new ModelSpec(
                    "th",
                    "PaddlePaddle/th_PP-OCRv5_mobile_rec_onnx",
                    7891015L,
                    "27618be66018f8598ac0a526a593f9f1cebf794e7eded93428e8fb016e537f5f",
                    true)),
    TAMIL(
            "tamil",
            "Tamil",
            new ModelSpec(
                    "ta",
                    "PaddlePaddle/ta_PP-OCRv5_mobile_rec_onnx",
                    7885691L,
                    "c6d2b682d2a0ea4cb1fccdba295976f93fd439964d16cdc666cadef531accbee",
                    true)),
    TELUGU(
            "telugu",
            "Telugu",
            new ModelSpec(
                    "te",
                    "PaddlePaddle/te_PP-OCRv5_mobile_rec_onnx",
                    7898759L,
                    "8238bfc46d4cffe720ed6706e3842802467343497428693ff2bfb4e6b3caa36b",
                    true));

    public static final ModelSpec DETECTOR = new ModelSpec(
            "det",
            "PaddlePaddle/PP-OCRv5_mobile_det_onnx",
            4826518L,
            "a431985659dc921974177a95adcfbb90fd9e51989a5e04d70d0b75f597b6e61d",
            false);

    private static final Set<String> CYRILLIC_LANGUAGES = new HashSet<String>(Arrays.asList(
            "ru", "uk", "be", "bg", "mk", "sr", "kk", "ky", "mn", "tg", "tt", "ba",
            "cv", "ce", "os", "ab", "kv", "sah", "tyv", "udm", "xal", "mdf", "myv"));
    private static final Set<String> CJK_LANGUAGES = new HashSet<String>(Arrays.asList(
            "zh", "ja", "yue", "wuu", "nan", "hak", "lzh"));
    private static final Set<String> ARABIC_LANGUAGES = new HashSet<String>(Arrays.asList(
            "ar", "fa", "prs", "ur", "ps", "pus", "sd", "ug", "ckb"));
    private static final Set<String> DEVANAGARI_LANGUAGES = new HashSet<String>(Arrays.asList(
            "hi", "mr", "ne", "sa", "mai", "bho", "kok", "doi", "brx"));

    private static final List<OcrScript> DOWNLOADABLE_SCRIPTS;

    static {
        List<OcrScript> list = new ArrayList<OcrScript>();
        for (OcrScript script : values()) {
            if (script.modelSpec != null) {
                list.add(script);
            }
        }
        DOWNLOADABLE_SCRIPTS = Collections.unmodifiableList(list);
    }

    private final String wireValue;
    private final String shortLabel;
    private final ModelSpec modelSpec;

    OcrScript(String wireValue, String shortLabel, ModelSpec modelSpec) {
        this.wireValue = wireValue;
        this.shortLabel = shortLabel;
        this.modelSpec = modelSpec;
    }

    public String wireValue() {
        return wireValue;
    }

    public ModelSpec modelSpec() {
        return modelSpec;
    }

    public String shortLabel() {
        return shortLabel;
    }

    public static OcrScript fromWireValue(String value) {
        if (value == null) {
            return AUTO;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return AUTO;
        }
        for (OcrScript script : values()) {
            if (script.wireValue.equals(normalized)) {
                return script;
            }
            if (script.modelSpec != null && script.modelSpec.key.equals(normalized)) {
                return script;
            }
        }
        return AUTO;
    }

    public static List<OcrScript> downloadableScripts() {
        return DOWNLOADABLE_SCRIPTS;
    }

    public static OcrScript resolveFromLanguageTag(String bcp47Tag) {
        Locale locale = parseLocaleOrDefault(bcp47Tag);
        String script = locale.getScript().toLowerCase(Locale.ROOT);
        String language = locale.getLanguage().toLowerCase(Locale.ROOT);

        if ("cyrl".equals(script)) {
            return CYRILLIC;
        }
        if ("arab".equals(script)) {
            return ARABIC;
        }
        if ("deva".equals(script)) {
            return DEVANAGARI;
        }
        if ("grek".equals(script)) {
            return GREEK;
        }
        if ("thai".equals(script)) {
            return THAI;
        }
        if ("taml".equals(script)) {
            return TAMIL;
        }
        if ("telu".equals(script)) {
            return TELUGU;
        }
        if ("kore".equals(script) || "hang".equals(script)) {
            return KOREAN;
        }
        if ("hans".equals(script)
                || "hant".equals(script)
                || "hani".equals(script)
                || "jpan".equals(script)
                || "kana".equals(script)
                || "hira".equals(script)) {
            return CJK;
        }
        if ("latn".equals(script)) {
            return "en".equals(language) ? EN : LATIN;
        }

        if ("en".equals(language)) {
            return EN;
        }
        if (CJK_LANGUAGES.contains(language)) {
            return CJK;
        }
        if ("ko".equals(language)) {
            return KOREAN;
        }
        if (ARABIC_LANGUAGES.contains(language)) {
            return ARABIC;
        }
        if (DEVANAGARI_LANGUAGES.contains(language)) {
            return DEVANAGARI;
        }
        if ("el".equals(language) || "grc".equals(language)) {
            return GREEK;
        }
        if ("th".equals(language)) {
            return THAI;
        }
        if ("ta".equals(language)) {
            return TAMIL;
        }
        if ("te".equals(language)) {
            return TELUGU;
        }
        if (CYRILLIC_LANGUAGES.contains(language)) {
            return CYRILLIC;
        }
        return LATIN;
    }

    private static Locale parseLocaleOrDefault(String bcp47Tag) {
        if (bcp47Tag != null) {
            String trimmed = bcp47Tag.trim();
            if (!trimmed.isEmpty()) {
                Locale parsed = Locale.forLanguageTag(trimmed.replace('_', '-'));
                String lang = parsed.getLanguage();
                String script = parsed.getScript();
                if ((lang != null && !lang.isEmpty()) || (script != null && !script.isEmpty())) {
                    return parsed;
                }
            }
        }
        Locale fallback = Locale.getDefault();
        return fallback != null ? fallback : Locale.US;
    }

    /**
     * Pinned Hugging Face ONNX model artifact metadata for a PP-OCRv5 detector or recognizer.
     */
    public static final class ModelSpec {
        public final String key;
        public final String repoId;
        public final long expectedBytes;
        public final String expectedSha256;
        public final boolean hasYamlDict;

        public ModelSpec(
                String key,
                String repoId,
                long expectedBytes,
                String expectedSha256,
                boolean hasYamlDict) {
            this.key = key;
            this.repoId = repoId;
            this.expectedBytes = expectedBytes;
            this.expectedSha256 = expectedSha256;
            this.hasYamlDict = hasYamlDict;
        }

        public String onnxUrl() {
            return "https://huggingface.co/" + repoId + "/resolve/main/inference.onnx";
        }

        public String ymlUrl() {
            return "https://huggingface.co/" + repoId + "/resolve/main/inference.yml";
        }
    }
}
