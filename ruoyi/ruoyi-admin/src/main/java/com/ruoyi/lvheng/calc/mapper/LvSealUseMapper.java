package com.ruoyi.lvheng.calc.mapper;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.calc.domain.LvSealUse;

/**
 * 用印台账 Mapper
 *
 * @author lvheng
 */
public interface LvSealUseMapper
{
    /** 查询列（注意：文本块会裁掉行尾空格，这里只能用普通字符串拼接，否则会出现 SELECTid 这种语法错误） */
    String COLS = "id AS id, approval_id AS approvalId, seal_type AS sealType, doc_name AS docName, "
            + "copies AS copies, use_date AS useDate, case_ref AS caseRef, reason AS reason, "
            + "applicant_id AS applicantId, applicant AS applicant, dept_name AS deptName, status AS status, "
            + "create_by AS createBy, create_time AS createTime, update_by AS updateBy, update_time AS updateTime";

    @Insert("INSERT INTO lv_seal_use (approval_id, seal_type, doc_name, copies, use_date, case_ref, reason, "
            + "applicant_id, applicant, dept_name, status, create_by, create_time) "
            + "VALUES (#{approvalId}, #{sealType}, #{docName}, #{copies}, #{useDate}, #{caseRef}, #{reason}, "
            + "#{applicantId}, #{applicant}, #{deptName}, #{status}, #{createBy}, #{createTime})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertSealUse(LvSealUse row);

    @Select("<script>SELECT " + COLS + " FROM lv_seal_use"
            + "<where>"
            + "del_flag = '0'"
            + "<if test=\"sealType != null and sealType != ''\"> AND seal_type = #{sealType}</if>"
            + "<if test=\"keyword != null and keyword != ''\"> AND (doc_name LIKE CONCAT('%', #{keyword}, '%')"
            + " OR applicant LIKE CONCAT('%', #{keyword}, '%') OR case_ref LIKE CONCAT('%', #{keyword}, '%'))</if>"
            + "</where>"
            + " ORDER BY id DESC</script>")
    List<LvSealUse> selectSealList(@Param("sealType") String sealType, @Param("keyword") String keyword);

    @Select("SELECT " + COLS + " FROM lv_seal_use WHERE id = #{id} AND del_flag = '0'")
    LvSealUse selectSealById(@Param("id") Long id);

    @Update("UPDATE lv_seal_use SET status = #{status}, update_by = #{updateBy}, update_time = #{updateTime} WHERE id = #{id}")
    int updateStatus(@Param("id") Long id, @Param("status") String status,
            @Param("updateBy") String updateBy, @Param("updateTime") Date updateTime);

    @Update("UPDATE lv_seal_use SET del_flag = '1' WHERE id = #{id} AND del_flag = '0'")
    int deleteSealUse(@Param("id") Long id);

    @Select("SELECT seal_type AS sealType, COUNT(*) AS total FROM lv_seal_use WHERE status = 'used' AND del_flag = '0' GROUP BY seal_type ORDER BY total DESC")
    List<Map<String, Object>> selectByType();

    @Select("SELECT COUNT(*) FROM lv_seal_use WHERE status = 'used' AND del_flag = '0'")
    int countUsed();
}
