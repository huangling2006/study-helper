package com.hl.study.knowledge.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 知识点字典。subject + chapter 与 question 表对齐（题库 5 章分属 Java / MySQL / Redis 三个科目），
 * code 全局唯一，sortNo 是章内序号 1—4。
 */
@Data
@TableName("knowledge_point")
public class KnowledgePoint {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String subject;

    private String chapter;

    private String code;

    private String name;

    private Integer sortNo;

    private LocalDateTime createTime;
}
