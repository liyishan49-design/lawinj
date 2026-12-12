package com.ruoyi.lvheng.cases.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 劳动/工伤案件档案 Mapper（对应 lv_case_labor，源自律诚 cases 表的 labor 字段）。
 *
 * 一个案件一条档案（case_id 唯一），精算与文书生成都以它为输入。
 *
 * @author lvheng
 */
public interface LvLaborMapper
{
    String LABOR_COLS = """
            l.id, l.case_id AS caseId, l.region,
            l.worker_name AS workerName, l.worker_id_no AS workerIdNo, l.worker_phone AS workerPhone,
            l.worker_address AS workerAddress, l.employer_name AS employerName,
            l.employer_credit_code AS employerCreditCode, l.employer_legal_rep AS employerLegalRep,
            l.employer_phone AS employerPhone, l.employer_address AS employerAddress,
            l.position, l.entry_date AS entryDate, l.leave_date AS leaveDate, l.wage_monthly AS wageMonthly,
            l.social_avg_wage AS socialAvgWage, l.injury_date AS injuryDate,
            l.disability_level AS disabilityLevel, l.medical_fee AS medicalFee,
            l.hospital_days AS hospitalDays, l.nursing_days AS nursingDays,
            l.stop_work_months AS stopWorkMonths, l.transport_fee AS transportFee,
            l.`terminated`, l.insurance_paid AS insurancePaid, l.termination_type AS terminationType,
            l.illegal_termination AS illegalTermination, l.overtime_weekday AS overtimeWeekday,
            l.overtime_weekend AS overtimeWeekend, l.overtime_holiday AS overtimeHoliday,
            l.annual_leave_days AS annualLeaveDays, l.unsigned_months AS unsignedMonths,
            l.arrears_wage AS arrearsWage, l.arbitration_commission AS arbitrationCommission,
            CAST(l.specials AS CHAR) AS specials, l.case_subtype AS caseSubtype, l.lawyer,
            l.notes, l.summary, l.create_time AS createTime, l.update_time AS updateTime
            """;

    @Select("SELECT " + LABOR_COLS + " FROM lv_case_labor l WHERE l.case_id = #{caseId} LIMIT 1")
    Map<String, Object> selectByCase(@Param("caseId") Long caseId);

    @Select("SELECT id FROM lv_case_labor WHERE case_id = #{caseId} LIMIT 1")
    Long selectIdByCase(@Param("caseId") Long caseId);

