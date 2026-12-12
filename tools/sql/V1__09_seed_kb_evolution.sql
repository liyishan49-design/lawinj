-- ===========================================================================
-- LawDesk 统一工作台 · V1__09 口径演进 5 条导入（由 lawdesk-migration/scripts/import_kb.py 自动生成，勿手改）
--   源：D:\最高法实务答复与口径库\最高法实务答复与口径库.html（第 1975 行起）
--   安全：源文件前 1974 行（过期 Firebase token + 明文 Google apiKey）整段丢弃；
--         生成前对提取结果做过 AIza/firebase/googleapis/apiKey 扫描，结果为空。
-- ===========================================================================
--   幂等：uk_evo_ext(ext_id) 去重

SET NAMES utf8mb4;

INSERT INTO `lv_kb_evolution`
  (`ext_id`,`dispute_topic`,`old_rule`,`new_rule`,`doc_ref`,`effective_date`,
   `legal_basis`,`transition_guidance`,`category`,`status`,`hash`)
VALUES
  ('evo-labor-01','劳动者自愿书面承诺“放弃缴纳社保”后的效力与解除补偿','部分法院以劳动者事后反悔索赔违背诚实信用原则为由，驳回经济补偿金诉请','明确认定放弃社保约定或承诺一律无效，劳动者以此被迫解除的依法支持经济补偿','法释〔2025〕12号 第19条','2025-09-01 起施行', '《劳动争议解释（二）》（法释〔2025〕12号）第19条；《劳动合同法》第38条','用人单位补缴社保后，可就已直接发放给劳动者的社保现金补贴主张返还。','labor','active','cc791fed806174c0697aa666ad346902bd90421d580581e2e5dc407561e97fd9')
ON DUPLICATE KEY UPDATE `dispute_topic`=VALUES(`dispute_topic`),`old_rule`=VALUES(`old_rule`),
  `new_rule`=VALUES(`new_rule`),`doc_ref`=VALUES(`doc_ref`),`effective_date`=VALUES(`effective_date`),
  `legal_basis`=VALUES(`legal_basis`),`transition_guidance`=VALUES(`transition_guidance`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_evolution`
  (`ext_id`,`dispute_topic`,`old_rule`,`new_rule`,`doc_ref`,`effective_date`,
   `legal_basis`,`transition_guidance`,`category`,`status`,`hash`)
VALUES
  ('evo-labor-02','工伤认定不服是否必须先经行政复议前置程序','2004年旧条例及〔2005〕行他字第19号答复曾要求先申请行政复议再起诉','废止〔2005〕行他字第19号答复，工伤认定争议可直接起诉或自愿先复议','法释〔2013〕7号废止 + 条例第55条','已全面清理现行适用', '《法释〔2013〕7号》废止决定；现行《工伤保险条例》第55条','对工伤认定决定不服可直接提起行政诉讼；对经办机构核定待遇数额不服仍需先复议。','labor','active','917e676a9a2be1c1e204801260b16d95a6de83152ff23cb74083e36b68124438')
ON DUPLICATE KEY UPDATE `dispute_topic`=VALUES(`dispute_topic`),`old_rule`=VALUES(`old_rule`),
  `new_rule`=VALUES(`new_rule`),`doc_ref`=VALUES(`doc_ref`),`effective_date`=VALUES(`effective_date`),
  `legal_basis`=VALUES(`legal_basis`),`transition_guidance`=VALUES(`transition_guidance`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_evolution`
  (`ext_id`,`dispute_topic`,`old_rule`,`new_rule`,`doc_ref`,`effective_date`,
   `legal_basis`,`transition_guidance`,`category`,`status`,`hash`)
VALUES
  ('evo-01','非破产情形股东出资加速到期','原则上不支持加速到期（仅限具备破产原因不申请破产等两种极端情形）','公司不能清偿到期债务的，债权人即可主张未届出资期限股东直接清偿','新《公司法》第54条 + 最高法民二庭法答网','2026-10-18 最新明确', '《公司法》（2023修订）第54条；最高人民法院民二庭《法答网精选答问》','个案诉讼支持直接清偿；进入破产程序后统一适用入库规则。','enforcement','active','93d69daeb90d9ac596f87cf8b896587bc22b052b7461be99f9ad52eaeb849628')
ON DUPLICATE KEY UPDATE `dispute_topic`=VALUES(`dispute_topic`),`old_rule`=VALUES(`old_rule`),
  `new_rule`=VALUES(`new_rule`),`doc_ref`=VALUES(`doc_ref`),`effective_date`=VALUES(`effective_date`),
  `legal_basis`=VALUES(`legal_basis`),`transition_guidance`=VALUES(`transition_guidance`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_evolution`
  (`ext_id`,`dispute_topic`,`old_rule`,`new_rule`,`doc_ref`,`effective_date`,
   `legal_basis`,`transition_guidance`,`category`,`status`,`hash`)
VALUES
  ('evo-02','涉刑民交叉纠纷合同效力与受理审查','部分法院以交易一方涉嫌诈骗等刑事犯罪为由直接适用“先刑后民”驳回起诉','民事合同并不当然无效，非同一法律事实应当继续实体审理合同效力','法释〔2026〕19号','2026-09-22 起施行', '《法释〔2026〕19号》第3条、第7条、第15条','公安不立案、撤案或检察院不起诉后另行提起民事诉讼的法院应当受理。','commercial','active','221a54d3f59bb8b3ff57cafbfbf71be7fd6545d151a0b8c6956c4e9abdc7539f')
ON DUPLICATE KEY UPDATE `dispute_topic`=VALUES(`dispute_topic`),`old_rule`=VALUES(`old_rule`),
  `new_rule`=VALUES(`new_rule`),`doc_ref`=VALUES(`doc_ref`),`effective_date`=VALUES(`effective_date`),
  `legal_basis`=VALUES(`legal_basis`),`transition_guidance`=VALUES(`transition_guidance`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_evolution`
  (`ext_id`,`dispute_topic`,`old_rule`,`new_rule`,`doc_ref`,`effective_date`,
   `legal_basis`,`transition_guidance`,`category`,`status`,`hash`)
VALUES
  ('evo-exec-bankruptcy','破产受理裁定作出后、执行法院收到通知前作出的以物抵债裁定效力','部分执行法院以尚未收到破产受理通知为由认定抵债有效','破产受理裁定作出时即自动中止执行，晚于破产受理作出日的以物抵债裁定一律无效','2026 法答网第37批 · 破产法第19条','2026-02-05 最新明确', '《企业破产法》第19条；最高法执行局《法答网精选答问（第三十七批）》','破产管理人比对裁定落款日期，凡晚于破产受理日的立即申请撤销并追回财产。','enforcement','active','c6bddf5ed45d03e1c79dc166029ad9843dbbaf43772aacdd3814b0e972c01d40')
ON DUPLICATE KEY UPDATE `dispute_topic`=VALUES(`dispute_topic`),`old_rule`=VALUES(`old_rule`),
  `new_rule`=VALUES(`new_rule`),`doc_ref`=VALUES(`doc_ref`),`effective_date`=VALUES(`effective_date`),
  `legal_basis`=VALUES(`legal_basis`),`transition_guidance`=VALUES(`transition_guidance`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

-- 校验：SELECT COUNT(*) FROM lv_kb_evolution;  -- 期望 5
