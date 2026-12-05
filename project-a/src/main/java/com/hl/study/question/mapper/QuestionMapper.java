package com.hl.study.question.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hl.study.question.entity.Question;
import com.hl.study.question.vo.QuestionListVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface QuestionMapper extends BaseMapper<Question> {

    /**
     * 根据 ID 列表批量查询题目（只查脱敏字段，不查 answer 和 analysis）
     * 用于错题本抽题
     */
    @Select("""
        <script>
        SELECT q.id, q.subject, q.chapter, q.content,
               q.option_a AS optionA, q.option_b AS optionB,
               q.option_c AS optionC, q.option_d AS optionD, q.difficulty
        FROM question q WHERE q.id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">
            #{id}
        </foreach>
        </script>
        """)
    List<QuestionListVO> selectListByIds(@Param("ids") List<Long> ids);

    /**
     * 按知识点分页查题。JOIN 必须在 SQL 里做：查出来再在内存过滤，total 和分页都会错。
     * MP 分页插件对自定义 SQL 会自动生成 count，不用手写。
     */
    @Select("""
        <script>
        SELECT q.id, q.subject, q.chapter, q.content,
               q.option_a AS optionA, q.option_b AS optionB,
               q.option_c AS optionC, q.option_d AS optionD, q.difficulty
        FROM question q
        JOIN question_knowledge_point qk ON qk.question_id = q.id
        WHERE qk.kp_id = #{kpId}
        <if test="subject != null and subject != ''"> AND q.subject = #{subject} </if>
        <if test="chapter != null and chapter != ''"> AND q.chapter = #{chapter} </if>
        <if test="difficulty != null"> AND q.difficulty = #{difficulty} </if>
        ORDER BY q.id
        </script>
        """)
    Page<QuestionListVO> selectPageByKp(Page<QuestionListVO> page,
                                        @Param("kpId") Long kpId,
                                        @Param("subject") String subject,
                                        @Param("chapter") String chapter,
                                        @Param("difficulty") Integer difficulty);
}