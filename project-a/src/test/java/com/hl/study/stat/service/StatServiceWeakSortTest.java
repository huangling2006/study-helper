package com.hl.study.stat.service;

import com.hl.study.knowledge.vo.KpMasteryVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 接口的薄弱排序必须与报告 Top5 一致：mastery 升序 → wrong 降序 → kpId 升序。
 * 之前并列时按名称排，同一份数据两个入口顺序不同（实测 kp 44/48/60 全 0 时接口给 44、60、48）。
 */
class StatServiceWeakSortTest {

    private static KpMasteryVO kp(long kpId, String name, double mastery, long wrong) {
        KpMasteryVO vo = new KpMasteryVO();
        vo.setKpId(kpId);
        vo.setName(name);
        vo.setMastery(mastery);
        vo.setWrong(wrong);
        vo.setTotal(3L);
        vo.setCorrect(3L - wrong);
        return vo;
    }

    @Test
    @DisplayName("并列不再按名称：wrong 降序 → kpId 升序")
    void tiesUseWrongThenKpId() {
        // 故意按名称的字典序打乱输入，确保不是碰巧排对
        List<KpMasteryVO> list = new ArrayList<>(List.of(
                kp(60, "线程池参数", 0.0, 3),
                kp(48, "迭代器与并发修改", 0.0, 3),
                kp(44, "数组与字符串", 0.0, 3),
                kp(51, "覆盖索引与回表", 0.0, 2),
                kp(43, "流程控制", 0.4939, 2)));

        StatService.sortForWeakest(list);

        assertThat(list).extracting(KpMasteryVO::getKpId)
                .containsExactly(44L, 48L, 60L, 51L, 43L);
    }

    @Test
    @DisplayName("mastery 不同时以 mastery 为主键，wrong 只能在并列内起作用")
    void masteryFirst() {
        List<KpMasteryVO> list = new ArrayList<>(List.of(
                kp(1, "甲", 0.8, 9),
                kp(2, "乙", 0.1, 1),
                kp(3, "丙", 0.5, 5)));

        StatService.sortForWeakest(list);

        assertThat(list).extracting(KpMasteryVO::getKpId).containsExactly(2L, 3L, 1L);
    }
}
