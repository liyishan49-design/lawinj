-- =============================================
-- 律衡软件授权表（单行，id = 1）
-- 执行：mysql -ulvheng -p*** lvheng < lv_license.sql
-- 幂等：可重复执行（CREATE TABLE IF NOT EXISTS）
-- 说明：
--   1) 授权文件（.lic）由 tools/license/keygen.py 生成，通过 POST /lv/license/import 导入；
--   2) 导入时会做 upsert，不需要手工往这张表写数据；
--   3) 没有记录（或记录被 DELETE）时系统走 30 天 / 3 席位试用。
-- =============================================

CREATE TABLE IF NOT EXISTS lv_license (
  id          BIGINT       NOT NULL                COMMENT '主键，固定 1（单行表）',
  customer    VARCHAR(120)          DEFAULT NULL    COMMENT '客户名称（律所名）',
  machine     VARCHAR(40)           DEFAULT NULL    COMMENT '机器码，* 表示不绑机器（站点授权）',
  seats       INT          NOT NULL DEFAULT 0       COMMENT '授权席位（启用账号上限）',
  edition     VARCHAR(20)           DEFAULT NULL    COMMENT '版本：trial/basic/standard/enterprise',
  features    VARCHAR(500)          DEFAULT NULL    COMMENT '功能点，逗号分隔（contract,approval,client...）',
  issued      VARCHAR(20)           DEFAULT NULL    COMMENT '签发日期 yyyy-MM-dd',
  expire      VARCHAR(20)           DEFAULT NULL    COMMENT '到期日期 yyyy-MM-dd',
  raw_text    MEDIUMTEXT                            COMMENT '导入的 .lic 文件原文（JSON）',
  sig         VARCHAR(128)          DEFAULT NULL    COMMENT 'HMAC-SHA256 签名（小写十六进制）',
  create_time DATETIME              DEFAULT NULL    COMMENT '创建时间',
  update_time DATETIME              DEFAULT NULL    COMMENT '更新时间',
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='律衡软件授权（单行，id=1）';

-- 参考：后端导入时执行的 upsert（手工热修时可用，正常请走接口）
-- INSERT INTO lv_license (id, customer, machine, seats, edition, features, issued, expire, raw_text, sig, create_time, update_time)
-- VALUES (1, '浙江某某律师事务所', 'ABCD-EFGH-IJKL-MNOP', 30, 'enterprise', 'contract,approval,client',
--         '2026-11-20', '2027-11-19', '{"v":1,...}', '<sig>', NOW(), NOW())
-- ON DUPLICATE KEY UPDATE customer = VALUES(customer), machine = VALUES(machine), seats = VALUES(seats),
--   edition = VALUES(edition), features = VALUES(features), issued = VALUES(issued), expire = VALUES(expire),
--   raw_text = VALUES(raw_text), sig = VALUES(sig), update_time = VALUES(update_time);

-- 说明：试用开始时间存 sys_config，key = 'lv.license.trial_start'，
--       由后端在「首次查询授权状态」时自动写入，不需要在这里预置。
