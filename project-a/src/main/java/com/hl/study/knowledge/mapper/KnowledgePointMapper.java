package com.hl.study.knowledge.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hl.study.knowledge.dto.KpAnswerRow;
import com.hl.study.knowledge.entity.KnowledgePoint;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface KnowledgePointMapper extends BaseMapper<KnowledgePoint> {

    /**
     * 指定用户在窗口期内的答题明细（挂到知识点上的），报告与统计接口共用这一条 SQL。
     * 不做 SQL 聚合：掌握度要按作答时间做指数衰减，聚合会丢掉时间。
     */
    @Select("""
            SELECT qk.kp_id AS kpId, kp.subject AS subject, kp.name AS kpName, kp.chapter AS chapter,
                   r.is_correct AS isCorrect, r.create_time AS createTime
            FROM user_answer_record r
            JOIN question_knowledge_point qk ON qk.question_id = r.question_id
            JOIN knowledge_point kp ON kp.id = qk.kp_id
            WHERE r.user_id = #{userId} AND r.create_time >= #{from}
            ORDER BY qk.kp_id, r.create_time
            """)
    List<KpAnswerRow> selectKpAnswers(@Param("userId") Long userId, @Param("from") LocalDateTime from);
}
