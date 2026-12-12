package com.ruoyi.lvheng.core.service;

import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ruoyi.lvheng.core.domain.LvPresence;
import com.ruoyi.lvheng.core.mapper.LvPresenceMapper;

/**
 * 成员在岗状态：状态推断与脱敏展示。
 *
 * 推断优先级（高→低）：
 *   1. 审批联动（已批请假 → leave，已批出差 → trip）—— 11/28 接审批中心后接入
 *   2. 今日开庭日程（开庭前 2 小时至结束后 1 小时 → court）—— 待日程表接入
 *   3. 手动状态（在 until 之内）
 *   4. 心跳 15 分钟内 → office
 *   5. 兜底 → offline
 *
 * 隐私：只存状态/说明/心跳，不存坐标、IP、设备指纹、日程标题、客户名、案件名。
 *
 * @author lvheng
 */
@Service
public class LvPresenceService
{
    /** 心跳有效窗口（分钟） */
    private static final int PING_WINDOW_MIN = 15;

    /** 手动状态默认有效期（小时），未指定 until 时按此计算 */
    private static final int MANUAL_HOURS = 12;

    public static final String OFFICE = "office";
    public static final String COURT = "court";
    public static final String FIELD = "field";
    public static final String TRIP = "trip";
    public static final String REMOTE = "remote";
    public static final String LEAVE = "leave";
    public static final String OFFLINE = "offline";
    public static final String AWAY = "away";

    private static final Map<String, String> DEFAULT_LABELS = new LinkedHashMap<>();

    static
    {
        DEFAULT_LABELS.put(OFFICE, "在所");
        DEFAULT_LABELS.put(COURT, "开庭");
        DEFAULT_LABELS.put(FIELD, "外勤");
        DEFAULT_LABELS.put(TRIP, "出差");
        DEFAULT_LABELS.put(REMOTE, "远程");
        DEFAULT_LABELS.put(LEAVE, "请假");
        DEFAULT_LABELS.put(OFFLINE, "不在线");
        DEFAULT_LABELS.put(AWAY, "暂离");
    }

    @Autowired
    private LvPresenceMapper presenceMapper;

    /** 判断是否合法状态 */
    public boolean validState(String state)
    {
        return state != null && DEFAULT_LABELS.containsKey(state) && !AWAY.equals(state);
    }

    /** 根据一行原始记录算出「真实状态」 */
    public String resolve(LvPresence row, Date now)
    {
        if (row == null)
        {
            return OFFLINE;
        }
        String manual = row.getState();
        boolean isManual = "manual".equals(row.getSource()) || "approval".equals(row.getSource());
        if (isManual && manual != null && validState(manual))
        {
            Date until = row.getUntil();
            if (until == null || until.after(now))
            {
                return manual;
            }
        }
        Date ping = row.getLastPing();
        if (ping != null && now.getTime() - ping.getTime() <= PING_WINDOW_MIN * 60_000L)
        {
            return OFFICE;
        }
        return OFFLINE;
    }

    /** 心跳：没有记录则建一条，有则只更新时间 */
    public LvPresence ping(Long userId, String nickName)
    {
        Date now = new Date();
        LvPresence row = presenceMapper.selectByUser(userId);
        if (row == null)
        {
            row = new LvPresence();
            row.setUserId(userId);
            row.setState(OFFICE);
            row.setSource("auto");
            row.setIsPublic(1);
            row.setLastPing(now);
            row.setCreateBy(nickName);
            row.setCreateTime(now);
            row.setUpdateTime(now);
            presenceMapper.insert(row);
            return row;
        }
        row.setSource(existingManualAlive(row, now) ? row.getSource() : "auto");
        row.setState(resolve(row, now));
        row.setLastPing(now);
        row.setUpdateTime(now);
        presenceMapper.update(row);
        return row;
    }

    private boolean existingManualAlive(LvPresence row, Date now)
    {
        boolean isManual = "manual".equals(row.getSource()) || "approval".equals(row.getSource());
        if (!isManual)
        {
            return false;
        }
        Date until = row.getUntil();
        return until == null || until.after(now);
    }

