package com.ruoyi.web.controller.common;

import java.util.ArrayList;
import java.util.List;
import java.io.InputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.ruoyi.common.config.RuoYiConfig;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.common.utils.file.FileUploadUtils;
import com.ruoyi.common.utils.file.FileUtils;
import com.ruoyi.framework.config.ServerConfig;

/**
 * 通用请求处理
 * 
 * @author ruoyi
 */
@RestController
@RequestMapping("/common")
public class CommonController
{
    private static final Logger log = LoggerFactory.getLogger(CommonController.class);

    @Autowired
    private ServerConfig serverConfig;

    private static final String FILE_DELIMITER = ",";

    /** 可做魔数校验的扩展名集合（这些类型的文件头必须与扩展名一致，防止把 exe 等伪装成图片/文档上传） */
    private static final String[] MAGIC_IMAGE_EXT = { "jpg", "jpeg", "png", "gif", "bmp", "webp" };
    private static final String[] MAGIC_DOC_EXT = { "pdf", "docx", "xlsx", "pptx", "doc", "xls", "ppt", "zip" };

    /**
     * 根据文件头（魔数）识别真实类型，返回小写类型名；无法识别返回空串。
     */
    private static String detectMagicType(byte[] b)
    {
        if (b == null || b.length < 4)
        {
            return "";
        }
        int h0 = b[0] & 0xFF, h1 = b[1] & 0xFF, h2 = b[2] & 0xFF, h3 = b[3] & 0xFF;
        // JPEG: FF D8 FF
        if (h0 == 0xFF && h1 == 0xD8 && h2 == 0xFF)
        {
            return "jpg";
        }
        // PNG: 89 50 4E 47
        if (h0 == 0x89 && h1 == 0x50 && h2 == 0x4E && h3 == 0x47)
        {
            return "png";
        }
        // GIF: 47 49 46 38
        if (h0 == 0x47 && h1 == 0x49 && h2 == 0x46 && h3 == 0x38)
        {
            return "gif";
        }
        // BMP: 42 4D
        if (h0 == 0x42 && h1 == 0x4D)
        {
            return "bmp";
        }
        // WEBP: 52 49 46 46 .. 57 45 42 50
        if (h0 == 0x52 && h1 == 0x49 && h2 == 0x46 && h3 == 0x46 && b.length >= 12
                && b[8] == 0x57 && b[9] == 0x45 && b[10] == 0x42 && b[11] == 0x50)
        {
            return "webp";
        }
        // PDF: 25 50 44 46
        if (h0 == 0x25 && h1 == 0x50 && h2 == 0x44 && h3 == 0x46)
        {
            return "pdf";
        }
        // ZIP 及 OOXML（docx/xlsx/pptx 本质是 zip）: 50 4B 03 04
        if (h0 == 0x50 && h1 == 0x4B && (h2 == 0x03 || h2 == 0x05 || h2 == 0x07))
        {
            return "zip";
        }
        // OLE2（老 doc/xls/ppt）: D0 CF 11 E0
        if (h0 == 0xD0 && h1 == 0xCF && h2 == 0x11 && h3 == 0xE0)
        {
            return "ole";
        }
        return "";
    }

    /** 校验文件头魔数与扩展名是否一致；无法识别魔数或非校验范围的扩展名一律放行（保守），不一致返回错误文案。 */
    private static String checkMagic(MultipartFile file)
    {
        try
        {
            String ext = FileUploadUtils.getExtension(file).toLowerCase();
            boolean isImage = StringUtils.inStringIgnoreCase(ext, MAGIC_IMAGE_EXT);
            boolean isDoc = StringUtils.inStringIgnoreCase(ext, MAGIC_DOC_EXT);
            if (!isImage && !isDoc)
            {
                return null; // 不在校验范围（如 txt），放行
            }
            byte[] head;
            try (InputStream in = file.getInputStream())
            {
                head = in.readNBytes(16);
            }
            String magic = detectMagicType(head);
            if (magic.isEmpty())
            {
                // 白名单内类型（图片/文档）的魔数都是明确的，识别不出即视为伪装，拒绝
                return StringUtils.format("文件内容与扩展名({})不符，已拒绝上传", ext);
            }
            if (isImage)
            {
                if (magic.equals("webp") && ext.equals("webp"))
                {
                    return null;
                }
                if (magic.equals("jpg") && (ext.equals("jpg") || ext.equals("jpeg")))
                {
                    return null;
                }
                if (magic.equals(ext))
                {
                    return null;
                }
                return StringUtils.format("文件内容与扩展名({})不符，已拒绝上传", ext);
            }
            // 文档类
            if (ext.equals("zip") && magic.equals("zip"))
            {
                return null;
            }
            if ((ext.equals("docx") || ext.equals("xlsx") || ext.equals("pptx")) && magic.equals("zip"))
            {
                return null;
            }
            if ((ext.equals("doc") || ext.equals("xls") || ext.equals("ppt")) && magic.equals("ole"))
            {
                return null;
            }
            if (ext.equals("pdf") && magic.equals("pdf"))
            {
                return null;
            }
            return StringUtils.format("文件内容与扩展名({})不符，已拒绝上传", ext);
        }
        catch (Exception e)
        {
            return "无法读取上传文件内容：" + e.getMessage();
        }
    }

