package com.hl.study.report.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 旧报告兼容：W6 之前的 content 里没有 mastery，读的时候要补。
 * 这条测试是给读接口兜底的，不碰数据库。
 */
class ReportServiceNormalizeTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private static final String LEGACY = """
            {"overall":"旧报告","weakPoints":[
              {"name":"MySQL·索引","wrongCount":2,"wrongRate":1.0},
              {"name":"集合","wrongCount":3,"wrongRate":0.25}],
             "causes":["a"],"suggestions":["b"],"practiceQuestionIds":[1],"degraded":true}
            """;

    @Test
    @DisplayName("旧报告没有 mastery：按 1 - wrongRate 补齐，原有字段不动")
    void backfillMastery() throws Exception {
        JsonNode json = objectMapper.readTree(ReportService.normalizeContent(LEGACY, objectMapper));

        JsonNode points = json.path("weakPoints");
        assertThat(points.get(0).path("mastery").asDouble()).isEqualTo(0.0);
        assertThat(points.get(0).path("wrongRate").asDouble()).isEqualTo(1.0);
        assertThat(points.get(0).path("wrongCount").asInt()).isEqualTo(2);
        assertThat(points.get(1).path("mastery").asDouble()).isEqualTo(0.75);
        assertThat(json.path("overall").asText()).isEqualTo("旧报告");
    }

    @Test
    @DisplayName("已有 mastery 不覆盖；空串、null、坏 JSON 原样返回")
    void keepsExistingAndPassesThroughBadInput() throws Exception {
        String withMastery = """
                {"overall":"新报告","weakPoints":[{"name":"集合","wrongCount":1,"wrongRate":0.2,"mastery":0.8}]}
                """;

        JsonNode json = objectMapper.readTree(ReportService.normalizeContent(withMastery, objectMapper));
        assertThat(json.path("weakPoints").get(0).path("mastery").asDouble()).isEqualTo(0.8);

        assertThat(ReportService.normalizeContent("", objectMapper)).isEmpty();
        assertThat(ReportService.normalizeContent(null, objectMapper)).isNull();
        assertThat(ReportService.normalizeContent("not json", objectMapper)).isEqualTo("not json");
    }
}
