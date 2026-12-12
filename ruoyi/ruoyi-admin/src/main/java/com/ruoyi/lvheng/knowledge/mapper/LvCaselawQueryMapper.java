package com.ruoyi.lvheng.knowledge.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.ruoyi.lvheng.knowledge.domain.LvCaselawQuery;

/**
 * 类案检索记录 Mapper
 *
 * @author lvheng
 */
public interface LvCaselawQueryMapper
{
    @Insert("""
            INSERT INTO lv_caselaw_query
                (user_id,case_type,keywords,facets,result,create_by,create_time,remark)
            VALUES
                (#{userId},#{caseType},#{keywords},#{facets},#{result},#{createBy},#{createTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertQuery(LvCaselawQuery query);

    @Select("<script>" + """
            SELECT q.id,q.user_id AS userId,q.case_type AS caseType,q.keywords,q.facets,q.result,
                   q.create_by AS createBy,q.create_time AS createTime,q.remark
            FROM lv_caselaw_query q
            WHERE q.user_id = #{userId}
              AND q.del_flag = '0'
              <if test="caseType != null and caseType != ''"> AND q.case_type = #{caseType} </if>
              <if test="keywords != null and keywords != ''"> AND q.keywords LIKE CONCAT('%',#{keywords},'%') </if>
            ORDER BY q.create_time DESC, q.id DESC
            </script>""")
    List<LvCaselawQuery> selectQueryList(@Param("userId") Long userId, @Param("caseType") String caseType,
            @Param("keywords") String keywords);
}
