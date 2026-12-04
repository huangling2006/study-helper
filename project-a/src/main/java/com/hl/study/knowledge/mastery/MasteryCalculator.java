package com.hl.study.knowledge.mastery;

import com.hl.study.knowledge.dto.KpAnswerRow;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 单知识点的掌握度：按作答时间做指数衰减的加权正确率。
 *
 * <pre>
 *   w_i     = 2 ^ ( -Δt_i / halfLifeDays )      Δt 为距今天的分钟数折成天，可带小数
 *   mastery = Σ(w_i × correct_i) / Σ(w_i)       ∈ [0, 1]
 * </pre>
 *
 * 三条工程约定：
 * 1) 不取整、不做样本数门槛——门槛与排序由调用方（报告聚合/统计接口）决定，这个类只算数；
 * 2) 未来时间戳（时钟误差）按 Δt = 0 处理，避免权重大于 1；
 * 3) 空集合返回 0，不返回 NaN——NaN 写进 JSON 会让前端 JSON.parse 直接失败。
 *
 * 已知性质：加权平均对"整体时间平移"不敏感——同一批记录整体往前挪 30 天，mastery 不变。
 * 所以掌握度表示的是"这批记录里的相对正确程度"，新鲜度要另外看最近作答时间。
 */
public class MasteryCalculator {

    private static final double LN2 = Math.log(2);
    private static final double MINUTES_PER_DAY = 1440.0;

    private final int halfLifeDays;
    private final LocalDateTime now;
    private final long total;
    private final double weightSum;
    private final double weightedCorrect;

    public MasteryCalculator(List<KpAnswerRow> rows, int halfLifeDays, LocalDateTime now) {
        if (halfLifeDays <= 0) {
            throw new IllegalArgumentException("halfLifeDays must be positive: " + halfLifeDays);
        }
        this.halfLifeDays = halfLifeDays;
        this.now = now == null ? LocalDateTime.now() : now;
        List<KpAnswerRow> list = rows == null ? List.of() : rows;
        this.total = list.size();

        double wSum = 0.0;
        double wCorrect = 0.0;
        for (KpAnswerRow r : list) {
            double w = weightOf(r.getCreateTime());
            wSum += w;
            if (isCorrect(r.getIsCorrect())) {
                wCorrect += w;
            }
        }
        this.weightSum = wSum;
        this.weightedCorrect = wCorrect;
    }

    /** 掌握度，0—1；无样本时为 0 */
    public double correctRate() {
        return weightSum <= 0 ? 0.0 : weightedCorrect / weightSum;
    }

    /** 样本数（不分对错） */
    public long total() {
        return total;
    }

    /** 权重之和，调用方可用它判断"证据是否充分"（例如 < 0.5 视为很久没练） */
    public double weightSum() {
        return weightSum;
    }

    private double weightOf(LocalDateTime answeredAt) {
        if (answeredAt == null) {
            return 1.0;   // 脏数据兜底：当作刚刚作答
        }
        double days = Duration.between(answeredAt, now).toMinutes() / MINUTES_PER_DAY;
        if (days < 0) {
            days = 0;
        }
        return Math.exp(-LN2 * days / halfLifeDays);
    }

    private static boolean isCorrect(Integer isCorrect) {
        return isCorrect != null && isCorrect == 1;
    }
}
