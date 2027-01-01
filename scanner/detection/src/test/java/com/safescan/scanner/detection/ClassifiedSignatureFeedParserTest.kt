package com.safescan.scanner.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ClassifiedSignatureFeedParserTest {
    private val parser = ClassifiedSignatureFeedParser()
    private val hash = "a".repeat(64)
    private val generatedAt = 1_800_000_000_000L

    @Test fun parsesDatasetLabelledMaliciousAndBenignRecords() {
        val malicious = parser.parse("$hash\tDataset-labelled Android malware\tdataset_label\t$generatedAt", "research-malicious", "MALICIOUS", generatedAt)
        val benign = parser.parse("$hash\tDataset-labelled benign sample\tdataset_label\t$generatedAt", "research-benign", "BENIGN", generatedAt)
        assertEquals("MALICIOUS", malicious.single().classification)
        assertEquals("BENIGN", benign.single().classification)
        assertEquals("Dataset-labelled benign sample", benign.single().sourceLabel)
    }

    @Test fun ignoresMetadataAndBlankLines() {
        val text = "# safescan-classified-feed-version=2\n# confidence=dataset_label_not_independently_verified\n\n$hash\tBenign sample\tdataset_label\t$generatedAt"
        assertEquals(1, parser.parse(text, "research-benign", "BENIGN", generatedAt).size)
    }

    @Test fun rejectsInvalidHashAndDuplicateHash() {
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("bad\tMalware\tdataset_label\t$generatedAt", "research-malicious", "MALICIOUS", generatedAt)
        }
        val line = "$hash\tMalware\tdataset_label\t$generatedAt"
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("$line\n$line", "research-malicious", "MALICIOUS", generatedAt)
        }
    }

    @Test fun rejectsWrongClassificationBasisAndTimestamp() {
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("$hash\tSample\thigh\t$generatedAt", "research-malicious", "MALICIOUS", generatedAt)
        }
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("$hash\tSample\tdataset_label\t1", "research-malicious", "MALICIOUS", generatedAt)
        }
    }

    @Test fun rejectsEmptyFeed() {
        assertThrows(IllegalArgumentException::class.java) {
            parser.parse("# empty", "research-benign", "BENIGN", generatedAt)
        }
    }
}
