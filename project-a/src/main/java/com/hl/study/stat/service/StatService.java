package com.hl.study.stat.service;

import com.hl.study.knowledge.dto.KpAnswerRow;
import com.hl.study.knowledge.mapper.KnowledgePointMapper;
import com.hl.study.knowledge.mastery.MasteryCalculator;
import com.hl.study.knowledge.vo.KpMasteryVO;
import com.hl.study.stat.dto.AnswerCount;
import com.hl.study.stat.dto.DailyStat;
import com.hl.study.stat.dto.SubjectStat;
import com.hl.study.stat.mapper.StatMapper;
import com.hl.study.stat.vo.SubjectStatVO;
import com.hl.study.stat.vo.TodayStatVO;
import com.hl.study.stat.vo.TrendVO;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class StatService {

    @Resource
    private StatMapper statMapper;
    @Resource
    private DailyStatCounter counter;
    @Resource
    private CheckinBitmap checkin;
    @Resource
    private KnowledgePointMapper knowledgePointMapper;

    @Value("${study.mastery.half-life-days:14}")
    private int halfLifeDays;
    @Value("${study.mastery.window-days:90}")
    private int windowDays;
    @Value("${study.mastery.min-samples:3}")
    private int minSamples;

    /** 统计接口最多返回多少个知识点 */
    private static final int KP_LIMIT = 20;

    /** 【W6/M9】Redis 故障后的本地短路窗口：窗口内直接走 MySQL，不再每条请求都等超时 */
    private static final long REDIS_DOWN_WINDOW_MS = 30_000L;
    private volatile long redisDownUntil = 0L;

    private void markRedisDown() {
        redisDownUntil = System.currentTimeMillis() + REDIS_DOWN_WINDOW_MS;
    }

    public TodayStatVO today(Long userId) {
        LocalDate day = LocalDate.now();
        boolean redisUp = System.currentTimeMillis() >= redisDownUntil;
        AnswerCount c = null;

        if (redisUp) {
            try {
                c = counter.read(userId, day);
            } catch (DataAccessException e) {
                // 只拦截基础设施异常（如 Redis 宕机、超时），不吞 NPE 等代码 Bug
                log.warn("stat redis unavailable, fallback to db, userId={}, error={}", userId, e.getClass().getSimpleName());
                redisUp = false;
                markRedisDown();
            }
        }

        if (c == null) {
            c = statMapper.countBetween(userId, day.atStartOfDay(), day.plusDays(1).atStartOfDay());
            if (c == null) c = new AnswerCount(0L, 0L);
            if (redisUp) {
                counter.backfillQuietly(userId, day, c);
            }
        }

        int streak, lastStreak;
        if (redisUp) {
            try {
                streak = checkin.streak(userId, day);
                lastStreak = checkin.streak(userId, day.minusDays(1));
            } catch (DataAccessException e) {
                log.warn("checkin bitmap unavailable, fallback to db, userId={}", userId);
                markRedisDown();
                streak = -1;
                lastStreak = -1;
            }
        } else {
            streak = -1;
            lastStreak = -1;
        }

        return TodayStatVO.builder()
                .date(day.toString())
                .todayTotal(c.getTotal())
                .todayCorrect(c.getCorrect())
                .todayAccuracy(rate(c.getCorrect(), c.getTotal()))
                .todayAnswered(c.getTotal() > 0)
                .streak(streak)
                .lastStreak(lastStreak)
                .build();
    }

    // ================= 【S2 修复】：返回带 accuracy 的 VO =================
    public List<SubjectStatVO> subject(Long userId) {
        LocalDate from30 = LocalDate.now().minusDays(29);
        List<SubjectStat> list = statMapper.selectSubject(userId, from30.atStartOfDay());

        return list.stream().map(s -> {
            SubjectStatVO vo = new SubjectStatVO();
            vo.setSubject(s.getSubject());
            vo.setTotal(s.getTotal());
            vo.setCorrect(s.getCorrect());
            vo.setAccuracy(rate(s.getCorrect(), s.getTotal()));
            return vo;
        }).toList();
    }

    public TrendVO trend(Long userId, int days) {
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(days - 1L);

        List<DailyStat> rows = statMapper.selectDaily(userId, start.atStartOfDay());
        Map<LocalDate, DailyStat> byDay = rows.stream()
                .collect(Collectors.toMap(DailyStat::getDay, d -> d, (a, b) -> a));

        List<TrendVO.Point> points = new ArrayList<>(days);
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            DailyStat s = byDay.get(d);
            long total = s == null ? 0 : s.getTotal();
            long correct = s == null ? 0 : s.getCorrect();
            points.add(new TrendVO.Point(d.toString(), total, correct, rate(correct, total)));
        }

        return new TrendVO(days, points);
    }

    /**
     * 知识点掌握度，最弱在前。
     * 与报告的区别：报告只要最弱 5 个（给诊断用），这里返回全量（给雷达图/列表用），
     * 所以两边各自组装 VO，不硬复用同一个模型。
     */
    public List<KpMasteryVO> knowledge(Long userId, String subject) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime from = LocalDate.now().minusDays(windowDays - 1L).atStartOfDay();

        List<KpAnswerRow> rows = knowledgePointMapper.selectKpAnswers(userId, from);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }

        Map<Long, List<KpAnswerRow>> byKp = new LinkedHashMap<>();
        for (KpAnswerRow r : rows) {
            if (subject != null && !subject.isBlank() && !subject.equals(r.getSubject())) {
                continue;
            }
            byKp.computeIfAbsent(r.getKpId(), k -> new ArrayList<>()).add(r);
        }

        List<KpMasteryVO> list = new ArrayList<>();
        for (Map.Entry<Long, List<KpAnswerRow>> e : byKp.entrySet()) {
            List<KpAnswerRow> group = e.getValue();
            if (group.size() < minSamples) {
                continue;
            }
            KpAnswerRow first = group.get(0);
            long correct = group.stream().filter(r -> r.getIsCorrect() != null && r.getIsCorrect() == 1).count();

            KpMasteryVO vo = new KpMasteryVO();
            vo.setKpId(e.getKey());
            vo.setSubject(first.getSubject());
            vo.setChapter(first.getChapter());
            vo.setName(first.getKpName());
            vo.setTotal((long) group.size());
            vo.setCorrect(correct);
            vo.setWrong(group.size() - correct);
            vo.setMastery(rate4(new MasteryCalculator(group, halfLifeDays, now).correctRate()));
            vo.setLastAnswerTime(group.stream()
                    .map(KpAnswerRow::getCreateTime)
                    .filter(java.util.Objects::nonNull)
                    .max(LocalDateTime::compareTo)
                    .orElse(null));
            list.add(vo);
        }

        sortForWeakest(list);
        return list.size() <= KP_LIMIT ? list : new ArrayList<>(list.subList(0, KP_LIMIT));
    }

    /**
     * 与报告 Top5 同一套排序：mastery 升序 → wrong 降序 → kpId 升序。
     * 之前并列时按知识点名称排，同一份数据在接口和报告里会给出不同的"最弱"顺序；
     * 名称还跟字符编码绑定，换语言/排序规则就变，不能作为稳定键。
     */
    static void sortForWeakest(List<KpMasteryVO> list) {
        list.sort(Comparator
                .comparingDouble(KpMasteryVO::getMastery)
                .thenComparing(Comparator.comparingLong(KpMasteryVO::getWrong).reversed())
                .thenComparingLong(KpMasteryVO::getKpId));
    }

    private double rate4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private double rate(long correct, long total) {
        return total == 0 ? 0.0 : Math.round(correct * 10000.0 / total) / 10000.0;
    }
}