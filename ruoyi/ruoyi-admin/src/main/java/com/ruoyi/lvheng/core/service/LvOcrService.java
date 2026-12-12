package com.ruoyi.lvheng.core.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSON;

/**
 * OCR 侧车客户端（Python：RapidOCR + PyMuPDF）
 *
 * 侧车独立进程，默认 127.0.0.1:18083；后端只走 HTTP，不加载任何 Python 运行时。
 * 侧车未启动时不阻塞业务：健康检查返回 available=false，调用方给出可读提示。
 *
 * @author lvheng
 */
@Service
public class LvOcrService
{
    private static final Logger log = LoggerFactory.getLogger(LvOcrService.class);

    @Value("${lvheng.ocr.base-url:http://127.0.0.1:18083}")
    private String baseUrl;

    @Value("${lvheng.ocr.timeout-seconds:180}")
    private int timeoutSeconds;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    /** 侧车健康状态；不可达时返回 available=false，不抛异常 */
    public Map<String, Object> health()
    {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("baseUrl", baseUrl);
        try
        {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/health"))
                    .timeout(Duration.ofSeconds(4)).GET().build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, Object> body = parse(res.body());
            out.put("available", res.statusCode() == 200 && Boolean.TRUE.equals(body.get("ok")));
            out.put("service", body.get("service"));
            out.put("version", body.get("version"));
            out.put("ocr", body.get("ocr"));
            out.put("ocrError", body.get("ocrError"));
            out.put("pymupdf", body.get("pymupdf"));
            out.put("pid", body.get("pid"));
        }
        catch (Exception e)
        {
            out.put("available", false);
            out.put("error", e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        return out;
    }

    /**
     * 解析 PDF：先取文字层，文字层不足的页再上 OCR。
     *
     * @param pdf  PDF 字节
     * @param dpi  渲染精度（150 够用，300 更准但慢）
     * @param mode auto|text|ocr
     */
    public Map<String, Object> parsePdf(byte[] pdf, int dpi, String mode)
    {
        String q = "?dpi=" + (dpi > 0 ? dpi : 150) + "&mode=" + (mode == null || mode.isBlank() ? "auto" : mode);
        return post("/api/ocr/pdf" + q, pdf);
    }

    public Map<String, Object> parseImage(byte[] image)
    {
        return post("/api/ocr/image", image);
    }

    public Map<String, Object> splitPdf(byte[] pdf)
    {
        return post("/api/pdf/split", pdf);
    }

    private Map<String, Object> post(String path, byte[] body)
    {
        try
        {
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(Duration.ofSeconds(Math.max(30, timeoutSeconds)))
                    .header("Content-Type", "application/octet-stream")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            HttpResponse<String> res = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            Map<String, Object> parsed = parse(res.body());
            parsed.putIfAbsent("ok", res.statusCode() == 200);
            if (res.statusCode() != 200)
            {
                parsed.put("httpStatus", res.statusCode());
            }
            return parsed;
        }
        catch (Exception e)
        {
            log.warn("OCR 侧车调用失败 {}：{}", path, e.toString());
            Map<String, Object> fail = new LinkedHashMap<>();
            fail.put("ok", false);
            fail.put("error", "OCR 侧车不可达（" + baseUrl + "）：" + e.getClass().getSimpleName()
                    + "，请先运行 启动律衡.cmd 或 tools\\start-sidecar.ps1");
            return fail;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parse(String text)
    {
        if (text == null || text.isBlank())
        {
            return new LinkedHashMap<>();
        }
        try
        {
            Object obj = JSON.parse(text);
            if (obj instanceof Map)
            {
                return (Map<String, Object>) obj;
            }
        }
        catch (Exception ignored)
        {
            // 侧车返回非 JSON 时按原样回传，方便排错
        }
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("ok", false);
        raw.put("error", "侧车返回非 JSON：" + (text.length() > 300 ? text.substring(0, 300) : text));
        return raw;
    }
}
