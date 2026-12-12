package com.ruoyi.lvheng.cases.controller;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.lvheng.cases.mapper.LvEvidenceMapper;
import com.ruoyi.lvheng.core.service.LvAuditService;
import com.ruoyi.lvheng.core.service.LvOcrService;

/**
 * 案卷材料接口（案件中心）
 *
 * GET    /lv/file/list       材料列表（按导入时间倒序）
 * POST   /lv/file/upload     上传原件（本地存储 + sha256 去重，纯本地不上云）
 * DELETE /lv/file/{ids}      逻辑删除（可批量）
 * GET    /lv/file/{id}/pages 分页/OCR 结果（Python 侧车写入后在此读取）
 * POST   /lv/file/{id}/ocr   调 Python 侧车解析 PDF/图片，逐页文本落 lv_evidence_page
 *
 * @author lvheng
 */
@RestController
@RequestMapping("/lv/file")
public class LvCaseFileController extends BaseController
{
    @Autowired
    private LvEvidenceMapper evidenceMapper;

    @Autowired
    private LvAuditService auditService;

    @Autowired
    private LvOcrService ocrService;

    /** 案卷原件根目录：默认放在安装目录 data/files 下，可被配置覆盖 */
    @Value("${lvheng.file.root:D:/律衡/data/files}")
    private String fileRoot;

    @GetMapping("/list")
    public TableDataInfo list(@RequestParam Long caseId, @RequestParam(required = false) String keyword)
    {
        startPage();
        List<Map<String, Object>> rows = evidenceMapper.selectDocs(caseId, keyword);
        return getDataTable(rows);
    }

