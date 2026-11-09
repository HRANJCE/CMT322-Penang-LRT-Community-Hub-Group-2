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

 Date: 10/11/2026 05:59:41
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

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
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '管理员表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of admin
-- ----------------------------
INSERT INTO `admin` VALUES (2, 'admin', '$2a$10$m6JxotijrgwbIR5Xz6mRP.BWzI.eL5V8cT6L.4dAdeGYX2f0JIyLG', '管理员', 'http://localhost:9090/files/download/1775654317187-438e5a2c-9f03-487a-9a35-2feb9f84101f.png', 'ADMIN', '18899990012', 'admin2@xm.com');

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
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of audit_log
-- ----------------------------
INSERT INTO `audit_log` VALUES (1, 'ADMIN', 2, 'NOTICE_CREATE', 'notice', 4, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 05:56:48');
INSERT INTO `audit_log` VALUES (2, 'ADMIN', 2, 'NOTICE_CREATE', 'notice', 5, NULL, '0:0:0:0:0:0:0:1', '2026-11-10 05:58:03');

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
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of community_feedback
-- ----------------------------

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
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of community_user
-- ----------------------------
INSERT INTO `community_user` VALUES (1, 'HRJ666', '$2a$10$V7wdBuDdQJGDfE/g91W65uZt/yt41G8u5yB79uYvC91v8YHsyPKqu', 'HRJ666', 'RESIDENT', 'USER', NULL, NULL, NULL, '2026-11-07 18:55:15');
INSERT INTO `community_user` VALUES (2, 'HRJ123', '$2a$10$j7OJ0Cub3Jw.B2Y7GjBGdO0mPYecG0TQMDuvt0bpgVvf0GxHmFO2m', 'HRJ123', 'BUSINESS', 'USER', NULL, NULL, NULL, '2026-11-07 18:56:05');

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
INSERT INTO `construction_update` VALUES (2, 'DEMO: Pedestrian access adjustment', 'Sungai Nibong', 'Jalan Sultan Azlan Shah', 'PEDESTRIAN_ACCESS', '2026-11-14 08:00:00', '2026-11-18 18:00:00', 'PLANNED', 'Illustrative pedestrian access change for classroom simulation only.', 'Use marked pedestrian paths if instructed on site.', '2026-11-06 16:37:05', '2026-11-06 16:37:05');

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
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of feedback_attachment
-- ----------------------------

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
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of feedback_history
-- ----------------------------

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
INSERT INTO `index_translation_cache` VALUES ('271b2a528d5c3a6c2fc6fcadb92515fd6989e7a9543b516556201ad5ab7a7911', 'en', 'ms', '555555555', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('271b2a528d5c3a6c2fc6fcadb92515fd6989e7a9543b516556201ad5ab7a7911', 'en', 'zh', '555555555', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('2bd563d53404ca82349d3aae31011eada88e509bf3061bbe3483506be6d8a3de', 'en', 'ms', 'Selamat datang kepada semua pengguna baharu!', '2026-11-10 05:58:17');
INSERT INTO `index_translation_cache` VALUES ('2bd563d53404ca82349d3aae31011eada88e509bf3061bbe3483506be6d8a3de', 'en', 'zh', '欢迎所有新用户！', '2026-11-10 05:58:16');
INSERT INTO `index_translation_cache` VALUES ('5fd7b21330869de9eea82f45461cb9e02963c22af316a18d7eaeeb553521c0cf', 'en', 'ms', '76545678', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('5fd7b21330869de9eea82f45461cb9e02963c22af316a18d7eaeeb553521c0cf', 'en', 'zh', '76545678', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('66535b2d2d00d12a4de02d60c2bd8af36621268757a200bcaa5bb5e63f356c82', 'en', 'ms', '66', '2026-11-10 05:57:29');
INSERT INTO `index_translation_cache` VALUES ('66535b2d2d00d12a4de02d60c2bd8af36621268757a200bcaa5bb5e63f356c82', 'en', 'zh', '66', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('68fad191752b6f48540099d479b2ca596cf1e04aaae415ee07fd6109db85d2f3', 'en', 'ms', '88888888888888', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('68fad191752b6f48540099d479b2ca596cf1e04aaae415ee07fd6109db85d2f3', 'en', 'zh', '88888888888888', '2026-11-10 05:58:25');
INSERT INTO `index_translation_cache` VALUES ('8a3caea14e297ac255493cf4a593a778d1a0a5b8d8b5c1f83f3297db04b969be', 'en', 'ms', '6666', '2026-11-10 05:57:29');
INSERT INTO `index_translation_cache` VALUES ('8a3caea14e297ac255493cf4a593a778d1a0a5b8d8b5c1f83f3297db04b969be', 'en', 'zh', '6666', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('9830d1fceb7b4fac9005b41ad334e3a9c0425ec1d9637fb82c9f6e18fed5672f', 'en', 'ms', 'berita baik!', '2026-11-10 05:58:17');
INSERT INTO `index_translation_cache` VALUES ('9830d1fceb7b4fac9005b41ad334e3a9c0425ec1d9637fb82c9f6e18fed5672f', 'en', 'zh', '好消息！', '2026-11-10 05:58:16');
INSERT INTO `index_translation_cache` VALUES ('b047000920fcb97add3a071a1a394b966eb4bdcde9cf12022b2631aa886f727c', 'en', 'ms', '34567', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('b047000920fcb97add3a071a1a394b966eb4bdcde9cf12022b2631aa886f727c', 'en', 'zh', '34567', '2026-11-10 05:56:27');
INSERT INTO `index_translation_cache` VALUES ('b30412454e821ca7b2c11ac346c6f8e52346cc044ec7eb3c6e8d876ac822e9a6', 'en', 'ms', '55555', '2026-11-10 05:58:35');
INSERT INTO `index_translation_cache` VALUES ('b30412454e821ca7b2c11ac346c6f8e52346cc044ec7eb3c6e8d876ac822e9a6', 'en', 'zh', '55555', '2026-11-10 05:56:27');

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
INSERT INTO `localized_content` VALUES ('construction', 2, 'ms', 'alternateRoute', 'Gunakan laluan pejalan kaki bertanda jika diarahkan di lokasi.');
INSERT INTO `localized_content` VALUES ('construction', 2, 'ms', 'details', 'Perubahan akses pejalan kaki ini hanya untuk simulasi kelas.');
INSERT INTO `localized_content` VALUES ('construction', 2, 'ms', 'roadName', 'Jalan Sultan Azlan Shah');
INSERT INTO `localized_content` VALUES ('construction', 2, 'ms', 'title', 'SIMULASI: Pelarasan akses pejalan kaki');
INSERT INTO `localized_content` VALUES ('construction', 2, 'ms', 'zone', 'Sungai Nibong');
INSERT INTO `localized_content` VALUES ('construction', 2, 'zh', 'alternateRoute', '如现场有指示，请使用标示的行人通道。');
INSERT INTO `localized_content` VALUES ('construction', 2, 'zh', 'details', '仅供课堂模拟的行人通行调整示例。');
INSERT INTO `localized_content` VALUES ('construction', 2, 'zh', 'roadName', '苏丹阿兹兰沙路');
INSERT INTO `localized_content` VALUES ('construction', 2, 'zh', 'title', '演示：行人通道临时调整');
INSERT INTO `localized_content` VALUES ('construction', 2, 'zh', 'zone', '双溪里蒙');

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
) ENGINE = InnoDB AUTO_INCREMENT = 6 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '系统公告表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of notice
-- ----------------------------
INSERT INTO `notice` VALUES (5, 'good news！', 'Welcome all new users!', '2026-11-10 05:58:03');
INSERT INTO `notice` VALUES (4, '88888888888888', '88888888888888', '2026-11-10 05:56:48');
INSERT INTO `notice` VALUES (3, '76545678', '34567', '2026-04-08 19:39:30');
INSERT INTO `notice` VALUES (2, '55555', '555555555', '2026-04-08 19:39:13');
INSERT INTO `notice` VALUES (1, '66', '6666', '2026-04-08 19:38:48');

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
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of password_reset_token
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
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of system_notification
-- ----------------------------

SET FOREIGN_KEY_CHECKS = 1;
