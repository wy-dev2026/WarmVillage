package com.community.dao;

import com.community.util.DbUtil;
import org.json.JSONObject;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;

/** 停车充电地图点位（充电桩 / 车位 / 违停上报）。 */
public class MapPointDao extends BaseDao {

    private volatile boolean ensured = false;

    /** 首次访问时建表并写入模拟点位，避免依赖手工执行 SQL。 */
    private void ensure() {
        if (ensured) {
            return;
        }
        synchronized (this) {
            if (ensured) {
                return;
            }
            update("CREATE TABLE IF NOT EXISTS map_point ("
                    + "id BIGINT PRIMARY KEY AUTO_INCREMENT,"
                    + "type VARCHAR(20) NOT NULL COMMENT 'CHARGER/PARKING/VIOLATION',"
                    + "name VARCHAR(100) NOT NULL,"
                    + "location VARCHAR(100),"
                    + "x DECIMAL(5,2) NOT NULL,"
                    + "y DECIMAL(5,2) NOT NULL,"
                    + "status VARCHAR(20) DEFAULT '空闲',"
                    + "charger_type VARCHAR(20),"
                    + "charger_kind VARCHAR(20),"
                    + "parking_no VARCHAR(20),"
                    + "share_time VARCHAR(50),"
                    + "reporter_id BIGINT,"
                    + "note VARCHAR(300),"
                    + "power DECIMAL(6,2) DEFAULT 0 COMMENT '当前功率 kW',"
                    + "ports_total INT DEFAULT 0,"
                    + "ports_free INT DEFAULT 0,"
                    + "created_at DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + "INDEX idx_mp_type (type)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='停车充电地图点位'");
            long hasKind = count("SELECT COUNT(*) FROM information_schema.columns"
                    + " WHERE table_schema = DATABASE() AND table_name = 'map_point' AND column_name = 'charger_kind'");
            if (hasKind == 0) {
                update("ALTER TABLE map_point ADD COLUMN charger_kind VARCHAR(20) COMMENT '汽车/电动自行车' AFTER charger_type");
            }
            long hasPower = count("SELECT COUNT(*) FROM information_schema.columns"
                    + " WHERE table_schema = DATABASE() AND table_name = 'map_point' AND column_name = 'power'");
            if (hasPower == 0) {
                update("ALTER TABLE map_point ADD COLUMN power DECIMAL(6,2) DEFAULT 0 COMMENT '当前功率 kW'");
            }
            long hasPorts = count("SELECT COUNT(*) FROM information_schema.columns"
                    + " WHERE table_schema = DATABASE() AND table_name = 'map_point' AND column_name = 'ports_total'");
            if (hasPorts == 0) {
                update("ALTER TABLE map_point ADD COLUMN ports_total INT DEFAULT 0 COMMENT '充电孔总数'");
                update("ALTER TABLE map_point ADD COLUMN ports_free INT DEFAULT 0 COMMENT '空闲充电孔数'");
                update("UPDATE map_point SET ports_total=1, ports_free=IF(status='空闲',1,0) WHERE type='CHARGER'");
            }
            update("UPDATE map_point SET charger_kind='汽车' WHERE type='CHARGER' AND charger_kind IS NULL"
                    + " AND (name LIKE '东门%' OR name LIKE '地下%')");
            update("UPDATE map_point SET charger_kind='电动自行车' WHERE type='CHARGER' AND charger_kind IS NULL");
            if (count("SELECT COUNT(*) FROM map_point") == 0) {
                update("INSERT INTO map_point(type,name,location,x,y,status,charger_type,charger_kind,parking_no,share_time,note) VALUES"
                        + "('CHARGER','东门快充 A 桩','东门充电区',78,62,'空闲','快充','汽车',NULL,NULL,'扫码即充，1.2 元/度'),"
                        + "('CHARGER','东门快充 B 桩','东门充电区',72,66,'使用中','快充','汽车',NULL,NULL,'扫码即充，1.2 元/度'),"
                        + "('CHARGER','地下车库慢充桩','地下车库入口',70,80,'使用中','慢充','汽车',NULL,NULL,'需刷卡进入车库'),"
                        + "('CHARGER','3 号楼车棚充电位','3 号楼西侧车棚',30,40,'空闲','慢充','电动自行车',NULL,NULL,'8 个充电口，扫码 1 元/2 小时'),"
                        + "('CHARGER','1 号楼车棚充电位','1 号楼车棚',14,44,'空闲','慢充','电动自行车',NULL,NULL,'8 个充电口，扫码 1 元/2 小时'),"
                        + "('CHARGER','2 号楼车棚充电位','2 号楼车棚',76,44,'使用中','慢充','电动自行车',NULL,NULL,'8 个充电口，扫码 1 元/2 小时'),"
                        + "('PARKING','A-01','1 号楼东侧车位',20,60,'空闲',NULL,NULL,'A-01',NULL,NULL),"
                        + "('PARKING','A-02','1 号楼东侧车位',24.5,63,'占用',NULL,NULL,'A-02',NULL,NULL),"
                        + "('PARKING','A-03','1 号楼东侧车位',29,66,'错时共享',NULL,NULL,'A-03','18:00-次日 08:00','业主上班时段对外共享，5 元/晚'),"
                        + "('PARKING','B-07','2 号楼南侧车位',60,30,'空闲',NULL,NULL,'B-07',NULL,NULL),"
                        + "('PARKING','B-08','2 号楼南侧车位',64,33,'占用',NULL,NULL,'B-08',NULL,NULL),"
                        + "('PARKING','C-12','中心广场西侧车位',44,52,'错时共享',NULL,NULL,'C-12','工作日 09:00-17:00','临停 3 元/小时'),"
                        + "('VIOLATION','消防通道违停','2 号楼北侧消防通道',46,22,'待处置',NULL,NULL,NULL,NULL,'居民上报：夜间有车辆占用消防通道')");
            }
            update("UPDATE map_point SET ports_total=1, ports_free=CASE WHEN status='空闲' THEN 1 ELSE 0 END"
                    + " WHERE type='CHARGER' AND ports_total=0");
            update("UPDATE map_point SET ports_total=6, ports_free=6"
                    + " WHERE type='CHARGER' AND name LIKE '%车棚%' AND ports_total=1 AND ports_free=1");
            ensured = true;
        }
    }

    /** 按类型查询点位，type 为空返回全部。 */
    public List<JSONObject> list(String type) {
        ensure();
        StringBuilder sql = new StringBuilder(
                "SELECT id, type, name, location, x, y, status, charger_type, charger_kind, parking_no, "
                        + "share_time, note, power, ports_total, ports_free, created_at FROM map_point ");
        List<Object> args = new ArrayList<Object>();
        if (type != null && type.trim().length() > 0) {
            sql.append("WHERE type = ? ");
            args.add(type.trim());
        }
        sql.append("ORDER BY FIELD(type, 'CHARGER', 'PARKING', 'VIOLATION'), id");

        return queryList(sql.toString(), rs -> {
            JSONObject o = new JSONObject();
            o.put("id", rs.getLong("id"));
            o.put("type", rs.getString("type"));
            o.put("name", rs.getString("name"));
            o.put("location", rs.getString("location"));
            o.put("x", rs.getDouble("x"));
            o.put("y", rs.getDouble("y"));
            o.put("status", rs.getString("status"));
            o.put("chargerType", rs.getString("charger_type"));
            o.put("chargerKind", rs.getString("charger_kind"));
            o.put("parkingNo", rs.getString("parking_no"));
            o.put("shareTime", rs.getString("share_time"));
            o.put("note", rs.getString("note"));
            o.put("power", rs.getDouble("power"));
            o.put("portsTotal", rs.getInt("ports_total"));
            o.put("portsFree", rs.getInt("ports_free"));
            Timestamp ts = rs.getTimestamp("created_at");
            o.put("createdAt", ts == null ? "" : new SimpleDateFormat("MM-dd HH:mm").format(ts));
            return o;
        }, args.toArray());
    }

    /** 充电桩模拟器上报状态：按 id 优先，其次按名称定位；多孔车棚同步扣减空闲孔，挪车时释放一个孔。 */
    public int updatePileStatus(long pileId, String pileNo, String status, double power, boolean move) {
        ensure();
        String where = pileId > 0 ? "id = ?" : "name = ?";
        Object key = pileId > 0 ? (Object) Long.valueOf(pileId) : pileNo;
        String sql = "UPDATE map_point SET status=?, power=?, ports_free = CASE "
                + "WHEN ports_total > 1 THEN "
                + "CASE WHEN ? = '空闲' THEN "
                + "CASE WHEN ? = 1 THEN LEAST(ports_free + 1, ports_total) ELSE ports_total END "
                + "WHEN ? = '充电中' THEN GREATEST(ports_free - 1, 0) "
                + "ELSE ports_free END "
                + "ELSE CASE WHEN ? = '空闲' THEN 1 ELSE 0 END END "
                + "WHERE " + where + " AND type='CHARGER'";
        return update(sql, status, power, status, move ? 1 : 0, status, status, key);
    }

    /** 违停上报：地图点位 + 社区直办工单（安全隐患类）在同一事务内写入。 */
    public long report(long reporterId, String location, double x, double y, String note, String reporterName) {
        ensure();
        Connection conn = null;
        PreparedStatement ps = null;
        PreparedStatement ps2 = null;
        ResultSet rs = null;
        try {
            conn = DbUtil.getConnection();
            DbUtil.begin(conn);

            ps = conn.prepareStatement(
                    "INSERT INTO map_point(type, name, location, x, y, status, reporter_id, note) "
                            + "VALUES('VIOLATION', '居民上报违停', ?, ?, ?, '待处置', ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, location);
            ps.setDouble(2, x);
            ps.setDouble(3, y);
            ps.setLong(4, reporterId);
            ps.setString(5, note);
            ps.executeUpdate();
            rs = ps.getGeneratedKeys();
            long pointId = rs.next() ? rs.getLong(1) : 0L;

            String content = (note == null || note.trim().isEmpty() ? "居民通过停车地图上报违停" : note)
                    + "（上报人：" + (reporterName == null ? "居民" : reporterName) + "）";
            ps2 = conn.prepareStatement(
                    "INSERT INTO life_request(type, title, content, reporter_id, point, status, status_group, priority, source) "
                            + "VALUES('HAZARD', ?, ?, ?, ?, 'PENDING', 'OPEN', 'NORMAL', 'APP')");
            ps2.setString(1, "违停上报：" + location);
            ps2.setString(2, content);
            ps2.setLong(3, reporterId);
            ps2.setString(4, location);
            ps2.executeUpdate();

            DbUtil.commit(conn);
            return pointId;
        } catch (SQLException e) {
            DbUtil.rollback(conn);
            throw new RuntimeException(e);
        } finally {
            if (ps2 != null) {
                try {
                    ps2.close();
                } catch (SQLException ignore) {
                }
            }
            DbUtil.close(conn, ps, rs);
        }
    }
}
