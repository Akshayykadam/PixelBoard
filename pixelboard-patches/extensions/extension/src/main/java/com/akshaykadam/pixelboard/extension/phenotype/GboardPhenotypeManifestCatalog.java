package com.akshaykadam.pixelboard.extension.phenotype;

import java.util.Map;

/**
 * Version-monotonic Superpacks and MDD manifest baselines.
 * Applied only when the APK default is empty or strictly older than the recorded baseline.
 */
final class GboardPhenotypeManifestCatalog {

    static final class MonotonicLongEntry {
        final Long value;

        MonotonicLongEntry(long value) {
            this.value = Long.valueOf(value);
        }
    }

    static final class MonotonicUrlEntry {
        final long baselineDateYyyyMmDd;
        final String value;

        MonotonicUrlEntry(long baselineDateYyyyMmDd, String value) {
            this.baselineDateYyyyMmDd = baselineDateYyyyMmDd;
            this.value = value;
        }
    }

    static final class MonotonicMddEntry {
        final long baselineDateYyyyMmDd;
        private final String base64;
        private volatile byte[] decoded;

        MonotonicMddEntry(long baselineDateYyyyMmDd, String base64) {
            this.baselineDateYyyyMmDd = baselineDateYyyyMmDd;
            this.base64 = base64;
        }

        byte[] copyBytes() {
            byte[] bytes = decoded;
            if (bytes == null) {
                bytes = GboardPhenotypeRuntime.decodeBase64(base64);
                decoded = bytes;
            }
            return bytes.clone();
        }
    }

    private GboardPhenotypeManifestCatalog() {
    }

