CREATE TABLE IF NOT EXISTS `localized_content` (
  `resource_type` VARCHAR(32) NOT NULL,
  `resource_id` INT NOT NULL,
  `locale` VARCHAR(2) NOT NULL,
  `field_name` VARCHAR(40) NOT NULL,
  `value_text` TEXT NOT NULL,
  PRIMARY KEY (`resource_type`, `resource_id`, `locale`, `field_name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `feedback_locale` (
  `feedback_id` INT NOT NULL PRIMARY KEY,
  `author_locale` VARCHAR(2) NOT NULL DEFAULT 'en',
  `reply_locale` VARCHAR(2) NULL,
  CONSTRAINT `fk_feedback_locale_feedback` FOREIGN KEY (`feedback_id`)
    REFERENCES `community_feedback` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `feedback_history_locale` (
  `history_id` INT NOT NULL PRIMARY KEY,
  `note_locale` VARCHAR(2) NOT NULL DEFAULT 'en',
  CONSTRAINT `fk_feedback_history_locale` FOREIGN KEY (`history_id`)
    REFERENCES `feedback_history` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT IGNORE INTO `feedback_locale` (`feedback_id`, `author_locale`)
SELECT `id`, 'en' FROM `community_feedback`;

INSERT IGNORE INTO `feedback_history_locale` (`history_id`, `note_locale`)
SELECT `id`, 'en' FROM `feedback_history`;

INSERT IGNORE INTO `localized_content` (`resource_type`, `resource_id`, `locale`, `field_name`, `value_text`) VALUES
('construction', 1, 'zh', 'title', '演示：峇六拜附近临时车道管理'),
('construction', 1, 'zh', 'zone', '峇六拜'),
('construction', 1, 'zh', 'roadName', '苏丹阿兹兰沙路'),
('construction', 1, 'zh', 'details', '仅供课程演示的模拟通知，并非官方道路封闭公告。'),
('construction', 1, 'zh', 'alternateRoute', '请遵循现场正式交通标志。本演示没有经过确认的绕行路线。'),
('construction', 1, 'ms', 'title', 'SIMULASI: Pengurusan lorong sementara berhampiran Bayan Lepas'),
('construction', 1, 'ms', 'zone', 'Bayan Lepas'),
('construction', 1, 'ms', 'roadName', 'Jalan Sultan Azlan Shah'),
('construction', 1, 'ms', 'details', 'Makluman contoh untuk simulasi kursus sahaja. Bukan notis penutupan jalan rasmi.'),
('construction', 1, 'ms', 'alternateRoute', 'Ikut arahan trafik rasmi di lokasi. Tiada laluan lencongan yang disahkan dalam simulasi ini.'),
('construction', 2, 'zh', 'title', '演示：行人通道临时调整'),
('construction', 2, 'zh', 'zone', '双溪里蒙'),
('construction', 2, 'zh', 'roadName', '苏丹阿兹兰沙路'),
('construction', 2, 'zh', 'details', '仅供课堂模拟的行人通行调整示例。'),
('construction', 2, 'zh', 'alternateRoute', '如现场有指示，请使用标示的行人通道。'),
('construction', 2, 'ms', 'title', 'SIMULASI: Pelarasan akses pejalan kaki'),
('construction', 2, 'ms', 'zone', 'Sungai Nibong'),
('construction', 2, 'ms', 'roadName', 'Jalan Sultan Azlan Shah'),
('construction', 2, 'ms', 'details', 'Perubahan akses pejalan kaki ini hanya untuk simulasi kelas.'),
('construction', 2, 'ms', 'alternateRoute', 'Gunakan laluan pejalan kaki bertanda jika diarahkan di lokasi.');

SELECT COUNT(*) AS `localized_entries` FROM `localized_content`;