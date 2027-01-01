package com.community.util;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 服务记录证明 PDF 生成。
 * 先用 AWT 排出一张 A4 版式的图片（中文渲染交给系统字体），
 * 再把图片以 DCTDecode 图片对象封装进单页 PDF，避免引入第三方 PDF 依赖。
 */
public final class CertificatePdf {

    private static final int IMG_W = 1240;
    private static final int IMG_H = 1754;
    private static final int PAGE_W = 595;
    private static final int PAGE_H = 842;

    private CertificatePdf() {
    }

    /** 生成能人“服务记录证明” PDF。 */
    public static File writeServiceProof(File out, String certNo, String title, String name, double hours, Date issueDate)
            throws IOException {
        byte[] jpeg = renderImage(title, certNo, name, hours,
                issueDate == null ? new Date() : issueDate);
        File dir = out.getParentFile();
        if (dir != null && !dir.exists()) {
            dir.mkdirs();
        }
        try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out))) {
            os.write(buildPdf(jpeg));
        }
        return out;
    }

    private static byte[] renderImage(String title, String certNo, String name, double hours, Date issueDate)
            throws IOException {
        BufferedImage img = new BufferedImage(IMG_W, IMG_H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        g.setColor(Color.WHITE);
        g.fillRect(0, 0, IMG_W, IMG_H);

        // 金色双线边框
        Color gold = new Color(0xB8, 0x86, 0x0B);
        g.setColor(gold);
        g.setStroke(new BasicStroke(8f));
        g.drawRect(56, 56, IMG_W - 113, IMG_H - 113);
        g.setStroke(new BasicStroke(2f));
        g.drawRect(82, 82, IMG_W - 165, IMG_H - 165);

        // 标题与编号
        g.setColor(new Color(0x8B, 0x00, 0x00));
        g.setFont(font("SimSun", Font.BOLD, 76));
        center(g, title, 306);
        g.setColor(new Color(0x66, 0x66, 0x66));
        g.setFont(font("SimSun", Font.PLAIN, 26));
        center(g, "证明编号：" + certNo, 372);

        // 姓名
        g.setColor(Color.BLACK);
        g.setFont(font("KaiTi", Font.BOLD, 70));
        center(g, name, 560);

        // 正文
        g.setFont(font("SimSun", Font.PLAIN, 40));
        String[] lines = {
                "兹证明 " + name + " 同志在幸福里社区公益服务中，",
                "累计公益服务时长 " + fmtHours(hours) + " 小时，",
                "服务记录均经社区与居民确认，特此证明。"
        };
        int y = 760;
        for (String line : lines) {
            center(g, line, y);
            y += 92;
        }

        // 落款
        g.setFont(font("SimSun", Font.PLAIN, 34));
        g.setColor(Color.BLACK);
        g.drawString("幸福里社区居民委员会", 640, 1350);
        g.drawString(new SimpleDateFormat("yyyy年MM月dd日").format(issueDate), 790, 1420);

        // 社区印章
        g.setColor(new Color(0xC0, 0x39, 0x2B));
        g.setStroke(new BasicStroke(6f));
        g.drawOval(820, 1290, 230, 230);
        g.setFont(font("SimSun", Font.BOLD, 30));
        centerAt(g, "幸福里社区", 935, 1380);
        centerAt(g, "居民委员会", 935, 1428);
        centerAt(g, "社区服务专用章", 935, 1476);

        g.dispose();

        BufferedImage rgb = img;
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(0.92f);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        // 用内存缓存流，避免 ImageIO 在容器临时目录写缓存文件失败
        try (ImageOutputStream ios = new MemoryCacheImageOutputStream(bos)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(rgb, null, null), param);
        } finally {
            writer.dispose();
        }
        return bos.toByteArray();
    }

    /** 单页 PDF：整页铺一张 JPEG 图片。 */
    private static byte[] buildPdf(byte[] jpeg) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<Integer>();

        writeAscii(bos, "%PDF-1.4\n");

        offsets.add(bos.size());
        writeAscii(bos, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        offsets.add(bos.size());
        writeAscii(bos, "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");

        offsets.add(bos.size());
        writeAscii(bos, "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + PAGE_W + " " + PAGE_H + "] "
                + "/Resources << /XObject << /Im0 5 0 R >> >> /Contents 4 0 R >>\nendobj\n");

        String content = "q\n" + PAGE_W + " 0 0 " + PAGE_H + " 0 0 cm\n/Im0 Do\nQ\n";
        offsets.add(bos.size());
        writeAscii(bos, "4 0 obj\n<< /Length " + content.length() + " >>\nstream\n" + content + "endstream\nendobj\n");

        offsets.add(bos.size());
        writeAscii(bos, "5 0 obj\n<< /Type /XObject /Subtype /Image /Width " + IMG_W + " /Height " + IMG_H
                + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length " + jpeg.length
                + " >>\nstream\n");
        bos.write(jpeg);
        writeAscii(bos, "\nendstream\nendobj\n");

        int xref = bos.size();
        StringBuilder sb = new StringBuilder();
        sb.append("xref\n0 6\n0000000000 65535 f \n");
        for (Integer off : offsets) {
            sb.append(String.format("%010d 00000 n \n", off));
        }
        sb.append("trailer\n<< /Size 6 /Root 1 0 R >>\nstartxref\n").append(xref).append("\n%%EOF\n");
        writeAscii(bos, sb.toString());
        return bos.toByteArray();
    }

    private static void writeAscii(OutputStream os, String s) throws IOException {
        os.write(s.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static Font font(String family, int style, int size) {
        Font f = new Font(family, style, size);
        // 系统缺少该字体时回退到通用衬线字体，保证中文仍可渲染
        if (!family.equalsIgnoreCase(f.getFamily())) {
            f = new Font(Font.SERIF, style, size);
        }
        return f;
    }

    private static void center(Graphics2D g, String text, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, (IMG_W - fm.stringWidth(text)) / 2, baseline);
    }

    private static void centerAt(Graphics2D g, String text, int cx, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }

    private static String fmtHours(double hours) {
        return new DecimalFormat("0.#").format(hours);
    }
}
