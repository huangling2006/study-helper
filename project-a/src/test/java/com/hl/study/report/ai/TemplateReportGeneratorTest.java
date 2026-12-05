package com.hl.study.report.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * 模板兜底的两条链路：无数据、AI 失败。
 * 断言尽量落在结构上，只有"必须出现的提示语"才断文案。
 */
class TemplateReportGeneratorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final TemplateReportGenerator generator = new TemplateReportGenerator(objectMapper);

    private static ReportStats.WeakPoint wp(long kpId, String name, long total, long wrong, double mastery) {
        return new ReportStats.WeakPoint(kpId, name, "集合", total, wrong, mastery);
    }

    @Test
    @DisplayName("无数据：degraded=true，overall 给出可执行提示，weakPoints 为空")
    void noData() throws Exception {
        ReportStats stats = new ReportStats(0, 0, 0.0, "平稳", List.of(), List.of());

        JsonNode json = objectMapper.readTree(generator.build(stats, "no_data"));

        assertThat(json.path("degraded").asBoolean()).isTrue();
        assertThat(json.path("overall").asText()).contains("没有答题记录");
        assertThat(json.path("causes").get(0).asText()).contains("错题样本不足");
        assertThat(json.path("weakPoints").size()).isZero();
    }

    @Test
    @DisplayName("AI 失败降级：仍出 Top5，weakPoints 同时带 wrongRate 与 mastery 且互补")
    void degradedStillHasWeakPoints() throws Exception {
        ReportStats stats = new ReportStats(20, 12, 0.6, "上升",
                List.of(wp(41, "变量与数据类型", 10, 6, 0.745),
                        wp(45, "List 与实现类", 8, 5, 0.4)),
                List.of(3L, 7L));

        JsonNode json = objectMapper.readTree(generator.build(stats, "timeout"));

        assertThat(json.path("degraded").asBoolean()).isTrue();
        assertThat(json.path("weakPoints").size()).isEqualTo(2);

        JsonNode first = json.path("weakPoints").get(0);
        assertThat(first.path("name").asText()).isEqualTo("变量与数据类型");
        assertThat(first.path("wrongCount").asInt()).isEqualTo(6);
        assertThat(first.path("mastery").asDouble()).isEqualTo(0.745);
        assertThat(first.path("wrongRate").asDouble() + first.path("mastery").asDouble())
                .isCloseTo(1.0, within(1e-4));

        assertThat(json.path("practiceQuestionIds").size()).isEqualTo(2);
        assertThat(json.path("overall").asText()).contains("20").contains("12");
    }
}
