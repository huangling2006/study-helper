package com.hl.study.report.ai;

import java.util.List;

public record ReportContent(
        String overall,
        List<WeakPoint> weakPoints,
        List<String> causes,
        List<String> suggestions,
        List<Long> practiceQuestionIds,
        boolean degraded
) {
    /** wrongRate = 1 - mastery，保留旧字段让老前端不用改；mastery 是新增的原始掌握度 */
    public record WeakPoint(String name, Integer wrongCount, Double wrongRate, Double mastery) {}
}
