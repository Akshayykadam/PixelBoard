package com.akshaykadam.pixelboard.extension.ocr;

import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class PpOcrDictParserTest {

    @Test
    public void parsesQuotedUnquotedUnicodeCommentsAndStopsAtNextYamlKey() {
        String yaml = ""
                + "Global:\n"
                + "  model_name: cyrillic_PP-OCRv5_mobile_rec\n"
                + "PreProcess:\n"
                + "  transform_ops:\n"
                + "    - DecodeImage:\n"
                + "        img_mode: BGR\n"
                + "PostProcess:\n"
                + "  name: CTCLabelDecode\n"
                + "  character_dict:\n"
                + "    - '!'\n"
                + "    - ''''\n"
                + "    - '\"'\n"
                + "    - ':'\n"
                + "    - '#' # hash comment\n"
                + "    - A # latin capital A\n"
                + "    - А\n"
                + "    - я\n"
                + "    - ё\n"
                + "\n"
                + "    # standalone comment inside list\n"
                + "    - \"\\u0419\"   \n"
                + "  use_space_char: true\n"
                + "Metrics:\n"
                + "  character_dict:\n"
                + "    - Z\n";

        List<String> dict = PpOcrDictParser.parseCtcDictionary(yaml);

        List<String> expected = Arrays.asList(
                "",
                "!",
                "'",
                "\"",
                ":",
                "#",
                "A",
                "А",
                "я",
                "ё",
                "Й",
                " ");
        Assert.assertEquals(expected, dict);
        Assert.assertEquals("", dict.get(0));
        Assert.assertEquals(" ", dict.get(dict.size() - 1));
    }

    @Test
    public void parsesSameIndentationSequenceAndFromUtf8InputStream() throws IOException {
        String yaml = "\uFEFF"
                + "PostProcess:\n"
                + "  name: CTCLabelDecode\n"
                + "  character_dict:\n"
                + "  - '0'\n"
                + "  - '1'\n"
                + "  - 中\n"
                + "  - 文\n"
                + "  - ' '\n"
                + "OtherTopLevel:\n"
                + "  - ignored\n";

        InputStream stream = new ByteArrayInputStream(yaml.getBytes(StandardCharsets.UTF_8));
        List<String> dict = PpOcrDictParser.parseCtcDictionary(stream);

        List<String> expected = Arrays.asList("", "0", "1", "中", "文", " ", " ");
        Assert.assertEquals(expected, dict);
    }

    @Test
    public void returnedDictionaryIsUnmodifiable() {
        String yaml = "PostProcess:\n  character_dict:\n    - A\n";
        List<String> dict = PpOcrDictParser.parseCtcDictionary(yaml);
        try {
            dict.add("B");
            Assert.fail("Expected UnsupportedOperationException");
        } catch (UnsupportedOperationException expected) {
            // Expected unmodifiable list
        }
    }

    @Test
    public void throwsWhenCharacterDictIsMissingOrEmpty() {
        assertInvalidYaml(null);
        assertInvalidYaml("");
        assertInvalidYaml("Global:\n  model_name: det\n");
        assertInvalidYaml("PostProcess:\n  name: CTCLabelDecode\n  character_dict:\nMetrics:\n  x: 1\n");
        assertInvalidYaml("PostProcess:\n  character_dict: []\n");
    }

    private static void assertInvalidYaml(String yaml) {
        try {
            PpOcrDictParser.parseCtcDictionary(yaml);
            Assert.fail("Expected IllegalArgumentException for invalid YAML");
        } catch (IllegalArgumentException expected) {
            // Expected
        }
    }
}
