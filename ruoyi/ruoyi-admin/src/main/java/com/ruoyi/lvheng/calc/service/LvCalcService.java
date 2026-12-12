package com.ruoyi.lvheng.calc.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSONObject;
import com.ruoyi.lvheng.core.service.LvRulesService;

/**
 * 工伤/劳动争议精算引擎。
 *
 * 1:1 移植自律诚 lvcheng/calc.py（`compute` / `draft_requests` / `to_upper_cny`），
 * 保证同一份案件事实在新平台算出的数字与旧客户端完全一致：
 *  - 计发基数：月工资夹在 [社平×0.6, 社平×3] 之间
 *  - 一次性伤残补助金按月数表 × 基数
 *  - 5~10 级解除劳动关系才有一次性工伤医疗/就业补助金（按地区月数表）
 *  - 违法解除 2N、协商/无过失 N、无过失另加代通知金
 *  - 加班费以「封顶后工资 / 21.75 / 8」为小时基数
 *
 * @author lvheng
 */
@Service
public class LvCalcService
{
    /** 一次性伤残补助金月数 */
    private static final Map<Integer, Integer> BENEFIT_MONTHS = Map.of(
            1, 27, 2, 25, 3, 23, 4, 21, 5, 18, 6, 16, 7, 13, 8, 11, 9, 9, 10, 7);

    /** 1~4 级伤残津贴比例（本人工资） */
    private static final Map<Integer, BigDecimal> ALLOWANCE_RATE = Map.of(
            1, new BigDecimal("0.90"), 2, new BigDecimal("0.85"), 3, new BigDecimal("0.80"),
            4, new BigDecimal("0.75"), 5, new BigDecimal("0.70"), 6, new BigDecimal("0.60"));

    /** 1~4 级生活护理费比例（社平工资） */
    private static final Map<Integer, BigDecimal> CARE_RATE = Map.of(
            1, new BigDecimal("0.50"), 2, new BigDecimal("0.40"), 3, new BigDecimal("0.30"), 4, new BigDecimal("0.30"));

    /** 住院伙食补助 元/天 */
    private static final BigDecimal HOSPITAL_DAILY = new BigDecimal("30");
    /** 停工留薪期护理 元/天 */
    private static final BigDecimal NURSING_DAILY = new BigDecimal("120");
    /** 月计薪天数 */
    private static final BigDecimal PAY_DAYS = new BigDecimal("21.75");
    /** 日工时 */
    private static final BigDecimal DAY_HOURS = new BigDecimal("8");
    /** 月工资封顶倍数 */
    private static final BigDecimal CAP_MULTIPLE = new BigDecimal("3");
    /** 月工资保底系数 */
    private static final BigDecimal FLOOR_RATE = new BigDecimal("0.6");

    @Autowired
    private LvRulesService rulesService;

