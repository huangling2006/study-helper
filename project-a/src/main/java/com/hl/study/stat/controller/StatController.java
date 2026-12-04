package com.hl.study.stat.controller;

import com.hl.study.common.R;
import com.hl.study.context.CurrentUser;
import com.hl.study.knowledge.vo.KpMasteryVO;
import com.hl.study.stat.service.StatService;
import com.hl.study.stat.vo.SubjectStatVO;
import com.hl.study.stat.vo.TodayStatVO;
import com.hl.study.stat.vo.TrendVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/stat")
@Tag(name = "统计模块")
public class StatController {

    @Resource
    private StatService statService;

    @GetMapping("/today")
    @Operation(summary = "今日概览")
    public R<TodayStatVO> today(@CurrentUser Long userId) {
        return R.ok(statService.today(userId));
    }

    // ================= 【S2 修复】：返回 List<SubjectStatVO> =================
    @GetMapping("/subject")
    @Operation(summary = "科目正确率分布")
    public R<List<SubjectStatVO>> subject(@CurrentUser Long userId) {
        return R.ok(statService.subject(userId));
    }

    @GetMapping("/knowledge")
    @Operation(summary = "知识点掌握度（最弱在前）")
    public R<List<KpMasteryVO>> knowledge(@CurrentUser Long userId,
                                          @RequestParam(required = false) String subject) {
        return R.ok(statService.knowledge(userId, subject));
    }

    @GetMapping("/trend")
    @Operation(summary = "近 N 日趋势")
    public R<TrendVO> trend(
            @CurrentUser Long userId,
            @RequestParam(defaultValue = "7")
            @Min(1) @Max(30) Integer days) {
        return R.ok(statService.trend(userId, days));
    }
}