    /**
     * 通用下载请求
     * 
     * @param fileName 文件名称
     * @param delete 是否删除
     */
    @GetMapping("/download")
    public void fileDownload(String fileName, Boolean delete, HttpServletResponse response, HttpServletRequest request)
    {
        try
        {
            if (!FileUtils.checkAllowDownload(fileName))
            {
                throw new Exception(StringUtils.format("文件名称({})非法，不允许下载。 ", fileName));
            }
            String realFileName = System.currentTimeMillis() + fileName.substring(fileName.indexOf("_") + 1);
            String filePath = RuoYiConfig.getDownloadPath() + fileName;

            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            FileUtils.setAttachmentResponseHeader(response, realFileName);
            FileUtils.writeBytes(filePath, response.getOutputStream());
            if (delete)
            {
                FileUtils.deleteFile(filePath);
            }
        }
        catch (Exception e)
        {
            log.error("下载文件失败", e);
        }
    }

    /**
     * 通用上传请求（单个）
     */
    @PostMapping("/upload")
    public AjaxResult uploadFile(MultipartFile file) throws Exception
    {
        try
        {
            String magicErr = checkMagic(file);
            if (magicErr != null)
            {
                return AjaxResult.error(magicErr);
            }
            // 上传文件路径
            String filePath = RuoYiConfig.getUploadPath();
            // 上传并返回新文件名称
            String fileName = FileUploadUtils.upload(filePath, file);
            String url = serverConfig.getUrl() + fileName;
            AjaxResult ajax = AjaxResult.success();
            ajax.put("url", url);
            ajax.put("fileName", fileName);
            ajax.put("newFileName", FileUtils.getName(fileName));
            ajax.put("originalFilename", file.getOriginalFilename());
            return ajax;
        }
        catch (Exception e)
        {
            return AjaxResult.error(e.getMessage());
        }
    }

    /**
     * 通用上传请求（多个）
     */
    @PostMapping("/uploads")
    public AjaxResult uploadFiles(List<MultipartFile> files) throws Exception
    {
        try
        {
            // 上传文件路径
            String filePath = RuoYiConfig.getUploadPath();
            List<String> urls = new ArrayList<String>();
            List<String> fileNames = new ArrayList<String>();
            List<String> newFileNames = new ArrayList<String>();
            List<String> originalFilenames = new ArrayList<String>();
            for (MultipartFile file : files)
            {
                String magicErr = checkMagic(file);
                if (magicErr != null)
                {
                    return AjaxResult.error(magicErr);
                }
                // 上传并返回新文件名称
                String fileName = FileUploadUtils.upload(filePath, file);
                String url = serverConfig.getUrl() + fileName;
                urls.add(url);
                fileNames.add(fileName);
                newFileNames.add(FileUtils.getName(fileName));
                originalFilenames.add(file.getOriginalFilename());
            }
            AjaxResult ajax = AjaxResult.success();
            ajax.put("urls", StringUtils.join(urls, FILE_DELIMITER));
            ajax.put("fileNames", StringUtils.join(fileNames, FILE_DELIMITER));
            ajax.put("newFileNames", StringUtils.join(newFileNames, FILE_DELIMITER));
            ajax.put("originalFilenames", StringUtils.join(originalFilenames, FILE_DELIMITER));
            return ajax;
        }
        catch (Exception e)
        {
            return AjaxResult.error(e.getMessage());
        }
    }

    /**
     * 本地资源通用下载
     */
    @GetMapping("/download/resource")
    public void resourceDownload(String resource, HttpServletRequest request, HttpServletResponse response)
            throws Exception
    {
        try
        {
            if (!FileUtils.checkAllowDownload(resource))
            {
                throw new Exception(StringUtils.format("资源文件({})非法，不允许下载。 ", resource));
            }
            // 本地资源路径
            String localPath = RuoYiConfig.getProfile();
            // 数据库资源地址
            String downloadPath = localPath + FileUtils.stripPrefix(resource);
            // 下载名称
            String downloadName = StringUtils.substringAfterLast(downloadPath, "/");
            response.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
            FileUtils.setAttachmentResponseHeader(response, downloadName);
            FileUtils.writeBytes(downloadPath, response.getOutputStream());
        }
        catch (Exception e)
        {
            log.error("下载文件失败", e);
        }
    }
}
