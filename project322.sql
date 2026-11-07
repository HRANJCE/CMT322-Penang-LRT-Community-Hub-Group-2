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

 Date: 06/11/2026 21:18:04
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
INSERT INTO `admin` VALUES (2, 'admin', '123', '管理员', 'http://localhost:9090/files/download/1775654317187-438e5a2c-9f03-487a-9a35-2feb9f84101f.png', 'ADMIN', '18899990012', 'admin2@xm.com');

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
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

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
  `created_at` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `username`(`username` ASC) USING BTREE,
  INDEX `idx_community_user_type`(`stakeholder_type` ASC) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of community_user
-- ----------------------------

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
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci ROW_FORMAT = Dynamic;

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
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_unicode_ci COMMENT = '系统公告表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of notice
-- ----------------------------
INSERT INTO `notice` VALUES (3, '76545678', '34567', '2026-04-08 19:39:30');
INSERT INTO `notice` VALUES (2, '55555', '555555555', '2026-04-08 19:39:13');
INSERT INTO `notice` VALUES (1, '66', '6666', '2026-04-08 19:38:48');

SET FOREIGN_KEY_CHECKS = 1;
