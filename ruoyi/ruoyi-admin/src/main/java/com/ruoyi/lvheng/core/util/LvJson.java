package com.ruoyi.lvheng.core.util;

import java.math.BigDecimal;
import java.util.Date;
import java.util.Map;
import com.alibaba.fastjson2.JSON;
import com.ruoyi.common.utils.DateUtils;
import com.ruoyi.common.utils.StringUtils;

/**
 * 律衡业务 JSON 小工具
 * 1. 前端提交的 JSON 对象/数组快照统一序列化为字符串存 json 列（detail/result/input/diff 等）；
 * 2. 提供宽松的数值、日期转换，避免前端传 0/1、true/false、日期串等差异导致 400。
 *
 * @author lvheng
 */
public class LvJson
{
    private LvJson()
    {
    }

    /**
     * 任意对象转 JSON 字符串：null 原样返回，字符串原样返回（前端已 stringify 的场景），其余交给 fastjson2
     */
    public static String toJson(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof String)
        {
            String s = ((String) value).trim();
            if (s.isEmpty())
            {
                return null;
            }
            // 已经是合法 JSON（对象/数组/标量）则原样保存；否则按普通字符串编码，避免写入 json 列时报 3140
            try
            {
                JSON.parse(s);
                return s;
            }
            catch (Exception e)
            {
                return JSON.toJSONString(s);
            }
        }
        try
        {
            return JSON.toJSONString(value);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /**
     * JSON 字符串还原为对象（Map/List），供详情接口把快照直接回给前端；解析失败或无内容返回 null
     */
    public static Object parse(String json)
    {
        if (StringUtils.isEmpty(json))
        {
            return null;
        }
        try
        {
            return JSON.parse(json);
        }
        catch (Exception e)
        {
            return json;
        }
    }

    /**
     * 宽松取字符串：null 返回 null，其余 toString
     */
    public static Integer integer(Object v)
    {
        if (v == null)
        {
            return null;
        }
        if (v instanceof Number)
        {
            return ((Number) v).intValue();
        }
        try
        {
            return Integer.valueOf(String.valueOf(v).trim());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    /**
     * JSON 字符串转 Map：空/非法一律返回空 Map（调用方不用判空）
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> toMap(String json)
    {
        if (StringUtils.isEmpty(json))
        {
            return new java.util.LinkedHashMap<>();
        }
        try
        {
            Object v = JSON.parse(json);
            if (v instanceof Map)
            {
                return (Map<String, Object>) v;
            }
        }
        catch (Exception ignored)
        {
        }
        return new java.util.LinkedHashMap<>();
    }

    public static String str(Object value)
    {
        if (value == null)
        {
            return null;
        }
        String s = value.toString().trim();
        return s.isEmpty() ? null : s;
    }

    /**
     * 宽松取整型：支持数字、数字串、布尔（true=1/false=0）
     */
    public static Integer toInt(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof Boolean)
        {
            return ((Boolean) value) ? 1 : 0;
        }
        if (value instanceof Number)
        {
            return ((Number) value).intValue();
        }
        String s = value.toString().trim();
        if (s.isEmpty())
        {
            return null;
        }
        try
        {
            return new BigDecimal(s).intValue();
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /**
     * 宽松取长整型
     */
    public static Long toLong(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof Number)
        {
            return ((Number) value).longValue();
        }
        String s = value.toString().trim();
        if (s.isEmpty())
        {
            return null;
        }
        try
        {
            return new BigDecimal(s).longValue();
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /**
     * 宽松取金额：默认 0
     */
    public static BigDecimal toDecimal(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof BigDecimal)
        {
            return (BigDecimal) value;
        }
        if (value instanceof Number)
        {
            return new BigDecimal(value.toString());
        }
        String s = value.toString().trim();
        if (s.isEmpty())
        {
            return null;
        }
        try
        {
            return new BigDecimal(s);
        }
        catch (Exception e)
        {
            return null;
        }
    }

    /**
     * 宽松取日期：Date 原样返回，其余按 RuoYi 常用格式（yyyy-MM-dd / yyyy-MM-dd HH:mm:ss 等）解析
     */
    public static Date toDate(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof Date)
        {
            return (Date) value;
        }
        if (value instanceof Number)
        {
            return new Date(((Number) value).longValue());
        }
        return DateUtils.parseDate(value.toString());
    }
}
