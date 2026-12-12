package com.ruoyi.lvheng.knowledge.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 打开 Spring 的定时任务能力（RuoYi 原生用 Quartz，这里为口径库自动巡检启用轻量 @Scheduled）。
 *
 * <p>放在 lvheng 业务包内，随组件扫描生效，不修改框架层。</p>
 */
@Configuration
@EnableScheduling
public class LvKnowledgeConfig
{
}
