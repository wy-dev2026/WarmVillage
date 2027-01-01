package com.community.util;

import org.apache.commons.fileupload.FileItemIterator;
import org.apache.commons.fileupload.FileItemStream;
import org.apache.commons.fileupload.FileUploadException;
import org.apache.commons.fileupload.servlet.ServletFileUpload;

import javax.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** 基于 commons-fileupload 的上传读取工具（流式，不落临时文件）。 */
public final class FileUploadHelper {

    /** 单文件大小上限 10MB，防止超大请求耗尽内存。 */
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final long MAX_REQUEST_BYTES = 20L * 1024 * 1024;

    private FileUploadHelper() {
    }

    /** 读取首个文件字段的字节内容。 */
    public static byte[] readBytes(HttpServletRequest req) throws FileUploadException, IOException {
        Content c = readContent(req);
        return c == null ? null : c.bytes;
    }

    /** 文件内容（含原始文件名）。 */
    public static class Content {
        public String fileName;
        public byte[] bytes;
    }

    /** 读取首个文件字段（含文件名）。 */
    public static Content readContent(HttpServletRequest req) throws FileUploadException, IOException {
        ServletFileUpload upload = new ServletFileUpload();
        upload.setFileSizeMax(MAX_FILE_BYTES);
        upload.setSizeMax(MAX_REQUEST_BYTES);
        FileItemIterator it = upload.getItemIterator(req);
        while (it.hasNext()) {
            FileItemStream item = it.next();
            if (!item.isFormField()) {
                InputStream in = item.openStream();
                try {
                    Content c = new Content();
                    c.fileName = item.getName();
                    c.bytes = readAll(in);
                    return c;
                } finally {
                    in.close();
                }
            }
        }
        return null;
    }

    /** 读取首个文件字段的文本内容（UTF-8）。 */
    public static String readText(HttpServletRequest req) throws FileUploadException, IOException {
        byte[] bytes = readBytes(req);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    /** 是否为 multipart 请求。 */
    public static boolean isMultipart(HttpServletRequest req) {
        return ServletFileUpload.isMultipartContent(req);
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    /** 便于调用方打印来源。 */
    public static String readTextQuietly(HttpServletRequest req) {
        try {
            return readText(req);
        } catch (Exception e) {
            return null;
        }
    }
}