    /**
     * 精算。
     *
     * @param profile 案件事实（lv_case_labor 行 + caseName/caseTypeCode/amount）
     * @param module  labor / injury / null（null = 全部项）
     */
    public Map<String, Object> compute(Map<String, Object> profile, String module)
    {
        String regionKey = str(profile.get("region"));
        if (regionKey == null)
        {
            regionKey = rulesService.defaultRegion();
        }
        JSONObject region = rulesService.region(regionKey);
        BigDecimal social = dec(region == null ? null : region.get("social_avg_wage"));
        if (social == null || social.signum() <= 0)
        {
            social = BigDecimal.ZERO;
        }
        List<String> warnings = new ArrayList<>();
        if (region == null)
        {
            warnings.add("未找到「" + regionKey + "」的地区规则，已回退为通用算法");
        }
        else if (!Boolean.TRUE.equals(region.get("verified")))
        {
            warnings.add("「" + regionKey + "」的社平工资尚未核验，结果仅供估算");
        }

        BigDecimal wage = dec(profile.get("wageMonthly"));
        if (wage == null || wage.signum() <= 0)
        {
            wage = social;
        }
        BigDecimal cap = social.signum() > 0 ? social.multiply(CAP_MULTIPLE) : BigDecimal.ZERO;
        BigDecimal floor = social.signum() > 0 ? social.multiply(FLOOR_RATE) : BigDecimal.ZERO;
        BigDecimal baseWage = social.signum() > 0 ? clamp(wage, floor, cap) : wage;
        if (social.signum() > 0 && wage.compareTo(cap) > 0)
        {
            warnings.add("月工资 " + money(wage) + " 超过社平三倍 " + money(cap) + "，已按封顶值计发");
        }
        boolean tertiary = social.signum() > 0 && wage.compareTo(cap) > 0;
        boolean insured = bool(profile.get("insurancePaid"));
        boolean terminated = bool(profile.get("terminated"));
        String terminationType = str(profile.get("terminationType"));
        if (terminationType == null)
        {
            terminationType = bool(profile.get("illegalTermination")) ? "illegal" : "none";
        }
        int level = intVal(profile.get("disabilityLevel"), 0);

        LocalDate entry = date(profile.get("entryDate"));
        LocalDate end = date(profile.get("leaveDate"));
        if (end == null)
        {
            end = date(profile.get("injuryDate"));
        }
        if (end == null)
        {
            end = LocalDate.now();
        }
        int tenureMonths = entry == null ? 0 : monthsBetween(entry, end);
        BigDecimal tenureYears = yearsOf(tenureMonths);
        BigDecimal compYears = (tertiary && tenureYears.compareTo(new BigDecimal("12")) > 0)
                ? new BigDecimal("12") : tenureYears;

        String caseType = str(profile.get("caseTypeCode"));
        if (caseType == null)
        {
            caseType = module == null ? "labor" : module;
        }

        List<Map<String, Object>> items = new ArrayList<>();
        List<Map<String, Object>> monthly = new ArrayList<>();

        // ---------- 工伤类 ----------
        if (!"labor".equals(module) && ("injury".equals(caseType) || "injury".equals(module) || level > 0))
        {
            if (level >= 1 && level <= 10)
            {
                BigDecimal months = BigDecimal.valueOf(BENEFIT_MONTHS.get(level));
                add(items, "injury_benefit", "一次性伤残补助金", "工伤", baseWage, months, null,
                        baseWage.multiply(months), "基金",
                        money(baseWage) + " × " + months.stripTrailingZeros().toPlainString() + " 个月",
                        "《工伤保险条例》第" + (level <= 4 ? "三十五、三十六" : "三十七") + "条");
                if (level <= 4)
                {
                    BigDecimal rate = ALLOWANCE_RATE.get(level);
                    add(monthly, "injury_allowance", "伤残津贴", "工伤", baseWage, null, rate,
                            baseWage.multiply(rate), "基金",
                            money(baseWage) + " × " + pct(rate), "《工伤保险条例》第三十五条");
                    BigDecimal care = CARE_RATE.get(level);
                    add(monthly, "injury_care", "生活护理费", "工伤", social, null, care,
                            social.multiply(care), "基金",
                            money(social) + " × " + pct(care), "《工伤保险条例》第三十四条");
                    warnings.add("1~4 级伤残津贴与生活护理费按月终身发放，未计入一次性总额");
                }
                else if ((level == 5 || level == 6) && !terminated)
                {
                    BigDecimal rate = ALLOWANCE_RATE.get(level);
                    add(monthly, "injury_allowance", "伤残津贴（保留劳动关系）", "工伤", baseWage, null, rate,
                            baseWage.multiply(rate), "用人单位",
                            money(baseWage) + " × " + pct(rate), "《工伤保险条例》第三十六条");
                    warnings.add("5~6 级保留劳动关系期间由用人单位按月发伤残津贴，未解除时不产生一次性医疗/就业补助金");
                }
            }
            if (terminated && level >= 5 && level <= 10)
            {
                BigDecimal subsidyBase = "social_avg_wage".equals(str(region == null ? null : region.get("subsidy_base")))
                        ? social : baseWage;
                BigDecimal medMonths = monthOf(region, "medical_subsidy_months", level);
                BigDecimal empMonths = monthOf(region, "employment_subsidy_months", level);
                if (medMonths != null)
                {
                    add(items, "injury_medical_subsidy", "一次性工伤医疗补助金", "工伤", subsidyBase, medMonths, null,
                            subsidyBase.multiply(medMonths), "基金",
                            money(subsidyBase) + " × " + medMonths.stripTrailingZeros().toPlainString() + " 个月",
                            basisOf(region, "一次性工伤医疗补助金"));
                }
                if (empMonths != null)
                {
                    add(items, "injury_employment_subsidy", "一次性伤残就业补助金", "工伤", subsidyBase, empMonths, null,
                            subsidyBase.multiply(empMonths), "用人单位",
                            money(subsidyBase) + " × " + empMonths.stripTrailingZeros().toPlainString() + " 个月",
                            basisOf(region, "一次性伤残就业补助金"));
                }
                if (medMonths == null && empMonths == null)
                {
                    warnings.add("地区规则缺少 " + level + " 级的补助金月数，未计算一次性医疗/就业补助金");
                }
            }
            BigDecimal medicalFee = dec(profile.get("medicalFee"));
            if (medicalFee != null && medicalFee.signum() > 0)
            {
                add(items, "injury_medical_fee", "医疗费", "工伤", medicalFee, null, null, medicalFee,
                        insured ? "基金" : "用人单位", "据实结算",
                        insured ? "《工伤保险条例》第三十条" : "未参保由用人单位承担（第六十二条第二款）");
            }
            BigDecimal hospitalDays = dec(profile.get("hospitalDays"));
            if (hospitalDays != null && hospitalDays.signum() > 0)
            {
                add(items, "injury_hospital_meal", "住院伙食补助费", "工伤", HOSPITAL_DAILY, hospitalDays, null,
                        HOSPITAL_DAILY.multiply(hospitalDays), insured ? "基金" : "用人单位",
                        "30 元/天 × " + plain(hospitalDays) + " 天", "《工伤保险条例》第三十条第四款");
            }
            BigDecimal nursingDays = dec(profile.get("nursingDays"));
            if (nursingDays != null && nursingDays.signum() > 0)
            {
                add(items, "injury_nursing", "停工留薪期护理费", "工伤", NURSING_DAILY, nursingDays, null,
                        NURSING_DAILY.multiply(nursingDays), "用人单位",
                        "120 元/天 × " + plain(nursingDays) + " 天", "《工伤保险条例》第三十三条第三款");
            }
            BigDecimal stopMonths = dec(profile.get("stopWorkMonths"));
            if (stopMonths != null && stopMonths.signum() > 0)
            {
                add(items, "injury_stop_work_pay", "停工留薪期工资", "工伤", baseWage, stopMonths, null,
                        baseWage.multiply(stopMonths), "用人单位",
                        money(baseWage) + " × " + plain(stopMonths) + " 个月", "《工伤保险条例》第三十三条");
            }
            BigDecimal transport = dec(profile.get("transportFee"));
            if (transport != null && transport.signum() > 0)
            {
                add(items, "injury_transport", "交通食宿费", "工伤", transport, null, null, transport,
                        insured ? "基金" : "用人单位", "据实结算", "《工伤保险条例》第三十条第四款");
            }
        }

        // ---------- 劳动类 ----------
        if (!"injury".equals(module) && (!"injury".equals(caseType) || "labor".equals(module)))
        {
            BigDecimal compBase = baseWage;
            if (terminated || "illegal".equals(terminationType) || "negotiated".equals(terminationType)
                    || "faultless".equals(terminationType) || "expire".equals(terminationType))
            {
                if ("illegal".equals(terminationType))
                {
                    add(items, "labor_illegal_2n", "违法解除赔偿金（2N）", "劳动", compBase, compYears, new BigDecimal("2"),
                            compBase.multiply(compYears).multiply(new BigDecimal("2")), "用人单位",
                            money(compBase) + " × " + plain(compYears) + " 年 × 2",
                            "《劳动合同法》第八十七条、第四十七条");
                }
                else if ("negotiated".equals(terminationType))
                {
                    add(items, "labor_severance_n", "协商解除经济补偿（N）", "劳动", compBase, compYears, null,
                            compBase.multiply(compYears), "用人单位",
                            money(compBase) + " × " + plain(compYears) + " 年",
                            "《劳动合同法》第三十六条、第四十六条第二项、第四十七条");
                }
                else if ("faultless".equals(terminationType))
                {
                    add(items, "labor_severance_n", "经济补偿（N）", "劳动", compBase, compYears, null,
                            compBase.multiply(compYears), "用人单位",
                            money(compBase) + " × " + plain(compYears) + " 年",
                            "《劳动合同法》第四十条、第四十六条第三项、第四十七条");
                    add(items, "labor_notice_pay", "代通知金（1 个月）", "劳动", compBase, BigDecimal.ONE, null,
                            compBase, "用人单位", money(compBase) + " × 1 个月", "《劳动合同法》第四十条");
                }
                else if ("expire".equals(terminationType))
                {
                    add(items, "labor_severance_n", "合同到期不续签补偿（N）", "劳动", compBase, compYears, null,
                            compBase.multiply(compYears), "用人单位",
                            money(compBase) + " × " + plain(compYears) + " 年",
                            "《劳动合同法》第四十四条第一项、第四十六条第五项");
                }
            }
            BigDecimal unsignedMonths = dec(profile.get("unsignedMonths"));
            if (unsignedMonths != null && unsignedMonths.signum() > 0)
            {
                BigDecimal m = unsignedMonths.min(new BigDecimal("11"));
                add(items, "labor_double_wage", "未签书面合同二倍工资差额", "劳动", wage, m, null,
                        wage.multiply(m), "用人单位",
                        money(wage) + " × " + plain(m) + " 个月（上限 11 个月）", "《劳动合同法》第八十二条");
            }
            BigDecimal hourWage = (tertiary ? cap : wage)
                    .divide(PAY_DAYS, 10, RoundingMode.HALF_UP)
                    .divide(DAY_HOURS, 10, RoundingMode.HALF_UP);
            BigDecimal weekday = dec(profile.get("overtimeWeekday"));
            if (weekday != null && weekday.signum() > 0)
            {
                add(items, "labor_overtime_weekday", "平日加班费（150%）", "劳动", hourWage, weekday, new BigDecimal("1.5"),
                        hourWage.multiply(weekday).multiply(new BigDecimal("1.5")), "用人单位",
                        plain(hourWage) + "/小时 × " + plain(weekday) + " 小时 × 1.5", "《劳动法》第四十四条第一项");
            }
            BigDecimal weekend = dec(profile.get("overtimeWeekend"));
            if (weekend != null && weekend.signum() > 0)
            {
                add(items, "labor_overtime_weekend", "休息日加班费（200%）", "劳动", hourWage, weekend, new BigDecimal("2"),
                        hourWage.multiply(weekend).multiply(new BigDecimal("2")), "用人单位",
                        plain(hourWage) + "/小时 × " + plain(weekend) + " 小时 × 2", "《劳动法》第四十四条第二项");
            }
            BigDecimal holiday = dec(profile.get("overtimeHoliday"));
            if (holiday != null && holiday.signum() > 0)
            {
                add(items, "labor_overtime_holiday", "法定节假日加班费（300%）", "劳动", hourWage, holiday, new BigDecimal("3"),
                        hourWage.multiply(holiday).multiply(new BigDecimal("3")), "用人单位",
                        plain(hourWage) + "/小时 × " + plain(holiday) + " 小时 × 3", "《劳动法》第四十四条第三项");
            }
            BigDecimal annualDays = dec(profile.get("annualLeaveDays"));
            if (annualDays != null && annualDays.signum() > 0)
            {
                BigDecimal dailyWage = (tertiary ? cap : wage).divide(PAY_DAYS, 10, RoundingMode.HALF_UP);
                add(items, "labor_annual_leave", "未休年假工资（200% 差额）", "劳动", dailyWage, annualDays, new BigDecimal("2"),
                        dailyWage.multiply(annualDays).multiply(new BigDecimal("2")), "用人单位",
                        plain(dailyWage) + "/天 × " + plain(annualDays) + " 天 × 200%", "《职工带薪年休假条例》第五条");
            }
            BigDecimal arrears = dec(profile.get("arrearsWage"));
            if (arrears != null && arrears.signum() > 0)
            {
                add(items, "labor_arrears", "拖欠工资", "劳动", arrears, null, null, arrears, "用人单位", "据实结算",
                        "《劳动合同法》第三十条");
            }
        }

        BigDecimal total = BigDecimal.ZERO;
        BigDecimal fundTotal = BigDecimal.ZERO;
        BigDecimal employerTotal = BigDecimal.ZERO;
        for (Map<String, Object> item : items)
        {
            BigDecimal amount = (BigDecimal) item.get("amount");
            total = total.add(amount);
            if (String.valueOf(item.get("bearer")).contains("基金"))
            {
                fundTotal = fundTotal.add(amount);
            }
            else
            {
                employerTotal = employerTotal.add(amount);
            }
        }
        BigDecimal monthlyTotal = BigDecimal.ZERO;
        for (Map<String, Object> item : monthly)
        {
            monthlyTotal = monthlyTotal.add((BigDecimal) item.get("amount"));
        }
        total = years2(total);
        monthlyTotal = years2(monthlyTotal);

        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("wage_monthly", money2(wage));
        meta.put("base_wage", money2(baseWage));
        meta.put("cap", money2(cap));
        meta.put("floor", money2(floor));
        meta.put("tertiary", tertiary);
        meta.put("insured", insured);
        meta.put("termination_type", terminationType);
        meta.put("tenure_months", tenureMonths);
        meta.put("tenure_years", tenureYears);
        meta.put("comp_years", compYears);
        meta.put("social_avg_wage", money2(social));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("module", module);
        result.put("case_type", caseType);
        result.put("region", regionKey);
        result.put("region_meta", region);
        result.put("items", items);
        result.put("monthly_items", monthly);
        result.put("total", money2(total));
        result.put("monthly_total", money2(monthlyTotal));
        result.put("fund_total", money2(fundTotal));
        result.put("employer_total", money2(employerTotal));
        result.put("total_upper", upper(total));
        result.put("meta", meta);
        result.put("warnings", warnings);
        return result;
    }

