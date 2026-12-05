package com.hl.study.knowledge.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识点掌握度视图。报告里只取最弱 5 个，统计接口返回全部（最多 20 条）。
 */
@Data
public class KpMasteryVO {

    private String subject;

    private String chapter;

    private String name;

    /** 0—1 */
    private Double mastery;

    private Long total;

    private Long correct;

    /** 知识点 id：与报告 Top5 共用的第三级排序键，出口暴露出去也方便前端对账 */
    private Long kpId;

    /** 组内答错次数：第二级排序键（掌握度并列时错得多的在前） */
    private Long wrong;

    /** 组内最近一次作答时间：掌握度是比值，看不出"练得新不新"，靠这个字段补 */
    private LocalDateTime lastAnswerTime;
}
