package com.ruoyi.lvheng.knowledge.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.knowledge.domain.LvVersionCompare;

/**
 * 版本对比记录 Mapper
 *
 * @author lvheng
 */
public interface LvVersionCompareMapper
{
    @Insert("""
            INSERT INTO lv_version_compare
                (user_id,contract_id,old_content,new_content,diff,score_old,score_new,create_by,create_time,remark)
            VALUES
                (#{userId},#{contractId},#{oldContent},#{newContent},#{diff},#{scoreOld},#{scoreNew},
                 #{createBy},#{createTime},#{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertCompare(LvVersionCompare compare);

    @Select("SELECT v.id, v.user_id AS userId, v.contract_id AS contractId, "
            + "v.score_old AS scoreOld, v.score_new AS scoreNew, "
            + "v.create_by AS createBy, v.create_time AS createTime, v.remark "
            + "FROM lv_version_compare v "
            + "WHERE v.user_id = #{userId} AND v.del_flag = '0' "
            + "ORDER BY v.create_time DESC, v.id DESC")
    List<LvVersionCompare> selectCompareList(@Param("userId") Long userId);

    /** 软删除本人的一条留档。不是本人的记录影响行数为 0。 */
    @Update("UPDATE lv_version_compare SET del_flag = '1' "
            + "WHERE id = #{id} AND user_id = #{userId} AND del_flag = '0'")
    int deleteCompare(@Param("id") Long id, @Param("userId") Long userId);
}