    /**
     * 由精算结果生成仲裁请求项与案件事实段落（源 calc.py draft_requests）。
     */
    public Map<String, Object> draftRequests(Map<String, Object> profile, Map<String, Object> calc)
    {
        List<Map<String, Object>> requests = new ArrayList<>();
        int idx = 1;
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) calc.get("items");
        java.util.TreeMap<String, BigDecimal> grouped = new java.util.TreeMap<>();
        java.util.LinkedHashMap<String, String> labels = new java.util.LinkedHashMap<>();
        for (Map<String, Object> item : items)
        {
            String label = String.valueOf(item.get("label"));
            String key = label.contains("一次性") ? label : label.replaceAll("（.*?）", "");
            BigDecimal amount = (BigDecimal) item.get("amount");
            grouped.merge(key, amount, BigDecimal::add);
            labels.put(key, label);
        }
        for (Map.Entry<String, BigDecimal> entry : grouped.entrySet())
        {
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("no", idx++);
            req.put("title", entry.getKey());
            req.put("amount", money2(entry.getValue()));
            req.put("amountUpper", upper(entry.getValue()));
            requests.add(req);
        }
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> monthly = (List<Map<String, Object>>) calc.get("monthly_items");
        for (Map<String, Object> item : monthly)
        {
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("no", idx++);
            req.put("title", item.get("label") + "（按月支付）");
            req.put("amount", item.get("amount"));
            req.put("amountUpper", upper((BigDecimal) item.get("amount")));
            req.put("monthly", true);
            requests.add(req);
        }
        BigDecimal commission = dec(profile.get("arbitrationCommission"));
        if (commission != null && commission.signum() > 0)
        {
            Map<String, Object> req = new LinkedHashMap<>();
            req.put("no", idx++);
            req.put("title", "仲裁费用");
            req.put("amount", money2(commission));
            requests.add(req);
        }