    /** 设置手动状态 */
    public LvPresence setManual(Long userId, String nickName, String state, String note, Date until, Integer isPublic)
    {
        Date now = new Date();
        LvPresence row = presenceMapper.selectByUser(userId);
        boolean create = row == null;
        if (create)
        {
            row = new LvPresence();
            row.setUserId(userId);
            row.setCreateBy(nickName);
            row.setCreateTime(now);
            row.setLastPing(now);
        }
        row.setState(state);
        row.setSource("manual");
        row.setNote(note);
        row.setUntil(until != null ? until : new Date(now.getTime() + MANUAL_HOURS * 3_600_000L));
        row.setIsPublic(isPublic == null ? 1 : isPublic);
        row.setUpdateBy(nickName);
        row.setUpdateTime(now);
        if (create)
        {
            presenceMapper.insert(row);
        }
        else
        {
            presenceMapper.update(row);
        }
        return row;
    }

    /**
     * 审批联动设置状态（已批请假 → leave，已批出差 → trip）。
     * 复用 setManual 的写入逻辑，仅把来源标记为 approval，便于看板区分「审批联动」与「自己设置」。
     */
    public LvPresence setSystemState(Long userId, String nickName, String state, String note, int hours)
    {
        int h = hours > 0 ? hours : MANUAL_HOURS;
        Date until = new Date(System.currentTimeMillis() + h * 3_600_000L);
        LvPresence row = setManual(userId, nickName, state, note, until, 1);
        row.setSource("approval");
        row.setUpdateTime(new Date());
        presenceMapper.update(row);
        return row;
    }

    /** 清除手动状态，回到自动推断 */
    public LvPresence clearManual(Long userId, String nickName)
    {
        Date now = new Date();
        LvPresence row = presenceMapper.selectByUser(userId);
        if (row == null)
        {
            row = new LvPresence();
            row.setUserId(userId);
            row.setState(OFFICE);
            row.setSource("auto");
            row.setIsPublic(1);
            row.setLastPing(now);
            row.setCreateBy(nickName);
            row.setCreateTime(now);
            row.setUpdateTime(now);
            presenceMapper.insert(row);
            return row;
        }
        row.setSource("auto");
        row.setState(resolve(row, now));
        row.setNote(null);
        row.setUntil(null);
        row.setUpdateBy(nickName);
        row.setUpdateTime(now);
        presenceMapper.update(row);
        return row;
    }

    /** 看板：真实状态 + 脱敏说明 */
    public List<LvPresence> board(Long selfId, boolean isAdmin, Map<String, String> labels)
    {
        Date now = new Date();
        List<LvPresence> rows = presenceMapper.selectBoard();
        List<LvPresence> out = new ArrayList<>();
        for (LvPresence row : rows)
        {
            if (row.getUserId() == null)
            {
                continue;
            }
            boolean self = selfId != null && selfId.equals(row.getUserId());
            String real = resolve(row, now);
            boolean hidden = row.getIsPublic() != null && row.getIsPublic() == 0 && !self && !isAdmin;
            row.setSelf(self);
            row.setState(hidden ? AWAY : real);
            row.setStateLabel(labels.getOrDefault(hidden ? AWAY : real, real));
            row.setNoteView(hidden ? null : row.getNote());
            row.setSource(hidden ? "hidden" : (row.getSource() == null ? "auto" : row.getSource()));
            out.add(row);
        }
        return out;
    }

    /** 聚合统计（只有数量，管理员与普通成员看到的一样） */
    public Map<String, Object> summary(Map<String, String> labels)
    {
        Date now = new Date();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String key : new String[] { OFFICE, COURT, FIELD, TRIP, REMOTE, LEAVE, OFFLINE })
        {
            counts.put(key, 0);
        }
        int total = 0;
        for (LvPresence row : presenceMapper.selectBoard())
        {
            if (row.getUserId() == null)
            {
                continue;
            }
            total++;
            String real = resolve(row, now);
            counts.put(real, counts.getOrDefault(real, 0) + 1);
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map.Entry<String, Integer> e : counts.entrySet())
        {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("state", e.getKey());
            one.put("label", labels.getOrDefault(e.getKey(), e.getKey()));
            one.put("count", e.getValue());
            items.add(one);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("total", total);
        res.put("items", items);
        return res;
    }

    /** 默认标签（配置缺失时用） */
    public Map<String, String> defaultLabels()
    {
        return new LinkedHashMap<>(DEFAULT_LABELS);
    }
}
