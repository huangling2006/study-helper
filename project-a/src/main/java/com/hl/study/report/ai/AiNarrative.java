package com.hl.study.report.ai;

import java.util.List;

/**
 * 模型只负责这一段：原因推断与复习建议。
 * 指标（overall / weakPoints / practiceQuestionIds）由后端算好直接落库，
 * 不让模型参与——否则同一份数据两次生成的报告不可复现。
 */
public record AiNarrative(List<String> causes, List<String> suggestions) {
}