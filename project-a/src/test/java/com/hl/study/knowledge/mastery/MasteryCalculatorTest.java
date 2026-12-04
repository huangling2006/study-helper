package com.hl.study.knowledge.mastery;

import com.hl.study.knowledge.dto.KpAnswerRow;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 掌握度公式的四个基本用例 + 两条性质用例。
 * 基准时间写死 2026-01-15T00:00，不要用 LocalDateTime.now()，否则隔天跑结果就变。
 */
class MasteryCalculatorTest {

    private static final int HALF_LIFE = 14;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 15, 0, 0);

    private static KpAnswerRow row(LocalDateTime at, Integer correct) {
        KpAnswerRow r = new KpAnswerRow();
        r.setKpId(1L);
        r.setKpName("流程控制");
        r.setChapter("基础语法");
        r.setIsCorrect(correct);
        r.setCreateTime(at);
        return r;
    }

    @Test
    @DisplayName("手算基准：10 天前错、5 天前对、今天对 -> 0.745")
    void mixedRecords() {
        List<KpAnswerRow> rows = List.of(
                row(NOW.minusDays(10), 0),   // w = 0.6095
                row(NOW.minusDays(5), 1),    // w = 0.7807
                row(NOW, 1));                // w = 1.0000
        MasteryCalculator c = new MasteryCalculator(rows, HALF_LIFE, NOW);

        assertThat(c.total()).isEqualTo(3);
        // (0×0.6095 + 1×0.7807 + 1×1.0000) / (0.6095+0.7807+1.0000)
        assertThat(c.correctRate()).isCloseTo(0.745, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    @DisplayName("全部答对 = 1.0")
    void allCorrect() {
        List<KpAnswerRow> rows = List.of(
                row(NOW, 1), row(NOW.minusDays(3), 1), row(NOW.minusDays(20), 1));
        assertThat(new MasteryCalculator(rows, HALF_LIFE, NOW).correctRate()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("全部答错 = 0.0")
    void allWrong() {
        List<KpAnswerRow> rows = List.of(
                row(NOW, 0), row(NOW.minusDays(3), 0), row(NOW.minusDays(20), 0));
        assertThat(new MasteryCalculator(rows, HALF_LIFE, NOW).correctRate()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("空集合：total=0 且返回 0，不返回 NaN")
    void emptyIsZeroNotNaN() {
        MasteryCalculator c = new MasteryCalculator(new ArrayList<>(), HALF_LIFE, NOW);

        assertThat(c.total()).isZero();
        assertThat(c.correctRate()).isZero();
        assertThat(Double.isNaN(c.correctRate())).isFalse();
        assertThat(c.weightSum()).isZero();
    }

    @Test
    @DisplayName("性质：整体时间平移不改变掌握度（加权平均的固有性质）")
    void shiftInvariant() {
        List<KpAnswerRow> base = List.of(
                row(NOW.minusDays(10), 0), row(NOW.minusDays(5), 1), row(NOW, 1));
        List<KpAnswerRow> shifted = List.of(
                row(NOW.minusDays(40), 0), row(NOW.minusDays(35), 1), row(NOW.minusDays(30), 1));

        double a = new MasteryCalculator(base, HALF_LIFE, NOW).correctRate();
        double b = new MasteryCalculator(shifted, HALF_LIFE, NOW).correctRate();

        // 只是权重整体缩小，比值不变——所以"很久没练"要靠 weightSum 或最近作答时间体现
        assertThat(b).isCloseTo(a, org.assertj.core.data.Offset.offset(1e-9));
    }

    @Test
    @DisplayName("未来时间戳按 0 天处理，权重不会大于 1")
    void futureTimestampClamped() {
        MasteryCalculator c = new MasteryCalculator(
                List.of(row(NOW.plusDays(5), 1), row(NOW.plusDays(1), 1)), HALF_LIFE, NOW);

        assertThat(c.correctRate()).isEqualTo(1.0);
        assertThat(c.weightSum()).isEqualTo(2.0);
    }

    @Test
    @DisplayName("半衰期必须为正")
    void rejectsNonPositiveHalfLife() {
        assertThatThrownBy(() -> new MasteryCalculator(List.of(), 0, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
