package com.hl.study.report.ai;

import java.util.List;

/**
 * W4 欠账：喂给 AI / 模板报告的真实统计摘要。
 * 所有字段均由 SQL 聚合而来，禁止硬编码。
 */
public record ReportStats(
        long total,
        long correct,
        double accuracy,
        String trend,
        List<WeakPoint> weakPoints,
        List<Long> practiceQuestionIds
) {
    /** 知识点维度：kpId 只用于稳定排序，不出现在报告文本里；mastery 是 0—1 的掌握度 */
    public record WeakPoint(Long kpId, String name, String chapter, long total, long wrong, double mastery) {}
}