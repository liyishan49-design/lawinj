package com.ruoyi.lvheng.calc.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvApprovalType;

/**
 * 审批类型 Mapper
 *
 * @author lvheng
 */
public interface LvApprovalTypeMapper
{
    @Select("<script>" + """
            SELECT t.id,t.code,t.name,t.group_code AS groupCode,t.form_schema AS formSchema,
                   t.flow_schema AS flowSchema,t.enabled,t.builtin,t.remark,
                   t.create_by AS createBy,t.create_time AS createTime,t.update_by AS updateBy,t.update_time AS updateTime
            FROM lv_approval_type t
            <where>
                <if test="groupCode != null and groupCode != ''"> AND t.group_code = #{groupCode} </if>
                <if test="enabled != null"> AND t.enabled = #{enabled} </if>
            </where>
            ORDER BY FIELD(t.group_code,'biz','hr','fin'), t.id
            </script>""")
    List<LvApprovalType> selectTypeList(@Param("groupCode") String groupCode, @Param("enabled") Integer enabled);

    @Select("""
            SELECT t.id,t.code,t.name,t.group_code AS groupCode,t.form_schema AS formSchema,
                   t.flow_schema AS flowSchema,t.enabled,t.builtin,t.remark,
                   t.create_by AS createBy,t.create_time AS createTime,t.update_by AS updateBy,t.update_time AS updateTime
            FROM lv_approval_type t
            WHERE t.code = #{code}
            """)
    LvApprovalType selectTypeByCode(@Param("code") String code);

    @Insert("""
            INSERT INTO lv_approval_type
                (code,name,group_code,form_schema,flow_schema,enabled,builtin,remark,create_by,create_time)
            VALUES
                (#{code},#{name},#{groupCode},#{formSchema},#{flowSchema},#{enabled},#{builtin},#{remark},
                 #{createBy},#{createTime})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertType(LvApprovalType type);

    @Update("""
            <script>
            UPDATE lv_approval_type
            <set>
                <if test="name != null">name = #{name},</if>
                <if test="groupCode != null">group_code = #{groupCode},</if>
                <if test="formSchema != null">form_schema = #{formSchema},</if>
                <if test="flowSchema != null">flow_schema = #{flowSchema},</if>
                <if test="enabled != null">enabled = #{enabled},</if>
                <if test="remark != null">remark = #{remark},</if>
                update_by = #{updateBy}, update_time = #{updateTime}
            </set>
            WHERE code = #{code}
            </script>
            """)
    int updateType(LvApprovalType type);
}