        List<String> facts = new ArrayList<>();
        String worker = str(profile.get("workerName"));
        String employer = str(profile.get("employerName"));
        LocalDate entry = date(profile.get("entryDate"));
        LocalDate leave = date(profile.get("leaveDate"));
        if (worker != null && employer != null)
        {
            StringBuilder sb = new StringBuilder();
            sb.append("申请人 ").append(worker).append(" 于 ");
            sb.append(entry != null ? entry.getYear() + "年" + entry.getMonthValue() + "月" + entry.getDayOfMonth() + "日" : "____");
            sb.append(" 入职被申请人 ").append(employer).append("，");
            if (str(profile.get("position")) != null)
            {
                sb.append("从事").append(str(profile.get("position"))).append("岗位，");
            }
            BigDecimal wage = dec(profile.get("wageMonthly"));
            if (wage != null)
            {
                sb.append("月工资 ").append(money(wage)).append(" 元，");
            }
            sb.append("双方").append(bool(profile.get("insured")) ? "已" : "未").append("依法缴纳社会保险。");
            facts.add(sb.toString());
        }
        LocalDate injury = date(profile.get("injuryDate"));
        if (injury != null)
        {
            facts.add("申请人于 " + injury.getYear() + "年" + injury.getMonthValue() + "月" + injury.getDayOfMonth()
                    + " 日因工受伤，经鉴定为 " + intVal(profile.get("disabilityLevel"), 0) + " 级伤残。");
        }
        if (leave != null)
        {
            facts.add("双方劳动关系于 " + leave.getYear() + "年" + leave.getMonthValue() + "月" + leave.getDayOfMonth()
                    + " 日解除（" + terminationLabel(str(profile.get("terminationType"))) + "）。");
        }
        if (!bool(profile.get("insured")) && (injury != null || "injury".equals(calc.get("case_type"))))
        {
            facts.add("因被申请人未依法为申请人参加工伤保险，依据《工伤保险条例》第六十二条第二款，工伤保险待遇全部由用人单位承担。");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("requests", requests);
        result.put("facts", facts);
        result.put("total", calc.get("total"));
        result.put("total_upper", calc.get("total_upper"));
        return result;
    }

