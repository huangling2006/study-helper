package com.hl.study.knowledge.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一条"挂到知识点上的答题记录"。
 * 掌握度要按作答时间做指数衰减，所以这里取明细而不是在 SQL 里聚合——聚合会丢掉时间。
 */
@Data
public class KpAnswerRow {

    private Long kpId;

    private String subject;

    private String kpName;

    private String chapter;

    /** 0 / 1，与 user_answer_record.is_correct 一致 */
    private Integer isCorrect;

    private LocalDateTime createTime;
}
