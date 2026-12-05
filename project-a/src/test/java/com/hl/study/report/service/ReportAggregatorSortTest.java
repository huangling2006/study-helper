package com.hl.study.report.service;

import com.hl.study.report.ai.ReportStats;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 薄弱点排序的稳定性。并列项如果靠 Map 迭代顺序，同一份数据两次生成的报告会不一样。
 */
class ReportAggregatorSortTest {

    private static ReportStats.WeakPoint wp(long kpId, double mastery, long wrong) {
        return new ReportStats.WeakPoint(kpId, "kp" + kpId, "集合", 10, wrong, mastery);
    }

    @Test
    @DisplayName("mastery 并列时按 wrong 降序、再按 kpId 升序；入参不被修改")
    void stableOrderWhenMasteryTies() {
        List<ReportStats.WeakPoint> input = new ArrayList<>(List.of(
                wp(60, 0.5, 2),
                wp(45, 0.5, 5),
                wp(30, 0.2, 1),
                wp(41, 0.5, 5)));

        List<ReportStats.WeakPoint> out = ReportAggregator.sortWeak(input);

        assertThat(out).extracting(ReportStats.WeakPoint::kpId)
                .containsExactly(30L, 41L, 45L, 60L);
        assertThat(input).extracting(ReportStats.WeakPoint::kpId)
                .containsExactly(60L, 45L, 30L, 41L);
    }

    @Test
    @DisplayName("超过 5 条只保留最弱 5 条")
    void keepsTopFive() {
        List<ReportStats.WeakPoint> input = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            input.add(wp(i, i / 10.0, 3));
        }

        List<ReportStats.WeakPoint> out = ReportAggregator.sortWeak(input);

        assertThat(out).hasSize(5);
        assertThat(out).extracting(ReportStats.WeakPoint::kpId)
                .containsExactly(1L, 2L, 3L, 4L, 5L);
    }
}
