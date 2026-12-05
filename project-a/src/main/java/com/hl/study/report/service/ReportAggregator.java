package com.hl.study.report.service;

import com.hl.study.knowledge.dto.KpAnswerRow;
import com.hl.study.knowledge.mapper.KnowledgePointMapper;
import com.hl.study.knowledge.mastery.MasteryCalculator;
import com.hl.study.report.ai.ReportStats;
import com.hl.study.report.mapper.ReportMapper;
import com.hl.study.stat.dto.AnswerCount;
import com.hl.study.stat.dto.DailyStat;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportAggregator {

    /** 薄弱点最多返回几条（报告与前端都按 5 条设计） */
    private static final int TOP_N = 5;

    private final ReportMapper reportMapper;
    private final KnowledgePointMapper knowledgePointMapper;

    @Value("${study.mastery.half-life-days:14}")
    private int halfLifeDays;

    @Value("${study.mastery.window-days:90}")
    private int windowDays;

    @Value("${study.mastery.min-samples:3}")
    private int minSamples;

    public ReportStats collect(Long userId) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime from30 = LocalDate.now().minusDays(29).atStartOfDay();
        LocalDateTime from7 = LocalDate.now().minusDays(6).atStartOfDay();
        // 掌握度窗口比报告概览长：衰减已经负责"越旧越轻"，窗口只用来限制扫描量
        LocalDateTime kpFrom = LocalDate.now().minusDays(windowDays - 1L).atStartOfDay();

        AnswerCount s = reportMapper.selectSummary(userId, from30);
        List<DailyStat> daily = reportMapper.selectDaily(userId, from7);
        List<Long> ids = reportMapper.selectPracticeQuestionIds(userId);
        List<ReportStats.WeakPoint> weakPoints = weakestPoints(userId, kpFrom, now);

        long total = s == null || s.getTotal() == null ? 0 : s.getTotal();
        long correct = s == null || s.getCorrect() == null ? 0 : s.getCorrect();

        return new ReportStats(
                total, correct, rate(correct, total), trend(daily), weakPoints, ids);
    }

    /**
     * 知识点维度的薄弱 Top5。
     * 排序：掌握度升序（最弱在前）→ 错误次数降序 → kpId 升序。
     * 后两级是为了让并列项顺序稳定：只按 mastery 排、并列时依赖 Map 迭代顺序的话，
     * 同一份数据两次生成的 weakPoints 可能不同，报告就不可复现了。
     */
    private List<ReportStats.WeakPoint> weakestPoints(Long userId, LocalDateTime from, LocalDateTime now) {
        List<KpAnswerRow> rows = knowledgePointMapper.selectKpAnswers(userId, from);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }

        Map<Long, List<KpAnswerRow>> byKp = new LinkedHashMap<>();
        for (KpAnswerRow r : rows) {
            byKp.computeIfAbsent(r.getKpId(), k -> new ArrayList<>()).add(r);
        }

        List<ReportStats.WeakPoint> all = new ArrayList<>();
        for (Map.Entry<Long, List<KpAnswerRow>> e : byKp.entrySet()) {
            List<KpAnswerRow> group = e.getValue();
            if (group.size() < minSamples) {
                continue;   // 样本太少不进榜：1—2 条记录不足以说明"薄弱"
            }
            KpAnswerRow first = group.get(0);
            long wrong = group.stream().filter(r -> r.getIsCorrect() == null || r.getIsCorrect() == 0).count();
            double mastery = new MasteryCalculator(group, halfLifeDays, now).correctRate();
            all.add(new ReportStats.WeakPoint(
                    e.getKey(), first.getKpName(), first.getChapter(), group.size(), wrong, mastery));
        }

        return sortWeak(all);
    }

    /**
     * 薄弱点排序抽成纯函数，单测不用起 Spring 上下文。
     * 顺序：mastery 升序 → wrong 降序 → kpId 升序；后两级保证并列项也稳定。
     * 入参不被修改（先拷贝），调用方拿到的是新列表。
     */
    static List<ReportStats.WeakPoint> sortWeak(List<ReportStats.WeakPoint> all) {
        List<ReportStats.WeakPoint> sorted = new ArrayList<>(all);
        sorted.sort(Comparator
                .comparingDouble(ReportStats.WeakPoint::mastery)
                .thenComparing(Comparator.comparingLong(ReportStats.WeakPoint::wrong).reversed())
                .thenComparingLong(ReportStats.WeakPoint::kpId));
        return sorted.size() <= TOP_N ? sorted : new ArrayList<>(sorted.subList(0, TOP_N));
    }

    /** 近 3 天正确率 - 前 4 天正确率：> 0.05 上升，< -0.05 下降，其余平稳 */
    private String trend(List<DailyStat> daily) {
        if (daily == null || daily.size() < 4) return "平稳";
        int n = daily.size();
        double recent = rate(sum(daily, n - 3, n), total(daily, n - 3, n));
        double earlier = rate(sum(daily, 0, n - 3), total(daily, 0, n - 3));
        if (recent - earlier > 0.05) return "上升";
        if (recent - earlier < -0.05) return "下降";
        return "平稳";
    }

    private long sum(List<DailyStat> list, int from, int to) {
        long s = 0;
        for (int i = from; i < to; i++) s += list.get(i).getCorrect();
        return s;
    }

    private long total(List<DailyStat> list, int from, int to) {
        long s = 0;
        for (int i = from; i < to; i++) s += list.get(i).getTotal();
        return s;
    }

    private double rate(long c, long t) {
        return t == 0 ? 0.0 : Math.round(c * 10000.0 / t) / 10000.0;
    }
}
