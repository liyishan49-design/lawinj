package com.ruoyi.lvheng.cases.mapper;

import java.util.List;
import java.util.Map;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 证据链 / 案卷材料 / 财务流水 Mapper（阶段 1 新增，对应 V1__02_evidence.sql）。
 *
 * 数据载体统一用 Map：证据字段多且大量可空，用 Map 传递可以避免为每种前端写法维护一个 POJO。
 * 列名到前端字段的别名在 EVIDENCE_COLS 等常量里集中维护。
 *
 * @author lvheng
 */
public interface LvEvidenceMapper
{
    String EVIDENCE_COLS = """
            e.id, e.case_id AS caseId, e.side, e.seq, e.name, e.kind,
            e.purpose, e.cross_exam AS crossExam,
            e.cross_exam_real AS crossExamReal, e.cross_exam_legal AS crossExamLegal,
            e.cross_exam_relevance AS crossExamRelevance,
            e.pages, e.original, e.deficiency, e.verified,
            e.doc_id AS docId, e.page_no AS pageNo, e.bbox,
            e.create_by AS createBy, e.create_time AS createTime, e.update_time AS updateTime,
            d.name AS docName, d.pages_count AS docPages
            """;

    String DOC_COLS = """
            d.id, d.case_id AS caseId, d.name, d.stored_path AS storedPath, d.ext, d.size,
            d.kind, d.pages_count AS pagesCount, d.ocr_status AS ocrStatus, d.note, d.hash,
            d.create_by AS createBy, d.create_time AS createTime
            """;

    // ---------------------------------------------------------------- 案件上下文

    /** 案件概要：证据缺口分析、精算、文书生成都要读的案件事实 */
    @Select("""
            SELECT id, name, case_no AS caseNo, case_type_code AS caseTypeCode, case_type AS caseType,
                   case_category AS caseCategory, amount, facts, party, court, stage, status,
                   hearing_date AS hearingDate, filing_date AS filingDate, note
              FROM lv_case WHERE id = #{caseId} AND del_flag = '0'
            """)
    Map<String, Object> selectCaseContext(@Param("caseId") Long caseId);

    /** 案件当事人（生成文书时用于当事人栏） */
    @Select("""
            SELECT id, name, role, party_kind AS partyKind, id_code AS idNo, phone, note, level, sort_no AS sortNo
              FROM lv_case_party WHERE case_id = #{caseId} ORDER BY sort_no ASC, id ASC
            """)
    List<Map<String, Object>> selectCaseParties(@Param("caseId") Long caseId);

    // ---------------------------------------------------------------- 证据

    @Select("<script>" + """
            SELECT
            """ + EVIDENCE_COLS + """
            FROM lv_evidence e
            LEFT JOIN lv_evidence_doc d ON d.id = e.doc_id
            WHERE e.del_flag = '0' AND e.case_id = #{caseId}
            <if test="side != null and side != ''"> AND e.side = #{side} </if>
            <if test="verified != null"> AND e.verified = #{verified} </if>
            <if test="keyword != null and keyword != ''">
              AND (e.name LIKE CONCAT('%', #{keyword}, '%')
                OR e.purpose LIKE CONCAT('%', #{keyword}, '%')
                OR e.kind LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY COALESCE(e.seq, 9999) ASC, e.id ASC
            </script>""")
    List<Map<String, Object>> selectEvidence(@Param("caseId") Long caseId, @Param("side") String side,
            @Param("keyword") String keyword, @Param("verified") Integer verified);

    @Select("""
            SELECT
            """ + EVIDENCE_COLS + """
            FROM lv_evidence e
            LEFT JOIN lv_evidence_doc d ON d.id = e.doc_id
            WHERE e.id = #{id} AND e.del_flag = '0'
            """)
    Map<String, Object> selectEvidenceById(@Param("id") Long id);

    @Select("SELECT COALESCE(MAX(seq), 0) FROM lv_evidence WHERE case_id = #{caseId} AND del_flag = '0'")
    Integer selectMaxSeq(@Param("caseId") Long caseId);

