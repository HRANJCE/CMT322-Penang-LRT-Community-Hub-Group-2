/*
 Navicat Premium Dump SQL

 Source Server         : 123
 Source Server Type    : MySQL
 Source Server Version : 80040 (8.0.40)
 Source Host           : localhost:3306
 Source Schema         : project322

 Target Server Type    : MySQL
 Target Server Version : 80040 (8.0.40)
 File Encoding         : 65001

 Date: 14/11/2026 22:04:33
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for account_password_reset
-- ----------------------------
DROP TABLE IF EXISTS `account_password_reset`;
CREATE TABLE `account_password_reset`  (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `account_role` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `account_id` int NOT NULL,
  `token_hash` char(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `expires_at` datetime NOT NULL,
  `used_at` datetime NULL DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_account_reset_hash`(`token_hash` ASC) USING BTREE,
  INDEX `idx_account_reset_owner`(`account_role` ASC, `account_id` ASC, `created_at` ASC) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of account_password_reset
-- ----------------------------

-- ----------------------------
-- Table structure for admin
-- ----------------------------
DROP TABLE IF EXISTS `admin`;
CREATE TABLE `admin`  (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `username` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '账号\r\n',
  `password` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '密码',
  `name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '姓名',
  `avatar` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '头像',
  `role` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '角色',
  `phone` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '电话',
  `email` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '邮箱',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '管理员表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of admin
-- ----------------------------
INSERT INTO `admin` VALUES (2, 'admin', '$2a$10$m6JxotijrgwbIR5Xz6mRP.BWzI.eL5V8cT6L.4dAdeGYX2f0JIyLG', 'Administrator', 'http://localhost:9090/files/download/1775654317187-438e5a2c-9f03-487a-9a35-2feb9f84101f.png', 'ADMIN', '18899990012', 'admin2@xm.com');

-- ----------------------------
-- Table structure for audit_log
-- ----------------------------
DROP TABLE IF EXISTS `audit_log`;
CREATE TABLE `audit_log`  (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `actor_role` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `actor_id` int NOT NULL,
  `action` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `target_type` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `target_id` int NULL DEFAULT NULL,
  `details` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `ip_address` varchar(45) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_audit_actor`(`actor_role` ASC, `actor_id` ASC, `created_at` ASC) USING BTREE,
  INDEX `idx_audit_date`(`created_at` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 27 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of audit_log
-- ----------------------------
INSERT INTO `audit_log` VALUES (1, 'ADMIN', 2, 'NOTICE_CREATE', 'notice', 4, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 05:56:48');
INSERT INTO `audit_log` VALUES (2, 'ADMIN', 2, 'NOTICE_CREATE', 'notice', 5, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 05:58:03');
INSERT INTO `audit_log` VALUES (3, 'USER', 3, 'FEEDBACK_SUBMIT', 'community_feedback', 1, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 13:21:24');
INSERT INTO `audit_log` VALUES (4, 'ADMIN', 2, 'NOTICE_DELETE', 'notice', 1, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 14:10:51');
INSERT INTO `audit_log` VALUES (5, 'ADMIN', 2, 'NOTICE_DELETE', 'notice', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 14:10:53');
INSERT INTO `audit_log` VALUES (6, 'ADMIN', 2, 'NOTICE_DELETE', 'notice', 3, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 14:10:55');
INSERT INTO `audit_log` VALUES (7, 'ADMIN', 2, 'NOTICE_DELETE', 'notice', 4, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 14:10:58');
INSERT INTO `audit_log` VALUES (8, 'ADMIN', 2, 'PROFILE_UPDATE', 'admin', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 15:59:40');
INSERT INTO `audit_log` VALUES (9, 'USER', 4, 'PROFILE_UPDATE', 'community_user', 4, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 16:01:05');
INSERT INTO `audit_log` VALUES (10, 'USER', 7, 'FEEDBACK_SUBMIT', 'community_feedback', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 17:50:35');
INSERT INTO `audit_log` VALUES (11, 'USER', 7, 'FEEDBACK_SUBMIT', 'community_feedback', 3, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 17:56:12');
INSERT INTO `audit_log` VALUES (12, 'USER', 7, 'FEEDBACK_REPLY', 'community_feedback', 3, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 18:00:13');
INSERT INTO `audit_log` VALUES (13, 'USER', 7, 'FEEDBACK_REPLY', 'community_feedback', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 18:00:31');
INSERT INTO `audit_log` VALUES (14, 'ADMIN', 2, 'FEEDBACK_STATUS', 'community_feedback', 3, 'SUBMITTED -> SUBMITTED', '0:0:0:0:0:0:0:1', '2026-11-10 18:02:49');
INSERT INTO `audit_log` VALUES (15, 'ADMIN', 2, 'ACCOUNT_CREATE', 'admin', 3, 'STAFF', '0:0:0:0:0:0:0:1', '2026-11-10 18:19:49');
INSERT INTO `audit_log` VALUES (16, 'STAFF', 3, 'FEEDBACK_STATUS', 'community_feedback', 3, 'SUBMITTED -> CLOSED', '0:0:0:0:0:0:0:1', '2026-11-10 19:23:17');
INSERT INTO `audit_log` VALUES (17, 'STAFF', 3, 'FEEDBACK_STATUS', 'community_feedback', 2, 'SUBMITTED -> CLOSED', '0:0:0:0:0:0:0:1', '2026-11-10 19:25:01');
INSERT INTO `audit_log` VALUES (18, 'USER', 7, 'FEEDBACK_REPLY', 'community_feedback', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:25:34');
INSERT INTO `audit_log` VALUES (19, 'ADMIN', 2, 'CONSTRUCTION_UPDATE', 'construction_update', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:39:34');
INSERT INTO `audit_log` VALUES (20, 'ADMIN', 2, 'CONSTRUCTION_UPDATE', 'construction_update', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:41:14');
INSERT INTO `audit_log` VALUES (21, 'ADMIN', 2, 'CONSTRUCTION_UPDATE', 'construction_update', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:42:50');
INSERT INTO `audit_log` VALUES (22, 'ADMIN', 2, 'CONSTRUCTION_UPDATE', 'construction_update', 2, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:43:23');
INSERT INTO `audit_log` VALUES (23, 'ADMIN', 2, 'NOTICE_UPDATE', 'notice', 5, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:44:08');
INSERT INTO `audit_log` VALUES (24, 'ADMIN', 2, 'NOTICE_CREATE', 'notice', 6, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:44:35');
INSERT INTO `audit_log` VALUES (25, 'ADMIN', 2, 'NOTICE_DELETE', 'notice', 6, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:44:47');
INSERT INTO `audit_log` VALUES (26, 'ADMIN', 2, 'ACCOUNT_DELETE', 'admin', 3, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 19:47:17');

-- ----------------------------
-- Table structure for community_feedback
-- ----------------------------
DROP TABLE IF EXISTS `community_feedback`;
CREATE TABLE `community_feedback`  (
  `id` int NOT NULL AUTO_INCREMENT,
  `user_id` int NOT NULL,
  `construction_id` int NULL DEFAULT NULL,
  `title` varchar(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `category` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `location` varchar(180) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `description` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `status` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'SUBMITTED',
  `staff_reply` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_feedback_user`(`user_id` ASC) USING BTREE,
  INDEX `idx_feedback_status`(`status` ASC) USING BTREE,
  INDEX `fk_feedback_construction`(`construction_id` ASC) USING BTREE,
  CONSTRAINT `fk_feedback_construction` FOREIGN KEY (`construction_id`) REFERENCES `construction_update` (`id`) ON DELETE SET NULL ON UPDATE RESTRICT,
  CONSTRAINT `fk_feedback_user` FOREIGN KEY (`user_id`) REFERENCES `community_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of community_feedback
-- ----------------------------
INSERT INTO `community_feedback` VALUES (1, 3, 2, 'The access route to work is blocked.', 'ROAD_ACCESS', '5.34119, 100.30174', 'I wonder when this road will be repaired? Could you open a temporary passage to facilitate our passage?', 'SUBMITTED', NULL, '2026-11-10 13:21:24', '2026-11-10 13:21:24');
INSERT INTO `community_feedback` VALUES (2, 7, NULL, 'road damage', 'PEDESTRIAN', 'vertu', 'road damage', 'UNDER_REVIEW', 'sloved', '2026-11-10 17:50:35', '2026-11-10 19:25:34');
INSERT INTO `community_feedback` VALUES (3, 7, 1, 'road  damage', 'NOISE', 'vertu', 'road damage', 'CLOSED', 'hello', '2026-11-10 17:56:12', '2026-11-10 19:23:17');

-- ----------------------------
-- Table structure for community_user
-- ----------------------------
DROP TABLE IF EXISTS `community_user`;
CREATE TABLE `community_user`  (
  `id` int NOT NULL AUTO_INCREMENT,
  `username` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `password` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT 'BCrypt hash only',
  `name` varchar(80) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `stakeholder_type` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'RESIDENT',
  `role` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'USER',
  `email` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `phone` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `avatar` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `username`(`username` ASC) USING BTREE,
  INDEX `idx_community_user_type`(`stakeholder_type` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 8 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of community_user
-- ----------------------------
INSERT INTO `community_user` VALUES (1, 'HRJ666', '$2a$10$V7wdBuDdQJGDfE/g91W65uZt/yt41G8u5yB79uYvC91v8YHsyPKqu', 'HRJ666', 'RESIDENT', 'USER', NULL, NULL, NULL, '2026-11-07 18:55:15');
INSERT INTO `community_user` VALUES (2, 'HRJ123', '$2a$10$j7OJ0Cub3Jw.B2Y7GjBGdO0mPYecG0TQMDuvt0bpgVvf0GxHmFO2m', 'HRJ123', 'BUSINESS', 'USER', NULL, NULL, NULL, '2026-11-07 18:56:05');
INSERT INTO `community_user` VALUES (3, 'bilijane', '$2a$10$pv0zwXKaUZmiQkiMSTxReewWa26uXHMJ0GLrW9BTaWj4GcnavqLr6', 'bilijane', 'RESIDENT', 'USER', NULL, NULL, NULL, '2026-11-10 13:15:04');
INSERT INTO `community_user` VALUES (4, 'lizhe', '$2a$10$RocUEeEBzID6ShzmxrfSO.dc4KnHUL.FYXowGg.cwH9Ww5JOr/xRO', 'lizhe', 'BUSINESS', 'USER', NULL, NULL, NULL, '2026-11-10 14:46:05');
INSERT INTO `community_user` VALUES (5, 'LIZHE1', '$2a$10$KMSxVAv9vDF6cP3ly7tcD.769RfK8VtMwxvKrrf2D2dthmkTiKXUS', 'LIZHE', 'RESIDENT', 'USER', '123456@qq.com', '135647895745', NULL, '2026-11-10 17:22:15');
INSERT INTO `community_user` VALUES (6, 'lizhe555', '$2a$10$rQZlDYveFI7iom0vJUPlpOAWz.7FMIN/4ZhCr4ypZHqpL7IDmN3pu', 'lizhe123', 'RESIDENT', 'USER', '12345679@qq.com', '13605495571', NULL, '2026-11-10 17:26:48');
INSERT INTO `community_user` VALUES (7, 'lizheqing', '$2a$10$UAISxOA2janfIECRWx0l0.MYgzKO6/2lQWEzWlmX5mkSan3dfeLXO', 'lizhe789', 'RESIDENT', 'USER', '2940401948@qq.com', '13605495581', NULL, '2026-11-10 17:28:58');

-- ----------------------------
-- Table structure for construction_update
-- ----------------------------
DROP TABLE IF EXISTS `construction_update`;
CREATE TABLE `construction_update`  (
  `id` int NOT NULL AUTO_INCREMENT,
  `title` varchar(180) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `zone` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `road_name` varchar(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `impact_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `start_time` datetime NOT NULL,
  `end_time` datetime NOT NULL,
  `status` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'PLANNED',
  `details` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `alternate_route` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_construction_zone`(`zone` ASC) USING BTREE,
  INDEX `idx_construction_dates`(`start_time` ASC, `end_time` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of construction_update
-- ----------------------------
INSERT INTO `construction_update` VALUES (1, 'DEMO: Temporary lane management near Bayan Lepas', 'Bayan Lepas', 'Jalan Sultan Azlan Shah', 'LANE_RESTRICTION', '2026-11-10 09:00:00', '2026-11-20 18:00:00', 'PLANNED', 'Sample notice for coursework demonstration only. Not an official road closure.', 'Follow official posted traffic directions; demo contains no confirmed detour.', '2026-11-06 16:37:05', '2026-11-06 16:37:05');
INSERT INTO `construction_update` VALUES (2, 'KISDWD', 'VERTU', ' RESAN ', 'GENERAL', '2026-11-02 00:00:00', '2026-11-11 00:00:00', 'PLANNED', 'UUUUU', '', '2026-11-06 16:37:05', '2026-11-10 19:43:23');

-- ----------------------------
-- Table structure for feedback_attachment
-- ----------------------------
DROP TABLE IF EXISTS `feedback_attachment`;
CREATE TABLE `feedback_attachment`  (
  `id` int NOT NULL AUTO_INCREMENT,
  `feedback_id` int NULL DEFAULT NULL,
  `user_id` int NOT NULL,
  `file_name` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `original_name` varchar(180) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `mime_type` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `size_bytes` int NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_feedback_file`(`file_name` ASC) USING BTREE,
  INDEX `idx_attachment_feedback`(`feedback_id` ASC) USING BTREE,
  INDEX `idx_attachment_user`(`user_id` ASC) USING BTREE,
  CONSTRAINT `fk_attachment_feedback` FOREIGN KEY (`feedback_id`) REFERENCES `community_feedback` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT,
  CONSTRAINT `fk_attachment_user` FOREIGN KEY (`user_id`) REFERENCES `community_user` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of feedback_attachment
-- ----------------------------
INSERT INTO `feedback_attachment` VALUES (1, NULL, 3, '8092c6a7-7111-42d9-b994-6c756ba18f5d.png', 'Construction site of Sishui Duay Road in Penang.png', 'image/png', 3390536, '2026-11-10 14:12:34');
INSERT INTO `feedback_attachment` VALUES (2, 2, 7, '19852360-22a8-41b8-a437-f380e0b7d88c.png', '0c1d8683-e3ad-4bf3-8684-9cfe9bc3cbca.png', 'image/png', 3418817, '2026-11-10 17:50:32');
INSERT INTO `feedback_attachment` VALUES (3, 3, 7, '012c02fd-cba3-4645-bf00-f783b6d9b631.png', '0c1d8683-e3ad-4bf3-8684-9cfe9bc3cbca.png', 'image/png', 3418817, '2026-11-10 17:56:09');

-- ----------------------------
-- Table structure for feedback_history
-- ----------------------------
DROP TABLE IF EXISTS `feedback_history`;
CREATE TABLE `feedback_history`  (
  `id` int NOT NULL AUTO_INCREMENT,
  `feedback_id` int NOT NULL,
  `old_status` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  `new_status` varchar(24) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `note` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL,
  `operator_role` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_history_feedback`(`feedback_id` ASC, `created_at` ASC) USING BTREE,
  CONSTRAINT `fk_history_feedback` FOREIGN KEY (`feedback_id`) REFERENCES `community_feedback` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 10 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of feedback_history
-- ----------------------------
INSERT INTO `feedback_history` VALUES (1, 1, NULL, 'SUBMITTED', 'Feedback received', 'USER', '2026-11-10 13:21:24');
INSERT INTO `feedback_history` VALUES (2, 2, NULL, 'SUBMITTED', 'Feedback received', 'USER', '2026-11-10 17:50:35');
INSERT INTO `feedback_history` VALUES (3, 3, NULL, 'SUBMITTED', 'Feedback received', 'USER', '2026-11-10 17:56:12');
INSERT INTO `feedback_history` VALUES (4, 3, 'SUBMITTED', 'SUBMITTED', 'huhu', 'USER', '2026-11-10 18:00:13');
INSERT INTO `feedback_history` VALUES (5, 2, 'SUBMITTED', 'SUBMITTED', 'hurry', 'USER', '2026-11-10 18:00:31');
INSERT INTO `feedback_history` VALUES (6, 3, 'SUBMITTED', 'SUBMITTED', 'hello', 'ADMIN', '2026-11-10 18:02:49');
INSERT INTO `feedback_history` VALUES (7, 3, 'SUBMITTED', 'CLOSED', 'hello', 'STAFF', '2026-11-10 19:23:17');
INSERT INTO `feedback_history` VALUES (8, 2, 'SUBMITTED', 'CLOSED', 'sloved', 'STAFF', '2026-11-10 19:25:01');
INSERT INTO `feedback_history` VALUES (9, 2, 'CLOSED', 'UNDER_REVIEW', 'thank you', 'USER', '2026-11-10 19:25:34');

-- ----------------------------
-- Table structure for feedback_history_locale
-- ----------------------------
DROP TABLE IF EXISTS `feedback_history_locale`;
CREATE TABLE `feedback_history_locale`  (
  `history_id` int NOT NULL,
  `note_locale` varchar(2) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'en',
  PRIMARY KEY (`history_id`) USING BTREE,
  CONSTRAINT `fk_feedback_history_locale` FOREIGN KEY (`history_id`) REFERENCES `feedback_history` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of feedback_history_locale
-- ----------------------------
INSERT INTO `feedback_history_locale` VALUES (1, 'en');
INSERT INTO `feedback_history_locale` VALUES (2, 'en');
INSERT INTO `feedback_history_locale` VALUES (3, 'en');
INSERT INTO `feedback_history_locale` VALUES (4, 'en');
INSERT INTO `feedback_history_locale` VALUES (5, 'en');
INSERT INTO `feedback_history_locale` VALUES (6, 'en');
INSERT INTO `feedback_history_locale` VALUES (7, 'en');
INSERT INTO `feedback_history_locale` VALUES (8, 'en');
INSERT INTO `feedback_history_locale` VALUES (9, 'en');

-- ----------------------------
-- Table structure for feedback_locale
-- ----------------------------
DROP TABLE IF EXISTS `feedback_locale`;
CREATE TABLE `feedback_locale`  (
  `feedback_id` int NOT NULL,
  `author_locale` varchar(2) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL DEFAULT 'en',
  `reply_locale` varchar(2) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NULL DEFAULT NULL,
  PRIMARY KEY (`feedback_id`) USING BTREE,
  CONSTRAINT `fk_feedback_locale_feedback` FOREIGN KEY (`feedback_id`) REFERENCES `community_feedback` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of feedback_locale
-- ----------------------------
INSERT INTO `feedback_locale` VALUES (1, 'en', NULL);
INSERT INTO `feedback_locale` VALUES (2, 'zh', 'en');
INSERT INTO `feedback_locale` VALUES (3, 'en', 'en');

-- ----------------------------
-- Table structure for feedback_map_pin
-- ----------------------------
DROP TABLE IF EXISTS `feedback_map_pin`;
CREATE TABLE `feedback_map_pin`  (
  `feedback_id` int NOT NULL,
  `latitude` decimal(10, 7) NOT NULL,
  `longitude` decimal(10, 7) NOT NULL,
  `show_on_map` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`feedback_id`) USING BTREE,
  INDEX `idx_feedback_pin_public`(`show_on_map` ASC) USING BTREE,
  CONSTRAINT `fk_feedback_map_pin_feedback` FOREIGN KEY (`feedback_id`) REFERENCES `community_feedback` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of feedback_map_pin
-- ----------------------------
INSERT INTO `feedback_map_pin` VALUES (1, 5.3411913, 100.3017393, 1);
INSERT INTO `feedback_map_pin` VALUES (2, 5.3572066, 100.3929636, 0);
INSERT INTO `feedback_map_pin` VALUES (3, 5.2922119, 100.2907774, 0);

-- ----------------------------
-- Table structure for index_translation_cache
-- ----------------------------
DROP TABLE IF EXISTS `index_translation_cache`;
CREATE TABLE `index_translation_cache`  (
  `source_hash` char(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `source_locale` varchar(2) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `target_locale` varchar(2) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `translated_text` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `created_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`source_hash`, `source_locale`, `target_locale`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of index_translation_cache
-- ----------------------------
INSERT INTO `index_translation_cache` VALUES ('08533557b1a70840ce7e72c1de16b5243f567e85eaea7f97499dd318a79d8d69', 'en', 'ms', 'Saya tertanya-tanya bilakah jalan ini akan dibaiki? Bolehkah anda membuka laluan sementara untuk memudahkan kami lalu?', '2026-11-10 14:09:53');
INSERT INTO `index_translation_cache` VALUES ('08533557b1a70840ce7e72c1de16b5243f567e85eaea7f97499dd318a79d8d69', 'en', 'zh', '我想知道这条路什么时候能修好？能不能开辟一条临时通道，方便我们通行？', '2026-11-10 14:09:40');
INSERT INTO `index_translation_cache` VALUES ('171ad56241162694fed8445c8a776e6f932ad65c5472d167b5460a5d67c298be', 'en', 'ms', 'hello', '2026-11-13 20:36:41');
INSERT INTO `index_translation_cache` VALUES ('171ad56241162694fed8445c8a776e6f932ad65c5472d167b5460a5d67c298be', 'en', 'zh', '你好', '2026-11-13 20:37:44');
INSERT INTO `index_translation_cache` VALUES ('271b2a528d5c3a6c2fc6fcadb92515fd6989e7a9543b516556201ad5ab7a7911', 'en', 'ms', '555555555', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('271b2a528d5c3a6c2fc6fcadb92515fd6989e7a9543b516556201ad5ab7a7911', 'en', 'zh', '555555555', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('2bd563d53404ca82349d3aae31011eada88e509bf3061bbe3483506be6d8a3de', 'en', 'ms', 'Selamat datang kepada semua pengguna baharu!', '2026-11-10 05:58:17');
INSERT INTO `index_translation_cache` VALUES ('2bd563d53404ca82349d3aae31011eada88e509bf3061bbe3483506be6d8a3de', 'en', 'zh', '欢迎所有新用户！', '2026-11-10 05:58:16');
INSERT INTO `index_translation_cache` VALUES ('319cd22f98d830b8b21de688a8d35b7ed49b76176178cc8ea734f6905c7b66dd', 'en', 'ms', 'Selamat datang kepada semua pengguna baharu! HHHH', '2026-11-13 11:33:45');
INSERT INTO `index_translation_cache` VALUES ('319cd22f98d830b8b21de688a8d35b7ed49b76176178cc8ea734f6905c7b66dd', 'en', 'zh', '欢迎所有新用户！HHHH', '2026-11-13 11:33:39');
INSERT INTO `index_translation_cache` VALUES ('32b04eeff41248192dcf56d86fc55c9bb75448110741dea18bcf9ead841f70de', 'en', 'ms', 'VERTU', '2026-11-13 11:33:45');
INSERT INTO `index_translation_cache` VALUES ('32b04eeff41248192dcf56d86fc55c9bb75448110741dea18bcf9ead841f70de', 'en', 'zh', 'VERTU', '2026-11-13 11:33:27');
INSERT INTO `index_translation_cache` VALUES ('5b15093858887e269a0e79ec9ea8ff3c9f4bab6f4c59840dc4f6c013e5ef0222', 'en', 'ms', 'vertu', '2026-11-13 20:36:41');
INSERT INTO `index_translation_cache` VALUES ('5b15093858887e269a0e79ec9ea8ff3c9f4bab6f4c59840dc4f6c013e5ef0222', 'en', 'zh', 'vertu', '2026-11-10 17:57:36');
INSERT INTO `index_translation_cache` VALUES ('5cc459a993ce33e89387731ad62c6debaf3c951957584eab8acbb5c7a678485a', 'en', 'ms', 'kerosakan jalan', '2026-11-13 20:36:41');
INSERT INTO `index_translation_cache` VALUES ('5cc459a993ce33e89387731ad62c6debaf3c951957584eab8acbb5c7a678485a', 'en', 'zh', '道路损坏', '2026-11-10 17:57:36');
INSERT INTO `index_translation_cache` VALUES ('5fd7b21330869de9eea82f45461cb9e02963c22af316a18d7eaeeb553521c0cf', 'en', 'ms', '76545678', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('5fd7b21330869de9eea82f45461cb9e02963c22af316a18d7eaeeb553521c0cf', 'en', 'zh', '76545678', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('66535b2d2d00d12a4de02d60c2bd8af36621268757a200bcaa5bb5e63f356c82', 'en', 'ms', '66', '2026-11-10 05:57:29');
INSERT INTO `index_translation_cache` VALUES ('66535b2d2d00d12a4de02d60c2bd8af36621268757a200bcaa5bb5e63f356c82', 'en', 'zh', '66', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('68fad191752b6f48540099d479b2ca596cf1e04aaae415ee07fd6109db85d2f3', 'en', 'ms', '88888888888888', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('68fad191752b6f48540099d479b2ca596cf1e04aaae415ee07fd6109db85d2f3', 'en', 'zh', '88888888888888', '2026-11-10 05:58:25');
INSERT INTO `index_translation_cache` VALUES ('6a8848bd9564e3833c9d6e9f87a90fa81cf73401c3c6c28acad871519d776f33', 'en', 'ms', 'sloved', '2026-11-13 20:36:41');
INSERT INTO `index_translation_cache` VALUES ('6a8848bd9564e3833c9d6e9f87a90fa81cf73401c3c6c28acad871519d776f33', 'en', 'zh', '已解决', '2026-11-13 20:37:44');
INSERT INTO `index_translation_cache` VALUES ('77390987cf1f0c19edc1603995159d52af4ec658e26ff6de8b24b3d5609e37f4', 'en', 'ms', 'kerosakan jalan', '2026-11-13 20:36:41');
INSERT INTO `index_translation_cache` VALUES ('77390987cf1f0c19edc1603995159d52af4ec658e26ff6de8b24b3d5609e37f4', 'en', 'zh', '道路损坏', '2026-11-10 17:57:36');
INSERT INTO `index_translation_cache` VALUES ('7d66bfb3233375ad2bc9222b452f1e15a9cb92500d2d7ada0ec3d367f2cec954', 'zh', 'en', 'vertu', '2026-11-10 17:56:25');
INSERT INTO `index_translation_cache` VALUES ('7d66bfb3233375ad2bc9222b452f1e15a9cb92500d2d7ada0ec3d367f2cec954', 'zh', 'ms', 'vertu', '2026-11-13 20:36:43');
INSERT INTO `index_translation_cache` VALUES ('858d33427539afc7b6208da06ee8b4af084f7c1a2d72f2da0890624efa27897a', 'en', 'ms', 'KISDWD', '2026-11-13 11:33:45');
INSERT INTO `index_translation_cache` VALUES ('858d33427539afc7b6208da06ee8b4af084f7c1a2d72f2da0890624efa27897a', 'en', 'zh', 'KISDWD', '2026-11-13 11:33:27');
INSERT INTO `index_translation_cache` VALUES ('8a3caea14e297ac255493cf4a593a778d1a0a5b8d8b5c1f83f3297db04b969be', 'en', 'ms', '6666', '2026-11-10 05:57:29');
INSERT INTO `index_translation_cache` VALUES ('8a3caea14e297ac255493cf4a593a778d1a0a5b8d8b5c1f83f3297db04b969be', 'en', 'zh', '6666', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('9830d1fceb7b4fac9005b41ad334e3a9c0425ec1d9637fb82c9f6e18fed5672f', 'en', 'ms', 'berita baik!', '2026-11-10 05:58:17');
INSERT INTO `index_translation_cache` VALUES ('9830d1fceb7b4fac9005b41ad334e3a9c0425ec1d9637fb82c9f6e18fed5672f', 'en', 'zh', '好消息！', '2026-11-10 05:58:16');
INSERT INTO `index_translation_cache` VALUES ('af5d045769d354f16c6879fcef3c682b144fa2efd895546655dda4905e3aa4dd', 'en', 'ms', 'UUUUU', '2026-11-13 11:33:45');
INSERT INTO `index_translation_cache` VALUES ('af5d045769d354f16c6879fcef3c682b144fa2efd895546655dda4905e3aa4dd', 'en', 'zh', 'UUUUU', '2026-11-13 11:33:27');
INSERT INTO `index_translation_cache` VALUES ('b047000920fcb97add3a071a1a394b966eb4bdcde9cf12022b2631aa886f727c', 'en', 'ms', '34567', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('b047000920fcb97add3a071a1a394b966eb4bdcde9cf12022b2631aa886f727c', 'en', 'zh', '34567', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('b30412454e821ca7b2c11ac346c6f8e52346cc044ec7eb3c6e8d876ac822e9a6', 'en', 'ms', '55555', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('b30412454e821ca7b2c11ac346c6f8e52346cc044ec7eb3c6e8d876ac822e9a6', 'en', 'zh', '55555', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('d210a0e0c189a7905328945e831aaad0fbe42d6c571e95ba99067dbff768d913', 'zh', 'en', 'road damage', '2026-11-10 17:56:25');
INSERT INTO `index_translation_cache` VALUES ('d210a0e0c189a7905328945e831aaad0fbe42d6c571e95ba99067dbff768d913', 'zh', 'ms', 'kerosakan jalan', '2026-11-13 20:36:43');
INSERT INTO `index_translation_cache` VALUES ('e373dd131e3d70057c3a7458d79fa7be54ea7fecbb3689619e8b129797e6db50', 'en', 'ms', 'RESAN', '2026-11-13 11:33:45');
INSERT INTO `index_translation_cache` VALUES ('e373dd131e3d70057c3a7458d79fa7be54ea7fecbb3689619e8b129797e6db50', 'en', 'zh', 'RESAN', '2026-11-13 11:33:27');
INSERT INTO `index_translation_cache` VALUES ('f84b498b4541172a07e6ef408fb54aa71838a92537e771b5bb64466a1ed34d6a', 'en', 'ms', 'Laluan akses ke tempat kerja telah disekat.', '2026-11-10 14:09:53');
INSERT INTO `index_translation_cache` VALUES ('f84b498b4541172a07e6ef408fb54aa71838a92537e771b5bb64466a1ed34d6a', 'en', 'zh', '通往工作的路线被封锁了。', '2026-11-10 14:09:33');
INSERT INTO `index_translation_cache` VALUES ('fd7fb1d977c01e8ead8c4a91f89d69bd5741251ab294277809c12b95398be5db', 'en', 'ms', '5.34119, 100.30174', '2026-11-10 14:09:53');
INSERT INTO `index_translation_cache` VALUES ('fd7fb1d977c01e8ead8c4a91f89d69bd5741251ab294277809c12b95398be5db', 'en', 'zh', '5.34119, 100.30174', '2026-11-10 14:09:33');

-- ----------------------------
-- Table structure for localized_content
-- ----------------------------
DROP TABLE IF EXISTS `localized_content`;
CREATE TABLE `localized_content`  (
  `resource_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `resource_id` int NOT NULL,
  `locale` varchar(2) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `field_name` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `value_text` text CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  PRIMARY KEY (`resource_type`, `resource_id`, `locale`, `field_name`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of localized_content
-- ----------------------------
INSERT INTO `localized_content` VALUES ('construction', 1, 'ms', 'alternateRoute', 'Ikut arahan trafik rasmi di lokasi. Tiada laluan lencongan yang disahkan dalam simulasi ini.');
INSERT INTO `localized_content` VALUES ('construction', 1, 'ms', 'details', 'Makluman contoh untuk simulasi kursus sahaja. Bukan notis penutupan jalan rasmi.');
INSERT INTO `localized_content` VALUES ('construction', 1, 'ms', 'roadName', 'Jalan Sultan Azlan Shah');
INSERT INTO `localized_content` VALUES ('construction', 1, 'ms', 'title', 'SIMULASI: Pengurusan lorong sementara berhampiran Bayan Lepas');
INSERT INTO `localized_content` VALUES ('construction', 1, 'ms', 'zone', 'Bayan Lepas');
INSERT INTO `localized_content` VALUES ('construction', 1, 'zh', 'alternateRoute', '请遵循现场正式交通标志。本演示没有经过确认的绕行路线。');
INSERT INTO `localized_content` VALUES ('construction', 1, 'zh', 'details', '仅供课程演示的模拟通知，并非官方道路封闭公告。');
INSERT INTO `localized_content` VALUES ('construction', 1, 'zh', 'roadName', '苏丹阿兹兰沙路');
INSERT INTO `localized_content` VALUES ('construction', 1, 'zh', 'title', '演示：峇六拜附近临时车道管理');
INSERT INTO `localized_content` VALUES ('construction', 1, 'zh', 'zone', '峇六拜');

-- ----------------------------
-- Table structure for notice
-- ----------------------------
DROP TABLE IF EXISTS `notice`;
CREATE TABLE `notice`  (
  `id` int NOT NULL AUTO_INCREMENT COMMENT '主键ID',
  `title` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '公告标题',
  `content` text CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL COMMENT '公告内容',
  `time` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NULL DEFAULT NULL COMMENT '发布时间',
  PRIMARY KEY (`id` DESC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 7 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '系统公告表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of notice
-- ----------------------------
INSERT INTO `notice` VALUES (5, 'good news！', 'Welcome all new users! HHHH', '2026-11-10 05:58:03');

-- ----------------------------
-- Table structure for password_reset_token
-- ----------------------------
DROP TABLE IF EXISTS `password_reset_token`;
CREATE TABLE `password_reset_token`  (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` int NOT NULL,
  `token_hash` char(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `expires_at` datetime NOT NULL,
  `used_at` datetime NULL DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_password_reset_hash`(`token_hash` ASC) USING BTREE,
  INDEX `idx_password_reset_user`(`user_id` ASC, `created_at` ASC) USING BTREE,
  CONSTRAINT `fk_password_reset_user` FOREIGN KEY (`user_id`) REFERENCES `community_user` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of password_reset_token
-- ----------------------------

-- ----------------------------
-- Table structure for station_feedback_link
-- ----------------------------
DROP TABLE IF EXISTS `station_feedback_link`;
CREATE TABLE `station_feedback_link`  (
  `feedback_id` int NOT NULL,
  `station_code` varchar(8) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `share_public` tinyint(1) NOT NULL DEFAULT 0,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`feedback_id`) USING BTREE,
  INDEX `idx_station_feedback_code`(`station_code` ASC) USING BTREE,
  CONSTRAINT `fk_station_feedback_case` FOREIGN KEY (`feedback_id`) REFERENCES `community_feedback` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of station_feedback_link
-- ----------------------------

-- ----------------------------
-- Table structure for system_notification
-- ----------------------------
DROP TABLE IF EXISTS `system_notification`;
CREATE TABLE `system_notification`  (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `recipient_role` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `recipient_id` int NOT NULL,
  `title` varchar(160) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `body` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `target_url` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
  `is_read` tinyint(1) NOT NULL DEFAULT 0,
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_notification_inbox`(`recipient_role` ASC, `recipient_id` ASC, `is_read` ASC, `id` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 11 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of system_notification
-- ----------------------------
INSERT INTO `system_notification` VALUES (1, 'ADMIN', 2, 'New community feedback', 'Case #1: The access route to work is blocked.', '/manager/feedback?case=1', 1, '2026-11-10 13:21:24');
INSERT INTO `system_notification` VALUES (2, 'ADMIN', 2, 'New community feedback', 'Case #2: road damage', '/manager/feedback?case=2', 0, '2026-11-10 17:50:35');
INSERT INTO `system_notification` VALUES (3, 'ADMIN', 2, 'New community feedback', 'Case #3: road  damage', '/manager/feedback?case=3', 1, '2026-11-10 17:56:12');
INSERT INTO `system_notification` VALUES (4, 'ADMIN', 2, 'Resident replied', 'Case #3 received an additional reply', '/manager/feedback?case=3', 0, '2026-11-10 18:00:13');
INSERT INTO `system_notification` VALUES (5, 'ADMIN', 2, 'Resident replied', 'Case #2 received an additional reply', '/manager/feedback?case=2', 1, '2026-11-10 18:00:31');
INSERT INTO `system_notification` VALUES (6, 'USER', 7, 'Case update', 'Case #3 status: SUBMITTED', '/front/my-feedback?case=3', 1, '2026-11-10 18:02:49');
INSERT INTO `system_notification` VALUES (7, 'USER', 7, 'Case update', 'Case #3 status: CLOSED', '/front/my-feedback?case=3', 1, '2026-11-10 19:23:17');
INSERT INTO `system_notification` VALUES (8, 'USER', 7, 'Case update', 'Case #2 status: CLOSED', '/front/my-feedback?case=2', 1, '2026-11-10 19:25:01');
INSERT INTO `system_notification` VALUES (9, 'ADMIN', 2, 'Resident replied', 'Case #2 received an additional reply', '/manager/feedback?case=2', 1, '2026-11-10 19:25:34');
INSERT INTO `system_notification` VALUES (10, 'STAFF', 3, 'Resident replied', 'Case #2 received an additional reply', '/manager/feedback?case=2', 1, '2026-11-10 19:25:34');

SET FOREIGN_KEY_CHECKS = 1;
