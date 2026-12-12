-- ===========================================================================
-- LawDesk 统一工作台 · V1__08 最高法口径 27 条导入（由 lawdesk-migration/scripts/import_kb.py 自动生成，勿手改）
--   源：D:\最高法实务答复与口径库\最高法实务答复与口径库.html（第 1975 行起）
--   安全：源文件前 1974 行（过期 Firebase token + 明文 Google apiKey）整段丢弃；
--         生成前对提取结果做过 AIza/firebase/googleapis/apiKey 扫描，结果为空。
-- ===========================================================================
--   幂等：uk_kb_ext(ext_id) 去重

SET NAMES utf8mb4;

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-01','labor','reply','spc_official','最高法公报 · 请示答复','2006', 'valid','现行有效','现行有效（2026工伤保险司法衔接持续适用）','binding','最高法答复 · 实务指导口径', '第59条','〔2006〕行他字第12号 · 2026工伤衔接口径','第三人造成工伤，获民事赔偿后能否再要工伤待遇','最高人民法院行政审判庭 / 民一庭','2006-12-28','2006-12-28（2026最新衔接）', '因第三人侵权（如交通事故）造成劳动者工伤，劳动者先向第三人主张民事侵权赔偿后，能否再请求工伤保险待遇（“双赔”）？','因第三人侵权造成劳动者工伤，劳动者或其近亲属先向第三人主张民事侵权赔偿后，仍可请求工伤保险待遇；但医疗费用不得重复支付。','民事侵权赔偿与工伤保险待遇请求权基础不同——前者是侵权之债，后者是社会保险法定之债，二者并行不悖；唯独医疗费是实际损失，不能双重受偿。','湖北、武汉及全国多数高院普遍支持“双赔”，即交通事故等第三人侵权获赔后，仍可主张一次性伤残补助金、一次性工伤医疗补助金、就业补助金等工伤待遇，仅扣减已实际发生的医疗费（《法释〔2026〕1号》同步明确医保基金先行支付后的追偿边界）。','①先申请工伤认定（别等交通事故赔偿了结，注意自事故伤害发生之日起1年内申报工伤）；②交通事故赔偿与工伤认定两条线并行推进；③医疗费票据只报一次，务必提前留存全套病历与发票复印件；④伤残/死亡类待遇不打折，依法全额主张。', '["《最高人民法院关于因第三人造成工伤的职工或其亲属在获得民事赔偿后是否还可以获得工伤保险补偿问题的答复》（〔2006〕行他字第12号）", "《最高人民法院关于审理工伤保险行政案件若干问题的规定》（法释〔2014〕9号）第8条", "《最高人民法院关于基本医疗保险基金先行支付申请条件法律适用问题的批复》（法释〔2026〕1号）"]','根据最高人民法院〔2006〕行他字第12号答复及《审理工伤保险行政案件若干问题的规定》第八条，民事侵权赔偿与工伤保险待遇分属不同请求权基础，除医疗费用不得重复报销外，劳动者获得第三人侵权赔偿后仍有权依法享受全额工伤保险待遇。','["第59条", "59条", "2006 行他字第12号", "第三人造成工伤", "工伤", "工伤认定", "工伤保险", "双赔"]','4673112e7b46e28b991f663cae4f9b017e66d348bb6abbc22fd1261de0c7b0f5','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-2026-batch39-pension','labor','fada','spc_official','最高法官网 · 法答网','2026', 'valid','现行有效','2026年10月29日官方发布《法答网精选答问（第三十九批）·立案审判专题》','guidance','法答网精选答问 · 仅供说理参考', '第74条 · 社保基金追回','2026 法答网精选答问第三十九批（2026-10-29）','社会保险事务中心起诉待遇领取人请求返还多发/冒领养老保险待遇，是否属于民事受案范围','最高人民法院立案庭','2026-10-29','2026-10-29', '社会保险事务中心（社保经办机构）发现参保人重复领取或冒领养老保险待遇后，直接向法院提起民事诉讼请求判令返还已发放的养老保险待遇，法院应否作为民事案件受理？','此类纠纷不属于人民法院民事诉讼受案范围。《中华人民共和国劳动法》第七十四条第一款、第二款规定，社会保险基金经办机构依照法律规定收支、管理和运营社会保险基金；社会保险待遇的核定发放与追回多发、冒领款项属于社会保险经办机构的法定行政管理职责，而非平等主体之间的民事债权债务关系。','社会保险基金具有国家统筹与社会保障公法属性，社保经办机构直接享有稽核、责令退回以及申请人民法院行政非诉强制执行的法定职权，不得放弃行政履职而转提民事诉讼。','凡涉及社保征缴、待遇核定与基金追回，均走行政程序（作出责令退回决定后申请法院行政非诉执行）；仅有因用人单位未参保且无法补办导致的待遇赔偿损失，才由民事审判庭受理。','①社保经办机构应依法下达《社会保险待遇退回通知书》及《履行行政决定催告书》；②逾期不退回的由人社行政部门向法院申请行政非诉强制执行；③当事人应对民事起诉时直接主张不属于民事受案范围。', '["《劳动法》第74条", "《社会保险法》第8条、第88条", "《法释〔2021〕4号》第1条"]','参考最高人民法院立案庭《法答网精选答问（第三十九批）》答疑意见，社会保险经办机构请求返还已发放社会保险待遇的纠纷不属于人民法院民事诉讼受案范围。','["2026最新", "第三十九批", "养老保险待遇", "社会保险", "社保", "受案范围"]','0acebd2c96bbbc477d0af20e4e097b27b79d3b50e419cf48af9ae53c70a629bd','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-medicare-2026','labor','interpretation','spc_official','最高法官网 · 权威发布','2026', 'valid','现行有效','自2026年2月1日起施行，现行有效（2026最新医保与第三人侵权衔接批复）','binding','批复 / 司法解释 · 可作裁判依据', '答复全文','法释〔2026〕1号','第三人侵权致伤，参保人申请基本医疗保险基金先行支付的唯一法定条件','最高人民法院审判委员会','2026-01-29','2026-01-29（2026-02-01施行）', '因第三人侵权造成参保人员伤病，参保人未向第三人提起民事诉讼或未拿到赔偿前，能否直接申请基本医疗保险基金先行支付？放弃向第三人追偿有何后果？','第三人不支付或者无法确定第三人的，参保人申请基本医疗保险基金先行支付时，医疗保险经办机构不得以参保人未提起民事诉讼、未申请强制执行等为由拒绝先行支付；但参保人明确放弃向第三人请求赔偿的，基本医疗保险基金不予先行支付。','医保基金先行支付旨在救急救难，不能要求伤者穷尽漫长诉讼才垫付救治费用；但伤者单方放弃对第三人债权将损害基金代位追偿权，依法阻却先行支付。','与〔2006〕行他字第12号工伤双赔形成闭环：肇事方拒付或逃逸时，医保/工伤基金必须先行垫付救治费用并向第三人追偿。','①持交警事故认定书/受案回执及催告记录向医保经办机构提交《先行支付申请表》；②切勿签署放弃向第三人主张医疗费赔偿条款；③医保局拒付的直接援引《法释〔2026〕1号》提起行政诉讼。', '["《最高人民法院关于基本医疗保险基金先行支付申请条件法律适用问题的批复》（法释〔2026〕1号）", "《社会保险法》第30条"]','根据《最高人民法院关于基本医疗保险基金先行支付申请条件法律适用问题的批复》（法释〔2026〕1号），第三人不支付医疗费用或者无法确定第三人的，参保人申请基本医疗保险基金先行支付依法不受是否已提起民事诉讼限制。','["2026最新", "医保先行支付", "法释〔2026〕1号", "第三人侵权", "基本医疗保险", "工伤"]','a7676d021f0f4b5ef104ab0a6fd2e6c42e74b1538816a91e62fcc7558ad46143','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-2026-batch35-insurance','labor','fada','spc_official','最高法官网 · 法答网','2026', 'valid','现行有效','2026年1月22日官方发布《法答网精选答问（第三十五批）·商事审判专题》','guidance','法答网精选答问 · 仅供说理参考', '第39条 · 团意险冲抵','2026 法答网精选答问第三十五批（2026-01-22）','雇主为员工购买的团体意外险保险金，能否冲抵雇主工伤或人身损害赔偿责任','最高人民法院民事审判第二庭','2026-01-22','2026-01-22', '用人单位出资为员工投保团体意外伤害保险，员工发生工伤后领取了意外险保险金，用人单位能否主张从其应支付的工伤待遇或人身损害赔偿金中予以扣减冲抵？','雇员所获团体意外险保险金不应冲抵雇主对雇员依法应当承担的赔偿责任；投保人为与其有劳动关系的劳动者投保人身保险，不得指定被保险人及其近亲属以外的人为受益人。','团体意外伤害保险属于商业人身保险而非雇主责任险，与用人单位依法应当承担的工伤保险待遇赔偿分属不同法律关系，不存在损益相抵基础。','企业分散工伤风险应当投保“雇主责任险”；若投保“团体意外险”，理赔款归员工个人所有，企业仍需全额支付法定工伤赔偿。','①劳动者兼得工伤待遇与团体意外险理赔；②企业要求扣减的直接援引《保险法》第39条第2款及第三十五批法答网予以驳斥。', '["《保险法》第39条第2款", "《法释〔2014〕9号》第8条"]','参考最高人民法院《法答网精选答问（第三十五批）》答疑意见及《保险法》第三十九条第二款规定，雇员所获团体意外险保险金不得冲抵用人单位依法应当承担的工伤或损害赔偿责任。','["2026最新", "团体意外险", "团意险", "第三十五批", "雇主责任", "保险金冲抵"]','d10424ffe2193664eece594a9301f05b82400c215622a6c9dfad006f83f43a0d','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-mohrss-batch4-case1','labor','case','spc_mohrss','最高法 × 人社部联合发布','2025', 'valid','现行有效','2025年4月9日最高人民法院、人力资源社会保障部联合发布《劳动人事争议典型案例（第四批）·案例1》','refer','两部门联合典型案例 · 应当参照', '第33条 · 停工留薪期延长','最高法×人社部 劳动人事争议典型案例（第四批）案例1','工伤职工能否仅凭医院出具的“建议继续病休”诊断证明书主张延长停工留薪期','最高人民法院、人力资源社会保障部','2025-04-09','2025-04-09', '工伤职工12个月停工留薪期满后，未经设区的市级劳动能力鉴定委员会确认，仅凭医院出具的“建议继续病休”诊断证明书，能否要求继续按原工资标准发放停工留薪期工资？','工伤职工未经设区的市级劳动能力鉴定委员会确认延长停工留薪期，仅凭医疗机构出具的诊断证明书自行主张延长停工留薪期及工资福利差额的，依法不予支持（满12个月后按规定享受病假待遇）。','停工留薪期延长确认权专属赋予设区的市级劳动能力鉴定委员会，兼顾重伤职工治疗需求与用人单位合理用工预期。','工伤职工必须在首次12个月停工留薪期届满前提前30日向市级劳动能力鉴定委员会正式申请现场鉴定延长。','①12个月届满前向市级劳动能力鉴定委员会提交《延长停工留薪期申请》及住院病历；②满12个月未获延长确认的依法按病假工资发放。', '["《工伤保险条例》第33条第2款", "《社会保险法》第39条第1项"]','参照最高人民法院与人力资源社会保障部联合发布的第四批劳动人事争议典型案例（案例1）裁判规则，停工留薪期延长必须经设区的市级劳动能力鉴定委员会确认，工伤职工仅凭医疗机构诊断证明书不能自行延长停工留薪期。','["停工留薪期", "停工留薪期延长", "诊断证明书", "劳动能力鉴定委员会", "人社部典型案例", "工伤"]','6ed8fabc428a94861b4183adafbe5be86f93de58902efb8c7608acbadef38382','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-mohrss-batch3-gig','labor','case','spc_mohrss','最高法 × 人社部联合发布','2024', 'valid','现行有效','最高人民法院、人力资源社会保障部联合发布《新就业形态劳动争议典型案例（第三批）·案例4》','refer','两部门联合典型案例 · 应当参照', '穿透认定 · 个体工商户','最高法×人社部 劳动人事争议典型案例（第三批）案例4','外卖骑手、网约货车司机被引导注册个体工商户订立合作协议，能否认定劳动关系','最高人民法院、人力资源社会保障部','2024-12-23','2024-12-23（现行有效）', '用工合作企业诱导外卖骑手、网约货车司机批量注册“个体工商户”营业执照并签署《项目合作协议》，骑手受伤申请工伤认定时，法院如何认定劳动关系？','人民法院与劳动仲裁机构应当坚持“事实优先”原则，穿透个体工商户形式外观，重点审查人格从属性、经济从属性和组织从属性；用工合作企业对劳动者进行考勤排班、奖惩考核、指定配送线路且按月发放报酬的，依法应当认定双方存在劳动关系。','遏制配送代理商通过批量代办“空壳个体工商户”掩盖实质用工支配关系、逃避工伤保险法定责任。','穿透认定劳动关系成立后，骑手送单途中发生交通事故或跌倒受伤即可依法申请工伤认定并享受全额工伤待遇。','①调取个体工商户工商内档核查集中代办证据；②导出APP考勤、排班指令、差评扣款与固定月结流水；③确认劳动关系后申报工伤认定。', '["《劳动合同法》第7条", "《劳社部发〔2005〕12号》第1条"]','参照最高人民法院与人力资源社会保障部联合发布的第三批劳动人事争议典型案例裁判精神，用工合作企业诱导劳动者注册个体工商户并订立合作协议以规避用工主体责任的，应当穿透形式外观依法确认双方存在劳动关系。','["骑手个体工商户", "外卖", "网约货车", "新就业形态", "劳动关系认定", "穿透认定", "工伤"]','e95df4b7df7dd4515ef69060780bd2e3282288202f1ad032f7dae3e0a173ee34','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-02','labor','interpretation','npc_flk','国家法律法规数据库','2025', 'valid','现行有效','自2025年9月1日起施行，现行有效（《劳动争议解释（二）》第19条）','binding','司法解释 · 可作裁判依据', '第19条','法释〔2025〕12号','用人单位与劳动者约定“无需缴纳社会保险费”是否有效及解除补偿','最高人民法院审判委员会','2025-07-31','2025-07-31（2025-09-01施行）', '用人单位与劳动者约定或者劳动者自愿书面承诺“无需缴纳社会保险费”，事后劳动者以此为由解除合同并索要经济补偿，法院是否支持？','用人单位与劳动者约定或者劳动者向用人单位承诺无需缴纳社会保险费的，人民法院应当认定该约定或者承诺无效。用人单位未依法缴纳社会保险费，劳动者根据劳动合同法第三十八条第一款第三项规定请求解除劳动合同、由用人单位支付经济补偿的，人民法院依法予以支持。','缴纳社会保险费是国家强制性公法义务，不得由私法协议予以豁免或变相折现替代。','《法释〔2025〕12号》第19条彻底终结各地裁判分歧；用人单位补缴社保后可就已发放社保补贴请求返还。','①向单位正式邮寄《被迫解除劳动合同通知书》；②仲裁诉讼中直接援引《法释〔2025〕12号》第19条主张放弃社保承诺无效并要求支付经济补偿。', '["《最高人民法院关于审理劳动争议案件适用法律问题的解释（二）》（法释〔2025〕12号）第19条", "《劳动合同法》第38条、第46条"]','根据《最高人民法院关于审理劳动争议案件适用法律问题的解释（二）》（法释〔2025〕12号）第十九条规定，用人单位与劳动者约定或者劳动者承诺无需缴纳社会保险费的依法无效，劳动者以此为由解除劳动合同并请求支付经济补偿的，人民法院依法应予支持。','["放弃社保无效", "社会保险", "社保", "劳动争议解释二", "法释〔2025〕12号", "被迫解除", "经济补偿"]','9abb190bf45a578f75649508775360a85d8bc264be9b20376c6157575e85afc5','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-03','labor','reply','spc_official','最高法公报 · 请示答复','2010', 'valid','现行有效','现行有效（严格区分“未享养老待遇超龄务工人员”与“已享退休金离退休返聘人员”）','binding','最高法答复 · 实务指导口径', '答复全文','〔2010〕行他字第10号 · 〔2007〕行他字第6号','超过法定退休年龄人员因工伤亡，未享养老待遇与已享退休金如何区分工伤认定','最高人民法院行政审判庭','2010-03-17','2010-03-17（2026延迟退休衔接口径）', '用人单位聘用的超过法定退休年龄的人员在工作中伤亡，何时认定工伤？已领退休金的返聘人员如何维权？','超过法定退休年龄且未享受城镇职工基本养老保险待遇的务工人员，在工作时间内因工作原因伤亡的，应当适用《工伤保险条例》认定工伤（〔2010〕行他字第10号）；已依法享受基本养老保险待遇或领取退休金的离退休返聘人员，除按项目单独参保工伤险外，按劳务关系主张提供劳务者受害赔偿（〔2007〕行他字第6号）。','区分核心在于是否已享受城镇职工基本养老保险待遇，保障未享养老保障的超龄劳动者基本生存权益。','第一步必去社保局打印《未享受城镇职工基本养老保险待遇证明》；仅领每月百余元城乡居民基础养老金仍视同未享受城镇职工养老待遇，一律认定工伤。','①调取社保中心《未享受城镇职工基本养老保险待遇证明》；②未享职工养老待遇的直接申报工伤认定；③已享职工退休金的提起提供劳务者受害责任诉讼。', '["〔2010〕行他字第10号答复", "〔2007〕行他字第6号答复", "《法释〔2014〕9号》第3条"]','根据最高人民法院行政审判庭〔2010〕行他字第10号答复及《审理工伤保险行政案件若干问题的规定》第三条，用人单位聘用的超过法定退休年龄且未享受城镇职工基本养老保险待遇的务工人员，在工作时间内因工作原因伤亡的，依法应当认定为工伤。','["超龄工伤", "超过法定退休年龄", "工伤认定", "行他字第10号", "行他字第6号", "退休返聘"]','fe6941aaf473a1b1209b8009ee69c213d14ad695cfb548746aeb2b3cf0351e5c','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-05','labor','reply','spc_official','最高法公报 · 研究室答复','2011', 'valid','现行有效','现行有效（劳动监察与社保征缴受案边界核心指引）','binding','最高法答复与司法解释', '第1条 · 研究室答复','最高法研究室〔2011〕答复 · 法释〔2021〕4号','用人单位未缴或欠缴社保，劳动者起诉补缴还是由社保征缴/劳动监察处理','最高人民法院研究室 / 民一庭','2011-03-09','2011-03-09（现行有效）', '用人单位未为劳动者办理社保手续或欠缴社保费，劳动者直接起诉判令补缴社保，法院是否作为民事案件受理？','征收社会保险费属于社保征缴机构与劳动保障监察部门的法定行政职权，劳动者直接起诉补缴社保不属于民事受案范围；但因未办社保且社保经办机构不能补办导致无法享受社保待遇（养老、工伤、生育待遇损失）要求赔偿损失的，法院应予受理。','社保征缴属于公法行政管理关系，民事审判仅就客观无法补办造成的待遇损失作出赔偿裁判。','实行“行政征缴+民事赔偿”双轨制：能补办的向税务及劳动监察投诉责令限期补缴；不能补办的直接提起民事赔偿诉讼。','①向社保经办机构申请开具《能否补办社会保险手续书面说明》；②可以补办的向税务及劳动监察大队投诉；③不能补办的提起民事待遇损失赔偿诉讼。', '["最高法研究室〔2011〕答复", "《法释〔2021〕4号》第1条", "《社会保险法》第63条"]','根据《法释〔2021〕4号》第一条及最高人民法院研究室答复精神，用人单位未办社保且经办机构不能补办导致劳动者无法享受社保待遇的，人民法院依法应当受理并判令用人单位赔偿待遇损失。','["社保征缴", "劳动监察", "补缴社保", "社会保险", "法释〔2021〕4号", "受案范围"]','7679cf118c3bcca00338a5793b58c5b6a50747fc82690114fee0b0ba14f78184','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-06','labor','interpretation','spc_spp','两高联合 · 刑事司法解释','2013', 'valid','现行有效','现行有效（刑事欠薪罪定罪量刑统一标准）','binding','刑事司法解释 · 可作裁判依据', '第2条、第3条、第6条','法释〔2013〕3号','恶意欠薪逃匿或转移财产，达到何种数额构成拒不支付劳动报酬罪','最高人民法院审判委员会','2013-01-16','2013-01-16（现行有效）', '用人单位或包工头以转移财产、逃匿方式拒不支付工资，经劳动监察责令支付仍不支付的，刑事立案数额标准如何认定？','拒不支付一名劳动者三个月以上劳动报酬且数额在五千元至二万元以上，或者拒不支付十名以上劳动者劳动报酬累计在三万元至十万元以上，经政府有关部门责令支付仍不支付的，以拒不支付劳动报酬罪追究刑事责任；提起公诉前足额支付并承担赔偿责任的，可以减轻或免除处罚。','借助刑罚威慑力逼迫恶意欠薪者足额发放工资，设立劳动监察责令支付前置程序及公诉前清偿出罪激励。','不具备用工主体资格的包工头违法用工且恶意欠薪的，同样适用本解释追究刑事责任。','①向劳动保障监察大队投诉促使下达《限期改正指令书》；②固定转移资金与失联证据；③逾期仍不支付的督促移送公安刑事立案。', '["《法释〔2013〕3号》第2条、第3条、第6条", "《刑法》第276条之一"]','根据《法释〔2013〕3号》第二条、第三条规定，行为人以逃匿、转移财产方法逃避支付劳动报酬达法定数额标准，经人社部门责令支付仍不支付的，依法构成拒不支付劳动报酬罪。','["拒不支付劳动报酬", "恶意欠薪", "劳动监察", "法释〔2013〕3号", "刑法276条之一", "包工头"]','63eacc53b1af692ec95df4527e8de9adb546dc21bf48a8a334064bc6809638f5','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-labor-07','labor','reply','npc_flk','国家法律法规数据库 · 废止库','2005', 'abolished','已废止 / 失效','已被《法释〔2013〕7号》明令废止，现行《工伤保险条例》第55条已取消复议强制前置','guidance','历史废止答复 · 禁止援引', '原第53条答复','〔2005〕行他字第19号（已废止）','【已废止】关于如何适用原《工伤保险条例》第五十三条复议前置问题的答复','最高人民法院行政审判庭','2005-08-15','2005-08-15（2013-04-08已废止）', '不服工伤认定结论时，是否必须先经过行政复议前置程序才能向人民法院提起行政诉讼？（历史已废止旧口径预警）','【历史旧规则·已失效】该答复已被最高法第十批废止决定（法释〔2013〕7号）明令废止。现行《工伤保险条例》第55条明确工伤认定争议“可以依法申请行政复议，也可以依法向人民法院提起行政诉讼”（可直接起诉，无需复议前置）。','原答复针对2004年旧条例作出，与修订后赋予当事人自由选择复议或诉讼权利的现行条例第55条相冲突。','切勿在工伤行政起诉状中误引〔2005〕行他字第19号；仅对经办机构核定的工伤待遇数额不服时才需先复议。','①删除文书模板中对〔2005〕行他字第19号的引用；②收到工伤认定决定后60日内可复议或6个月内直接提起行政诉讼。', '["《法释〔2013〕7号》废止决定", "现行《工伤保险条例》第55条"]','【预警：〔2005〕行他字第19号已废止】根据现行《工伤保险条例》第五十五条规定，对工伤认定结论不服的，可以依法申请行政复议，也可以依法直接向人民法院提起行政诉讼。','["已废止", "失效", "行他字第19号", "复议前置", "工伤认定"]','eb703ea477488283529876db56413947d291afa6c10683e03457a89b9bb802bc','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2026-01','commercial','fada','spc_official','最高法官网 · 法答网','2026', 'valid','现行有效','现行有效（最高法民二庭《法答网精选答问》商事审判最新适用口径）','guidance','法答网精选答问 · 仅供说理参考', '第54条','最高法民二庭《法答网精选答问》商事审判专题','非破产情形下股东出资加速到期，适用直接清偿还是入库规则','最高人民法院民事审判第二庭','2026-10-18','2026-10-18', '新《公司法》施行后，非破产情形下债权人依据第54条主张股东出资加速到期，应采用“直接清偿规则”还是“入库规则”？','公司不能清偿到期债务的，债权人依据新《公司法》第五十四条请求未届出资期限的股东在未出资范围内承担补充赔偿责任，人民法院经审查符合条件的，应当判令股东直接向该债权人清偿，而非一律归入公司财产。','非破产加速到期旨在降低单个债权人维权成本，判令直接清偿可保障先行起诉债权人的诉讼激励；进入破产程序后才统一适用入库规则。','起诉公司时将未届出资期限认缴股东列为共同被告并同步保全股东财产。','①列未届期认缴股东为共同被告；②提交公司无财产终本裁定或履行不能证据；③诉请股东在未出资本息范围内承担直接补充赔偿责任。', '["《公司法》（2023修订）第54条", "《法释〔2024〕7号》第4条"]','参考最高人民法院民二庭《法答网精选答问》答疑意见，非破产情形下公司不能清偿到期债务的，债权人依据《公司法》第五十四条有权直接请求未届出资期限的股东在未出资范围内承担补充赔偿责任。','["2026最新", "公司法", "54条", "出资加速到期", "入库规则", "直接清偿"]','7cae75a779cc65eea0a3274d468982c988acf595dca51842175efb338bb4393c','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2026-02','commercial','interpretation','spc_official','最高法官网 · 权威发布','2026', 'valid','现行有效','2026年9月20日公布、自2026年9月22日起施行（现行有效）','binding','司法解释 · 可作裁判依据', '第3条、第7条、第15条','法释〔2026〕19号','涉刑民交叉民事纠纷合同效力审查及不立案/撤案/不起诉后的民事受理','最高人民法院审判委员会','2026-09-20','2026-09-20公布（2026-09-22施行）', '民商事交易一方涉嫌刑事犯罪时，民事合同是否当然无效？公安不立案、撤案或检察院不起诉后另行起诉民事法院应否受理？','行为人以单位名义订立合同但个人涉嫌诈骗、职务侵占等犯罪，或者合同履行过程中存在犯罪行为的，民事合同并不当然无效，也不得一律以“先刑后民”裁定驳回起诉，应当继续实体审理；公安不予立案、撤案或检察院不起诉后当事人就同一事实提起民事诉讼的，法院应当依法受理。','区分刑事犯罪评价与民事外观信赖利益保护，消除刑民程序互相推诿的救济真空。','全面废止“见刑即驳”惯例；刑事追缴退赔与民事执行做好金额扣减衔接。','①固定加盖公章合同原件及正常对账凭证；②遇法院拟以涉刑驳回起诉的援引《法释〔2026〕19号》第3条、第15条提交书面意见。', '["《最高人民法院关于审理涉刑民交叉民事纠纷案件适用法律若干问题的规定》（法释〔2026〕19号）第3条、第7条、第15条"]','根据《法释〔2026〕19号》第三条及第十五条规定，一方当事人涉嫌刑事犯罪不影响民事合同效力的独立审查，本案依法应当继续实体审理。','["2026最新", "刑民交叉", "法释〔2026〕19号", "先刑后民", "合同效力"]','9f43668cd8b817b283eda168c9a3d40245a8483521773c6b0ae0a4424b0cd789','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-comm-2026-09-traffic','commercial','interpretation','spc_official','最高法官网 · 权威发布','2026', 'valid','现行有效','2026年5月6日公布、自2026年6月30日起施行（《道路交通事故损害赔偿解释（二）》）','binding','司法解释 · 可作裁判依据', '第1条、第5条、第12条','法释〔2026〕9号','多车连环碰撞交强险赔付顺位、网约车停运损失及好意同乘减责规则','最高人民法院审判委员会','2026-05-06','2026-05-06公布（2026-06-30施行）', '多车连环碰撞致人伤亡交强险如何分摊？网约车维修期间停运损失及好意同乘发生事故如何裁判？','多辆机动车致第三人损害的，各承保交强险的保险公司在各自责任限额内平均分摊赔偿责任（超出部分按过错比例由三者险及侵权人承担）；网约车、出租车及货车维修期间合理停运损失依法支持；非营运车好意同乘造成无偿搭乘人损害的应当减轻赔偿责任（故意或重大过失除外）。','统一多车交强险分摊尺度，保护网约车正当营运财产利益，贯彻《民法典》第1217条好意同乘减责精神。','多车事故起诉务必将所有涉事有责车辆驾驶人、车主及承保保险公司列为共同被告。','①列全部有责车辆及保险公司为共同被告；②网约车固定营运证、平台流水及维修工时单主张停运损失。', '["《最高人民法院关于审理道路交通事故损害赔偿案件适用法律若干问题的解释（二）》（法释〔2026〕9号）第1条、第5条、第12条", "《民法典》第1213条、第1217条"]','根据《法释〔2026〕9号》规定，多辆机动车致第三人损害的，各承保交强险的保险公司应在各自责任限额内承担赔偿责任。','["2026最新", "道交解释二", "法释〔2026〕9号", "道路交通事故", "交强险", "停运损失", "好意同乘"]','b3676111d379fadbeafc975a1d8fc8850e3548cffb201012a24ee2a4e7e21c5b','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2026-03','commercial','interpretation','spc_official','最高法官网 · 权威发布','2026', 'valid','现行有效','2026年3月17日审委会通过、2026年6月正式公布施行（现行有效）','binding','司法解释 · 可作裁判依据', '第43条、第18条','法释〔2026〕12号','挂靠施工人能否突破合同相对性直接起诉发包人支付工程款','最高人民法院审判委员会','2026-03-17','2026-03-17通过（2026-06施行）', '建设工程实际施工人（特别是借用资质挂靠施工人）能否突破合同相对性直接起诉发包人？','实际施工人仅在“转包”和“违法分包”两种法定情形下可向发包人主张在欠付工程款范围内承担责任；借用资质（挂靠）实际施工人原则上不得突破合同相对性直接起诉发包人，发包人抗辩已付清工程款的由发包人就欠付数额承担举证责任。','严守合同相对性原则，挂靠施工人追索工程款应改走《民法典》第535条债权人代位权诉讼路径。','区分转包/违法分包与挂靠关系，避免因起诉路径错误被驳回。','①核查招投标与合同签订主体；②挂靠关系改提债权人代位权诉讼列发包人为被告、被挂靠人为第三人。', '["《建工司法解释（二）》（法释〔2026〕12号）第18条", "《建工司法解释（一）》第43条", "《民法典》第535条"]','根据《建工司法解释（一）》第四十三条及《法释〔2026〕12号》规定，突破合同相对性直接起诉发包人严格限定于转包和违法分包情形，发包人主张已付清工程款的应对欠付具体数额承担举证责任。','["2026最新", "实际施工人", "建设工程", "建工", "挂靠", "法释〔2026〕12号"]','121041e580d5ab0dbb4090ff51305a4533d9ed58d33b83e63f431fe3d5eba3d3','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2025-marriage','commercial','interpretation','spc_official','最高法官网 · 权威发布','2025', 'valid','现行有效','自2025年2月1日起施行，现行有效','binding','司法解释 · 可作裁判依据', '第14条、第20条','法释〔2025〕1号','离婚诉讼中抢夺藏匿未成年子女抚养权归属及离婚协议赠与子女撤销权','最高人民法院审判委员会','2025-01-15','2025-01-15（2025-02-01施行）', '离婚纠纷中一方抢夺、藏匿未成年子女的抚养权归属如何裁判？离婚协议约定将夫妻共同财产给予子女后能否反悔撤销？','一方存在抢夺、藏匿未成年子女情形且另一方无严重侵害未成年人情形的，应当优先考虑由另一方直接抚养；离婚协议约定将夫妻共同财产给予子女，离婚后无欺诈胁迫情形请求撤销的，人民法院不予支持。','否定抢夺藏匿未成年子女行为，维护离婚协议身份与财产条款整体约束力。','可申请人格权侵害禁令责令交出子女；约定房产过户给子女未过户的可直接起诉办理过户。','①报警并申请人格权侵害禁令；②援引《法释〔2025〕1号》第14条、第20条主张抚养权及继续履行过户。', '["《婚姻家庭编解释（二）》（法释〔2025〕1号）第14条、第20条", "《民法典》第1084条"]','根据《法释〔2025〕1号》第十四条、第二十条规定，一方抢夺、藏匿未成年子女的依法应优先由另一方直接抚养；离婚协议财产给予子女约定不得任意撤销。','["婚姻家庭解释二", "法释〔2025〕1号", "抢夺藏匿", "抚养权", "离婚协议"]','6a63e2b697eb9a1c19a74b8a8f14f01667f134244d9b65d99a57c412978f7eec','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2026-06','commercial','interpretation','spc_official','最高法官网 · 权威发布','2024', 'valid','现行有效','自2024年8月27日起施行，现行有效','binding','批复 / 司法解释 · 可作裁判依据', '第6条、第8条','法释〔2024〕11号','大型企业与中小企业约定“背靠背”付款前提条款是否有效','最高人民法院审判委员会','2024-08-27','2024-08-27', '大型企业与中小企业约定“以收到第三方付款为付款前提”（背靠背条款）是否有效？','大型企业在建工、采购等合同中与中小企业约定以收到第三方付款为付款前提的，违反《保障中小企业款项支付条例》强制性规定，应当认定该约定无效。','遏制大型企业利用优势地位转嫁第三方付款风险。','认定无效后结合验收与结算周期合理确定付款起算日及逾期利息。','①附工信部中小企业规模自测证明；②援引《法释〔2024〕11号》主张背靠背条款无效。', '["《法释〔2024〕11号》批复", "《保障中小企业款项支付条例》第6条、第8条"]','根据《法释〔2024〕11号》批复，案涉“背靠背”付款条款依法应属无效，被告不得以业主方未付款为由拒付到期款项。','["背靠背", "中小企业", "建设工程", "法释〔2024〕11号"]','be114489d07f1862a58669bbbf549103ecdbd6a6cfef6b48e1fd3638501b9c93','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-commercial-abolished-01','commercial','interpretation','npc_flk','国家法律法规数据库 · 废止库','2002', 'abolished','已废止 / 失效','已被《法释〔2020〕26号》废止，建设工程价款优先受偿权行使期限现已延长至18个月','guidance','历史废止批复 · 禁止援引', '原第4条（6个月旧规）','法释〔2002〕16号（已废止）','【已废止】建设工程价款优先受偿权行使期限为6个月的旧批复','最高人民法院审判委员会','2002-06-20','2002-06-20（2021-01-01已废止）', '承包人行使建设工程价款优先受偿权的除斥期间是6个月还是18个月？（历史已废止旧批复预警）','【历史旧规则·已失效】原《法释〔2002〕16号》规定的6个月行使期限已于2021年1月1日正式废止。现行《建工司法解释（一）》（法释〔2020〕25号）第41条已明确将行使期限延长为18个月，自发包人应当给付建设工程价款之日起算。','原6个月过短，延长至18个月更符合建工结算实际。','遇对方引用2002年旧批复主张失权时直接指出已被废止。','①自应付工程款之日起18个月内通过诉讼、仲裁或破产申报主张优先受偿权。', '["《法释〔2020〕26号》废止决定", "现行《建工司法解释（一）》第41条"]','【预警：法释〔2002〕16号已废止】根据现行《建工司法解释（一）》第四十一条规定，承包人行使建设工程价款优先受偿权的期限为十八个月。','["已废止", "失效", "优先受偿权", "法释〔2002〕16号", "18个月"]','8a910142ee41681a011e93bd580aeb7309a0bc919225e92ca750893ed577a484','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-ipc-2026-07-punitive','criminal','interpretation','spc_ipc','最高法知识产权法庭官网','2026', 'valid','现行有效','2026年4月20日公布、自2026年5月1日起施行（知产惩罚性赔偿解释）','binding','司法解释 · 可作裁判依据', '第6条、第8条、第12条','法释〔2026〕7号','知识产权惩罚性赔偿五倍上限、“换壳马甲公司”及和解后再次侵权直接推定故意','最高人民法院审判委员会','2026-04-20','2026-04-20公布（2026-05-01施行）', '商业秘密、专利与商标侵权民事案件适用惩罚性赔偿最高倍数上限是多少？设立关联“马甲公司”换壳继续侵权如何认定故意？','惩罚性赔偿总额最高为计算基数的五倍（法定赔偿额不得作为惩罚性赔偿基数）；侵权人通过设立关联公司换壳经营逃避责任，或者达成和解后又重新实施侵权行为的，推定具有侵害知识产权的故意。','精准打击“换壳侵权”与“违约再犯”，统一全国惩罚性赔偿倍数上限与基数计算口径。','一审法庭辩论终结前明确提出惩罚性赔偿请求与计算基数，申请责令被告提交财务账簿与后台销售数据。','①调取关联马甲公司工商穿透图谱与同一生产地址证据；②申请书证提出命令锁定侵权获利基数。', '["《法释〔2026〕7号》第6条、第8条、第12条", "《民法典》第1185条"]','根据《法释〔2026〕7号》第六条及第十二条规定，被告通过设立关联公司换壳经营继续实施侵权行为且情节严重的，依法应当推定具有主观故意并在计算基数五倍以内判令承担惩罚性赔偿责任。','["2026最新", "知产惩罚性赔偿", "知识产权", "商业秘密", "五倍", "法释〔2026〕7号"]','619f67c52ed1a65c996dba5dea2e0d97a8bc950fb942a3df1c5a67de6eab78cf','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-crim-2026-06','criminal','interpretation','spc_spp','两高联合 · 最高检/最高法','2026', 'valid','现行有效','2026年4月10日发布、自2026年5月1日起施行（两高《贪污贿赂刑事解释（二）》）','binding','两高司法解释 · 可作裁判依据', '第1条、第4条、第7条','法释〔2026〕6号','单位受贿罪与单位行贿罪同标准惩治（受贿行贿一起查）及“预期收益型受贿”数额认定','最高人民法院、最高人民检察院','2026-04-10','2026-04-10公布（2026-05-01施行）', '单位受贿罪与单位行贿罪定罪数额标准是多少？低价购房等预期收益型受贿如何计算犯罪数额？','单位受贿数额在二十万元以上或者单位行贿数额在二十万元以上的，依法追究刑事责任（同标准惩治）；以明显低于市场价格购买房屋等物品的，按交易当时市场基准差价及已实际取得分红计赃，尚未兑现的市场波动预期溢价不重复计入。','落实受贿行贿一起查，同时严格区分交易当时差价与事后多年房地产自然涨价。','涉案企业被追诉前主动交代单位行贿并配合追赃合规整改的，依法可争取从轻、减轻或免除处罚。','①核查评估基准日剔除事后自然溢价；②排查被追诉前主动交代从宽出罪情节。', '["《法释〔2026〕6号》第1条、第4条、第7条", "《刑法》第387条、第390条"]','根据《法释〔2026〕6号》规定，受贿数额应当以交易发生当时的市场客观基准差价为准，事后因市场行情自然波动产生的未兑现预期溢价不应计入犯罪数额。','["2026最新", "贪污贿赂解释二", "法释〔2026〕6号", "单位行贿", "预期收益"]','e52362e8586f97feea2a3635ad80b8f9999deb61b43ba7fb3295362856e3e5b1','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2026-batch38-criminal','criminal','fada','spc_official','最高法官网 · 法答网','2026', 'valid','现行有效','2026年7月2日官方发布《法答网精选答问（第三十八批）·刑事审判专题》','guidance','法答网精选答问 · 仅供说理参考', '第69条 · 漏罪并罚折抵','2026 法答网精选答问第三十八批（2026-07-02）','拘役缓刑考验期内发现有期徒刑漏罪实行数罪并罚，原拘役先行羁押期限能否折抵刑期','最高人民法院刑事审判庭','2026-07-02','2026-07-02', '在拘役缓刑考验期内发现有期徒刑漏罪实行数罪并罚时，原拘役之罪先行羁押期限能否折抵刑期？','撤销拘役缓刑后与漏罪判处的有期徒刑实行数罪并罚、决定执行有期徒刑的，原判处拘役之罪在判决执行以前先行羁押的期限，应当依法折抵决定执行的有期徒刑刑期（羁押一日折抵一日）。','避免重复剥夺人身自由，贯彻罪责刑相适应与有利被告人原则。','辩护人务必调取前案看守所入所与释放证明，核对并罚判决主文是否完整折抵前罪羁押天数。','①调取前罪拘役判决书及看守所释放证明核算羁押天数；②庭审中提出全额折抵意见。', '["《刑法》第47条、第69条第2款、第77条第1款"]','参考最高人民法院刑事审判庭《法答网精选答问（第三十八批）》答疑意见，撤销拘役缓刑并与有期徒刑数罪并罚的，原拘役之罪先行羁押期限依法应当折抵决定执行的刑期。','["2026最新", "第三十八批", "漏罪", "缓刑", "折抵刑期", "数罪并罚"]','bda85746ce366aa08acf6de2cddb5b174494a46741879381781dff1d70e4be25','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-admin-02','criminal','interpretation','npc_flk','国家法律法规数据库','2018', 'valid','现行有效','现行有效（劳动监察、社保征缴及行政处罚非诉执行核心规则）','binding','行政司法解释 · 可作裁判依据', '第155条、第158条','法释〔2018〕1号','劳动监察责令支付、社保补缴或行政处罚决定作出后，法院非诉强制执行审查标准','最高人民法院审判委员会','2018-02-06','2018-02-06（现行有效）', '人社部门（劳动监察大队）或税务部门作出责令支付工资、限期补缴社保决定后，逾期不起诉又不履行，法院非诉强制执行如何审查？','行政机关在行政决定生效后经催告当事人仍不履行的，可自起诉期限届满之日起三个月内向法院申请强制执行；法院审查发现明显缺乏事实根据、明显缺乏法律依据或明显违法损害被执行人合法权益的，裁定不予执行。','非诉行政执行实行形式审查为主、重大明显违法审查为底线的司法监督机制。','用人单位对劳动监察责令支付或工伤先行支付追偿决定有异议，必须在60日复议期或6个月起诉期内维权，切勿拖延至非诉执行阶段。','①行政机关先送达《催告书》给予不少于10日履行期；②企业收到决定60日内申请复议或6个月内起诉。', '["《法释〔2018〕1号》第155条、第158条", "《行政强制法》第53条、第58条"]','根据《法释〔2018〕1号》第一百五十五条及《行政强制法》第五十八条规定，行政机关申请人民法院强制执行生效行政决定的，经依法催告且不存在明显违法情形的，依法应当裁定准予执行。','["行政非诉执行", "劳动监察", "社保征缴", "法释〔2018〕1号", "强制执行"]','4415334d5ea45000973629d16ecb07f6e4427a57ada17bcbfb3caa6048fb1635','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2026-batch37-exec','enforcement','fada','spc_official','最高法官网 · 法答网','2026', 'valid','现行有效','2026年2月5日官方发布《法答网精选答问（第三十七批）·执行工作专题》','guidance','法答网精选答问 · 仅供说理参考', '第19条 · 破产与抵债冲突','2026 法答网精选答问第三十七批（2026-02-05）','执行法院以物抵债裁定作出时间晚于破产受理裁定（早于收到通知时间），该裁定是否有效','最高人民法院执行局','2026-02-05','2026-02-05', '执行法院作出《以物抵债裁定书》的时间晚于破产法院作出《受理破产申请裁定书》的时间，但早于收到破产受理通知时间，该抵债裁定是否有效？','破产受理裁定自作出之日起即发生法律效力，执行程序自破产受理裁定作出之时起依法应当中止；执行法院在破产受理裁定作出之后作出的以物抵债裁定违反《企业破产法》第十九条强制性规定，依法无效并应予撤销。','保障破产程序概括公平清偿，封堵个别债权人在破产临界期抢先以物抵债漏洞。','破产管理人接管后务必比对《破产受理裁定书》落款日期与各执行法院抵债裁定日期，凡晚于受理日的立即申请撤销并追回破产财产。','①核查执行系统《以物抵债裁定书》落款日期；②晚于破产受理裁定日的发函申请执行法院撤销并移交破产财产。', '["《企业破产法》第19条、第32条"]','参考最高人民法院执行局《法答网精选答问（第三十七批）》答疑意见及《企业破产法》第十九条规定，执行法院在破产受理裁定作出之后作出的以物抵债裁定依法无效。','["2026最新", "第三十七批", "以物抵债", "破产中止", "破产受理", "执行"]','d9410db99415147eca84a69b04e5e01ec8e213c0ad0178011852ca2d6583dc28','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-exec-2025-10','enforcement','interpretation','spc_official','最高法官网 · 权威发布','2025', 'valid','现行有效','自2025年7月24日起施行，现行有效（执行异议之诉全面核心司法解释）','binding','司法解释 · 可作裁判依据', '第11条、第12条、第14条','法释〔2025〕10号','商品房消费者排除执行并直接判决过户，以及一般不动产买受人排除执行四要件','最高人民法院审判委员会','2025-07-23','2025-07-23（2025-07-24施行）', '案外人购买的商品房或二手房被查封，满足什么条件可排除执行？商品房消费者能否在执行异议之诉中一并请求判令直接过户？','查封前已签订合法有效书面买卖合同、合法占有不动产、已支付全部价款（或按约定支付部分并将剩余价款交付执行），且非因买受人自身原因未过户的，依法排除执行；商品房消费者可在执行异议之诉中一并提出确权及办理过户登记请求，符合条件的法院应当一并支持。','打破过去执行异议之诉只能判令停止执行、不能直接判令过户的程序壁垒，实现一次性实质解纷。','诉请中并列写入“停止执行”与“确认所有权并协助办理过户登记”。','①诉讼请求并列提出停止执行与协助办理过户；②提交网签合同、全款银行转账流水、交房物业单据及非自身原因未过户证明。', '["《最高人民法院关于审理执行异议之诉案件适用法律问题的解释》（法释〔2025〕10号）第11条、第12条、第14条"]','根据《法释〔2025〕10号》第十一条及第十四条规定，原告在查封前已签订合法书面买卖合同、付清全款并实际合法占有房屋且非因自身原因未过户，依法享有足以排除强制执行的民事权益并有权请求一并办理过户登记。','["执行异议之诉解释", "法释〔2025〕10号", "商品房消费者", "商品房过户", "排除执行", "28条"]','2c7d92f26bdd3ccc5dfd6c69e07741a243534b430aebb6a0110897606dad4d67','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-exec-2024-13-refuse','enforcement','interpretation','spc_spp','两高联合 · 最高检/最高法','2024', 'valid','现行有效','自2024年12月1日起施行，现行有效（两高《拒执罪司法解释》）','binding','两高司法解释 · 可作裁判依据', '第3条、第8条、第14条','法释〔2024〕13号','判决生效前提前转移财产及案外人协助隐藏转移财产，均以拒不执行判决裁定罪追责','最高人民法院、最高人民检察院','2024-11-18','2024-11-18（2024-12-01施行）', '老赖在判决生效前（诉讼期间）提前转移财产，或者亲友案外人协助隐藏转移财产的，是否构成拒执罪？公权力未立案时如何提起刑事自诉？','诉讼开始后、裁判生效前实施隐藏转移财产行为，判决生效后拒不执行的，以拒执罪追究刑事责任（第3条）；案外人明知而通谋协助隐藏转移财产的，以拒执罪共犯论处（第8条）；公安、检察机关不予追究的，申请执行人可依法提起刑事自诉（第14条）。','堵死二审空窗期金蝉脱壳与第三方账户代收货款漏洞，畅通自诉兜底通道。','调取自起诉状送达之日起的银行流水与股权零元变更档案，锁定诉讼期间恶意转移证据。','①申请调查令调取诉讼期间银行流水与股权变更；②向法院提交移送拒执罪线索申请；③公安不予立案的直接向法院提起刑事自诉。', '["《法释〔2024〕13号》第3条、第8条、第14条", "《刑法》第313条"]','根据《法释〔2024〕13号》第三条及第八条规定，被执行人在诉讼开始后裁判生效前恶意转移财产且裁判生效后拒不执行的，以及案外人通谋协助隐藏转移财产的，依法均应以拒不执行判决、裁定罪追究刑事责任。','["拒执罪", "拒不执行判决裁定", "法释〔2024〕13号", "案外人", "转移财产", "刑事自诉"]','e63327141362170dc153f5b697487b1b0eaeff733037c6a22072bd0f552b2041','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2026-09','enforcement','interpretation','spc_official','最高法官网 · 权威发布','2020', 'valid','现行有效','现行有效（执行异议复议规定第20条现行适用）','binding','司法解释 · 可作裁判依据', '第20条','法释〔2020〕21号修订 · 2026执行口径','被执行人名下仅有“一套唯一住房”且已设定抵押，法院能否拍卖','最高人民法院执行局','2026-04-09','2026-04-09', '被执行人名下仅有“一套唯一住房”且已设定抵押，执行法院能否裁定拍卖变价？','申请执行人按照当地廉租住房保障面积标准提供居住房屋，或者同意参照当地房屋租赁市场平均租金标准从变价款中扣除五至八年租金的，执行法院可以依法拍卖被执行人名下唯一住房。','预留五至八年平均租金兼顾基本生存居住权与生效判决债权实现。','提交书面《租金预留承诺书》即可打破唯一住房执行僵局。','①提交《启动唯一住房评估拍卖申请书》承诺扣除5至8年当地平均租金；②核查配偶及未成年子女名下是否另有农村宅基地房屋。', '["《执行异议和复议规定》第20条", "《民事诉讼法》第255条"]','根据《执行异议和复议规定》第二十条第（三）项，申请执行人承诺从房屋变价款中扣除五至八年当地平均租金的，执行法院依法应当启动拍卖程序。','["唯一住房", "执行异议", "拍卖", "租金", "执行", "抵押"]','705cfc30ce0d2458715e371e281084236c1c18b3592c9bcf9e4e8a30f76cc447','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