    @Insert("""
            INSERT INTO lv_evidence
              (case_id, side, seq, name, kind, purpose, cross_exam, cross_exam_real,
               cross_exam_legal, cross_exam_relevance, pages, original, deficiency, verified,
               doc_id, page_no, bbox, create_by, create_time, del_flag, org_id)
            VALUES
              (#{caseId}, COALESCE(#{side}, 'our'), #{seq}, #{name}, COALESCE(#{kind}, '书证'),
               #{purpose}, #{crossExam}, #{crossExamReal}, #{crossExamLegal}, #{crossExamRelevance},
               #{pages}, #{original}, #{deficiency}, COALESCE(#{verified}, 0),
               #{docId}, #{pageNo}, #{bbox}, #{createBy}, NOW(), '0', COALESCE(#{orgId}, 0))
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertEvidence(Map<String, Object> evidence);

    @Update("""
            <script>
            UPDATE lv_evidence
            SET update_time = NOW()
            <if test="side != null"> , side = #{side} </if>
            <if test="seq != null"> , seq = #{seq} </if>
            <if test="name != null"> , name = #{name} </if>
            <if test="kind != null"> , kind = #{kind} </if>
            <if test="purpose != null"> , purpose = #{purpose} </if>
            <if test="crossExam != null"> , cross_exam = #{crossExam} </if>
            <if test="crossExamReal != null"> , cross_exam_real = #{crossExamReal} </if>
            <if test="crossExamLegal != null"> , cross_exam_legal = #{crossExamLegal} </if>
            <if test="crossExamRelevance != null"> , cross_exam_relevance = #{crossExamRelevance} </if>
            <if test="pages != null"> , pages = #{pages} </if>
            <if test="original != null"> , original = #{original} </if>
            <if test="deficiency != null"> , deficiency = #{deficiency} </if>
            <if test="verified != null"> , verified = #{verified} </if>
            <if test="docId != null"> , doc_id = #{docId} </if>
            <if test="pageNo != null"> , page_no = #{pageNo} </if>
            <if test="bbox != null"> , bbox = #{bbox} </if>
            WHERE id = #{id} AND del_flag = '0'
            </script>""")
    int updateEvidence(Map<String, Object> evidence);

    @Update("""
            <script>
            UPDATE lv_evidence SET del_flag = '1', update_time = NOW()
             WHERE id IN <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>""")
    int deleteEvidence(@Param("ids") List<Long> ids);

    @Update("UPDATE lv_evidence SET verified = #{verified}, update_time = NOW() WHERE id = #{id} AND del_flag = '0'")
    int updateVerified(@Param("id") Long id, @Param("verified") Integer verified);

    @Update("UPDATE lv_evidence SET seq = #{seq}, update_time = NOW() WHERE id = #{id} AND del_flag = '0'")
    int updateSeq(@Param("id") Long id, @Param("seq") Integer seq);

    /** 证据缺口分析用的轻量列表 */
    @Select("""
            SELECT id, name, kind, purpose, verified, doc_id AS docId, cross_exam AS crossExam
              FROM lv_evidence WHERE case_id = #{caseId} AND del_flag = '0' ORDER BY COALESCE(seq, 9999), id
            """)
    List<Map<String, Object>> selectEvidenceBrief(@Param("caseId") Long caseId);

    // ---------------------------------------------------------------- 案卷材料

    @Select("<script>" + """
            SELECT
            """ + DOC_COLS + """
            FROM lv_evidence_doc d
            WHERE d.del_flag = '0' AND d.case_id = #{caseId}
            <if test="keyword != null and keyword != ''">
              AND (d.name LIKE CONCAT('%', #{keyword}, '%') OR d.kind LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            ORDER BY d.id DESC
            </script>""")
    List<Map<String, Object>> selectDocs(@Param("caseId") Long caseId, @Param("keyword") String keyword);

    @Select("SELECT " + DOC_COLS + " FROM lv_evidence_doc d WHERE d.id = #{id} AND d.del_flag = '0'")
    Map<String, Object> selectDocById(@Param("id") Long id);

    /** 同一案件同一 sha256 视为重复导入 */
    @Select("""
            SELECT id FROM lv_evidence_doc
             WHERE case_id = #{caseId} AND hash = #{hash} AND del_flag = '0' LIMIT 1
            """)
    Long selectDocIdByHash(@Param("caseId") Long caseId, @Param("hash") String hash);

    @Insert("""
            INSERT INTO lv_evidence_doc
              (case_id, name, stored_path, ext, size, kind, pages_count, ocr_status, note, hash,
               create_by, create_time, del_flag, org_id)
            VALUES
              (#{caseId}, #{name}, #{storedPath}, #{ext}, #{size}, #{kind}, COALESCE(#{pagesCount}, 0),
               COALESCE(#{ocrStatus}, 'none'), #{note}, #{hash}, #{createBy}, NOW(), '0', COALESCE(#{orgId}, 0))
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertDoc(Map<String, Object> doc);

    @Update("""
            <script>
            UPDATE lv_evidence_doc SET del_flag = '1'
             WHERE id IN <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
            </script>""")
    int deleteDocs(@Param("ids") List<Long> ids);

    @Select("""
            SELECT id, doc_id AS docId, page_no AS pageNo, image_path AS imagePath, width, height, ocr,
                   CHAR_LENGTH(COALESCE(text, '')) AS textLength, LEFT(COALESCE(text, ''), 200) AS textPreview
              FROM lv_evidence_page WHERE doc_id = #{docId} ORDER BY page_no ASC
            """)
    List<Map<String, Object>> selectPages(@Param("docId") Long docId);

    @Insert("""
            INSERT INTO lv_evidence_page (doc_id, page_no, image_path, text, width, height, words, ocr)
            VALUES (#{docId}, #{pageNo}, #{imagePath}, #{text}, #{width}, #{height}, #{words}, #{ocr})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insertPage(Map<String, Object> page);

    @Update("UPDATE lv_evidence_doc SET ocr_status = #{status}, pages_count = #{pagesCount} WHERE id = #{id}")
    int updateDocOcr(@Param("id") Long id, @Param("status") String status, @Param("pagesCount") Integer pagesCount);

    @Delete("DELETE FROM lv_evidence_page WHERE doc_id = #{docId}")
    int deletePagesByDoc(@Param("docId") Long docId);

    // ---------------------------------------------------------------- 财务流水

    @Select("""
            SELECT id, case_id AS caseId, doc_id AS docId, tx_date AS txDate, amount, direction,
                   counterparty, summary, balance
              FROM lv_finance_tx WHERE case_id = #{caseId}
             ORDER BY tx_date ASC, id ASC
            """)
    List<Map<String, Object>> selectFinance(@Param("caseId") Long caseId);
}
