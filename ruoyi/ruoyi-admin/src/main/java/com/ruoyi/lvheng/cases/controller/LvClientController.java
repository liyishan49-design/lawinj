package com.ruoyi.lvheng.cases.controller;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.exception.ServiceException;
import com.ruoyi.lvheng.cases.domain.LvClient;
import com.ruoyi.lvheng.cases.mapper.LvClientMapper;
import com.ruoyi.lvheng.core.util.LvJson;

/**
 * 客户档案 /lv/client
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/client")
public class LvClientController extends BaseController
{
    @Autowired
    private LvClientMapper clientMapper;

    /** 列表（本人 + 全所可见：客户是全所资源，按 owner 过滤交给前端筛选） */
    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) String clientType,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long ownerId)
    {
        startPage();
        List<LvClient> list = clientMapper.selectClientList(blank(keyword), blank(clientType), blank(level),
                blank(status), ownerId);
        return getDataTable(list);
    }

    /** 下拉选项（立案、建案件时选客户） */
    @GetMapping("/options")
    public AjaxResult options(@RequestParam(required = false) String keyword)
    {
        List<LvClient> list = clientMapper.selectClientList(blank(keyword), null, null, "0", null);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LvClient c : list)
        {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", c.getId());
            m.put("name", c.getName());
            m.put("shortName", c.getShortName());
            m.put("clientType", c.getClientType());
            rows.add(m);
        }
        return AjaxResult.success(rows);
    }

    @GetMapping("/stats")
    public AjaxResult stats()
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", clientMapper.countClients());
        List<Map<String, Object>> types = clientMapper.countByType();
        data.put("byType", types == null ? new ArrayList<>() : types);
        List<Map<String, Object>> levels = clientMapper.countByLevel();
        data.put("byLevel", levels == null ? new ArrayList<>() : levels);
        return AjaxResult.success(data);
    }

    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable Long id)
    {
        LvClient c = clientMapper.selectClientById(id);
        if (c == null)
        {
            throw new ServiceException("客户不存在或已删除", 404);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("client", c);
        data.put("cases", clientMapper.selectCasesByClient(id));
        return AjaxResult.success(data);
    }

    @GetMapping("/{id}/cases")
    public AjaxResult cases(@PathVariable Long id)
    {
        return AjaxResult.success(clientMapper.selectCasesByClient(id));
    }

    @PostMapping
    public AjaxResult add(@RequestBody Map<String, Object> body)
    {
        LvClient c = parse(body);
        if (c.getName() == null || c.getName().trim().isEmpty())
        {
            throw new ServiceException("客户名称不能为空", 400);
        }
        LvClient exists = clientMapper.selectClientByName(c.getName().trim());
        if (exists != null)
        {
            throw new ServiceException("已存在同名客户：" + exists.getName() + "（#"
                    + exists.getId() + "），请直接编辑，或把名字写细一点", 400);
        }
        c.setCreateBy(getUsername());
        c.setCreateTime(new Date());
        clientMapper.insertClient(c);
        return AjaxResult.success("客户已创建", c);
    }

    @PutMapping("/{id}")
    public AjaxResult edit(@PathVariable Long id, @RequestBody Map<String, Object> body)
    {
        LvClient exists = clientMapper.selectClientById(id);
        if (exists == null)
        {
            throw new ServiceException("客户不存在或已删除", 404);
        }
        LvClient c = parse(body);
        c.setId(id);
        c.setUpdateBy(getUsername());
        c.setUpdateTime(new Date());
        clientMapper.updateClient(c);
        return AjaxResult.success("已保存");
    }

    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable Long id)
    {
        clientMapper.deleteClient(id, getUsername(), new Date());
        return AjaxResult.success("已删除");
    }

    private LvClient parse(Map<String, Object> body)
    {
        LvClient c = new LvClient();
        c.setName(LvJson.str(body.get("name")));
        c.setShortName(LvJson.str(body.get("shortName")));
        c.setClientType(defaultIfEmpty(LvJson.str(body.get("clientType")), "company"));
        c.setCreditCode(LvJson.str(body.get("creditCode")));
        c.setLegalPerson(LvJson.str(body.get("legalPerson")));
        c.setContact(LvJson.str(body.get("contact")));
        c.setPhone(LvJson.str(body.get("phone")));
        c.setEmail(LvJson.str(body.get("email")));
        c.setAddress(LvJson.str(body.get("address")));
        String level = defaultIfEmpty(LvJson.str(body.get("level")), "B");
        if (level.length() > 32)
        {
            throw new ServiceException("客户等级最多 32 个字", 400);
        }
        c.setLevel(level);
        c.setSource(LvJson.str(body.get("source")));
        c.setOwnerId(body.get("ownerId") == null ? null : Long.valueOf(String.valueOf(body.get("ownerId"))));
        c.setOwnerName(LvJson.str(body.get("ownerName")));
        c.setDeptName(LvJson.str(body.get("deptName")));
        c.setTags(LvJson.str(body.get("tags")));
        c.setStatus(defaultIfEmpty(LvJson.str(body.get("status")), "0"));
        c.setNote(LvJson.str(body.get("note")));
        if (c.getOwnerId() == null)
        {
            c.setOwnerId(getUserId());
        }
        if (c.getOwnerName() == null || c.getOwnerName().isEmpty())
        {
            c.setOwnerName(getLoginUser().getUser().getNickName());
        }
        return c;
    }

    private static String blank(String s)
    {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }

    private static String defaultIfEmpty(String v, String dft)
    {
        return v == null || v.trim().isEmpty() ? dft : v.trim();
    }
}
