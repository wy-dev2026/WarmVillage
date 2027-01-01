package com.community.dao;

import com.community.entity.Notice;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** 通知公告 / 政务宣传 / 停水停电 DAO。 */
public class NoticeDao extends BaseDao {

    public static final String COLS = "id,title,type,level,content,cover,issuer,doc_no,"
            + "DATE_FORMAT(pub_date,'%Y-%m-%d') AS pub_date,"
            + "DATE_FORMAT(effective_start,'%Y-%m-%d %H:%i') AS effective_start,"
            + "DATE_FORMAT(effective_end,'%Y-%m-%d %H:%i') AS effective_end,"
            + "area,pinned,status,publisher_id,created_at";

    public static Notice map(ResultSet rs) throws SQLException {
        Notice n = new Notice();
        n.id = getLong(rs, "id");
        n.title = rs.getString("title");
        n.type = rs.getString("type");
        n.level = rs.getString("level");
        n.content = rs.getString("content");
        n.cover = rs.getString("cover");
        n.issuer = rs.getString("issuer");
        n.docNo = rs.getString("doc_no");
        n.pubDate = rs.getString("pub_date");
        n.effectiveStart = rs.getString("effective_start");
        n.effectiveEnd = rs.getString("effective_end");
        n.area = rs.getString("area");
        n.pinned = getInt(rs, "pinned");
        n.status = rs.getString("status");
        n.publisherId = getLong(rs, "publisher_id");
        n.createdAt = rs.getTimestamp("created_at");
        return n;
    }

    public Notice findById(Long id) {
        return queryOne("SELECT " + COLS + " FROM notice WHERE id=?", NoticeDao::map, id);
    }

    public List<Notice> list(String type, Integer pageNum, Integer pageSize) {
        StringBuilder sql = new StringBuilder("SELECT " + COLS + " FROM notice WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        if (type != null && type.trim().length() > 0) { sql.append(" AND type=?"); args.add(type.trim()); }
        sql.append(" ORDER BY pinned DESC, id DESC");
        return queryList(limit(sql.toString(), pageNum, pageSize), NoticeDao::map, args.toArray());
    }

    /** 居民端只展示已发布公告：置顶优先，紧急/重要优先，同级别按 id 倒序。 */
    public List<Notice> listPublic(String type, Integer pageNum, Integer pageSize) {
        StringBuilder sql = new StringBuilder("SELECT " + COLS + " FROM notice WHERE status='已发布'");
        List<Object> args = new ArrayList<Object>();
        if (type != null && type.trim().length() > 0) { sql.append(" AND type=?"); args.add(type.trim()); }
        sql.append(" ORDER BY pinned DESC, FIELD(level,'紧急','重要','普通'), id DESC");
        return queryList(limit(sql.toString(), pageNum, pageSize), NoticeDao::map, args.toArray());
    }

    public List<Notice> listByType(String type) {
        return queryList("SELECT " + COLS + " FROM notice WHERE type=? ORDER BY id DESC", NoticeDao::map, type);
    }

    public long add(Notice n) {
        return insert("INSERT INTO notice(title,type,level,content,cover,issuer,doc_no,pub_date,effective_start,effective_end,area,pinned,status,publisher_id) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                n.title, n.type, n.level, n.content, n.cover, n.issuer, n.docNo, blankToNull(n.pubDate),
                blankToNull(n.effectiveStart), blankToNull(n.effectiveEnd), blankToNull(n.area),
                n.pinned == null ? 0 : n.pinned, n.status, n.publisherId);
    }

    public int update(Notice n) {
        return update("UPDATE notice SET title=?,type=?,level=?,content=?,cover=?,issuer=?,doc_no=?,pub_date=?,"
                        + "effective_start=?,effective_end=?,area=?,pinned=?,status=? WHERE id=?",
                n.title, n.type, n.level, n.content, n.cover, n.issuer, n.docNo, blankToNull(n.pubDate),
                blankToNull(n.effectiveStart), blankToNull(n.effectiveEnd), blankToNull(n.area),
                n.pinned == null ? 0 : n.pinned, n.status, n.id);
    }

    public int delete(Long id) {
        return update("DELETE FROM notice WHERE id=?", id);
    }

    public long countAll() {
        return count("SELECT COUNT(1) FROM notice");
    }

    private static String blankToNull(String s) {
        return s == null || s.trim().isEmpty() ? null : s.trim();
    }
}
