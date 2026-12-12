package com.ruoyi.lvheng.core.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;

/**
 * 规则库服务：把原律诚客户端 rules.json（2026.2）作为 classpath 资源加载，供精算、证据缺口分析共用。
 *
 * 设计原则：规则库只读、纯本地，不联网；读取失败时降级为空规则而不是让接口 500。
 *
 * @author lvheng
 */
@Service
public class LvRulesService
{
    private static final Logger log = LoggerFactory.getLogger(LvRulesService.class);

    private static final String RESOURCE = "lvheng/calc_rules.json";

    private JSONObject root = new JSONObject();

    private List<JSONObject> regions = new ArrayList<>();

    private JSONObject regionIndex = new JSONObject();

    @PostConstruct
    public void load()
    {
        try (java.io.InputStream in = new ClassPathResource(RESOURCE).getInputStream())
        {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            root = JSON.parseObject(text);
            regions = root.getJSONArray("regions") == null ? new ArrayList<>() : root.getJSONArray("regions").toJavaList(JSONObject.class);
            for (JSONObject region : regions)
            {
                if (region.getString("name") != null)
                {
                    regionIndex.put(region.getString("name"), region);
                }
                if (region.getString("short") != null)
                {
                    regionIndex.put(region.getString("short"), region);
                }
                if (region.getString("code") != null)
                {
                    regionIndex.put(region.getString("code"), region);
                }
            }
            log.info("律衡规则库已加载：version={}, regions={}", version(), regions.size());
        }
        catch (Exception e)
        {
            log.error("律衡规则库加载失败：{}", e.getMessage());
        }
    }

    public String version()
    {
        return root.getString("version");
    }

    public String defaultRegion()
    {
        String name = root.getString("default_region");
        return name == null ? "江西省" : name;
    }

    /** 地区下拉：name/short/social_avg_wage/min_wage/verified */
    public List<Map<String, Object>> regionOptions()
    {
        List<Map<String, Object>> list = new ArrayList<>();
        for (JSONObject region : regions)
        {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", region.getString("code"));
            row.put("name", region.getString("name"));
            row.put("short", region.getString("short"));
            row.put("socialAvgWage", region.getBigDecimal("social_avg_wage"));
            row.put("minWage", region.getBigDecimal("min_wage"));
            row.put("effectiveYear", region.getInteger("effective_year"));
            row.put("verified", region.getBoolean("verified"));
            row.put("subsidyBase", region.getString("subsidy_base"));
            row.put("basis", region.getString("basis"));
            row.put("note", region.getString("local_notes"));
            list.add(row);
        }
        return list;
    }

    /** 按名称/简称/行政区划码取地区规则，取不到回落默认地区 */
    public JSONObject region(String key)
    {
        if (key != null && !key.isBlank())
        {
            JSONObject hit = regionIndex.getJSONObject(key.trim());
            if (hit != null)
            {
                return hit;
            }
        }
        JSONObject fallback = regionIndex.getJSONObject(defaultRegion());
        return fallback == null ? new JSONObject() : fallback;
    }

    /** 某案由的必备证据清单（gap_rules），用于证据缺口分析 */
    public JSONArray gapRules(String caseType)
    {
        JSONObject gapRules = root.getJSONObject("gap_rules");
        if (gapRules == null)
        {
            return new JSONArray();
        }
        String key = caseType == null ? "general" : caseType;
        JSONObject rule = gapRules.getJSONObject(key);
        if (rule == null)
        {
            rule = gapRules.getJSONObject("general");
        }
        if (rule == null)
        {
            return new JSONArray();
        }
        JSONArray required = rule.getJSONArray("required");
        return required == null ? new JSONArray() : required;
    }

    public JSONArray evidenceKinds()
    {
        JSONArray kinds = root.getJSONArray("evidence_kinds");
        return kinds == null ? new JSONArray() : kinds;
    }

    public JSONArray timelineKinds()
    {
        JSONArray kinds = root.getJSONArray("timeline_kinds");
        return kinds == null ? new JSONArray() : kinds;
    }

    public JSONObject calcOptions()
    {
        JSONObject calc = root.getJSONObject("calc");
        return calc == null ? new JSONObject() : calc;
    }

    /** 社平工资 3 倍封顶 / 60% 下限，统一出口，避免各处重复算 */
    public BigDecimal cap(BigDecimal social)
    {
        return social == null ? BigDecimal.ZERO : social.multiply(new BigDecimal("3"));
    }

    public BigDecimal floor(BigDecimal social)
    {
        return social == null ? BigDecimal.ZERO : social.multiply(new BigDecimal("0.6"));
    }
}
