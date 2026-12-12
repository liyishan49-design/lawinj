-- ===========================================================================
-- LawDesk 统一工作台 · V1__06 律诚存量数据迁移（SQLite → MySQL）
--   源库：~/.lvcheng_client_data/lvheng_cases.db
--   2 条 cases 已迁移；timeline/evidence/documents/doc_pages/finance：timeline=0 / evidence=0 / documents=0 / doc_pages=0 / finance=0 / mask_map=0
--   幂等：依靠 lv_case 的 uk_case_legacy(source,legacy_id) 去重，可重复执行
--   字段映射：name→name, case_no→case_no, stage→stage, next_hearing_date→hearing_date,
--             summary→facts, notes→note, 其余劳动/工伤字段→lv_case_labor
-- ===========================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------- case 2
INSERT INTO `lv_case`
  (`user_id`,`name`,`case_no`,`case_type`,`case_type_code`,`amount`,`facts`,`status`,`stage`,
   `hearing_date`,`note`,`source`,`legacy_id`,`create_by`,`create_time`,`update_time`,`del_flag`,`org_id`)
VALUES
  (1,'江西九级工伤演示案','（2026）赣0102民初66号','gongshang','injury',NULL,'九级伤残，已解除劳动关系，主张三项补助金及医疗费。','trial','hearing','2026-12-20','','lvcheng','2','lvcheng','2026-11-30 18:25:23','2026-11-30 19:17:23','0',0)
ON DUPLICATE KEY UPDATE `name`=VALUES(`name`),`case_no`=VALUES(`case_no`),
  `case_type_code`=VALUES(`case_type_code`),`facts`=VALUES(`facts`),`stage`=VALUES(`stage`),
  `hearing_date`=VALUES(`hearing_date`),`note`=VALUES(`note`),`update_time`=VALUES(`update_time`);

INSERT INTO `lv_case_labor` (`case_id`,`region`,`worker_name`,`worker_id_no`,`worker_phone`,`worker_address`,`employer_name`,`employer_credit_code`,`employer_legal_rep`,`employer_phone`,`employer_address`,`position`,`entry_date`,`leave_date`,`wage_monthly`,`social_avg_wage`,`injury_date`,`disability_level`,`medical_fee`,`hospital_days`,`nursing_days`,`stop_work_months`,`transport_fee`,`terminated`,`insurance_paid`,`termination_type`,`illegal_termination`,`overtime_weekday`,`overtime_weekend`,`overtime_holiday`,`annual_leave_days`,`unsigned_months`,`arrears_wage`,`arbitration_commission`,`specials`,`case_subtype`,`lawyer`,`notes`,`summary`,`create_time`,`update_time`)
SELECT c.`id`,'江西省','王小明','','','','江西某机械制造有限公司','','','','','',NULL,'2025-06-30',6000.0,0.0,'2025-03-12',9,0.0,0.0,0.0,0.0,0.0,1,1,'none',0,0.0,0.0,0.0,0.0,0.0,0.0,NULL,'[]','九级伤残','周律师','','九级伤残，已解除劳动关系，主张三项补助金及医疗费。','2026-11-30 18:25:23','2026-11-30 19:17:23' FROM `lv_case` c WHERE c.`source`='lvcheng' AND c.`legacy_id`='2'
ON DUPLICATE KEY UPDATE `region`=VALUES(`region`),`worker_name`=VALUES(`worker_name`),`worker_id_no`=VALUES(`worker_id_no`),`worker_phone`=VALUES(`worker_phone`),`worker_address`=VALUES(`worker_address`),`employer_name`=VALUES(`employer_name`),`employer_credit_code`=VALUES(`employer_credit_code`),`employer_legal_rep`=VALUES(`employer_legal_rep`),`employer_phone`=VALUES(`employer_phone`),`employer_address`=VALUES(`employer_address`),`position`=VALUES(`position`),`entry_date`=VALUES(`entry_date`),`leave_date`=VALUES(`leave_date`),`wage_monthly`=VALUES(`wage_monthly`),`social_avg_wage`=VALUES(`social_avg_wage`),`injury_date`=VALUES(`injury_date`),`disability_level`=VALUES(`disability_level`),`medical_fee`=VALUES(`medical_fee`),`hospital_days`=VALUES(`hospital_days`),`nursing_days`=VALUES(`nursing_days`),`stop_work_months`=VALUES(`stop_work_months`),`transport_fee`=VALUES(`transport_fee`),`terminated`=VALUES(`terminated`),`insurance_paid`=VALUES(`insurance_paid`),`termination_type`=VALUES(`termination_type`),`illegal_termination`=VALUES(`illegal_termination`),`overtime_weekday`=VALUES(`overtime_weekday`),`overtime_weekend`=VALUES(`overtime_weekend`),`overtime_holiday`=VALUES(`overtime_holiday`),`annual_leave_days`=VALUES(`annual_leave_days`),`unsigned_months`=VALUES(`unsigned_months`),`arrears_wage`=VALUES(`arrears_wage`),`arbitration_commission`=VALUES(`arbitration_commission`),`specials`=VALUES(`specials`),`case_subtype`=VALUES(`case_subtype`),`lawyer`=VALUES(`lawyer`),`notes`=VALUES(`notes`),`summary`=VALUES(`summary`);

