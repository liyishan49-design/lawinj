package com.ruoyi.lvheng.cases.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.cases.domain.LvCase;

/**
 * 案件主档 Mapper。
 * userId 为空表示当前登录人可见全部案件（超级管理员，或数据范围为「全部」的角色）。
 *
 * @author lvheng
 */
public interface LvCaseMapper
{
    String CASE_COLS = """
            c.id, c.user_id AS userId, c.name, c.case_type AS caseType,
            c.case_category AS caseCategory, c.case_subtype AS caseSubtype,
            c.case_subtype_path AS caseSubtypePath, c.case_type_custom AS caseTypeCustom,
            c.client_id AS clientId, cl.name AS clientName,
            c.lawyer_id AS lawyerId, lu.nick_name AS lawyerName,
            c.court, c.status, c.note,
            c.case_no AS caseNo, c.case_type_code AS caseTypeCode, c.amount,
            c.stage, c.hearing_date AS hearingDate,
            c.create_by AS createBy, c.create_time AS createTime, c.update_by AS updateBy,
            c.update_time AS updateTime, c.remark
            """;

    @Select("<script>" + """
            SELECT
            """ + CASE_COLS + """
            ,
            COALESCE(
                (SELECT GROUP_CONCAT(p.name ORDER BY p.sort_no ASC, p.id ASC SEPARATOR '、')
                   FROM lv_case_party p
                  WHERE p.case_id = c.id AND p.name IS NOT NULL AND p.name &lt;&gt; ''),
                NULLIF(c.party, '')
            ) AS party
            FROM lv_case c
            LEFT JOIN lv_client cl ON cl.id = c.client_id
            LEFT JOIN sys_user lu ON lu.user_id = c.lawyer_id
            WHERE c.del_flag = '0'
              <if test="userId != null"> AND c.user_id = #{userId} </if>
              <if test="name != null and name != ''"> AND (c.name LIKE CONCAT('%',#{name},'%') OR c.party LIKE CONCAT('%',#{name},'%')
                OR EXISTS (SELECT 1 FROM lv_case_party pn WHERE pn.case_id = c.id AND pn.name LIKE CONCAT('%',#{name},'%')))</if>
              <if test="caseType != null and caseType != ''"> AND c.case_type = #{caseType} </if>
              <if test="caseCategory != null and caseCategory != ''">
                AND (
                  c.case_category = #{caseCategory}
                  <if test="caseCategory == '民事'">
                    OR ((c.case_category IS NULL OR c.case_category = '') AND c.case_type IN
                        ('general','sale','lease','service','labor','loan','construction','guarantee','tort'))
                  </if>
                )
              </if>
              <if test="status != null and status != ''"> AND c.status = #{status} </if>
              <if test="clientId != null"> AND c.client_id = #{clientId} </if>
              <if test="lawyerId != null"> AND c.lawyer_id = #{lawyerId} </if>
            ORDER BY c.create_time DESC, c.id DESC
            </script>""")
    List<LvCase> selectCaseList(@Param("userId") Long userId, @Param("name") String name,
            @Param("caseType") String caseType, @Param("caseCategory") String caseCategory,
            @Param("status") String status, @Param("clientId") Long clientId,
            @Param("lawyerId") Long lawyerId);

    @Select("<script>" + """
            SELECT
            """ + CASE_COLS + """
            , c.party AS party
            FROM lv_case c
            LEFT JOIN lv_client cl ON cl.id = c.client_id
            LEFT JOIN sys_user lu ON lu.user_id = c.lawyer_id
            WHERE c.id = #{id} AND c.del_flag = '0'
              <if test="userId != null"> AND c.user_id = #{userId} </if>
            </script>""")
    LvCase selectCaseById(@Param("id") Long id, @Param("userId") Long userId);

    /** 利益冲突检索：可见范围内案件名、当事人摘要或当事人行命中 */
    @Select("<script>" + """
            SELECT
            """ + CASE_COLS + """
            , c.party AS party
            FROM lv_case c
            LEFT JOIN lv_client cl ON cl.id = c.client_id
            LEFT JOIN sys_user lu ON lu.user_id = c.lawyer_id
            WHERE c.del_flag = '0'
              <if test="userId != null"> AND c.user_id = #{userId} </if>
              AND (c.name LIKE CONCAT('%',#{party},'%') OR c.party LIKE CONCAT('%',#{party},'%')
                OR EXISTS (SELECT 1 FROM lv_case_party p WHERE p.case_id = c.id AND p.name LIKE CONCAT('%',#{party},'%')))
            ORDER BY c.create_time DESC, c.id DESC
            </script>""")
    List<LvCase> selectConflictCases(@Param("userId") Long userId, @Param("party") String party);

    @Insert("""
            INSERT INTO lv_case
                (user_id, name, case_type, case_category, case_subtype, case_subtype_path, case_type_custom,
                 client_id, lawyer_id, party, court, status, note, create_by, create_time, update_by, update_time, remark,
                 case_no, case_type_code, amount, facts, stage, hearing_date, filing_date, source)
            VALUES
                (#{userId}, #{name}, #{caseType}, #{caseCategory}, #{caseSubtype}, #{caseSubtypePath}, #{caseTypeCustom},
                 #{clientId}, #{lawyerId}, #{party}, #{court}, #{status}, #{note}, #{createBy}, #{createTime},
                 #{updateBy}, #{updateTime}, #{remark},
                 #{caseNo}, #{caseTypeCode}, #{amount}, #{facts}, #{stage}, #{hearingDate}, #{filingDate}, #{source})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertCase(LvCase lvCase);

    @Update("<script>" + """
            UPDATE lv_case
            <set>
                <if test="name != null">name = #{name},</if>
                <if test="caseType != null">case_type = #{caseType},</if>
                case_category = #{caseCategory},
                case_subtype = #{caseSubtype},
                case_subtype_path = #{caseSubtypePath},
                case_type_custom = #{caseTypeCustom},
                lawyer_id = #{lawyerId},
                <if test="party != null">party = #{party},</if>
                <if test="court != null">court = #{court},</if>
                <if test="status != null">status = #{status},</if>
                <if test="note != null">note = #{note},</if>
                <if test="remark != null">remark = #{remark},</if>
                <if test="caseNo != null">case_no = #{caseNo},</if>
                <if test="caseTypeCode != null">case_type_code = #{caseTypeCode},</if>
                <if test="amount != null">amount = #{amount},</if>
                <if test="facts != null">facts = #{facts},</if>
                <if test="stage != null">stage = #{stage},</if>
                <if test="hearingDate != null">hearing_date = #{hearingDate},</if>
                <if test="filingDate != null">filing_date = #{filingDate},</if>
                update_by = #{updateBy}, update_time = #{updateTime}
            </set>
            WHERE id = #{id}
              <if test="userId != null"> AND user_id = #{userId} </if>
            </script>""")
    int updateCase(LvCase lvCase);

    @Update("<script>" + """
            UPDATE lv_case SET del_flag = '1'
            WHERE id = #{id} AND del_flag = '0'
              <if test="userId != null"> AND user_id = #{userId} </if>
            </script>""")
    int deleteCase(@Param("id") Long id, @Param("userId") Long userId);

    /** 在职用户，供「负责律师」下拉。不走系统用户管理权限。 */
    @Select("""
            SELECT u.user_id AS userId, u.nick_name AS nickName, u.user_name AS userName
            FROM sys_user u
            WHERE u.del_flag = '0' AND u.status = '0'
            ORDER BY u.user_id ASC
            """)
    List<Map<String, Object>> selectActiveUsers();
}