    /** 人民币大写（源 to_upper_cny） */
    public static String upper(BigDecimal amount)
    {
        if (amount == null)
        {
            return "零元整";
        }
        BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
        if (value.signum() == 0)
        {
            return "零元整";
        }
        if (value.abs().compareTo(new BigDecimal("10000000000000000")) >= 0)
        {
            return "金额超出范围";
        }
        String negative = value.signum() < 0 ? "负" : "";
        value = value.abs();
        String digits = "零壹贰叁肆伍陆柒捌玖";
        String[] units = { "", "拾", "佰", "仟" };
        String[] groups = { "", "万", "亿", "万亿" };
        long integer = value.toBigInteger().longValue();
        int fraction = value.subtract(new BigDecimal(value.toBigInteger())).movePointRight(2).intValue();
        int jiao = fraction / 10;
        int fen = fraction % 10;

        StringBuilder sb = new StringBuilder();
        List<Integer> groupList = new ArrayList<>();
        long rest = integer;
        if (rest == 0)
        {
            groupList.add(0);
        }
        while (rest > 0)
        {
            groupList.add((int) (rest % 10000));
            rest /= 10000;
        }
        boolean needZero = false;
        for (int g = groupList.size() - 1; g >= 0; g--)
        {
            int group = groupList.get(g);
            if (group == 0)
            {
                needZero = sb.length() > 0;
                continue;
            }
            if (needZero)
            {
                sb.append("零");
                needZero = false;
            }
            String part = groupToString(group, digits, units);
            if (group < 1000 && sb.length() > 0)
            {
                sb.append("零");
            }
            sb.append(part).append(groups[g]);
        }
        String intPart = sb.length() == 0 ? "零" : sb.toString();
        StringBuilder out = new StringBuilder(negative).append(intPart).append("元");
        if (jiao == 0 && fen == 0)
        {
            out.append("整");
        }
        else
        {
            if (jiao > 0)
            {
                out.append(digits.charAt(jiao)).append("角");
            }
            else if (fen > 0)
            {
                out.append("零");
            }
            if (fen > 0)
            {
                out.append(digits.charAt(fen)).append("分");
            }
        }
        return out.toString();
    }

