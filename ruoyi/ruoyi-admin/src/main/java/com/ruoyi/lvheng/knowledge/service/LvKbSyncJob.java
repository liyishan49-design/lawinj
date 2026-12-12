package com.ruoyi.lvheng.knowledge.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 口径库 / 法条库自动联网增量更新的后台调度。
 *
 * <ul>
 *   <li>启动后 30 秒做一次检查（对应「启动检查」设置，取 {@code boot_check}）；</li>
 *   <li>此后每 30 分钟检查一次「是否到达巡检间隔」（默认 24 小时），到点才真正发起抓取；</li>
 *   <li>断网时由 {@link LvKbSyncService#syncAll(boolean)} 内部静默跳过并写「离线跳过」日志；</li>
 *   <li>本类只负责节拍，绝不向外抛异常，避免影响本地办案主流程。</li>
 * </ul>
 */
@Component
public class LvKbSyncJob
{
    private static final Logger log = LoggerFactory.getLogger(LvKbSyncJob.class);

    @Autowired
    private LvKbSyncService syncService;

    /** 启动检查：延迟 30 秒。 */
    @Scheduled(initialDelay = 30_000, fixedDelay = Long.MAX_VALUE)
    public void bootCheck()
    {
        try
        {
            Object boot = syncService.settings().get("boot_check");
            if (!"1".equals(String.valueOf(boot)))
            {
                return;
            }
            Object summary = syncService.syncIfDue();
            log.info("口径库启动检查完成：{}", summary);
        }
        catch (Exception e)
        {
            log.warn("口径库启动检查跳过：{}", e.getMessage());
        }
    }

    /** 周期节拍：每 30 分钟看一次是否到达巡检间隔。 */
    @Scheduled(initialDelay = 120_000, fixedDelay = 1_800_000)
    public void tick()
    {
        try
        {
            syncService.syncIfDue();
        }
        catch (Exception e)
        {
            log.warn("口径库定时巡检跳过：{}", e.getMessage());
        }
    }

    /**
     * 信源失效自动恢复：每 15 分钟探活一次到期的 DEGRADED / FAILED 信源。
     * 断网由 healDue() 内部识别并直接跳过（不累加失败次数），本方法只兜住异常。
     */
    @Scheduled(initialDelay = 300_000, fixedDelay = 900_000)
    public void heal()
    {
        try
        {
            Object summary = syncService.healDue();
            log.debug("信源自动探活完成：{}", summary);
        }
        catch (Exception e)
        {
            log.warn("信源自动探活跳过：{}", e.getMessage());
        }
    }
}
