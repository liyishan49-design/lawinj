-- =====================================================================
-- V1__10_kb_sync.sql   法条库与口径库「自动联网增量更新」支撑表与信源配置
-- 幂等：可重复执行
-- 阶段 4 补丁：为 /lv/kb 联网抓取提供设置表、指纹索引与可用信源配置
-- =====================================================================

-- 1) 自动更新设置（键值表）
CREATE TABLE IF NOT EXISTS `lv_kb_setting` (
  `k` varchar(64) NOT NULL COMMENT '设置键',
  `v` varchar(512) DEFAULT NULL COMMENT '设置值',
  `note` varchar(200) DEFAULT NULL COMMENT '说明',
  `update_time` datetime DEFAULT NULL,
  PRIMARY KEY (`k`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='LawDesk-口径库自动更新设置';

INSERT IGNORE INTO `lv_kb_setting` (`k`,`v`,`note`,`update_time`) VALUES
 ('auto_enabled','1','自动联网增量更新开关（1 开 / 0 关）',NOW()),
 ('interval_hours','24','自动巡检间隔（小时）',NOW()),
 ('boot_check','1','启动后 30 秒首次检查（1 开 / 0 关）',NOW()),
 ('last_sync_at','','最近一次自动巡检时间',NOW()),
 ('last_sync_result','','最近一次自动巡检结果摘要',NOW());

-- 2) 抓取指纹索引（source_url 去重 + 抓取时间排序）
SET @s = (SELECT IF(COUNT(*)=0,
  'ALTER TABLE `lv_kb_doc` ADD INDEX `idx_kb_source_url` (`source_url`(191))',
  'DO 0')
  FROM information_schema.statistics
  WHERE table_schema=DATABASE() AND table_name='lv_kb_doc' AND index_name='idx_kb_source_url');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

SET @s = (SELECT IF(COUNT(*)=0,
  'ALTER TABLE `lv_kb_doc` ADD INDEX `idx_kb_fetched` (`fetched_at`)',
  'DO 0')
  FROM information_schema.statistics
  WHERE table_schema=DATABASE() AND table_name='lv_kb_doc' AND index_name='idx_kb_fetched');
PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;

-- 3) 内置可用官方信源（开箱即用）：指向真实可解析的列表页
UPDATE `lv_kb_source` SET
  `parser`='court_gengduo',
  `url`='https://www.court.gov.cn/fabu/gengduo/16.html,https://www.court.gov.cn/fabu/gengduo/17.html',
  `kind`='html', `enabled`=1, `interval_sec`=86400,
  `update_time`=NOW()
WHERE `code`='spc_official';

UPDATE `lv_kb_source` SET
  `parser`='mohrss_list',
  `url`='https://www.mohrss.gov.cn/xxgk2020/fdzdgknr/zcfg/flfg/',
  `kind`='html', `enabled`=1, `interval_sec`=86400,
  `update_time`=NOW()
WHERE `code`='spc_mohrss';

UPDATE `lv_kb_source` SET
  `parser`='flk_api',
  `url`='https://flk.npc.gov.cn/api/',
  `kind`='json', `enabled`=1, `interval_sec`=604800,
  `update_time`=NOW()
WHERE `code`='npc_flk';

UPDATE `lv_kb_source` SET
  `parser`='spp_list',
  `url`='https://www.spp.gov.cn/spp/flfg/index.shtml',
  `kind`='html', `enabled`=1, `interval_sec`=86400,
  `update_time`=NOW()
WHERE `code`='spc_spp';

-- 4) 新增「法答网精选答问」信源（最高法官网答问口径，真实列表页）
INSERT IGNORE INTO `lv_kb_source`
 (`code`,`label`,`url`,`kind`,`parser`,`enabled`,`interval_sec`,`create_time`,`update_time`)
VALUES
 ('spc_fada','最高法答问口径（法答网）','https://www.court.gov.cn/fabu/gengduo/16.html',
  'html','court_gengduo',0,86400,NOW(),NOW());
