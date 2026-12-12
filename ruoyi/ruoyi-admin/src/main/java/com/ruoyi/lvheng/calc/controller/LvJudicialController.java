package com.ruoyi.lvheng.calc.controller;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ruoyi.common.core.domain.AjaxResult;

/**
 * 诉讼费用与期限工具箱（模块三）
 *
 * 1. 诉讼费（财产案件分段累进 / 非财产案件定额）、保全费、执行费（《诉讼费用交纳办法》第13、14条）；
 * 2. 逾期利息：按 lv_lpr_rate 的 1Y LPR 分段计息，支持 1 倍 / 4 倍上限 / 固定利率；
 * 3. 法定期限推算：答辩、上诉、举证、执行、仲裁时效、工伤认定、复议、诉讼时效等。
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/judicial")
public class LvJudicialController
{
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 财产案件受理费分段：[下限, 上限, 费率]，上限为 null 表示不封顶；第一段为定额 50 元 */
    private static final BigDecimal[][] PROPERTY_BRACKETS = {
            { bd("0"), bd("10000"), null },
            { bd("10000"), bd("100000"), bd("0.025") },
            { bd("100000"), bd("200000"), bd("0.02") },
            { bd("200000"), bd("500000"), bd("0.015") },
            { bd("500000"), bd("1000000"), bd("0.01") },
            { bd("1000000"), bd("2000000"), bd("0.009") },
            { bd("2000000"), bd("5000000"), bd("0.008") },
            { bd("5000000"), bd("10000000"), bd("0.007") },
            { bd("10000000"), bd("20000000"), bd("0.006") },
            { bd("20000000"), null, bd("0.005") } };

    /** 法定期限类型 */
    private static final Map<String, Object[]> DEADLINES = new LinkedHashMap<>();

    static
    {
        DEADLINES.put("answer", new Object[] { "答辩期（民事一审）", 15, "日" });
        DEADLINES.put("answerForeign", new Object[] { "答辩期（涉外）", 30, "日" });
        DEADLINES.put("appealJudgment", new Object[] { "上诉期（判决）", 15, "日" });
        DEADLINES.put("appealRuling", new Object[] { "上诉期（裁定）", 10, "日" });
        DEADLINES.put("evidence", new Object[] { "举证期限（简易程序）", 15, "日" });
        DEADLINES.put("evidenceNormal", new Object[] { "举证期限（普通程序）", 30, "日" });
        DEADLINES.put("paymentOrder", new Object[] { "支付令异议期", 15, "日" });
        DEADLINES.put("execution", new Object[] { "申请执行期间", 2, "年" });
        DEADLINES.put("laborArbitration", new Object[] { "劳动仲裁申请时效", 1, "年" });
        DEADLINES.put("injuryUnit", new Object[] { "工伤认定申请（用人单位）", 30, "日" });
        DEADLINES.put("injuryPerson", new Object[] { "工伤认定申请（职工/近亲属）", 1, "年" });
        DEADLINES.put("reconsideration", new Object[] { "行政复议申请期限", 60, "日" });
        DEADLINES.put("limitation", new Object[] { "普通诉讼时效", 3, "年" });
        DEADLINES.put("criminalAppeal", new Object[] { "刑事上诉/抗诉期", 10, "日" });
        DEADLINES.put("retrial", new Object[] { "申请再审期限", 6, "月" });
    }

    @Autowired
    private JdbcTemplate jdbc;

    // ------------------------------------------------------------------ 诉讼费

    @PostMapping("/litigation-fee")
    public AjaxResult litigationFee(@RequestBody Map<String, Object> body)
    {
        BigDecimal amount = bdOf(body.get("amount"));
        String caseType = body.get("caseType") == null ? "property" : String.valueOf(body.get("caseType"));
        boolean half = truthy(body.get("half"));
        BigDecimal fee;
        List<Map<String, Object>> segments = new ArrayList<>();
        String basis;

        if ("property".equals(caseType) || "propertyWithClaim".equals(caseType))
        {
            fee = propertyFee(amount, segments);
            basis = "《诉讼费用交纳办法》第十三条第（一）项：财产案件按争议价额分段累进交纳";
        }
        else if ("divorce".equals(caseType))
        {
            fee = bd("300");
            Map<String, Object> seg = new LinkedHashMap<>();
            seg.put("label", "离婚案件基础受理费（50–300 元，取上限）");
            seg.put("rate", "-");
            seg.put("amount", fee);
            segments.add(seg);
            BigDecimal propertyPart = amount.subtract(bd("200000"));
            if (propertyPart.signum() > 0)
            {
                BigDecimal extra = propertyPart.multiply(bd("0.005")).setScale(2, RoundingMode.HALF_UP);
                seg = new LinkedHashMap<>();
                seg.put("label", "财产分割总额超过 20 万元部分 × 0.5%");
                seg.put("rate", "0.5%");
                seg.put("amount", extra);
                segments.add(seg);
                fee = fee.add(extra);
            }
            basis = "《诉讼费用交纳办法》第十三条第（二）项第 1 目";
        }
        else if ("personality".equals(caseType))
        {
            fee = bd("500");
            segments.add(seg("侵害人格权案件（100–500 元，取上限）", "-", fee));
            basis = "《诉讼费用交纳办法》第十三条第（二）项第 2 目";
        }
        else if ("labor".equals(caseType))
        {
            fee = bd("10");
            segments.add(seg("劳动争议案件每件 10 元", "-", fee));
            basis = "《诉讼费用交纳办法》第十三条第（四）项";
        }
        else if ("administrative".equals(caseType))
        {
            fee = bd("50");
            segments.add(seg("行政案件（不含商标、专利、海事行政案件）每件 50 元", "-", fee));
            basis = "《诉讼费用交纳办法》第十三条第（五）项";
        }
        else
        {
            fee = bd("100");
            segments.add(seg("其他非财产案件（50–100 元，取上限）", "-", fee));
            basis = "《诉讼费用交纳办法》第十三条第（二）项第 3 目";
        }

        BigDecimal original = fee;
        if (half)
        {
            fee = fee.multiply(bd("0.5")).setScale(2, RoundingMode.HALF_UP);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("caseType", caseType);
        data.put("amount", amount);
        data.put("segments", segments);
        data.put("fee", fee.setScale(2, RoundingMode.HALF_UP));
        data.put("originalFee", original.setScale(2, RoundingMode.HALF_UP));
        data.put("half", half);
        data.put("basis", basis);
        data.put("note", half ? "适用简易程序、调解结案、撤诉或适用小额诉讼的，减半交纳。" : "");
        return AjaxResult.success(data);
    }

    @PostMapping("/preservation-fee")
    public AjaxResult preservationFee(@RequestBody Map<String, Object> body)
    {
        BigDecimal amount = bdOf(body.get("amount"));
        BigDecimal fee;
        List<Map<String, Object>> segments = new ArrayList<>();
        if (amount.compareTo(bd("1000")) <= 0)
        {
            fee = bd("30");
            segments.add(seg("财产数额不超过 1000 元或不涉及财产数额，每件 30 元", "-", fee));
        }
        else if (amount.compareTo(bd("100000")) <= 0)
        {
            fee = bd("30").add(amount.subtract(bd("1000")).multiply(bd("0.01")));
            segments.add(seg("1000 元至 10 万元部分 × 1%（另加基础 30 元）", "1%", fee));
        }
        else
        {
            fee = bd("1020").add(amount.subtract(bd("100000")).multiply(bd("0.005")));
            segments.add(seg("10 万元以上部分 × 0.5%（另加 1020 元）", "0.5%", fee));
        }
        BigDecimal capped = fee.min(bd("5000")).setScale(2, RoundingMode.HALF_UP);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("amount", amount);
        data.put("segments", segments);
        data.put("fee", capped);
        data.put("rawFee", fee.setScale(2, RoundingMode.HALF_UP));
        data.put("capped", fee.compareTo(bd("5000")) > 0);
        data.put("basis", "《诉讼费用交纳办法》第十四条第（一）项：保全费最高不超过 5000 元");
        return AjaxResult.success(data);
    }

    @PostMapping("/execution-fee")
    public AjaxResult executionFee(@RequestBody Map<String, Object> body)
    {
        BigDecimal amount = bdOf(body.get("amount"));
        BigDecimal fee;
        List<Map<String, Object>> segments = new ArrayList<>();
        if (amount.signum() <= 0)
        {
            fee = bd("300");
            segments.add(seg("无执行金额或者价额，每件 50–500 元（取中间值 300 元）", "-", fee));
        }
        else if (amount.compareTo(bd("10000")) <= 0)
        {
            fee = bd("50");
            segments.add(seg("执行金额不超过 1 万元，每件 50 元", "-", fee));
        }
        else if (amount.compareTo(bd("500000")) <= 0)
        {
            fee = bd("50").add(amount.subtract(bd("10000")).multiply(bd("0.015")));
            segments.add(seg("1 万元至 50 万元部分 × 1.5%（另加 50 元）", "1.5%", fee));
        }
        else if (amount.compareTo(bd("5000000")) <= 0)
        {
            fee = bd("7400").add(amount.subtract(bd("500000")).multiply(bd("0.01")));
            segments.add(seg("50 万元至 500 万元部分 × 1%（另加 7400 元）", "1%", fee));
        }
        else if (amount.compareTo(bd("10000000")) <= 0)
        {
            fee = bd("52400").add(amount.subtract(bd("5000000")).multiply(bd("0.005")));
            segments.add(seg("500 万元至 1000 万元部分 × 0.5%（另加 52400 元）", "0.5%", fee));
        }
        else
        {
            fee = bd("77400").add(amount.subtract(bd("10000000")).multiply(bd("0.001")));
            segments.add(seg("1000 万元以上部分 × 0.1%（另加 77400 元）", "0.1%", fee));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("amount", amount);
        data.put("segments", segments);
        data.put("fee", fee.setScale(2, RoundingMode.HALF_UP));
        data.put("basis", "《诉讼费用交纳办法》第十四条第（五）项：执行费由被执行人负担");
        return AjaxResult.success(data);
    }

    // ------------------------------------------------------------------ 利息

    @PostMapping("/interest")
    public AjaxResult interest(@RequestBody Map<String, Object> body)
    {
        BigDecimal principal = bdOf(body.get("principal"));
        LocalDate start = dateOf(body.get("startDate"));
        LocalDate end = dateOf(body.get("endDate"));
        String rateType = body.get("rateType") == null ? "LPR" : String.valueOf(body.get("rateType"));
        BigDecimal fixedRate = bdOf(body.get("fixedRate"));
        if (principal.signum() <= 0)
        {
            return AjaxResult.error("本金应大于 0");
        }
        if (start == null || end == null)
        {
            return AjaxResult.error("请填写起算日与截止日");
        }
        if (!end.isAfter(start))
        {
            return AjaxResult.error("截止日应晚于起算日");
        }

        List<Map<String, Object>> rates = jdbc.queryForList(
                "SELECT effective_date AS d, rate FROM lv_lpr_rate WHERE term = '1Y' ORDER BY effective_date");
        List<Map<String, Object>> segments = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        long totalDays = 0;

        if ("fixed".equals(rateType))
        {
            if (fixedRate.signum() <= 0)
            {
                return AjaxResult.error("固定利率应大于 0");
            }
            long days = ChronoUnit.DAYS.between(start, end);
            BigDecimal interest = principal.multiply(fixedRate).multiply(bd(String.valueOf(days)))
                    .divide(bd("36500"), 2, RoundingMode.HALF_UP);
            Map<String, Object> s = seg(start + " 至 " + end, fixedRate + "%（固定）", interest);
            s.put("days", days);
            segments.add(s);
            total = interest;
            totalDays = days;
        }
        else
        {
            // 按 LPR 生效日切分区间
            List<LocalDate[]> spans = new ArrayList<>();
            LocalDate cursor = start;
            for (Map<String, Object> r : rates)
            {
                LocalDate eff = dateOf(r.get("d"));
                if (eff == null)
                {
                    continue;
                }
                if (!eff.isAfter(start))
                {
                    cursor = start;
                    continue;
                }
                if (!eff.isBefore(end))
                {
                    break;
                }
                if (eff.isAfter(cursor))
                {
                    spans.add(new LocalDate[] { cursor, eff });
                }
                cursor = eff;
            }
            spans.add(new LocalDate[] { cursor, end });

            for (LocalDate[] span : spans)
            {
                LocalDate d1 = span[0];
                LocalDate d2 = span[1];
                long days = ChronoUnit.DAYS.between(d1, d2);
                if (days <= 0)
                {
                    continue;
                }
                BigDecimal base = lprAt(rates, d1);
                if (base == null)
                {
                    continue;
                }
                BigDecimal rate = "LPR4X".equals(rateType) ? base.multiply(bd("4")) : base;
                if (fixedRate.signum() > 0)
                {
                    // 允许在 LPR 基础上加计，例如 LPR×1.5
                    rate = rate.multiply(fixedRate);
                }
                BigDecimal interest = principal.multiply(rate).multiply(bd(String.valueOf(days)))
                        .divide(bd("36500"), 2, RoundingMode.HALF_UP);
                Map<String, Object> s = seg(d1 + " 至 " + d2, rate.setScale(4, RoundingMode.HALF_UP) + "%", interest);
                s.put("days", days);
                s.put("lpr", base.setScale(4, RoundingMode.HALF_UP));
                segments.add(s);
                total = total.add(interest);
                totalDays += days;
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("principal", principal);
        data.put("startDate", start.toString());
        data.put("endDate", end.toString());
        data.put("rateType", rateType);
        data.put("days", totalDays);
        data.put("segments", segments);
        data.put("interest", total.setScale(2, RoundingMode.HALF_UP));
        data.put("total", principal.add(total).setScale(2, RoundingMode.HALF_UP));
        data.put("basis", "LPR4X".equals(rateType)
                ? "《最高人民法院关于审理民间借贷案件适用法律若干问题的规定》第二十五条：以合同成立时一年期 LPR 的四倍为上限"
                : "按一年期贷款市场报价利率（LPR）分段计息，年利率 ÷ 365 × 实际天数");
        data.put("note", "分段依据 lv_lpr_rate 表的公布日；如遇利率调整未收录，请在「LPR 利率表」中补充后重算。");
        return AjaxResult.success(data);
    }

    @GetMapping("/lpr-rates")
    public AjaxResult lprRates(@RequestParam(required = false, defaultValue = "1Y") String term)
    {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, term, effective_date AS effectiveDate, rate, note FROM lv_lpr_rate WHERE term = ? ORDER BY effective_date DESC", term);
        return AjaxResult.success(rows);
    }

    @PostMapping("/lpr-rate")
    public AjaxResult saveLpr(@RequestBody Map<String, Object> body)
    {
        String term = body.get("term") == null ? "1Y" : String.valueOf(body.get("term"));
        LocalDate eff = dateOf(body.get("effectiveDate"));
        BigDecimal rate = bdOf(body.get("rate"));
        if (eff == null || rate.signum() <= 0)
        {
            return AjaxResult.error("请填写生效日与年利率");
        }
        jdbc.update("INSERT INTO lv_lpr_rate (term, effective_date, rate, note) VALUES (?,?,?,?)"
                + " ON DUPLICATE KEY UPDATE rate = VALUES(rate), note = VALUES(note)",
                term, eff.toString(), rate, str(body.get("note")));
        return AjaxResult.success("已保存");
    }

    // ------------------------------------------------------------------ 期限

    @GetMapping("/deadline-kinds")
    public AjaxResult deadlineKinds()
    {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, Object[]> e : DEADLINES.entrySet())
        {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", e.getKey());
            m.put("label", e.getValue()[0]);
            m.put("amount", e.getValue()[1]);
            m.put("unit", e.getValue()[2]);
            list.add(m);
        }
        return AjaxResult.success(list);
    }

    @PostMapping("/deadline")
    public AjaxResult deadline(@RequestBody Map<String, Object> body)
    {
        String kind = body.get("kind") == null ? "answer" : String.valueOf(body.get("kind"));
        LocalDate base = dateOf(body.get("baseDate"));
        if (base == null)
        {
            base = dateOf(body.get("startDate"));
        }
        Integer customDays = body.get("days") == null ? null : ((Number) body.get("days")).intValue();
        if (base == null)
        {
            return AjaxResult.error("请填写起算日");
        }
        Object[] def = DEADLINES.getOrDefault(kind, new Object[] { "自定义期间", 15, "日" });
        int amount = customDays != null && customDays > 0 ? customDays : ((Number) def[1]).intValue();
        String unit = customDays != null && customDays > 0 ? "日" : String.valueOf(def[2]);
        LocalDate end = "年".equals(unit) ? base.plusYears(amount)
                : "月".equals(unit) ? base.plusMonths(amount) : base.plusDays(amount);

        String note = "";
        LocalDate adjusted = end;
        DayOfWeek w = adjusted.getDayOfWeek();
        if (w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY)
        {
            while (adjusted.getDayOfWeek() == DayOfWeek.SATURDAY || adjusted.getDayOfWeek() == DayOfWeek.SUNDAY)
            {
                adjusted = adjusted.plusDays(1);
            }
            note = "期间届满日为休息日，顺延至 " + adjusted.format(FMT) + "（《民事诉讼法》第八十五条）。";
        }
        if ("日".equals(unit))
        {
            note += note.isEmpty() ? "" : " ";
            note += "期间开始的时和日不计算在内，从次日起算。";
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("kind", kind);
        data.put("label", def[0]);
        data.put("baseDate", base.toString());
        data.put("amount", amount);
        data.put("unit", unit);
        data.put("rawEndDate", end.format(FMT));
        data.put("endDate", adjusted.format(FMT));
        data.put("daysLeft", ChronoUnit.DAYS.between(LocalDate.now(), adjusted));
        data.put("note", note);
        data.put("basis", "《中华人民共和国民事诉讼法》第八十五条：期间届满的最后一日是法定休假日的，以休假日后的第一日为期间届满的日期。");
        return AjaxResult.success(data);
    }

    // ------------------------------------------------------------------ 内部

    private BigDecimal propertyFee(BigDecimal amount, List<Map<String, Object>> segments)
    {
        if (amount.signum() <= 0)
        {
            Map<String, Object> s = seg("未填写争议价额，按件收取 50 元", "-", bd("50"));
            segments.add(s);
            return bd("50");
        }
        BigDecimal fee = BigDecimal.ZERO;
        for (BigDecimal[] b : PROPERTY_BRACKETS)
        {
            BigDecimal lower = b[0];
            BigDecimal upper = b[1];
            BigDecimal rate = b[2];
            if (amount.compareTo(lower) <= 0)
            {
                break;
            }
            BigDecimal top = upper == null || amount.compareTo(upper) < 0 ? amount : upper;
            BigDecimal portion = top.subtract(lower);
            if (portion.signum() <= 0)
            {
                continue;
            }
            BigDecimal part;
            String label;
            if (rate == null)
            {
                part = bd("50");
                label = "不超过 1 万元，每件 50 元";
            }
            else
            {
                part = portion.multiply(rate);
                label = lower.stripTrailingZeros().toPlainString() + " 元以上至 "
                        + (upper == null ? "不封顶" : upper.stripTrailingZeros().toPlainString()) + " 元部分 × "
                        + rate.multiply(bd("100")).stripTrailingZeros().toPlainString() + "%";
            }
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("label", label);
            s.put("base", portion.setScale(2, RoundingMode.HALF_UP));
            s.put("rate", rate == null ? "-" : rate.multiply(bd("100")).stripTrailingZeros().toPlainString() + "%");
            s.put("amount", part.setScale(2, RoundingMode.HALF_UP));
            segments.add(s);
            fee = fee.add(part);
        }
        return fee;
    }

    private BigDecimal lprAt(List<Map<String, Object>> rates, LocalDate date)
    {
        BigDecimal found = null;
        for (Map<String, Object> r : rates)
        {
            LocalDate eff = dateOf(r.get("d"));
            if (eff == null)
            {
                continue;
            }
            if (!eff.isAfter(date))
            {
                found = bdOf(r.get("rate"));
            }
        }
        return found;
    }

    private static Map<String, Object> seg(String label, String rate, BigDecimal amount)
    {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("label", label);
        s.put("rate", rate);
        s.put("amount", amount.setScale(2, RoundingMode.HALF_UP));
        return s;
    }

    private static BigDecimal bd(String v)
    {
        return new BigDecimal(v);
    }

    private static BigDecimal bdOf(Object v)
    {
        if (v == null)
        {
            return BigDecimal.ZERO;
        }
        if (v instanceof Number)
        {
            return new BigDecimal(String.valueOf(((Number) v).doubleValue()));
        }
        String s = String.valueOf(v).replace(",", "").replace("，", "").trim();
        if (s.isEmpty())
        {
            return BigDecimal.ZERO;
        }
        try
        {
            return new BigDecimal(s);
        }
        catch (NumberFormatException e)
        {
            return BigDecimal.ZERO;
        }
    }

    private static LocalDate dateOf(Object v)
    {
        if (v == null)
        {
            return null;
        }
        if (v instanceof java.sql.Date)
        {
            return ((java.sql.Date) v).toLocalDate();
        }
        if (v instanceof java.util.Date)
        {
            return new java.sql.Date(((java.util.Date) v).getTime()).toLocalDate();
        }
        String s = String.valueOf(v).trim();
        if (s.length() > 10)
        {
            s = s.substring(0, 10);
        }
        if (s.isEmpty())
        {
            return null;
        }
        try
        {
            return LocalDate.parse(s, FMT);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static boolean truthy(Object v)
    {
        if (v == null)
        {
            return false;
        }
        if (v instanceof Boolean)
        {
            return (Boolean) v;
        }
        String s = String.valueOf(v).trim();
        return "1".equals(s) || "true".equalsIgnoreCase(s) || "是".equals(s);
    }

    private static String str(Object o)
    {
        return o == null ? "" : String.valueOf(o);
    }
}
