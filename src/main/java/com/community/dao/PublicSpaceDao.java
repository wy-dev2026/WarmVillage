package com.community.dao;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 公共空间 360° 全景点位与热点 DAO。 */
public class PublicSpaceDao extends BaseDao {

    private static final String SPACE_COLS =
            "id,name,building,unit,floor,space_type,panorama_url,init_yaw,init_pitch,remark,sort_no,status";

    private static final String HOTSPOT_COLS =
            "h.id,h.space_id,h.target_space_id,h.hotspot_type,h.title,h.description,h.yaw,h.pitch,"
                    + "h.severity,h.status,h.related_request_id,n.status AS request_status";

    public List<Map<String, Object>> listSpaces(boolean onlyEnabled) {
        String sql = "SELECT " + SPACE_COLS + " FROM public_space ";
        if (onlyEnabled) {
            sql += "WHERE status='启用' ";
        }
        sql += "ORDER BY sort_no, id";
        return queryList(sql, PublicSpaceDao::row);
    }

    public Map<String, Object> findSpace(long id) {
        return queryOne("SELECT " + SPACE_COLS + " FROM public_space WHERE id=?", PublicSpaceDao::row, id);
    }

    public boolean spaceExists(long id) {
        return count("SELECT COUNT(*) FROM public_space WHERE id=?", id) > 0;
    }

    public List<Map<String, Object>> listHotspots(long spaceId, boolean onlyEnabled) {
        String sql = "SELECT " + HOTSPOT_COLS + " FROM space_hotspot h "
                + "LEFT JOIN neighbor_request n ON n.id=h.related_request_id WHERE h.space_id=? ";
        if (onlyEnabled) {
            sql += "AND h.status='启用' ";
        }
        sql += "ORDER BY h.id";
        return queryList(sql, PublicSpaceDao::row, spaceId);
    }

    public List<Map<String, Object>> listAllHotspots(boolean onlyEnabled) {
        String sql = "SELECT " + HOTSPOT_COLS + " FROM space_hotspot h "
                + "LEFT JOIN neighbor_request n ON n.id=h.related_request_id ";
        if (onlyEnabled) {
            sql += "WHERE h.status='启用' ";
        }
        sql += "ORDER BY h.space_id, h.id";
        return queryList(sql, PublicSpaceDao::row);
    }

    public Map<String, Object> findHotspot(long id) {
        return queryOne("SELECT " + HOTSPOT_COLS + " FROM space_hotspot h "
                + "LEFT JOIN neighbor_request n ON n.id=h.related_request_id WHERE h.id=?", PublicSpaceDao::row, id);
    }

    public long addSpace(String name, String building, String unit, String floor, String spaceType,
                         String panoramaUrl, double initYaw, double initPitch, String remark, int sortNo, String status) {
        return insert("INSERT INTO public_space(name,building,unit,floor,space_type,panorama_url,init_yaw,init_pitch,remark,sort_no,status) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                name, building, unit, floor, spaceType, panoramaUrl, initYaw, initPitch, remark, sortNo, status);
    }

    public int updateSpace(long id, String name, String building, String unit, String floor, String spaceType,
                           String panoramaUrl, double initYaw, double initPitch, String remark, int sortNo, String status) {
        return update("UPDATE public_space SET name=?,building=?,unit=?,floor=?,space_type=?,panorama_url=?,"
                        + "init_yaw=?,init_pitch=?,remark=?,sort_no=?,status=? WHERE id=?",
                name, building, unit, floor, spaceType, panoramaUrl, initYaw, initPitch, remark, sortNo, status, id);
    }

    /** 删除点位：清空其它点位指向它的导览目标，并删除该点位下所有热点。 */
    public int deleteSpace(long id) {
        update("UPDATE space_hotspot SET target_space_id=NULL WHERE target_space_id=?", id);
        update("DELETE FROM space_hotspot WHERE space_id=?", id);
        return update("DELETE FROM public_space WHERE id=?", id);
    }

    public long addHotspot(long spaceId, Long targetSpaceId, String hotspotType, String title, String description,
                           double yaw, double pitch, String severity, String status) {
        return insert("INSERT INTO space_hotspot(space_id,target_space_id,hotspot_type,title,description,yaw,pitch,severity,status) "
                        + "VALUES(?,?,?,?,?,?,?,?,?)",
                spaceId, targetSpaceId, hotspotType, title, description, yaw, pitch, severity, status);
    }

    public int updateHotspot(long id, long spaceId, Long targetSpaceId, String hotspotType, String title,
                             String description, double yaw, double pitch, String severity, String status) {
        return update("UPDATE space_hotspot SET space_id=?,target_space_id=?,hotspot_type=?,title=?,description=?,"
                        + "yaw=?,pitch=?,severity=?,status=? WHERE id=?",
                spaceId, targetSpaceId, hotspotType, title, description, yaw, pitch, severity, status, id);
    }

    public int deleteHotspot(long id) {
        return update("DELETE FROM space_hotspot WHERE id=?", id);
    }

    /** 隐患热点关联的公共报修单（可选增强，失败不影响主流程）。 */
    public int linkRequest(long hotspotId, long requestId) {
        return update("UPDATE space_hotspot SET related_request_id=? WHERE id=?", requestId, hotspotId);
    }

    public static Map<String, Object> row(ResultSet rs) throws SQLException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        java.sql.ResultSetMetaData md = rs.getMetaData();
        for (int i = 1; i <= md.getColumnCount(); i++) {
            m.put(md.getColumnLabel(i), rs.getObject(i));
        }
        return m;
    }
}
