package com.community.dao;

import org.json.JSONObject;

import java.util.List;

/** 反诈大闯关：比赛成绩与擂主榜。 */
public class FraudRaceDao extends BaseDao {

    private volatile boolean ensured = false;

    private void ensure() {
        if (ensured) {
            return;
        }
        synchronized (this) {
            if (ensured) {
                return;
            }
            update("CREATE TABLE IF NOT EXISTS fraud_race ("
                    + "id BIGINT PRIMARY KEY AUTO_INCREMENT,"
                    + "user_id BIGINT NOT NULL,"
                    + "username VARCHAR(50) NOT NULL,"
                    + "score INT NOT NULL COMMENT '答对题数',"
                    + "opponent_score INT NOT NULL DEFAULT 0,"
                    + "steps INT NOT NULL DEFAULT 0 COMMENT '前进步数',"
                    + "result VARCHAR(8) NOT NULL COMMENT '胜/负/平',"
                    + "created_at DATETIME DEFAULT CURRENT_TIMESTAMP,"
                    + "INDEX idx_fr_user (user_id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='反诈大闯关成绩'");
            ensured = true;
        }
    }

    public void save(long userId, String username, int score, int opponentScore, int steps, String result) {
        ensure();
        update("INSERT INTO fraud_race(user_id, username, score, opponent_score, steps, result) VALUES(?,?,?,?,?,?)",
                userId, username, score, opponentScore, steps, result);
    }

    /** 擂主榜：按胜场排序，其次看单场最佳成绩。 */
    public List<JSONObject> leaderboard() {
        ensure();
        return queryList("SELECT username, COUNT(*) plays, SUM(result='胜') wins, MAX(score) best_score"
                + " FROM fraud_race GROUP BY user_id, username"
                + " ORDER BY wins DESC, best_score DESC, plays ASC, MIN(created_at) ASC LIMIT 10", rs -> {
            JSONObject o = new JSONObject();
            o.put("username", rs.getString("username"));
            o.put("plays", rs.getInt("plays"));
            o.put("wins", rs.getInt("wins"));
            o.put("bestScore", rs.getInt("best_score"));
            return o;
        });
    }
}
