package com.ruoyi.lvheng.knowledge.service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * LawDesk 联网抓取的基础 HTTP 客户端（只用 JDK，不引入第三方 HTTP 库）。
 *
 * <p>设计要点：</p>
 * <ul>
 *   <li>所有抓取都带浏览器 UA 与中文 Accept-Language，避免被政府站点按客户端指纹拒绝；</li>
 *   <li>自动解 gzip/deflate，按 Content-Type 的 charset 解码，缺省按 UTF-8，
 *       解码出现替换符时回退 GB18030（部分政府站点仍是 GBK）；</li>
 *   <li>{@link #online()} 做轻量连通性探测（DNS + TCP 443），断网时同步直接静默跳过；</li>
 *   <li>失败抛 {@link FetchException}，由上层写进 lv_kb_task_log，绝不伪造抓取结果。</li>
 * </ul>
 */
public final class LvHttp
{
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";

    private static final int MAX_BYTES = 8 * 1024 * 1024;

    private LvHttp()
    {
    }

    /** 抓取失败（含状态码、网络异常），message 会原样写进任务日志。 */
    public static class FetchException extends RuntimeException
    {
        private static final long serialVersionUID = 1L;

        public FetchException(String message)
        {
            super(message);
        }
    }

    /** 联网探测：DNS 解析 + 443 端口 TCP 握手，3 秒内完成。 */
    public static boolean online()
    {
        String[] hosts = { "www.court.gov.cn", "www.mohrss.gov.cn", "flk.npc.gov.cn" };
        for (String host : hosts)
        {
            try (Socket socket = new Socket())
            {
                socket.connect(new InetSocketAddress(host, 443), 2500);
                return true;
            }
            catch (Exception ignored)
            {
                // 换下一个信源主机
            }
        }
        return false;
    }

    /** GET 文本，返回已解码的正文。 */
    public static String getText(String url, int timeoutSeconds)
    {
        byte[] bytes = getBytes(url, timeoutSeconds);
        return decode(bytes, null);
    }

    /** GET 文本，附带站点声明的编码（可为 null）。 */
    public static String getText(String url, String charset, int timeoutSeconds)
    {
        byte[] bytes = getBytes(url, timeoutSeconds);
        return decode(bytes, charset);
    }

    /** GET 原始字节。 */
    public static byte[] getBytes(String url, int timeoutSeconds)
    {
        HttpURLConnection conn = null;
        try
        {
            URL target = URI.create(url).toURL();
            conn = (HttpURLConnection) target.openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(Math.min(timeoutSeconds, 10) * 1000);
            conn.setReadTimeout(timeoutSeconds * 1000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "text/html,application/json,application/xhtml+xml,*/*;q=0.8");
            conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.5");
            conn.setRequestProperty("Accept-Encoding", "gzip, deflate");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300)
            {
                throw new FetchException("HTTP " + code + " " + conn.getResponseMessage() + " @" + url);
            }
            String encoding = conn.getContentEncoding();
            InputStream raw = conn.getInputStream();
            InputStream in = raw;
            if (encoding != null)
            {
                String e = encoding.toLowerCase();
                if (e.contains("gzip"))
                {
                    in = new GZIPInputStream(raw);
                }
                else if (e.contains("deflate"))
                {
                    in = new InflaterInputStream(raw);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
            byte[] buf = new byte[16 * 1024];
            int n;
            int total = 0;
            while ((n = in.read(buf)) > 0)
            {
                total += n;
                if (total > MAX_BYTES)
                {
                    break;
                }
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        }
        catch (FetchException e)
        {
            throw e;
        }
        catch (Exception e)
        {
            throw new FetchException(e.getClass().getSimpleName() + ": " + e.getMessage() + " @" + url);
        }
        finally
        {
            if (conn != null)
            {
                conn.disconnect();
            }
        }
    }

    /** 按声明编码解码；未声明时先 UTF-8，出现替换符再回退 GB18030。 */
    public static String decode(byte[] bytes, String declared)
    {
        if (bytes == null || bytes.length == 0)
        {
            return "";
        }
        String[] order;
        if (declared != null && !declared.isEmpty() && !"utf-8".equalsIgnoreCase(declared))
        {
            order = new String[] { declared, "GB18030", "UTF-8" };
        }
        else
        {
            order = new String[] { "UTF-8", "GB18030" };
        }
        for (String cs : order)
        {
            try
            {
                String text = new String(bytes, Charset.forName(cs));
                if (cs.equals(order[order.length - 1]) || text.indexOf('\uFFFD') < 0)
                {
                    return text;
                }
            }
            catch (Exception ignored)
            {
                // 继续尝试下一个编码
            }
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