    @Insert("""
            INSERT INTO lv_case_labor
              (case_id, region, worker_name, worker_id_no, worker_phone, worker_address,
               employer_name, employer_credit_code, employer_legal_rep, employer_phone, employer_address,
               position, entry_date, leave_date, wage_monthly, social_avg_wage, injury_date,
               disability_level, medical_fee, hospital_days, nursing_days, stop_work_months, transport_fee,
               `terminated`, insurance_paid, termination_type, illegal_termination,
               overtime_weekday, overtime_weekend, overtime_holiday, annual_leave_days,
               unsigned_months, arrears_wage, arbitration_commission, specials, case_subtype, lawyer,
               notes, summary, create_time, update_time)
            VALUES
              (#{caseId}, #{region}, #{workerName}, #{workerIdNo}, #{workerPhone}, #{workerAddress},
               #{employerName}, #{employerCreditCode}, #{employerLegalRep}, #{employerPhone}, #{employerAddress},
               #{position}, #{entryDate}, #{leaveDate}, #{wageMonthly}, #{socialAvgWage}, #{injuryDate},
               #{disabilityLevel}, #{medicalFee}, #{hospitalDays}, #{nursingDays}, #{stopWorkMonths}, #{transportFee},
               #{terminated}, #{insurancePaid}, #{terminationType}, #{illegalTermination},
               #{overtimeWeekday}, #{overtimeWeekend}, #{overtimeHoliday}, #{annualLeaveDays},
               #{unsignedMonths}, #{arrearsWage}, #{arbitrationCommission}, #{specials}, #{caseSubtype}, #{lawyer},
               #{notes}, #{summary}, NOW(), NOW())
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertLabor(Map<String, Object> labor);

    @Update("""
            <script>
            UPDATE lv_case_labor SET update_time = NOW()
            <if test="region != null"> , region = #{region} </if>
            <if test="workerName != null"> , worker_name = #{workerName} </if>
            <if test="workerIdNo != null"> , worker_id_no = #{workerIdNo} </if>
            <if test="workerPhone != null"> , worker_phone = #{workerPhone} </if>
            <if test="workerAddress != null"> , worker_address = #{workerAddress} </if>
            <if test="employerName != null"> , employer_name = #{employerName} </if>
            <if test="employerCreditCode != null"> , employer_credit_code = #{employerCreditCode} </if>
            <if test="employerLegalRep != null"> , employer_legal_rep = #{employerLegalRep} </if>
            <if test="employerPhone != null"> , employer_phone = #{employerPhone} </if>
            <if test="employerAddress != null"> , employer_address = #{employerAddress} </if>
            <if test="position != null"> , position = #{position} </if>
            <if test="entryDate != null"> , entry_date = #{entryDate} </if>
            <if test="leaveDate != null"> , leave_date = #{leaveDate} </if>
            <if test="wageMonthly != null"> , wage_monthly = #{wageMonthly} </if>
            <if test="socialAvgWage != null"> , social_avg_wage = #{socialAvgWage} </if>
            <if test="injuryDate != null"> , injury_date = #{injuryDate} </if>
            <if test="disabilityLevel != null"> , disability_level = #{disabilityLevel} </if>
            <if test="medicalFee != null"> , medical_fee = #{medicalFee} </if>
            <if test="hospitalDays != null"> , hospital_days = #{hospitalDays} </if>
            <if test="nursingDays != null"> , nursing_days = #{nursingDays} </if>
            <if test="stopWorkMonths != null"> , stop_work_months = #{stopWorkMonths} </if>
            <if test="transportFee != null"> , transport_fee = #{transportFee} </if>
            <if test="terminated != null"> , `terminated` = #{terminated} </if>
            <if test="insurancePaid != null"> , insurance_paid = #{insurancePaid} </if>
            <if test="terminationType != null"> , termination_type = #{terminationType} </if>
            <if test="illegalTermination != null"> , illegal_termination = #{illegalTermination} </if>
            <if test="overtimeWeekday != null"> , overtime_weekday = #{overtimeWeekday} </if>
            <if test="overtimeWeekend != null"> , overtime_weekend = #{overtimeWeekend} </if>
            <if test="overtimeHoliday != null"> , overtime_holiday = #{overtimeHoliday} </if>
            <if test="annualLeaveDays != null"> , annual_leave_days = #{annualLeaveDays} </if>
            <if test="unsignedMonths != null"> , unsigned_months = #{unsignedMonths} </if>
            <if test="arrearsWage != null"> , arrears_wage = #{arrearsWage} </if>
            <if test="arbitrationCommission != null"> , arbitration_commission = #{arbitrationCommission} </if>
            <if test="specials != null"> , specials = #{specials} </if>
            <if test="caseSubtype != null"> , case_subtype = #{caseSubtype} </if>
            <if test="lawyer != null"> , lawyer = #{lawyer} </if>
            <if test="notes != null"> , notes = #{notes} </if>
            <if test="summary != null"> , summary = #{summary} </if>
            WHERE case_id = #{caseId}
            </script>""")
    int updateLabor(Map<String, Object> labor);

    /** 全部已建档案的案件（精算工作台左侧清单） */
    @Select("""
            SELECT l.case_id AS caseId, c.name AS caseName, c.case_no AS caseNo, l.region,
                   l.worker_name AS workerName, l.employer_name AS employerName, l.disability_level AS disabilityLevel,
                   l.wage_monthly AS wageMonthly
              FROM lv_case_labor l JOIN lv_case c ON c.id = l.case_id AND c.del_flag = '0'
             ORDER BY l.update_time DESC
            """)
    List<Map<String, Object>> selectProfiles();
}
