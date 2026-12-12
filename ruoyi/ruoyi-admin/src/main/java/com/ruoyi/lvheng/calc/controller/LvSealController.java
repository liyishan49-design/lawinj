package com.ruoyi.lvheng.calc.controller;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.github.pagehelper.PageHelper;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.calc.domain.LvSealUse;
import com.ruoyi.lvheng.calc.mapper.LvSealUseMapper;

/**
 * 用印台账（审批通过后自动写入）
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/seal")
public class LvSealController extends BaseController
{
    @Autowired
    private LvSealUseMapper sealUseMapper;

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam(value = "sealType", required = false) String sealType,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "pageNum", defaultValue = "1") int pageNum,
            @RequestParam(value = "pageSize", defaultValue = "10") int pageSize)
    {
        PageHelper.startPage(Math.max(pageNum, 1), Math.min(Math.max(pageSize, 1), 100));
        List<LvSealUse> rows = sealUseMapper.selectSealList(sealType, keyword);
        return getDataTable(rows);
    }

    @GetMapping("/stats")
    public AjaxResult stats()
    {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", sealUseMapper.countUsed());
        data.put("byType", sealUseMapper.selectByType());
        return success(data);
    }

    @GetMapping("/{id}")
    public AjaxResult detail(@PathVariable("id") Long id)
    {
        LvSealUse row = sealUseMapper.selectSealById(id);
        if (row == null)
        {
            return error("用印记录不存在");
        }
        return success(row);
    }

    /** 作废（保留流水，不改历史） */
    @PutMapping("/{id}/void")
    public AjaxResult voidRow(@PathVariable("id") Long id)
    {
        if (!isAdmin())
        {
            return error("只有所主任可以操作用印台账");
        }
        LvSealUse row = sealUseMapper.selectSealById(id);
        if (row == null)
        {
            return error("用印记录不存在");
        }
        sealUseMapper.updateStatus(id, "void", getUsername(), new Date());
        return success("已作废（记录保留）");
    }

    @DeleteMapping("/{id}")
    public AjaxResult remove(@PathVariable("id") Long id)
    {
        if (!isAdmin())
        {
            return error("只有所主任可以操作用印台账");
        }
        return toAjax(sealUseMapper.deleteSealUse(id));
    }

    /** 只有超级管理员（admin）或所主任（firmAdmin）可操作用印台账 */
    private boolean isAdmin()
    {
        try
        {
            com.ruoyi.common.core.domain.entity.SysUser user = getLoginUser().getUser();
            if (user == null)
            {
                return false;
            }
            if (user.isAdmin())
            {
                return true;
            }
            if (user.getRoles() != null)
            {
                for (com.ruoyi.common.core.domain.entity.SysRole role : user.getRoles())
                {
                    if ("firmAdmin".equals(role.getRoleKey()))
                    {
                        return true;
                    }
                }
            }
            return false;
        }
        catch (Exception e)
        {
            return false;
        }
    }
}
