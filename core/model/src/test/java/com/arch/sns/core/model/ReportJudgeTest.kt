package com.arch.sns.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReportJudgeTest {
    @Test
    fun reasonSetsSeverity() {
        assertEquals(ReportSeverity.High, judgeReport(ReportReason.Sexual, "본문").severity)
        assertEquals(ReportSeverity.High, judgeReport(ReportReason.Violence, "본문").severity)
        assertEquals(ReportSeverity.Medium, judgeReport(ReportReason.Hate, "본문").severity)
        assertEquals(ReportSeverity.Low, judgeReport(ReportReason.Spam, "본문").severity)
        assertEquals(ReportSeverity.Low, judgeReport(ReportReason.Other, "짧음").severity)
        assertEquals(ReportSeverity.Medium, judgeReport(ReportReason.Other, "열두자가 넘는 기타 사유입니다").severity)
    }

    @Test
    fun threatInTheNoteIsHigh() {
        val judgment = judgeReport(ReportReason.Spam, "광고인데 협박이 섞임")
        assertEquals(ReportSeverity.High, judgment.severity)
        assertEquals("협박", judgment.evidence)
    }
}
