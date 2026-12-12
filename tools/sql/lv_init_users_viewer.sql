SET NAMES utf8mb4;
DELETE FROM sys_user_role WHERE user_id = 2104;
DELETE FROM sys_user WHERE user_id = 2104;
INSERT INTO sys_user(user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, login_ip, login_date, pwd_update_date, create_by, create_time, update_by, update_time, remark)
SELECT 2104, 2102, 'viewer01', '只读演示', '00', '', '', '0', '', password, '0', '0', '', NULL, NULL, 'admin', NOW(), '', NULL, '只读角色演示账号'
FROM sys_user WHERE user_id = 1;
INSERT INTO sys_user_role(user_id, role_id) VALUES (2104, 2103);
SELECT u.user_id, u.user_name, u.nick_name, GROUP_CONCAT(ur.role_id) AS roles FROM sys_user u LEFT JOIN sys_user_role ur ON ur.user_id = u.user_id WHERE u.user_id = 2104 GROUP BY u.user_id;
