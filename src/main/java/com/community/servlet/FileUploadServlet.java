package com.community.servlet;

import com.community.util.FileUploadHelper;
import com.community.util.WebUtil;
import org.json.JSONObject;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.UUID;

/** 文件上传（活动封面、证书附件等）。 */
@WebServlet("/api/upload")
public class FileUploadServlet extends BaseServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!requireLogin(req, resp)) {
            return;
        }
        try {
            FileUploadHelper.Content c = FileUploadHelper.readContent(req);
            if (c == null || c.bytes == null || c.bytes.length == 0) {
                fail(resp, 400, "未接收到文件");
                return;
            }
            String dir = req.getServletContext().getRealPath("/uploads");
            File d = new File(dir);
            if (!d.exists()) {
                d.mkdirs();
            }
            String ext = "";
            String name = c.fileName == null ? "" : c.fileName;
            int dot = name.lastIndexOf('.');
            if (dot >= 0 && dot < name.length() - 1) {
                ext = name.substring(dot).toLowerCase();
                if (!ext.matches("\\.(jpg|jpeg|png|gif|webp|pdf|doc|docx|xls|xlsx|csv|zip)")) {
                    fail(resp, 400, "不支持的文件类型");
                    return;
                }
            }
            String fileName = UUID.randomUUID().toString().replace("-", "") + ext;
            File f = new File(d, fileName);
            FileOutputStream fos = new FileOutputStream(f);
            try {
                fos.write(c.bytes);
            } finally {
                fos.close();
            }
            JSONObject data = new JSONObject();
            // 返回带部署上下文的地址，前端在 /WarmVillage 或 /red 下都能直接显示
            data.put("url", req.getContextPath() + "/uploads/" + fileName);
            data.put("name", name);
            data.put("size", c.bytes.length);
            okData(resp, data);
        } catch (Exception e) {
            fail(resp, 500, "上传失败：" + e.getMessage());
        }
    }
}
