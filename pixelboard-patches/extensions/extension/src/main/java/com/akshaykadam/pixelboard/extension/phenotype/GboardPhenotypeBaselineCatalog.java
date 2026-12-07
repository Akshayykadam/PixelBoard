package com.akshaykadam.pixelboard.extension.phenotype;

import java.util.Map;

/**
 * Non-telemetry Phenotype baseline flags for Gboard, excluding flags already owned by
 * PixelBoard's feature-specific runtimes.
 */
final class GboardPhenotypeBaselineCatalog {

    static final class Base64BytesEntry {
        private final String base64;
        private volatile byte[] decoded;

        Base64BytesEntry(String base64) {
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

    private static final String[] BOOLEAN_TRUE_FLAGS = {
            "allow_mixed_language_and_digits",
            "apply_early_literal_sentence_piece_lm_predictions",
            "cache_and_coalesce_sbg_availability_checks",
            "call_ic_from_background",
            "check_checkbox",
            "check_time_before_populate_kc",
            "concept_prediction_sample_emoji_by_popularity",
            "disable_refresh_in_result_page_emoji_kitchen_browse_search",
            "dismiss_voice_ui_on_recognition_error",
            "emotion_model_enabled",
            "emotion_model_enabled_in_gif_tab",
            "enable_access_points_customization_hint",
            "enable_adaptive_language_switching_cost",
            "enable_add_punctuation_into_dynamic_art_sticker",
            "enable_add_punctuation_into_prod_dynamic_art_sticker",
            "enable_audio_silence_callback",
            "enable_auto_capitalization_on_pk",
            "enable_biasing_for_commands",
            "enable_biasing_for_contact_fields",
            "enable_biasing_for_contacts",
            "enable_biasing_for_contacts_learned_from_past_corrections",
            "enable_biasing_for_past_corrections",
            "enable_blocklist_for_proactive_emoji_kitchen",
            "enable_clip_item_consumers",
            "enable_contextual_gif_search_query_suggestion",
            "enable_crank_for_primary_locale_in_multilingual",
            "enable_decoder_response_wait_without_lock",
            "enable_deterministic_audio_track_release",
            "enable_emoji_for_dynamic_art_template_candidate",
            "enable_emoji_group_candidate_ui",
            "enable_emoji_mistap",
            "enable_emoji_variant_mapping_for_emoji_candidates",
            "enable_emoji_variant_preferences_backup",
            "enable_expression_content_cache",
            "enable_expression_data_pruning",
            "enable_expression_moment_push_up_animation",
            "enable_expression_moment_push_up_animation_close_extension_early",
            "enable_expressive_concept_model",
            "enable_expressive_concept_triggering_engine",
            "enable_fallback_for_emoji_search_server_error",
            "enable_floating_dock_hint_v2",
            "enable_full_width_layout_promo",
            "enable_gboard_focus_ring",
            "enable_gemma_embedding_emoji_kitchen_ranker",
            "enable_grammar_checker",
            "enable_handle_emoji_for_expression_candidates",
            "enable_handle_expression_moment_standard_emoji_kitchen",
            "enable_hmm_user_history_backup",
            "enable_image_file_database_backup",
            "enable_inline_suggestions_with_ac_from_crank_cifg",
            "enable_language_order_menu",
            "enable_language_reporter",
            "enable_mdd_metadata_cleanup",
            "enable_merge_dup_key_score",
            "enable_migration",
            "enable_multiword_predictions_as_inline_from_crank_cifg",
            "enable_multiword_suggestions_as_inline_from_crank_cifg",
            "enable_neural_otf_rescoring",
            "enable_non_exclusive_audio_focus_for_talkback",
            "enable_onback_handling",
            "enable_ondevice_recognizer",
            "enable_one_handed_dialog",
            "enable_personalize_top_bar",
            "enable_play_emoji_kitchen_mix_animation",
            "enable_private_command_show_mic_tooltip",
            "enable_proactive_gif_categories_with_icon",
            "enable_punctuation_spacing_normalization",
            "enable_semantic_emoji",
            "enable_settings_two_pane_display",
            "enable_settle_gesture_end_before_reset",
            "enable_sharing",
            "enable_sharing_link_receiver",
            "enable_special_mode_fragment",
            "enable_split_layout_promo",
            "enable_stronger_boost_for_generic_phrases_biasing",
            "enable_suggestion_view_edu_mini_dialog",
            "enable_talkback_state_listener_debounce",
            "enable_text_conversion",
            "enable_tflite_triggering_model_on_all_keys",
            "enable_transformer_expression_engine",
            "enable_transition_between_emoji_and_emoji_kitchen_browse",
            "enable_triggering_model",
            "enable_variants_indicator_in_emoji_search_filter_view",
            "enable_variants_indicator_in_emoji_search_result",
            "enable_voice_chip_tooltip",
            "enable_voice_in_handwriting",
            "enable_voice_in_japanese",
            "enable_voice_sound_media_volume_scaling",
            "expression_search_append_headers_to_request",
            "force_reset_streaming_after_no_states",
            "grammar_checker_use_grammar_checker_manager",
            "is_emoji_kitchen_search_result_ranking_required",
            "modularize_voice_ui_provider",
            "mozc_enable_compound_noun_partial_match",
            "mozc_enable_nwp_on_selection_changed",
            "mozc_fix_edited_before_commit_reset",
            "mozc_neural_rescoring_fix_zero_query_dict_cost",
            "mozc_ngram_enable_nwp",
            "mozc_ngram_nwp_use_precomputed_top_states",
            "only_keep_newest_session_if_context_is_long",
            "parser_support_multiple_words_span",
            "phonetic_output_enabled",
            "populate_sentencepiece_lm_score",
            "predict_next_keys_with_sentence_piece_lm",
            "require_exact_match_for_filtering_in_hybrid_engine",
            "show_contextual_emoji_kitchen_in_expression_moment",
            "show_emoji_kitchen_mix_in_expression_moment",
            "show_error_status_for_emoji_search_server_error",
            "show_multiple_categories",
            "strip_left_context_trailing_whitespace_for_last_punctuation",
            "support_send_meta_key_events_to_app",
            "use_jni_results_to_filter_country_flags",
            "use_non_breaking_emoticon"
    };

    private static final String[] BOOLEAN_FALSE_FLAGS = {
            "enable_emoji_predictor_tflite_engine",
            "enable_nwp_tflite_engine",
            "enable_text_conversion_off_the_spot",
            "ja_enable_smart_emoji_nwp",
            "ja_physical_keyboard_stop_bypassing_decoder",
            "ja_show_composition_mode_switch_indicator",
            "mozc_disable_zero_query_suffix_prediction",
            "mozc_enable_multi_segment_candidate",
            "mozc_enable_search_query_suggestion_learning",
            "mozc_enable_weekday_zero_query_prediction",
            "mozc_neural_rescoring_apply_softmax",
            "mozc_suppress_realtime_conversion_with_converter"
    };

    private GboardPhenotypeBaselineCatalog() {
    }

    static void populateInto(Map<String, Object> target) {
        for (String flag : BOOLEAN_TRUE_FLAGS) {
            target.put(flag, Boolean.TRUE);
        }
        for (String flag : BOOLEAN_FALSE_FLAGS) {
            target.put(flag, Boolean.FALSE);
        }
        populateLongs(target);
        populateDoubles(target);
        populateStrings(target);
        populateBytes(target);
    }

    private static void populateLongs(Map<String, Object> target) {
        target.put("asr_start_timeout_ms", 2000L);
        target.put("chinese_max_chars_around_cursor", 50L);
        target.put("contextual_emoji_kitchen_result_ordering_strategy", 1L);
        target.put("crank_engine_timeout_millis", 100L);
        target.put("device_intelligence_min_gms_version_supported", 203012000L);
        target.put("display_loading_status_for_emoji_search_delay", 300L);
        target.put("emoji_key_ignore_time_interval_for_cjk", 100L);
        target.put("emoji_kitchen_search_result_ordering_strategy", 2L);
        target.put("emoji_search_server_engine_timeout_millis", 1000L);
        target.put("expressive_concept_emoji_predictor_max_num_words", 50L);
        target.put("failures_to_disable_primary_engine_in_emoji_search_with_fallback_engine", 3L);
        target.put("gesture_spatial_score_scale_decay_mode", 5L);
        target.put("gif_simplified_browse_section_limit", 8L);
        target.put("globe_key_ignore_time_interval", 300L);
        target.put("globe_key_ignore_time_interval_for_cjk", 300L);
        target.put("grammar_checker_min_sentence_length", 3L);
        target.put("hidden_state_trim_delay_ms", 30000L);
        target.put("inline_suggestion_dismiss_tooltip_delay_time_millis", 2000L);
        target.put("input_context_copy_rate_limit_us", 2500L);
        target.put("ja_surrounding_text_chars_length", 32L);
        target.put("kc_history_sample_size", 15L);
        target.put("key_correction_speed_limit_millis", 2000L);
        target.put("limit_gif_search_query_suggestion", 2L);
        target.put("low_ram_size_threshold", 1024L);
        target.put("max_chars_to_read_before_and_after_cursor", 600L);
        target.put("max_chinese_context_length", 20L);
        target.put("max_command_length", 100L);
        target.put("max_emoji_shortcut_candidates", 2L);
        target.put("max_keyword_count_from_emoji_search_for_emoji_kitchen_search", 6L);
        target.put("max_keyword_count_from_mixed_emojis_for_emoji_kitchen_search", 300L);
        target.put("max_latin_in_t13n_multilingual", 2L);
        target.put("max_num_contextual_emoji_kitchen_results", 12L);
        target.put("max_num_fetched_primary_content_suggestions", 12L);
        target.put("max_num_images_to_cache_per_keyword", 12L);
        target.put("max_num_rendered_content_suggestions", 12L);
        target.put("max_total_keyword_count_for_emoji_kitchen_search", 300L);
        target.put("min_gesture_time_threshold", 150L);
        target.put("min_tap_gesture_interval", 300L);
        target.put("mozc_candidate_consistency_cost_max_diff", 2000L);
        target.put("mozc_disable_legacy_rewriter_in_all_conversion_mode", 0L);
        target.put("mozc_disable_legacy_rewriter_mode", 4L);
        target.put("mozc_disabled_supplemental_model_ids", 0L);
        target.put("mozc_fst_decoder_mode", 121L);
        target.put("mozc_fst_decoder_penalty", 0L);
        target.put("mozc_max_composition_event_to_process", 2L);
        target.put("mozc_neural_generation_max_num_tokens", 5L);
        target.put("mozc_neural_generation_num_beams", 8L);
        target.put("mozc_neural_generation_num_results", 3L);
        target.put("mozc_neural_rescoring_mode_for_decoding", 0L);
        target.put("mozc_neural_rescoring_mode_for_nwp", 1L);
        target.put("mozc_neural_rescoring_num_targets", 10L);
        target.put("mozc_ngram_nwp_max_tokens", 2L);
        target.put("mozc_ngram_nwp_num_results", 8L);
        target.put("mozc_nram_nwp_max_branches", 10L);
        target.put("mozc_partial_candidate_cost_penalty", 5000L);
        target.put("mozc_particle_omission_transition_cost_bonus", 1000L);
        target.put("mozc_post_correction_max_context_size", 0L);
        target.put("mozc_post_correction_max_correction_size", 0L);
        target.put("mozc_post_correction_nbest_size", 0L);
        target.put("mozc_suffix_nwp_transition_cost_threshold", 1500L);
        target.put("mozc_typing_completion_max_length", 4L);
        target.put("mozc_typing_completion_start_length", 2L);
        target.put("mozc_typing_correction_apply_user_history_size", 2L);
        target.put("mozc_typing_correction_result_reranker_mode", 46L);
        target.put("mozc_user_history_partial_prefix_wcost", 2000L);
        target.put("mozc_user_history_partial_weak_prefix_wcost", 0L);
        target.put("mozc_user_history_prediction_max_char_coverage", 10L);
        target.put("ngram_language_switching_num_words_used", 2L);
        target.put("num_buffered_input_context_copies", 2L);
        target.put("number_of_emoji_recents_to_cache_content_for", 36L);
        target.put("nwp_hour_of_the_day_interval", 1L);
        // Paired with enable_nwp_tflite_engine = false.
        target.put("nwp_manifest_version", 20180920L);
        target.put("nwp_min_supported_version", 20190717L);
        target.put("populate_lm_scores_for_top_k_candidates", 5L);
        target.put("prediction_branching_limit", 1L);
        target.put("pruning_max_chars_to_read_before_or_after_cursor", 600L);
        target.put("pruning_num_chars_to_trigger_pruning", 1200L);
        target.put("recent_content_suggestion_share_max_count", 100L);
        target.put("repeat_key_max_time_delta", 100L);
        target.put("semantic_emoji_max_sentence_word_num", 20L);
        target.put("spellchecker_max_suggestion_count", 3L);
        target.put("sqlite_content_fetcher_init_delay_ms", 500L);
        target.put("time_interval_percentile", 95L);
        target.put("time_to_restore_keyboard_when_screen_rotating", 1000L);
        target.put("transformer_expression_min_supported_version", 2022052410L);
        target.put("unified_ime_timeout", 10000L);
        target.put("wait_ic_call_timeout", 100L);
    }

    private static void populateDoubles(Map<String, Object> target) {
        target.put("adaptive_language_switching_cost_scale", 0.5d);
        target.put("concept_prediction_triggering_threshold", 0.57d);
        target.put("default_lm_score_for_emoji_key", 2e-13d);
        target.put("default_lm_score_for_globe_key", 2e-13d);
        target.put("gesture_distance_threshold", 2.0d);
        target.put("gesture_first_key_align_score_scale", 1.5d);
        target.put("gesture_key_error_sigma", 0.7d);
        target.put("gesture_spatial_score_scale_decay_base", 0.8d);
        target.put("gesture_spatial_score_scale_decay_ratio", 1.0d);
        target.put("gesture_start_non_char_key_allowance_zone_size_mm", 100.0d);
        target.put("gesture_worst_align_score", -7.0d);
        target.put("glide_bitmap_pool_screens", 0.3d);
        target.put("glide_memory_cache_screens", 0.6d);
        target.put("ja_handwriting_score_temperature", 1.0d);
        target.put("kc_keycenter_offset_weight", 0.5d);
        target.put("key_edge_distance_threshold", 0.05d);
        target.put("key_gaussian_height_multiplier", 0.7d);
        target.put("language_kernel_param", 0.25d);
        target.put("min_gesture_distance_threshold", 2.0d);
        target.put("min_lm_score_for_best_key_consideration", 0.005d);
        target.put("mozc_kana_modifier_insensitive_corrections_top_score_max_diff", 1.0d);
        target.put("mozc_neural_generation_diversify_penalty", 0.0d);
        target.put("mozc_neural_rescoring_interpolation_weight_for_decoding", 0.0d);
        target.put("mozc_neural_rescoring_interpolation_weight_for_nwp", 1.0d);
        target.put("mozc_neural_rescoring_unk_penalty", 10.0d);
        target.put("mozc_typing_completion_extended_per_char_penalty", 4.0d);
        target.put("mozc_typing_completion_identity_score_max_diff", -1.0d);
        target.put("mozc_typing_correction_identity_score_max_diff", 0.0d);
        target.put("mozc_typing_correction_literal_on_top_length_decay", 0.75d);
        target.put("mozc_typing_correction_literal_on_top_length_score_max_diff", 1.0d);
        target.put("mozc_typing_correction_result_reranker_interpolation_weight", 0.25d);
        target.put("mozc_typing_correction_result_reranker_literal_on_top_weight", 0.43d);
        target.put("mozc_typing_correction_top_score_max_diff", 1.0d);
        target.put("post_correction_min_lm_score_improvement", 9.0d);
        target.put("ranker_additional_weight_intercept_emoji", 0.0d);
        target.put("search_radius_weight", 0.3d);
        target.put("secondary_emoji_shortcut_candidates_score", -25.0d);
        target.put("suggestion_kc_dist_threshold", -100.0d);
        target.put("tap_beam_adjustment", 3.0d);
        target.put("tap_key_error_sigma_mean", 0.23d);
        target.put("tap_key_error_sigma_var", 2.0d);
    }

    private static void populateStrings(Map<String, Object> target) {
        target.put("access_points_order",
                "sticker;gif_search;settings;translate;theme_setting;clipboard;smiley;one_handed;textediting;share;keyboard_resize;floating_keyboard;undo;language_switcher;split;autofill;quality_bug_report;ocr");
        target.put("access_points_order_for_new_user_on_phone",
                "clipboard;translate;settings;theme_setting;sticker;gif_search;smiley;one_handed;textediting;share;keyboard_resize;floating_keyboard;undo;language_switcher;split;autofill;quality_bug_report;ocr");
        target.put("app_completion_commit_completion_whitelist",
                "com.google.android.apps.maps*,com.google.android.apps.gmm*,com.google.android.googlequicksearchbox*,com.google.android.apps.nexuslauncher*");
        target.put("app_completion_whitelist",
                "com.google.android.apps.maps*,com.google.android.apps.gmm*,com.google.android.googlequicksearchbox*,com.google.android.apps.nexuslauncher*");
        target.put("apps_to_respect_type_text_flag_no_suggestions",
                "com.google.android.apps.searchlite,com.duolingo.devel,com.google.android.virtualization.terminal,com.android.virtualization.terminal");
        target.put("concept_prediction_supported_language_tags", "en,es,pt");
        target.put("content_suggestion_tenor_collection_url_param",
                "emoji_kitchen_v6_and_sticker_prediction_wordart_v4");
        target.put("contextual_emoji_kitchen_supported_languages", "en,es,pt");
        target.put("crank_ranker_supported_language_tags", "de,en,es,fr,it,pt");
        target.put("disable_extended_spellchecker_locales", "en-US,en-GB,en-AU,en-840");
        target.put("emoji_compat_app_whitelist",
                "com.facebook.katana,com.facebook.orca,com.google.android.apps.messaging,com.whatsapp");
        target.put("emoji_kitchen_sticker_share_confirmation_app_restriction", "*");
        target.put("emoji_suggestion_punctuation_allowlist", "?,!");
        target.put("emojify_popular_emojis_for_fallback_pattern",
                "\ud83d\ude02,\ud83d\ude18,\ud83d\ude00,\u2764\ufe0f,\ud83d\ude0e,\ud83d\udd25,\ud83c\udf89,\ud83d\udc4d");
        target.put("enable_dynamic_art_language_tags", "en,es,pt");
        target.put("enable_emojify_model_language_tags", "en");
        target.put("enable_expression_moment_language_tags", "en,es,pt");
        target.put("enable_text_appearance_info_support_apps",
                "com.whatsapp,com.google.auxe.compose,org.telegram.messenger,jp.naver.line.android,com.airbnb.android,com.verizon.messaging.vzmsgs,com.Slack,com.discord,com.facebook.orca,com.google.android.apps.messaging,com.instagram.android");
        target.put("expressive_concept_triggering_supported_language_tags", "en,es,pt");
        target.put("fallback_ondevice_input_method_entries",
                "de-DE,en-AU,en-CA,en-GB,en-IN,en-US,es-ES,es-US,fr-FR,hi-IN,id-ID,it-IT,ja-JP,nl-NL,pt-BR,ru-RU");
        target.put("fast_access_bar_enabled_keyboard_types",
                "prime,digit,symbol,alphabet,tri_state_digit,clipboard,text_editing");
        target.put("handle_dummy_ic_allowlist",
                "-com.google.android.apps.nexuslauncher,-com.google.android.googlequicksearchbox");
        target.put("image_content_types_to_clear_text_after_shares",
                "TENOR_STICKER,DYNAMIC_ART_STICKER");
        target.put("instagram_unwanted_message_prefixes",
                "Tap and hold|Appuyez longuement|Appuyer longuement|Tippen und halten|Tocca e tieni premuto|Toque e segure|Mant\u00e9m premido|Mant\u00e9n pulsado|Mant\u00e9n presionado|\u957f\u6309\u5373\u53ef|\u6309\u4f4f\u53ef|\u9577\u62bc\u3057\u3067|\uacf5\uac10\uc744 \ub0a8\uae30\ub824\uba74");
        target.put("language_tags_excluded", "en");
        target.put("markup_mode_entry_point_app_restriction", "*");
        target.put("mozc_ngram_nwp_singleton_chars", "\u3001\u3002\uff01\uff1f!?");
        target.put("multiword_candidate_language_tags", "en-US");
        // Paired with enable_nwp_tflite_engine = false.
        target.put("nwp_superpacks_manifest_uri",
                "https://www.gstatic.com/android/keyboard/next_word_predictor/prod/superpacks-manifest-20180920.json");
        target.put("package_names_not_to_clear_text_after_image_shares",
                "com.google.android.gm,com.google.android.apps.docs.editors.docs,com.facebook.katana");
        target.put("send_swipe_on_space_whitelist",
                "com.google.android.gm,com.google.android.apps.nexuslauncher,com.google.android.apps.dynamite,com.google.android.googlequicksearchbox");
        target.put("sharing_access_point_app_whitelist",
                "com.whatsapp,com.tencent.mm,org.telegram.messenger,com.facebook.orca,com.android.mms,com.google.android.apps.dynamite,com.google.android.apps.messaging,com.google.android.talk,com.google.android.apps.fireball,com.twitter.android,com.snapchat.android,com.verizon.messaging.vzmsgs,com.facebook.katana,com.instagram.android,com.viber.voip,jp.naver.line.android,kik.android,com.bsb.hike,com.bbm,com.skype.raider,com.facebook.lite,com.tinder,com.textra,com.zing.zalo,com.badoo.mobile,com.grindrapp.android,com.imo.android.imoim,ru.ok.android,com.jb.gosms,com.pof.android");
        target.put("speech_ondevice_locales", "en-US,en-CA,en-GB,en-AU");
        target.put("support_auto_float_in_landscape_in_apps", "-com.android.systemui");
        target.put("supported_languages_for_emoji_kitchen_search_in_browse", "*");
        target.put("supported_languages_for_emoji_kitchen_server_search_engine", "en");
        // Server emoji search returns empty results on re-signed/renamed packages without tripping
        // fallback; keep Gboard's "-" default so emoji search uses the offline JNI dictionary.
        target.put("supported_languages_for_emoji_search_from_server", "-");
        target.put("supported_languages_for_proactive_emoji_kitchen_blocklist", "en");
        target.put("transformer_expression_supported_language_tags", "de,en,fr,it");
        target.put("use_replace_text_api_in_apps",
                "-com.google.android.apps.docs*,-com.microsoft.office*,-com.whatsapp*");
    }

    private static void populateBytes(Map<String, Object> target) {
        target.put("additional_emojis_require_jni_filtering_in_hybrid_engine",
                new Base64BytesEntry("CgTwn5e+"));
        target.put("expression_moment_image_supplier_order",
                new Base64BytesEntry(
                        "CgYIBBABGAEKBggHEAMYZAoGCAEQAxhkCgYIBhADGGQKBggFEAgYCAoGCAMQBBgECgYIAhAEGAQ="));
        target.put("inline_suggestion_app_to_right_boundary_ratio",
                new Base64BytesEntry(
                        "CiwKIGNvbS5nb29nbGUuYW5kcm9pZC5hcHBzLmR5bmFtaXRlFUjhej8dMzNzPwolChdjb20uZ29vZ2xlLmFuZHJvaWQudGFsaxVI4Xo/HTMzcz8gDwoaCgxjb20ud2hhdHNhcHAVmplZPx0Urkc/IBIKIwoXY29tLmdvb2dsZS5hdXhlLmNvbXBvc2UVmplZPx2amVk/CiQKFm9yZy50ZWxlZ3JhbS5tZXNzZW5nZXIVexRuPx2amVk/IBIKIwoVanAubmF2ZXIubGluZS5hbmRyb2lkFZqZWT8dzcxMPyAPCiAKEmNvbS5haXJibmIuYW5kcm9pZBWamVk/Hc3MTD8gEQooChxjb20udmVyaXpvbi5tZXNzYWdpbmcudnptc2dzFZqZWT8dFK5HPwoXCgljb20uU2xhY2sVSOF6Px32KFw/IA8KGQoLY29tLmRpc2NvcmQVmplZPx0zMzM/IA4="));
        target.put("language_pack_download_debounce_interval",
                new Base64BytesEntry("CJAc"));
    }
}