    @PostMapping("/upload")
    public AjaxResult upload(@RequestParam("file") MultipartFile file,
            @RequestParam Long caseId,
            @RequestParam(required = false) String kind,
            @RequestParam(required = false) String note)
    {
        if (file == null || file.isEmpty())
        {
            return AjaxResult.error("上传文件为空");
        }
        String original = file.getOriginalFilename() == null ? "unnamed" : file.getOriginalFilename();
        String safeName = original.replaceAll("[\\\\/:*?\"<>|]", "_");
        String ext = "";
        int dot = safeName.lastIndexOf('.');
        if (dot > -1)
        {
            ext = safeName.substring(dot + 1).toLowerCase();
        }
        try (InputStream in = file.getInputStream())
        {
            String hash = sha256(in);
            Long exists = evidenceMapper.selectDocIdByHash(caseId, hash);
            if (exists != null)
            {
                Map<String, Object> dup = evidenceMapper.selectDocById(exists);
                return AjaxResult.success("该文件已导入（按内容 sha256 去重），未重复存储", dup);
            }
            Path dir = Paths.get(fileRoot, "case-" + caseId);
            Files.createDirectories(dir);
            String storedName = UUID.randomUUID().toString().replace("-", "") + "_" + safeName;
            Path target = dir.resolve(storedName);
            try (InputStream copyIn = file.getInputStream())
            {
                Files.copy(copyIn, target, StandardCopyOption.REPLACE_EXISTING);
            }
            Map<String, Object> doc = new LinkedHashMap<>();
            doc.put("caseId", caseId);
            doc.put("name", original);
            doc.put("storedPath", "case-" + caseId + "/" + storedName);
            doc.put("ext", ext);
            doc.put("size", target.toFile().length());
            doc.put("kind", kind == null || kind.isBlank() ? "案卷材料" : kind);
            doc.put("pagesCount", 0);
            doc.put("ocrStatus", "pending");
            doc.put("note", note);
            doc.put("hash", hash);
            doc.put("createBy", getUsername());
            evidenceMapper.insertDoc(doc);
            auditService.audit(getUserId(), "file.upload", "file:" + doc.get("id"), original);
            Map<String, Object> result = new LinkedHashMap<>(doc);
            result.put("absPath", target.toString());
            return AjaxResult.success("上传成功", result);
        }
        catch (IOException e)
        {
            return AjaxResult.error("文件保存失败：" + e.getMessage());
        }
        catch (Exception e)
        {
            return AjaxResult.error("上传处理失败：" + e.getMessage());
        }
    }

    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        if (ids == null || ids.length == 0)
        {
            return AjaxResult.error("请选择要删除的材料");
        }
        List<Long> list = new ArrayList<>();
        for (Long id : ids)
        {
            list.add(id);
        }
        int rows = evidenceMapper.deleteDocs(list);
        auditService.audit(getUserId(), "file.delete", "file:" + list, "删除 " + rows + " 条（仅标记，原件保留）");
        return AjaxResult.success("已删除 " + rows + " 条（原件未删除，可在磁盘找回）");
    }

    @GetMapping("/{id}/pages")
    public AjaxResult pages(@PathVariable Long id)
    {
        Map<String, Object> doc = evidenceMapper.selectDocById(id);
        if (doc == null)
        {
            return AjaxResult.error("材料不存在或已删除");
        }
        List<Map<String, Object>> pages = evidenceMapper.selectPages(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("doc", doc);
        result.put("pages", pages);
        result.put("ocrStatus", doc.get("ocrStatus"));
        return AjaxResult.success(result);
    }

    /**
     * 调用 Python 侧车（RapidOCR + PyMuPDF）解析案卷原件。
     *
     * PDF：先取文字层，文字层不足 30 字的页再渲染 PNG 上 OCR；
     * 图片：整图 OCR。结果逐页写入 lv_evidence_page，并把 lv_evidence_doc.ocr_status 置 done。
     * 侧车未启动时返回可读提示，不影响其他功能。
     */
    @PostMapping("/{id}/ocr")
    public AjaxResult ocr(@PathVariable Long id)
    {
        Map<String, Object> doc = evidenceMapper.selectDocById(id);
        if (doc == null)
        {
            return AjaxResult.error("材料不存在或已删除");
        }
        Object stored = doc.get("storedPath");
        if (stored == null)
        {
            return AjaxResult.error("该材料没有本地原件路径");
        }
        Path source = Paths.get(fileRoot, String.valueOf(stored));
        if (!Files.exists(source))
        {
            return AjaxResult.error("原件不在磁盘上（可能已被移动）：" + source);
        }
        String ext = doc.get("ext") == null ? "" : String.valueOf(doc.get("ext")).toLowerCase();
        Map<String, Object> parsed;
        try
        {
            byte[] bytes = Files.readAllBytes(source);
            if ("pdf".equals(ext))
            {
                parsed = ocrService.parsePdf(bytes, 150, "auto");
            }
            else if (ext.matches("png|jpg|jpeg|webp|bmp|tif|tiff"))
            {
                parsed = ocrService.parseImage(bytes);
            }
            else
            {
                return AjaxResult.error("仅支持 PDF 与图片（png/jpg/webp/bmp/tif）：" + ext);
            }
        }
        catch (IOException e)
        {
            return AjaxResult.error("读取原件失败：" + e.getMessage());
        }
        if (!Boolean.TRUE.equals(parsed.get("ok")))
        {
            evidenceMapper.updateDocOcr(id, "failed", toInt(doc.get("pagesCount")));
            String msg = parsed.get("error") == null ? "解析失败" : String.valueOf(parsed.get("error"));
            return AjaxResult.error(msg);
        }

        List<Map<String, Object>> pages = castPages(parsed.get("pages"));
        evidenceMapper.deletePagesByDoc(id);
        int ocrPages = 0;
        for (Map<String, Object> page : pages)
        {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("docId", id);
            row.put("pageNo", toInt(page.get("pageNo")));
            row.put("imagePath", page.get("imagePath"));
            row.put("text", page.get("text"));
            row.put("width", page.get("width"));
            row.put("height", page.get("height"));
            row.put("words", page.get("words") == null ? null
                    : com.alibaba.fastjson2.JSON.toJSONString(page.get("words")));
            boolean used = Boolean.TRUE.equals(page.get("ocr"));
            row.put("ocr", used ? "1" : "0");
            if (used)
            {
                ocrPages++;
            }
            evidenceMapper.insertPage(row);
        }
        evidenceMapper.updateDocOcr(id, "done", pages.size());
        auditService.audit(getUserId(), "file.ocr", "file:" + id,
                "解析 " + pages.size() + " 页，其中 OCR " + ocrPages + " 页");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("docId", id);
        result.put("pagesCount", pages.size());
        result.put("ocrPages", ocrPages);
        result.put("truncated", parsed.get("truncated"));
        result.put("elapsedMs", parsed.get("elapsedMs"));
        return AjaxResult.success("解析完成：" + pages.size() + " 页（OCR " + ocrPages + " 页）", result);
    }

    /** OCR 侧车可用性，前端据此决定是否显示“解析原件”按钮 */
    @GetMapping("/ocr/status")
    public AjaxResult ocrStatus()
    {
        return AjaxResult.success(ocrService.health());
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> castPages(Object raw)
    {
        List<Map<String, Object>> out = new ArrayList<>();
        if (raw instanceof List)
        {
            for (Object item : (List<Object>) raw)
            {
                if (item instanceof Map)
                {
                    out.add((Map<String, Object>) item);
                }
            }
        }
        return out;
    }

    private static int toInt(Object value)
    {
        if (value instanceof Number)
        {
            return ((Number) value).intValue();
        }
        try
        {
            return value == null ? 0 : Integer.parseInt(String.valueOf(value));
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }

    private String sha256(InputStream in) throws Exception
    {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) > -1)
        {
            digest.update(buffer, 0, read);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : digest.digest())
        {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