    private static String groupToString(int group, String digits, String[] units)
    {
        StringBuilder sb = new StringBuilder();
        int[] d = { group / 1000 % 10, group / 100 % 10, group / 10 % 10, group % 10 };
        boolean started = false;
        for (int i = 0; i < 4; i++)
        {
            int digit = d[i];
            if (digit == 0)
            {
                if (started)
                {
                    sb.append("零");
                }
                continue;
            }
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) == '零' && digit == 0)
            {
                continue;
            }
            sb.append(digits.charAt(digit)).append(units[3 - i]);
            started = true;
        }
        String s = sb.toString();
        while (s.endsWith("零"))
        {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    // ---------------- 工具 ----------------

    private static void add(List<Map<String, Object>> items, String key, String label, String category,
            BigDecimal base, BigDecimal months, BigDecimal ratio, BigDecimal amount, String bearer,
            String formula, String basis)
    {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("key", key);
        item.put("label", label);
        item.put("category", category);
        item.put("base", money2(base));
        item.put("months", months == null ? null : money2(months));
        item.put("ratio", ratio);
        item.put("amount", years2(amount));
        item.put("bearer", bearer);
        item.put("formula", formula);
        item.put("basis", basis);
        items.add(item);
    }

    private static BigDecimal monthOf(JSONObject region, String field, int level)
    {
        if (region == null)
        {
            return null;
        }
        Object table = region.get(field);
        if (!(table instanceof JSONObject))
        {
            return null;
        }
        Object v = ((JSONObject) table).get(String.valueOf(level));
        return dec(v);
    }

    private static String basisOf(JSONObject region, String what)
    {
        if (region == null)
        {
            return what;
        }
        String basis = str(region.get("basis"));
        return basis == null ? what : basis;
    }

    private static String terminationLabel(String type)
    {
        if (type == null)
        {
            return "未注明";
        }
        switch (type)
        {
            case "illegal":
                return "违法解除";
            case "negotiated":
                return "协商一致解除";
            case "faultless":
                return "无过失性辞退";
            case "expire":
                return "合同到期终止";
            default:
                return "未注明";
        }
    }

    private static BigDecimal clamp(BigDecimal value, BigDecimal min, BigDecimal max)
    {
        if (min.signum() > 0 && value.compareTo(min) < 0)
        {
            return min;
        }
        if (max.signum() > 0 && value.compareTo(max) > 0)
        {
            return max;
        }
        return value;
    }

    /** 自然月数差（源 months_between：末日+1 早于起日则减 1 个月） */
    static int monthsBetween(LocalDate start, LocalDate end)
    {
        int months = (end.getYear() - start.getYear()) * 12 + (end.getMonthValue() - start.getMonthValue());
        if (end.getDayOfMonth() + 1 < start.getDayOfMonth())
        {
            months -= 1;
        }
        return Math.max(months, 0);
    }

    /** 满 6 个月计 1 年，不满 6 个月计 0.5 年（源 years_of） */
    static BigDecimal yearsOf(int months)
    {
        if (months <= 0)
        {
            return BigDecimal.ZERO;
        }
        int years = months / 12;
        int rem = months % 12;
        BigDecimal result = new BigDecimal(years);
        if (rem >= 6)
        {
            return result.add(BigDecimal.ONE);
        }
        if (rem > 0)
        {
            return result.add(new BigDecimal("0.5"));
        }
        return result;
    }

    private static BigDecimal dec(Object v)
    {
        if (v == null)
        {
            return null;
        }
        if (v instanceof BigDecimal)
        {
            return (BigDecimal) v;
        }
        String s = String.valueOf(v).trim();
        if (s.isEmpty() || "null".equalsIgnoreCase(s))
        {
            return null;
        }
        try
        {
            return new BigDecimal(s);
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    private static String str(Object v)
    {
        if (v == null)
        {
            return null;
        }
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : s;
    }

    private static boolean bool(Object v)
    {
        if (v == null)
        {
            return false;
        }
        if (v instanceof Boolean)
        {
            return (Boolean) v;
        }
        if (v instanceof Number)
        {
            return ((Number) v).intValue() != 0;
        }
        String s = String.valueOf(v).trim().toLowerCase();
        return "1".equals(s) || "true".equals(s) || "yes".equals(s) || "是".equals(s);
    }

    private static int intVal(Object v, int dft)
    {
        if (v == null)
        {
            return dft;
        }
        try
        {
            return Integer.parseInt(String.valueOf(v).trim());
        }
        catch (NumberFormatException e)
        {
            return dft;
        }
    }

    private static LocalDate date(Object v)
    {
        String s = str(v);
        if (s == null)
        {
            return null;
        }
        try
        {
            if (s.length() > 10)
            {
                s = s.substring(0, 10);
            }
            if (s.length() == 7)
            {
                s = s + "-01";
            }
            return LocalDate.parse(s);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    private static BigDecimal years2(BigDecimal v)
    {
        return v == null ? BigDecimal.ZERO : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static String money2(BigDecimal v)
    {
        if (v == null)
        {
            return null;
        }
        return v.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String money(BigDecimal v)
    {
        if (v == null)
        {
            return "0";
        }
        return v.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String plain(BigDecimal v)
    {
        return v == null ? "0" : v.stripTrailingZeros().toPlainString();
    }

    private static String pct(BigDecimal v)
    {
        return v.multiply(new BigDecimal("100")).stripTrailingZeros().toPlainString() + "%";
    }
}