    static void populateInto(Map<String, Object> target) {
        putLong(target, "concept_prediction_superpacks_manifest_version", 2023011913L);
        putLong(target, "content_cache_superpacks_manifest_version", 2024032915L);
        putLong(target, "delight_latest_metadata_version", 2026110200L);
        putLong(target, "dynamic_art_superpacks_manifest_version", 20221021L);
        putLong(target, "emoji_predictor_manifest_version", 20200212L);
        putLong(target, "emoji_superpacks_manifest_version", 2026020320L);
        putLong(target, "expressive_concept_triggering_superpacks_manifest_version", 2022062400L);
        putLong(target, "handwriting_superpacks_manifest_version_v2", 94L);
        putLong(target, "hmm_superpacks_manifest_version", 2026111711L);
        putLong(target, "key_correction_tflite_model_superpacks_manifest_version", 2020082801L);
        putLong(target, "lang_id_manifest_version", 20230119L);
        putLong(target, "ranking_model_superpacks_manifest_version", 20211120L);
        putLong(target, "transformer_expression_superpacks_manifest_version", 2023102013L);

        putUrl(target, "concept_prediction_superpacks_manifest_url", 20230119L,
                "https://www.gstatic.com/android/keyboard/modelpack/transformer_concept/2023011913/superpacks_manifest.json");
        putUrl(target, "content_cache_superpacks_manifest_url", 20240329L,
                "https://www.gstatic.com/android/keyboard/modelpack/contentcache/202403291544/superpacks_manifest.json");
        putUrl(target, "delight_metadata_uri", 20261021L,
                "https://www.gstatic.com/android/keyboard/dictionarypack/2026102122/metadata.json");
        putUrl(target, "dynamic_art_superpacks_manifest_url", 20221021L,
                "https://www.gstatic.com/android/keyboard/dynamic_art/20221021184232/manifest.json");
        putUrl(target, "emoji_superpacks_manifest_url", 20260203L,
                "https://www.gstatic.com/android/keyboard/modelpack/emoji/20260203200248/superpacks_manifest.zip");
        putUrl(target, "expressive_concept_triggering_superpacks_manifest_url", 20220624L,
                "https://www.gstatic.com/android/keyboard/modelpack/expressive_concepts_triggering/2022062400/superpacks_manifest.json");
        putUrl(target, "grammar_checker_manifest_uri", 20230807L,
                "https://www.gstatic.com/android/keyboard/spell_checker/prod/2023080700/metadata_cpu_2023080700.json");
        putUrl(target, "handwriting_superpacks_manifest_url_v2", 20260206L,
                "https://dl.google.com/handwriting/models/handwriting_release.superpack_manifest.20260206.json");
        putUrl(target, "hmm_superpacks_manifest_url", 20261117L,
                "https://www.gstatic.com/android/keyboard/hmmpack/experimental/2026111711_zhuyin_lstm_tee_r2260/metadata_2026111711.json");
        putUrl(target, "key_correction_tflite_model_superpacks_manifest_url", 20200828L,
                "https://www.gstatic.com/android/keyboard/kc_triggering_model/superpacks-manifest-20200828_154332.json");
        putUrl(target, "lang_id_superpacks_manifest_uri", 20230119L,
                "https://www.gstatic.com/android/keyboard/langid/20230119/superpacks_manifest.json");
        putUrl(target, "ranking_model_superpacks_manifest_url", 20211120L,
                "https://www.gstatic.com/android/keyboard/gesture_ranking_model/superpacks-manifest-20211120_163517.json");
        putUrl(target, "speech_superpacks_manifest_url", 20220414L,
                "https://dl.google.com//android/voice/gboard/en_us/ondevice_recognizer/superpacks-manifest-20220414.json");
        putUrl(target, "transformer_expression_superpacks_manifest_url", 20231020L,
                "https://www.gstatic.com/android/keyboard/modelpack/transformer_expression/2023102013/superpacks_manifest.json");

        putMdd(target, "emoji_kitchen_mdd_data_file_group", 20261009L,
                "ChJlbW9qaV9raXRjaGVuX2RhdGES3wESY2h0dHBzOi8vd3d3LmdzdGF0aWMuY29tL2FuZHJvaWQva2V5Ym9hcmQvbW9kZWxwYWNrL2Vtb2ppX2tpdGNoZW4vMjAyNjEwMDkyMi9rZXl3b3JkX2FsbG93bGlzdHMuemxpYiCXRSooOTAyMzA2ZGVmMjlkODZkNGVmYzRjYWVlNjUwN2Y1YWI3OTllYzNlODoVa2V5d29yZF9hbGxvd2xpc3RzLnBiWgQKAgoAcig3MDE2MjI2NTZiMjBhZmY5MjIzZjI2MmM3M2JiZjE4NDZhMzliOWE3eACAAdcbEs8BEltodHRwczovL3d3dy5nc3RhdGljLmNvbS9hbmRyb2lkL2tleWJvYXJkL21vZGVscGFjay9lbW9qaV9raXRjaGVuLzIwMjYxMDA5MjIvZWtfbWFwcGluZy56bGliIJZGKigyNDcxYzdiMTdjOGRkN2JiMWEwZGE5MDlkMDQ5MGZjOWNhODJhMGM2Og1la19tYXBwaW5nLnBiWgQKAgoAcihlNTk2ZGMxMjJiOTM5M2M5OTQ2Y2M3YTc1NGRkMzg2NzU1M2EyZDUweACAAe4XEs0BEltodHRwczovL3d3dy5nc3RhdGljLmNvbS9hbmRyb2lkL2tleWJvYXJkL21vZGVscGFjay9lbW9qaV9raXRjaGVuLzIwMjYxMDA5MjIvZWtfZGJfaW5mby56bGliIAgqKDhlYTUxZTA1NGRkODgwNDU0NjE0YzRiMjkzNjIxMjViOTExYzEzNzE6DWVrX2RiX2luZm8ucGJaBAoCCgByKDhhNGUwMjM3OWQ4NWYxOTkxNGI5NmRkNmE1OTk5ZTdjMGUzNjg2NjR4AIABEBKvARJeaHR0cHM6Ly93d3cuZ3N0YXRpYy5jb20vYW5kcm9pZC9rZXlib2FyZC9tb2RlbHBhY2svZW1vamlfa2l0Y2hlbi8yMDI2MTAwOTIyL2Vtb2ppX2tpdGNoZW4uemxpYiCAgOoFKig2OTkxZGQ4ZTRiM2E0OTcyMjRlYjBjMGJjOWJhMTRlOGFkODZhMzg2OhBlbW9qaV9raXRjaGVuLmRiYgQKAgoAeACAAbaSywEYgMYKULqxj8YH");
        putMdd(target, "gemma_embedding_emoji_kitchen_ranker_mdd_data_file_group", 20260528L,
                "CiNwcm9hY3RpdmVfZWtfZW1iZWRkaW5nX2dlbW1hX3JhbmtlchLmARJvaHR0cHM6Ly93d3cuZ3N0YXRpYy5jb20vYW5kcm9pZC9rZXlib2FyZC9tb2RlbHBhY2svcHJvYWN0aXZlZWsvZW1iZWRkaW5nX2dlbW1hL3Jhbmtlci8yMDI2MDUyODA2L2VrX3Jhbmtlci56bGliIMwoKihlY2JlNjM4OWY0ZDg2NTU0ZDViZDA4YWE1NTUzYTM2YWM3OTYzNGQzOhBla19yYW5rZXIudGZsaXRlWgQKAgoAcig3YWQwNDVjOGY4MzQ1MzA5ZTYxNmFmZTNjMDg2YmViZWQ1MjViYzhheACAAdkeEuQBEm9odHRwczovL3d3dy5nc3RhdGljLmNvbS9hbmRyb2lkL2tleWJvYXJkL21vZGVscGFjay9wcm9hY3RpdmVlay9lbWJlZGRpbmdfZ2VtbWEvcmFua2VyLzIwMjYwNTI4MDYvZWtfc2NhbGVyLnpsaWIgmQQqKDJmYTM3ZmVhNWVlMDhhY2YzM2NlYmY2NmQwZjc2ZjE5NWJkYjFhMDY6DmVrX3NjYWxlci5qc29uWgQKAgoAcihmYTRjNTgyNmE1YzBjNTRhNTNjM2M3YjFjYTZlNjI1OWZkMDA5NzI5eACAAZ4CGIDGClDGuYzGBw==");
        putMdd(target, "mozc_main_lm_mdd_data_file_group", 20260817L,
                "ChlfX01PWkNQQUNLX21vemNtYWluX2phX0pQEncSVWh0dHBzOi8vZGwuZ29vZ2xlLmNvbS9kbC9lZGdlZGwvamFwYW5lc2UtaW1lL2RpY3Rpb25hcnkvMjQvbW96Y2RhdGEtMjQuMjAyNjA4MTcuOS56aXAg8JrSEjoIbW96Y2RhdGFaBwoFIgMKASp4AYAB6ZHaDVCtm47GBw==");
        putMdd(target, "mozc_spell_checker_lm_mdd_data_file_group", 20260827L,
                "CiFfX01PWkNQQUNLX21vemNzcGVsbGNoZWNrZXJfamFfSlASmgESbGh0dHBzOi8vZGwuZ29vZ2xlLmNvbS9kbC9lZGdlZGwvamFwYW5lc2UtaW1lL2RpY3Rpb25hcnkvc3R1ZGllcy9zcGVsbGluZy9tb3pjc3BlbGxjaGVja2VyZGF0YS0yMDI2MDgyNzAwLnppcCCfmLIgOhRtb3pjc3BlbGxjaGVja2VyZGF0YVoHCgUiAwoBKngBgAGppZYWUIyjjsYH");
    }

    private static void putLong(Map<String, Object> target, String name, long value) {
        target.put(name, new MonotonicLongEntry(value));
    }

    private static void putUrl(Map<String, Object> target, String name, long date, String url) {
        target.put(name, new MonotonicUrlEntry(date, url));
    }

    private static void putMdd(Map<String, Object> target, String name, long date, String base64) {
        target.put(name, new MonotonicMddEntry(date, base64));
    }
}
