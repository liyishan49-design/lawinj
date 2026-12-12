package com.ruoyi.lvheng.knowledge.controller;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.knowledge.domain.LvLaw;
import com.ruoyi.lvheng.knowledge.domain.LvLawArticle;
import com.ruoyi.lvheng.knowledge.mapper.LvLawMapper;

/**
 * 法条库接口
 * GET /lv/law/list          法律列表（分页，q 模糊）
 * GET /lv/law/{id}          法律详情
 * GET /lv/law/{id}/articles 某法的条文（分页，可 no 精确）
 * GET /lv/law/article/{id}  单条条文
 * GET /lv/law/search?q=     全文检索（ngram FULLTEXT）
 * GET /lv/law/check?law=&no= 法条核对
 * GET /lv/law/stats         法条库统计
 */
@RestController
@RequestMapping("/lv/law")
public class LvLawController extends BaseController {

    @Autowired
    private LvLawMapper lawMapper;

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String q,
                              @RequestParam(required = false) String status,
                              @RequestParam(required = false) String lawType) {
        startPage();
        List<LvLaw> list = lawMapper.selectLawList(q, status, lawType);
        return getDataTable(list);
    }

    @GetMapping("/stats")
    public AjaxResult stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("laws", lawMapper.countLawByStatus("in_force"));
        m.put("retired", lawMapper.countLawByStatus("retired"));
        m.put("articles", lawMapper.countArticles());
        return AjaxResult.success(m);
    }

    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id) {
        LvLaw law = lawMapper.selectLawById(id);
        if (law == null) {
            return AjaxResult.error("法律不存在");
        }
        return AjaxResult.success(law);
    }

    @GetMapping("/{id}/articles")
    public TableDataInfo articles(@PathVariable Long id,
                                  @RequestParam(required = false) String no) {
        startPage();
        List<LvLawArticle> list = lawMapper.selectArticlesByLaw(id, no);
        return getDataTable(list);
    }

    @GetMapping("/article/{id}")
    public AjaxResult article(@PathVariable Long id) {
        LvLawArticle a = lawMapper.selectArticleById(id);
        return a == null ? AjaxResult.error("条文不存在") : AjaxResult.success(a);
    }

    /**
     * 全文检索：先按法条正文 ngram 全文匹配；q 少于 2 字时退化为法律名匹配
     */
    @GetMapping("/search")
    public AjaxResult search(@RequestParam String q,
                             @RequestParam(defaultValue = "20") int limit) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("q", q);
        String qq = q == null ? "" : q.trim();
        if (qq.length() < 2) {
            m.put("articles", new ArrayList<>());
            m.put("laws", lawMapper.searchLawByName(qq));
            m.put("hint", "关键词太短，已改为按法律名称匹配");
            return AjaxResult.success(m);
        }
        List<LvLawArticle> arts = lawMapper.searchArticles(qq, Math.min(Math.max(limit, 1), 100));
        m.put("articles", arts);
        m.put("laws", lawMapper.searchLawByName(qq));
        m.put("total", arts.size());
        return AjaxResult.success(m);
    }

    /**
     * 法条核对：给法律名与条号，返回是否存在与原文
     * 未收录的法规要明确说「未收录」，不能回退到其他法律（律衡原版踩过这个坑）
     */
    @GetMapping("/check")
    public AjaxResult check(@RequestParam String law, @RequestParam String no) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("law", law);
        m.put("no", no);
        String name = law == null ? "" : law.trim();
        String noStr = no == null ? "" : no.trim();
        Long lawId = lawMapper.selectLawIdByName(name);
        if (lawId == null) {
            List<LvLaw> cand = lawMapper.searchLawByName(name);
            m.put("found", false);
            m.put("reason", "not_collected");
            m.put("msg", "本库未收录《" + name + "》");
            m.put("candidates", cand);
            return AjaxResult.success(m);
        }
        LvLaw lv = lawMapper.selectLawById(lawId);
        m.put("lawName", lv.getName());
        m.put("lawStatus", lv.getStatus());
        LvLawArticle a = lawMapper.selectArticleByLawNo(lawId, noStr);
        if (a == null) {
            m.put("found", false);
            m.put("reason", "no_such_article");
            m.put("msg", "《" + lv.getName() + "》没有第 " + noStr + " 条（现有 " + lv.getArticleCount() + " 条）");
            return AjaxResult.success(m);
        }
        m.put("found", true);
        m.put("article", a);
        if ("retired".equals(lv.getStatus())) {
            m.put("warning", "该法规已废止/被替代，引用前请核实"
                    + (lv.getReplaceBy() == null || lv.getReplaceBy().isEmpty() ? "" : "：" + lv.getReplaceBy()));
        }
        return AjaxResult.success(m);
    }

    /** 供前端一次性拿到多条的批量核对（正文匹配用） */
    @GetMapping("/checkBatch")
    public AjaxResult checkBatch(@RequestParam String law,
                                 @RequestParam String nos) {
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> items = new HashMap<>();
        String[] arr = nos.split(",");
        for (String s : arr) {
            String k = s.trim();
            if (k.isEmpty()) {
                continue;
            }
            items.put(k, check(law, k).get("data"));
        }
        out.put("items", items);
        return AjaxResult.success(out);
    }
}
