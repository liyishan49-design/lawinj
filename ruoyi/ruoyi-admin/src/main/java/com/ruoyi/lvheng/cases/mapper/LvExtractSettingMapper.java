package com.ruoyi.lvheng.cases.mapper;

import java.util.List;
import java.util.Map;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 「AI 智能提取案件材料」配置读写（lv_extract_setting）。
 */
@Mapper
public interface LvExtractSettingMapper
{
    @Select("SELECT k, v FROM lv_extract_setting")
    List<Map<String, Object>> selectAll();

    @Select("SELECT v FROM lv_extract_setting WHERE k = #{k}")
    String selectValue(@Param("k") String k);

    @Insert("""
            INSERT INTO lv_extract_setting (k, v, update_time)
            VALUES (#{k}, #{v}, NOW())
            ON DUPLICATE KEY UPDATE v = VALUES(v), update_time = NOW()
            """)
    int upsert(@Param("k") String k, @Param("v") String v);
}
