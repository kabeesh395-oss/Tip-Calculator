package com.example

import com.example.data.PdfResumeParser
import com.example.data.ResumeParseOutcome
import com.example.model.CareerTargetPresets
import com.example.model.RoadmapStatus
import com.example.model.SkillItem
import com.example.model.SkillLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater

class CareerHubUnitTest {

    @Test
    fun parseRawText_extractsGenuineFieldsAndUsesNotDetectedForMissing() {
        val resumeText = """
            Education
            B.S. in Computer Science, State University
            Experience
            Software Engineer building Android apps with Kotlin, Jetpack Compose, and Retrofit.
            Projects
            Open source contributor at https://github.com/devbuilder/compose-kit
        """.trimIndent()

        val outcome = PdfResumeParser.parseRawText("resume.txt", resumeText)
        assertTrue(outcome is ResumeParseOutcome.Success)
        val data = (outcome as ResumeParseOutcome.Success).data
        assertEquals("Not detected", data.detectedEmail)
        assertEquals("Not detected", data.detectedPhone)
        assertTrue(data.detectedLinks.any { it.contains("github.com/devbuilder/compose-kit") })
        assertTrue(data.detectedSkills.contains("Kotlin"))
        assertTrue(data.detectedSkills.contains("Jetpack Compose"))
        assertTrue(data.detectedSections.contains("Education"))
        assertTrue(data.detectedSections.contains("Experience"))
    }

    @Test
    fun parseRawText_rejectsTooShortInput() {
        val outcome = PdfResumeParser.parseRawText("empty.txt", "Short text")
        assertTrue(outcome is ResumeParseOutcome.Failure)
    }

    @Test
    fun extractTextFromPdfBytes_decodesFlateDecodeStream() {
        val pdfContentStream = "BT /F1 12 Tf 72 720 Td (Jane Engineer Kotlin Jetpack Compose Android Developer) Tj T* (Experience building open source libraries on github.com/jane/oss) Tj ET"
        val deflater = Deflater()
        deflater.setInput(pdfContentStream.toByteArray(StandardCharsets.ISO_8859_1))
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(1024)
        while (!deflater.finished()) {
            val count = deflater.deflate(buf)
            out.write(buf, 0, count)
        }
        deflater.end()

        val header = "%PDF-1.4\n1 0 obj << /Filter /FlateDecode >>\nstream\n".toByteArray(StandardCharsets.ISO_8859_1)
        val footer = "\nendstream\nendobj\n%%EOF".toByteArray(StandardCharsets.ISO_8859_1)
        val pdfBytes = header + out.toByteArray() + footer

        val extracted = PdfResumeParser.extractTextFromPdfBytes(pdfBytes)
        assertTrue(extracted.contains("Jane Engineer"))
        assertTrue(extracted.contains("Jetpack Compose"))
        assertTrue(extracted.contains("github.com/jane/oss"))
    }

    @Test(expected = IllegalStateException::class)
    fun extractTextFromPdfBytes_rejectsEncryptedPdf() {
        val fakeEncrypted = "%PDF-1.4\n<< /Encrypt 4 0 R >>\n%%EOF".toByteArray(StandardCharsets.ISO_8859_1)
        PdfResumeParser.extractTextFromPdfBytes(fakeEncrypted)
    }

    @Test
    fun skillItem_roundTripsEncodeAndDecode() {
        val skill = SkillItem("Jetpack Compose", SkillLevel.ADVANCED)
        val decoded = SkillItem.decode(skill.encode())
        assertEquals("Jetpack Compose", decoded.name)
        assertEquals(SkillLevel.ADVANCED, decoded.level)
    }

    @Test
    fun roadmapStatus_cyclesCleanly() {
        assertEquals(RoadmapStatus.IN_PROGRESS, RoadmapStatus.NOT_STARTED.next())
        assertEquals(RoadmapStatus.COMPLETED, RoadmapStatus.IN_PROGRESS.next())
        assertEquals(RoadmapStatus.NOT_STARTED, RoadmapStatus.COMPLETED.next())
    }

    @Test
    fun careerTargetPresets_provideNonEmptyGitHubQueries() {
        CareerTargetPresets.all.forEach { preset ->
            assertTrue(preset.githubSearchQuery.isNotBlank())
            assertTrue(preset.recommendedSkills.isNotEmpty())
        }
    }
}
