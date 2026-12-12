package com.ruoyi.lvheng.calc.controller;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.alibaba.fastjson2.JSON;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.calc.mapper.LvCalcMapper;
import com.ruoyi.lvheng.calc.mapper.LvDocGenMapper;
import com.ruoyi.lvheng.calc.service.LvCalcService;
import com.ruoyi.lvheng.calc.service.LvDocGenService;
import com.ruoyi.lvheng.cases.mapper.LvEvidenceMapper;
import com.ruoyi.lvheng.cases.mapper.LvLaborMapper;
import com.ruoyi.lvheng.core.service.LvAuditService;

/**
 * 精算接口（审查与精算 → 法规精算与诊断）
 *
 * POST   /lv/calc/preview     试算（不落库；body 可覆盖档案字段，便于「改一个数字看结果」）
 * POST   /lv/calc/save        保存一次精算（落 lv_calc_result，留痕可复算）
 * GET    /lv/calc/list        精算历史
 * GET    /lv/calc/{id}        明细（含 input/result 原始 JSON）
 * DELETE /lv/calc/{ids}       删除
 * POST   /lv/calc/{id}/to-document 把精算口径写成文书（回挂 case_id 并记录 doc_id）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/calc")
public class LvCalcController extends BaseController
{
    @Autowired
    private LvCalcService calcService;

    @Autowired
    private LvCalcMapper calcMapper;

    @Autowired
    private LvLaborMapper laborMapper;

    @Autowired
    private LvEvidenceMapper evidenceMapper;

    @Autowired
    private LvDocGenMapper docGenMapper;

    @Autowired
    private LvDocGenService docGenService;

    @Autowired
    private LvAuditService auditService;

    @PostMapping("/preview")
    public AjaxResult preview(@RequestBody Map<String, Object> body)
    {
        Long caseId = longOf(body.get("caseId"));
        if (caseId == null)
        {
            return AjaxResult.error("缺少 caseId");
        }
        String module = str(body.get("module"));
        Map<String, Object> profile = mergeProfile(caseId, body);
        Map<String, Object> calc = calcService.compute(profile, module);
        Map<String, Object> result = new LinkedHashMap<>(calc);
        result.put("profile", profile);
        return AjaxResult.success(result);
    }

    @PostMapping("/save")
    public AjaxResult save(@RequestBody Map<String, Object> body)
    {
        Long caseId = longOf(body.get("caseId"));
        if (caseId == null)
        {
            return AjaxResult.error("缺少 caseId");
        }
        String module = str(body.get("module"));
        Map<String, Object> profile = mergeProfile(caseId, body);
        Map<String, Object> calc = calcService.compute(profile, module);
        Map<String, Object> caseCtx = evidenceMapper.selectCaseContext(caseId);
        String caseName = caseCtx == null ? "未命名案件" : String.valueOf(caseCtx.get("name"));
        String title = str(body.get("title"));
        if (title == null)
        {
            title = ("injury".equals(module) ? "工伤精算" : "labor".equals(module) ? "劳动精算" : "综合精算")
                    + "·" + caseName;
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("caseId", caseId);
        row.put("module", module);
        row.put("inputJson", JSON.toJSONString(profile));
        row.put("resultJson", JSON.toJSONString(calc));
        row.put("totalAmount", new BigDecimal(String.valueOf(calc.get("total"))));
        row.put("title", title);
        row.put("docId", null);
        row.put("engine", "calc-java-1.0");
        row.put("createBy", getUsername());
        calcMapper.insertCalc(row);
        audit("calc.save", "case:" + caseId, title + " 合计 " + calc.get("total"));
        Map<String, Object> saved = calcMapper.selectById(longOf(row.get("id")));
        return AjaxResult.success("已保存精算", saved);
    }

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) Long caseId, @RequestParam(required = false) String module)
    {
        startPage();
        List<Map<String, Object>> rows = calcMapper.selectList(caseId, module);
        return getDataTable(rows);
    }

    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        Map<String, Object> row = calcMapper.selectById(id);
        if (row == null)
        {
            return AjaxResult.error("精算记录不存在");
        }
        return AjaxResult.success(row);
    }

    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        List<Long> list = new ArrayList<>();
        for (Long id : ids)
        {
            list.add(id);
        }
        int rows = calcMapper.deleteCalc(list);
        audit("calc.delete", "calc:" + list, "删除 " + rows + " 条");
        return AjaxResult.success("已删除 " + rows + " 条");
    }

    /** 精算 → 文书：把口径与计算过程写成文书草稿，回挂本案 */
    @PostMapping("/{id}/to-document")
    public AjaxResult toDocument(@PathVariable Long id)
    {
        Map<String, Object> row = calcMapper.selectById(id);
        if (row == null)
        {
            return AjaxResult.error("精算记录不存在");
        }
        Long caseId = longOf(row.get("caseId"));
        StringBuilder sb = new StringBuilder();
        sb.append(row.get("title")).append("\n\n");
        Map<String, Object> vars = new LinkedHashMap<>();
        String table = "";
        String upper = "";
        try
        {
            Map<String, Object> calc = JSON.parseObject(String.valueOf(row.get("resultJson")), Map.class);
            table = docGenService.calcTable(calc);
            upper = String.valueOf(calc.get("total_upper"));
            vars.put("items", calc.get("items"));
        }
        catch (Exception e)
        {
            table = "（精算明细解析失败，请重新试算后保存）";
        }
        sb.append(table).append("\n\n");
        sb.append("合计：").append(row.get("totalAmount")).append(" 元\n");
        sb.append("大写：").append(upper).append("\n");
        sb.append("\n（本清单由系统按当前案件事实与地区规则生成，庭审前请复核社平工资口径与证据支撑）\n");
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("caseId", caseId);
        doc.put("templateId", null);
        doc.put("title", String.valueOf(row.get("title")) + "·计算清单");
        doc.put("content", sb.toString());
        doc.put("status", "draft");
        doc.put("createBy", getUsername());
        docGenMapper.insertDoc(doc);
        calcMapper.updateDocId(id, longOf(doc.get("id")));
        audit("calc.toDocument", "case:" + caseId, "精算转文书 doc:" + doc.get("id"));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("docId", doc.get("id"));
        result.put("title", doc.get("title"));
        result.put("content", doc.get("content"));
        return AjaxResult.success("已生成计算清单文书", result);
    }

    /** 档案 + 本次入参覆盖（仅非空字段） */
    private Map<String, Object> mergeProfile(Long caseId, Map<String, Object> body)
    {
        Map<String, Object> profile = new LinkedHashMap<>();
        Map<String, Object> labor = laborMapper.selectByCase(caseId);
        if (labor != null)
        {
            profile.putAll(labor);
        }
        Map<String, Object> caseCtx = evidenceMapper.selectCaseContext(caseId);
        if (caseCtx != null)
        {
            profile.put("caseName", caseCtx.get("name"));
            profile.put("caseNo", caseCtx.get("caseNo"));
            if (profile.get("caseTypeCode") == null)
            {
                profile.put("caseTypeCode", caseCtx.get("caseTypeCode"));
            }
            if (profile.get("amount") == null)
            {
                profile.put("amount", caseCtx.get("amount"));
            }
        }
        for (Map.Entry<String, Object> entry : body.entrySet())
        {
            String key = entry.getKey();
            if ("caseId".equals(key) || "module".equals(key) || "title".equals(key) || "calcId".equals(key))
            {
                continue;
            }
            if (entry.getValue() != null && !"".equals(entry.getValue()))
            {
                profile.put(key, entry.getValue());
            }
        }
        profile.put("caseId", caseId);
        return profile;
    }

    private void audit(String action, String target, String detail)
    {
        auditService.audit(getUserId(), action, target, detail);
    }

    private static Long longOf(Object v)
    {
        if (v == null)
        {
            return null;
        }
        try
        {
            return Long.valueOf(String.valueOf(v).trim());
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
}