INSERT INTO `lv_deadline` (`case_id`,`label`,`deadline_type`,`date`,`done`,`reminder_days`,`create_time`)
SELECT c.`id`,'办案期限','labor_arbitration','2026-03-12',0,7,NOW() FROM `lv_case` c
WHERE c.`source`='lvcheng' AND c.`legacy_id`='2'
  AND NOT EXISTS (SELECT 1 FROM `lv_deadline` d WHERE d.`case_id`=c.`id` AND d.`date`='2026-03-12' AND d.`del_flag`='0');

INSERT INTO `lv_case_party` (`case_id`,`role`,`name`,`party_kind`,`phone`,`id_code`,`sort_no`,`create_time`)
SELECT c.`id`,'委托人','王小明','个人','','',0,NOW() FROM `lv_case` c
WHERE c.`source`='lvcheng' AND c.`legacy_id`='2'
  AND NOT EXISTS (SELECT 1 FROM `lv_case_party` p WHERE p.`case_id`=c.`id` AND p.`name`='王小明');

INSERT INTO `lv_case_party` (`case_id`,`role`,`name`,`party_kind`,`phone`,`id_code`,`sort_no`,`create_time`)
SELECT c.`id`,'对方当事人','江西某机械制造有限公司','单位','','',0,NOW() FROM `lv_case` c
WHERE c.`source`='lvcheng' AND c.`legacy_id`='2'
  AND NOT EXISTS (SELECT 1 FROM `lv_case_party` p WHERE p.`case_id`=c.`id` AND p.`name`='江西某机械制造有限公司');

-- ---------------------------------------------------------------- case 3
INSERT INTO `lv_case`
  (`user_id`,`name`,`case_no`,`case_type`,`case_type_code`,`amount`,`facts`,`status`,`stage`,
   `hearing_date`,`note`,`source`,`legacy_id`,`create_by`,`create_time`,`update_time`,`del_flag`,`org_id`)
VALUES
  (1,'某科技公司违法解除劳动争议案','（2026）赣0102民初88号','labor_arbitration','labor',NULL,'未签书面合同、违法解除，主张2N及二倍工资差额。','draft','intake','2027-01-15','','lvcheng','3','lvcheng','2026-11-30 18:25:23','2026-11-30 18:38:29','0',0)
ON DUPLICATE KEY UPDATE `name`=VALUES(`name`),`case_no`=VALUES(`case_no`),
  `case_type_code`=VALUES(`case_type_code`),`facts`=VALUES(`facts`),`stage`=VALUES(`stage`),
  `hearing_date`=VALUES(`hearing_date`),`note`=VALUES(`note`),`update_time`=VALUES(`update_time`);

