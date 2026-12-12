package com.ruoyi.lvheng.knowledge.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.ruoyi.lvheng.knowledge.domain.LvLaw;
import com.ruoyi.lvheng.knowledge.domain.LvLawArticle;

/**
 * 法条库 Mapper（只读为主；同步接口用 update 计数）
 */
public interface LvLawMapper {

    @Select("<script>"
            + "SELECT id,name,short_name AS shortName,law_type AS lawType,status,doc_no AS docNo,retired_law AS retiredLaw,"
            + "replace_by AS replaceBy,effective_date AS effectiveDate,article_count AS articleCount,source,remark "
            + "FROM lv_law "
            + "<where>"
            + "  <if test=\"q != null and q != ''\"> AND (name LIKE CONCAT('%',#{q},'%') OR short_name LIKE CONCAT('%',#{q},'%')) </if>"
            + "  <if test=\"status != null and status != ''\"> AND status = #{status} </if>"
            + "  <if test=\"lawType != null and lawType != ''\"> AND law_type = #{lawType} </if>"
            + "</where>"
            + " ORDER BY (article_count IS NULL), article_count DESC, id ASC"
            + "</script>")
    List<LvLaw> selectLawList(@Param("q") String q, @Param("status") String status, @Param("lawType") String lawType);

    @Select("SELECT id,name,short_name AS shortName,law_type AS lawType,status,doc_no AS docNo,retired_law AS retiredLaw,"
            + "replace_by AS replaceBy,effective_date AS effectiveDate,article_count AS articleCount,source,remark "
            + "FROM lv_law WHERE id = #{id}")
    LvLaw selectLawById(@Param("id") Long id);

    @Select("<script>"
            + "SELECT id FROM lv_law WHERE (name = #{name} OR short_name = #{name}) "
            + "ORDER BY (status='in_force') DESC, article_count DESC LIMIT 1"
            + "</script>")
    Long selectLawIdByName(@Param("name") String name);

    @Select("<script>"
            + "SELECT id,name,short_name AS shortName,status,article_count AS articleCount FROM lv_law "
            + "WHERE (name LIKE CONCAT('%',#{name},'%') OR short_name LIKE CONCAT('%',#{name},'%')) "
            + "ORDER BY (status='in_force') DESC, article_count DESC LIMIT 20"
            + "</script>")
    List<LvLaw> searchLawByName(@Param("name") String name);

    @Select("<script>"
            + "SELECT a.id,a.law_id AS lawId,a.no,a.content,l.name AS lawName,l.short_name AS lawShort "
            + "FROM lv_law_article a JOIN lv_law l ON l.id = a.law_id "
            + "WHERE a.law_id = #{lawId} "
            + "<if test=\"no != null and no != ''\"> AND a.no = #{no} </if>"
            + " ORDER BY CAST(a.no AS UNSIGNED), a.id"
            + "</script>")
    List<LvLawArticle> selectArticlesByLaw(@Param("lawId") Long lawId, @Param("no") String no);

    @Select("SELECT a.id,a.law_id AS lawId,a.no,a.content,l.name AS lawName,l.short_name AS lawShort "
            + "FROM lv_law_article a JOIN lv_law l ON l.id = a.law_id WHERE a.id = #{id}")
    LvLawArticle selectArticleById(@Param("id") Long id);

    @Select("SELECT a.id,a.law_id AS lawId,a.no,a.content,l.name AS lawName,l.short_name AS lawShort "
            + "FROM lv_law_article a JOIN lv_law l ON l.id = a.law_id "
            + "WHERE a.law_id = #{lawId} AND a.no = #{no} LIMIT 1")
    LvLawArticle selectArticleByLawNo(@Param("lawId") Long lawId, @Param("no") String no);

    @Select("SELECT a.id,a.law_id AS lawId,a.no,a.content,l.name AS lawName,l.short_name AS lawShort "
            + "FROM lv_law_article a JOIN lv_law l ON l.id = a.law_id "
            + "WHERE MATCH(a.content) AGAINST (#{q} IN NATURAL LANGUAGE MODE) "
            + "LIMIT #{limit}")
    List<LvLawArticle> searchArticles(@Param("q") String q, @Param("limit") int limit);

    @Select("<script>"
            + "SELECT a.id,a.law_id AS lawId,a.no,a.content,l.name AS lawName,l.short_name AS lawShort "
            + "FROM lv_law_article a JOIN lv_law l ON l.id = a.law_id "
            + "WHERE MATCH(a.content) AGAINST (#{q} IN NATURAL LANGUAGE MODE) "
            + "<if test=\"lawId != null\"> AND a.law_id = #{lawId} </if>"
            + "</script>")
    List<LvLawArticle> searchArticlesByLaw(@Param("q") String q, @Param("lawId") Long lawId);

    @Select("SELECT COUNT(*) FROM lv_law WHERE status = #{status}")
    long countLawByStatus(@Param("status") String status);

    @Select("SELECT COUNT(*) FROM lv_law_article")
    long countArticles();

    @Update("UPDATE lv_law SET article_count = (SELECT COUNT(*) FROM lv_law_article WHERE law_id = lv_law.id) WHERE 1=1")
    int refreshArticleCount();
}