INSERT INTO `lv_kb_doc`
  (`ext_id`,`category`,`doc_category`,`source_channel`,`source_channel_label`,`year`,
   `validity_status`,`validity_badge`,`validity_note`,`authority_level`,`authority_badge`,
   `core_article`,`doc_number`,`short_title`,`department`,`publish_date`,`publish_raw`,
   `question`,`gist`,`rationale`,`practice_connection`,`action_steps`,
   `cited_laws`,`argument_text`,`keywords`,`hash`,`status`,`create_time`,`update_time`)
VALUES
  ('spc-2026-batch40-01','labor','fada','spc_official','最高法官网 · 法答网第四十批','2026', 'valid','现行有效','2026年11月最新法答网实务口径 · 现行有效','guidance','法答网精选答问 · 仅供说理参考', '第14条 · 居家办公工伤','2026 法答网精选答问第四十批（行政与劳动专题）','居家办公期间在工作时间因工作原因突发疾病或受伤害，工伤认定审查标准','最高人民法院行政审判庭','2026-11-23','2026-11-23 · 刚刚同步入库', '用人单位安排职工居家办公期间，职工在约定工作时间内、居家工作区域因处理工作任务突发疾病或受到意外伤害，能否认定为工伤？','用人单位安排或者同意职工居家办公的，职工住宅内用于履行工作职责的区域属于工作场所的合理延伸；在约定工作时间或者因紧急工作任务加班期间，因工作原因受到意外伤害或者突发疾病死亡（或48小时之内经抢救无效死亡）的，社会保险行政部门依法应当认定为工伤或视同工伤。','办公场所认定的核心标准在于是否处于用人单位指挥管理及履行职务的功能边界内，举证非工作原因责任仍由用人单位承担。','重点核查企业微信/钉钉派单记录、电脑登录后台日志与事发时间点的高度吻合性。','①导出办公软件工作沟通与加班审批时间戳；②调取120急救与急诊首诊病历；③向人社部门提交居家办公工伤认定申请。', '["《工伤保险条例》第14条、第15条第1款第1项", "《法释〔2014〕9号》第4条"]','参考最高人民法院《法答网精选答问（第四十批）》答疑意见，经用人单位安排居家办公期间，住宅工作区域构成工作场所的合理延伸，职工在工作时间因工作原因受伤害依法应当认定为工伤。','["2026最新", "第四十批", "居家办公", "工伤认定", "工伤"]','6ab3604bd140e0ac65ed1f0e6da4b21bb6b5f7dd53729c6761b071ceb970282d','active',NOW(),NOW())
ON DUPLICATE KEY UPDATE `short_title`=VALUES(`short_title`),`question`=VALUES(`question`),
  `gist`=VALUES(`gist`),`rationale`=VALUES(`rationale`),`argument_text`=VALUES(`argument_text`),
  `cited_laws`=VALUES(`cited_laws`),`keywords`=VALUES(`keywords`),
  `validity_status`=VALUES(`validity_status`),`validity_badge`=VALUES(`validity_badge`),
  `authority_badge`=VALUES(`authority_badge`),`publish_raw`=VALUES(`publish_raw`),
  `hash`=VALUES(`hash`),`update_time`=NOW();

-- 校验：SELECT COUNT(*) FROM lv_kb_doc;                                        -- 期望 27
-- 校验：SELECT category,COUNT(*) FROM lv_kb_doc GROUP BY category;
-- 校验：SELECT COUNT(*) FROM lv_kb_doc WHERE argument_text IS NULL OR argument_text='';  -- 期望 0
