package com.ruoyi.lvheng.cases.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.ruoyi.lvheng.cases.domain.LvCaseParty;

/**
 * 案件当事人
 */
public interface LvCasePartyMapper
{
    @Select("""
            SELECT id, case_id AS caseId, role, name, party_kind AS partyKind, phone, id_code AS idCode,
                   note, level, client_id AS clientId, sort_no AS sortNo, create_time AS createTime
            FROM lv_case_party
            WHERE case_id = #{caseId}
            ORDER BY sort_no ASC, id ASC
            """)
    List<LvCaseParty> selectByCaseId(@Param("caseId") Long caseId);

    @Insert("""
            INSERT INTO lv_case_party
                (case_id, role, name, party_kind, phone, id_code, note, level, client_id, sort_no, create_time)
            VALUES
                (#{caseId}, #{role}, #{name}, #{partyKind}, #{phone}, #{idCode}, #{note}, #{level},
                 #{clientId}, #{sortNo}, #{createTime})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertParty(LvCaseParty party);

    @Delete("DELETE FROM lv_case_party WHERE case_id = #{caseId}")
    int deleteByCaseId(@Param("caseId") Long caseId);
}