INSERT INTO `lv_case_labor` (`case_id`,`region`,`worker_name`,`worker_id_no`,`worker_phone`,`worker_address`,`employer_name`,`employer_credit_code`,`employer_legal_rep`,`employer_phone`,`employer_address`,`position`,`entry_date`,`leave_date`,`wage_monthly`,`social_avg_wage`,`injury_date`,`disability_level`,`medical_fee`,`hospital_days`,`nursing_days`,`stop_work_months`,`transport_fee`,`terminated`,`insurance_paid`,`termination_type`,`illegal_termination`,`overtime_weekday`,`overtime_weekend`,`overtime_holiday`,`annual_leave_days`,`unsigned_months`,`arrears_wage`,`arbitration_commission`,`specials`,`case_subtype`,`lawyer`,`notes`,`summary`,`create_time`,`update_time`)
SELECT c.`id`,'江西省','李四','','','','某科技公司','','','','','','2021-03-01','2026-06-30',9000.0,0.0,NULL,0,0.0,0.0,0.0,0.0,0.0,1,0,'illegal',0,0.0,0.0,0.0,0.0,0.0,0.0,NULL,'[]','违法解除2N','陈律师','','未签书面合同、违法解除，主张2N及二倍工资差额。','2026-11-30 18:25:23','2026-11-30 18:38:29' FROM `lv_case` c WHERE c.`source`='lvcheng' AND c.`legacy_id`='3'
ON DUPLICATE KEY UPDATE `region`=VALUES(`region`),`worker_name`=VALUES(`worker_name`),`worker_id_no`=VALUES(`worker_id_no`),`worker_phone`=VALUES(`worker_phone`),`worker_address`=VALUES(`worker_address`),`employer_name`=VALUES(`employer_name`),`employer_credit_code`=VALUES(`employer_credit_code`),`employer_legal_rep`=VALUES(`employer_legal_rep`),`employer_phone`=VALUES(`employer_phone`),`employer_address`=VALUES(`employer_address`),`position`=VALUES(`position`),`entry_date`=VALUES(`entry_date`),`leave_date`=VALUES(`leave_date`),`wage_monthly`=VALUES(`wage_monthly`),`social_avg_wage`=VALUES(`social_avg_wage`),`injury_date`=VALUES(`injury_date`),`disability_level`=VALUES(`disability_level`),`medical_fee`=VALUES(`medical_fee`),`hospital_days`=VALUES(`hospital_days`),`nursing_days`=VALUES(`nursing_days`),`stop_work_months`=VALUES(`stop_work_months`),`transport_fee`=VALUES(`transport_fee`),`terminated`=VALUES(`terminated`),`insurance_paid`=VALUES(`insurance_paid`),`termination_type`=VALUES(`termination_type`),`illegal_termination`=VALUES(`illegal_termination`),`overtime_weekday`=VALUES(`overtime_weekday`),`overtime_weekend`=VALUES(`overtime_weekend`),`overtime_holiday`=VALUES(`overtime_holiday`),`annual_leave_days`=VALUES(`annual_leave_days`),`unsigned_months`=VALUES(`unsigned_months`),`arrears_wage`=VALUES(`arrears_wage`),`arbitration_commission`=VALUES(`arbitration_commission`),`specials`=VALUES(`specials`),`case_subtype`=VALUES(`case_subtype`),`lawyer`=VALUES(`lawyer`),`notes`=VALUES(`notes`),`summary`=VALUES(`summary`);

INSERT INTO `lv_case_party` (`case_id`,`role`,`name`,`party_kind`,`phone`,`id_code`,`sort_no`,`create_time`)
SELECT c.`id`,'委托人','李四','个人','','',0,NOW() FROM `lv_case` c
WHERE c.`source`='lvcheng' AND c.`legacy_id`='3'
  AND NOT EXISTS (SELECT 1 FROM `lv_case_party` p WHERE p.`case_id`=c.`id` AND p.`name`='李四');

INSERT INTO `lv_case_party` (`case_id`,`role`,`name`,`party_kind`,`phone`,`id_code`,`sort_no`,`create_time`)
SELECT c.`id`,'对方当事人','某科技公司','单位','','',0,NOW() FROM `lv_case` c
WHERE c.`source`='lvcheng' AND c.`legacy_id`='3'
  AND NOT EXISTS (SELECT 1 FROM `lv_case_party` p WHERE p.`case_id`=c.`id` AND p.`name`='某科技公司');

-- ---------------------------------------------------------------------------
-- 校验：
--   SELECT id,name,case_no,case_type_code,stage,source,legacy_id FROM lv_case WHERE source='lvcheng';
--   SELECT l.case_no, p.worker_name, p.employer_name FROM lv_case l
--     JOIN lv_case_labor p ON p.case_id=l.id WHERE l.source='lvcheng';
-- ---------------------------------------------------------------------------
