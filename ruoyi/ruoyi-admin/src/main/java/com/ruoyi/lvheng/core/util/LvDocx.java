package com.ruoyi.lvheng.core.util;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletResponse;

import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;

/**
 * 律衡 Word 文书构造小工具（POI XWPF）
 *
 * 统一全站导出的排版：仿宋_GB2312 正文、黑体标题、宋体表头，
 * 供利益冲突核查单、证据目录质证意见表、常顾工时月报等导出复用。
 *
 * @author lvheng
 */
public class LvDocx
{
    private LvDocx()
    {
    }

    public static XWPFDocument create()
    {
        XWPFDocument doc = new XWPFDocument();
        doc.createParagraph();
        return doc;
    }

    /** 居中大标题 */
    public static XWPFParagraph title(XWPFDocument doc, String text)
    {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(ParagraphAlignment.CENTER);
        p.setSpacingAfter(180);
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setBold(true);
        r.setFontFamily("黑体");
        r.setFontSize(20);
        return p;
    }

    /** 副标题/说明行 */
    public static XWPFParagraph subtitle(XWPFDocument doc, String text)
    {
        XWPFParagraph p = doc.createParagraph();
        p.setAlignment(ParagraphAlignment.CENTER);
        p.setSpacingAfter(240);
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setFontFamily("楷体");
        r.setFontSize(10);
        r.setColor("595959");
        return p;
    }

    /** 小节标题 */
    public static XWPFParagraph section(XWPFDocument doc, String text)
    {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(180);
        p.setSpacingAfter(80);
        XWPFRun r = p.createRun();
        r.setText(text);
        r.setBold(true);
        r.setFontFamily("黑体");
        r.setFontSize(12);
        return p;
    }

    /** 正文段落 */
    public static XWPFParagraph para(XWPFDocument doc, String text)
    {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBetween(1.5);
        p.setIndentationFirstLine(420);
        XWPFRun r = p.createRun();
        r.setText(text == null ? "" : text);
        r.setFontFamily("仿宋_GB2312");
        r.setFontSize(12);
        return p;
    }

    /** 无缩进小字（用于落款说明） */
    public static XWPFParagraph small(XWPFDocument doc, String text)
    {
        XWPFParagraph p = doc.createParagraph();
        p.setSpacingBefore(120);
        XWPFRun r = p.createRun();
        r.setText(text == null ? "" : text);
        r.setFontFamily("仿宋_GB2312");
        r.setFontSize(9);
        r.setColor("808080");
        return p;
    }

    /** 建表：首行为表头 */
    public static XWPFTable table(XWPFDocument doc, int rows, int cols, String[] headers)
    {
        XWPFTable t = doc.createTable(rows, cols);
        t.setWidth("100%");
        if (headers != null)
        {
            for (int c = 0; c < headers.length && c < cols; c++)
            {
                setCell(t.getRow(0), c, headers[c], true);
            }
        }
        return t;
    }

    public static void setCell(XWPFTableRow row, int col, String text, boolean header)
    {
        if (row == null)
        {
            return;
        }
        XWPFTableCell cell = row.getCell(col);
        if (cell == null)
        {
            cell = row.addNewTableCell();
        }
        XWPFParagraph p = cell.getParagraphs().isEmpty() ? cell.addParagraph() : cell.getParagraphs().get(0);
        for (int i = p.getRuns().size() - 1; i >= 0; i--)
        {
            p.removeRun(i);
        }
        XWPFRun r = p.createRun();
        r.setText(text == null ? "" : text);
        r.setFontFamily(header ? "宋体" : "仿宋_GB2312");
        r.setFontSize(header ? 10 : 10);
        if (header)
        {
            r.setBold(true);
        }
    }

    public static void fillRow(XWPFTable table, int rowIndex, Object[] values)
    {
        XWPFTableRow row = table.getRow(rowIndex);
        for (int c = 0; c < values.length; c++)
        {
            setCell(row, c, values[c] == null ? "" : String.valueOf(values[c]), false);
        }
    }

    /**
     * 按 key 列表批量建表（表头 + 数据行）
     *
     * @param rows   数据行
     * @param headers 表头文字
     * @param keys   每列取值的 Map 键
     * @param widths 列宽比例（可为 null，默认等宽）
     */
    public static XWPFTable table(XWPFDocument doc, List<Map<String, Object>> rows, String[] headers, String[] keys,
            float[] widths)
    {
        int dataRows = rows == null ? 0 : rows.size();
        XWPFTable t = table(doc, dataRows + 1, headers.length, headers);
        for (int r = 0; r < dataRows; r++)
        {
            Map<String, Object> row = rows.get(r);
            XWPFTableRow tr = t.getRow(r + 1);
            for (int c = 0; c < keys.length && c < headers.length; c++)
            {
                String v = str(row, keys[c]);
                setCell(tr, c, v, false);
            }
        }
        // 列宽交由 Word 自动分配（POI 5+ 的 XWPFTable 无 setColumnWidth）
        return t;
    }

    public static byte[] bytes(XWPFDocument doc) throws Exception
    {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.write(out);
        doc.close();
        return out.toByteArray();
    }

    public static void download(HttpServletResponse response, XWPFDocument doc, String filename) throws Exception
    {
        byte[] data = bytes(doc);
        String name = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        response.reset();
        response.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + name);
        response.setContentLength(data.length);
        response.getOutputStream().write(data);
        response.getOutputStream().flush();
    }

    public static void downloadBytes(HttpServletResponse response, byte[] data, String filename) throws Exception
    {
        String name = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        response.reset();
        response.setContentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + name);
        response.setContentLength(data.length);
        response.getOutputStream().write(data);
        response.getOutputStream().flush();
    }

    public static String str(Map<String, Object> row, String key)
    {
        if (row == null)
        {
            return "";
        }
        Object v = row.get(key);
        return v == null ? "" : String.valueOf(v);
    }

    public static String join(List<?> list)
    {
        if (list == null || list.isEmpty())
        {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (Object o : list)
        {
            if (sb.length() > 0)
            {
                sb.append("、");
            }
            sb.append(String.valueOf(o).trim());
        }
        return sb.toString();
    }
}
