package com.ruoyi.lvheng.cases.mapper;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.cases.domain.LvClient;

/**
 * 客户档案 Mapper（注意：列清单只能用普通字符串拼接，文本块会裁掉行尾空格生成 SELECTid）
 *
 * @author lvheng
 */
public interface LvClientMapper
{
    String COLS = "c.id AS id, c.name AS name, c.short_name AS shortName, c.client_type AS clientType, "
            + "c.credit_code AS creditCode, c.legal_person AS legalPerson, c.contact AS contact, c.phone AS phone, "
            + "c.email AS email, c.address AS address, c.level AS level, c.source AS source, c.owner_id AS ownerId, "
            + "c.owner_name AS ownerName, c.dept_name AS deptName, c.tags AS tags, c.status AS status, c.note AS note, "
            + "c.create_by AS createBy, c.create_time AS createTime, c.update_by AS updateBy, c.update_time AS updateTime";

    @Select("<script>SELECT " + COLS + ", "
            + "(SELECT COUNT(*) FROM lv_case k WHERE k.client_id = c.id) AS caseCount "
            + "FROM lv_client c WHERE c.del_flag = '0'"
            + "<if test=\"keyword != null and keyword != ''\"> AND (c.name LIKE CONCAT('%', #{keyword}, '%')"
            + " OR c.short_name LIKE CONCAT('%', #{keyword}, '%') OR c.contact LIKE CONCAT('%', #{keyword}, '%')"
            + " OR c.phone LIKE CONCAT('%', #{keyword}, '%'))</if>"
            + "<if test=\"clientType != null and clientType != ''\"> AND c.client_type = #{clientType}</if>"
            + "<if test=\"level != null and level != ''\"> AND c.level = #{level}</if>"
            + "<if test=\"status != null and status != ''\"> AND c.status = #{status}</if>"
            + "<if test=\"ownerId != null\"> AND c.owner_id = #{ownerId}</if>"
            + " ORDER BY c.level ASC, c.id DESC</script>")
    List<LvClient> selectClientList(@Param("keyword") String keyword, @Param("clientType") String clientType,
            @Param("level") String level, @Param("status") String status, @Param("ownerId") Long ownerId);

    @Select("SELECT " + COLS + " FROM lv_client c WHERE c.id = #{id} AND c.del_flag = '0'")
    LvClient selectClientById(@Param("id") Long id);

    @Select("SELECT " + COLS + " FROM lv_client c WHERE c.del_flag = '0' AND c.name = #{name} LIMIT 1")
    LvClient selectClientByName(@Param("name") String name);

    @Insert("INSERT INTO lv_client (name, short_name, client_type, credit_code, legal_person, contact, phone, email, "
            + "address, level, source, owner_id, owner_name, dept_name, tags, status, note, create_by, create_time) "
            + "VALUES (#{name}, #{shortName}, #{clientType}, #{creditCode}, #{legalPerson}, #{contact}, #{phone}, #{email}, "
            + "#{address}, #{level}, #{source}, #{ownerId}, #{ownerName}, #{deptName}, #{tags}, #{status}, #{note}, "
            + "#{createBy}, #{createTime})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertClient(LvClient row);

    @Update("UPDATE lv_client SET name = #{name}, short_name = #{shortName}, client_type = #{clientType}, "
            + "credit_code = #{creditCode}, legal_person = #{legalPerson}, contact = #{contact}, phone = #{phone}, "
            + "email = #{email}, address = #{address}, level = #{level}, source = #{source}, owner_id = #{ownerId}, "
            + "owner_name = #{ownerName}, dept_name = #{deptName}, tags = #{tags}, status = #{status}, note = #{note}, "
            + "update_by = #{updateBy}, update_time = #{updateTime} WHERE id = #{id}")
    int updateClient(LvClient row);

    @Update("UPDATE lv_client SET del_flag = '2', update_by = #{updateBy}, update_time = #{updateTime} WHERE id = #{id}")
    int deleteClient(@Param("id") Long id, @Param("updateBy") String updateBy, @Param("updateTime") Date updateTime);

    @Select("SELECT COUNT(*) FROM lv_client WHERE del_flag = '0'")
    int countClients();

    @Select("SELECT client_type AS clientType, COUNT(*) AS total FROM lv_client WHERE del_flag = '0' GROUP BY client_type")
    List<Map<String, Object>> countByType();

    @Select("SELECT level AS level, COUNT(*) AS total FROM lv_client WHERE del_flag = '0' GROUP BY level")
    List<Map<String, Object>> countByLevel();

    @Select("""
            SELECT k.id AS id, k.name AS name, k.party AS party, k.case_type AS caseType, k.status AS status,
                   k.create_time AS createTime
            FROM lv_case k WHERE k.client_id = #{clientId}
            ORDER BY k.create_time DESC, k.id DESC
            """)
    List<Map<String, Object>> selectCasesByClient(@Param("clientId") Long clientId);
}
