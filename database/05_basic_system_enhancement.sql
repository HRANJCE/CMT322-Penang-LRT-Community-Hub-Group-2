CREATE TABLE IF NOT EXISTS `lrt_staff` (
  `user_id` INT NOT NULL,
  `enabled` TINYINT(1) NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`user_id`),
  CONSTRAINT `fk_lrt_staff_user` FOREIGN KEY (`user_id`) REFERENCES `community_user`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `community_avatar` (
  `user_id` INT NOT NULL,
  `stored_name` VARCHAR(80) NOT NULL,
  PRIMARY KEY (`user_id`),
  CONSTRAINT `fk_community_avatar_user` FOREIGN KEY (`user_id`) REFERENCES `community_user`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `feedback_attachment` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `feedback_id` INT NOT NULL,
  `stored_name` VARCHAR(80) NOT NULL,
  `file_name` VARCHAR(180) NOT NULL,
  `mime_type` VARCHAR(40) NOT NULL,
  `file_size` INT NOT NULL,
  `uploader_role` VARCHAR(16) NOT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  INDEX `idx_attachment_case` (`feedback_id`),
  CONSTRAINT `fk_attachment_case` FOREIGN KEY (`feedback_id`) REFERENCES `community_feedback`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `feedback_assignment` (
  `feedback_id` INT NOT NULL,
  `staff_id` INT NOT NULL,
  `assigned_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`feedback_id`),
  INDEX `idx_assigned_staff` (`staff_id`),
  CONSTRAINT `fk_assigned_feedback` FOREIGN KEY (`feedback_id`) REFERENCES `community_feedback`(`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_assigned_staff` FOREIGN KEY (`staff_id`) REFERENCES `community_user`(`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `lrt_notification` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `user_id` INT NOT NULL,
  `feedback_id` INT NULL,
  `message_key` VARCHAR(70) NOT NULL,
  `is_read` TINYINT(1) NOT NULL DEFAULT 0,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  INDEX `idx_notify_user` (`user_id`,`is_read`,`id`),
  CONSTRAINT `fk_notify_user` FOREIGN KEY (`user_id`) REFERENCES `community_user`(`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_notify_feedback` FOREIGN KEY (`feedback_id`) REFERENCES `community_feedback`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `lrt_operation_log` (
  `id` INT NOT NULL AUTO_INCREMENT,
  `actor_id` INT NOT NULL,
  `actor_role` VARCHAR(16) NOT NULL,
  `action` VARCHAR(60) NOT NULL,
  `target_type` VARCHAR(40) NOT NULL,
  `target_id` INT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  INDEX `idx_operation_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS `lrt_password_reset` (
  `user_id` INT NOT NULL,
  `token_hash` CHAR(64) NOT NULL,
  `expires_at` DATETIME NOT NULL,
  `used_at` DATETIME NULL,
  PRIMARY KEY (`user_id`),
  INDEX `idx_reset_token` (`token_hash`),
  CONSTRAINT `fk_reset_user` FOREIGN KEY (`user_id`) REFERENCES `community_user`(`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

SELECT COUNT(*) AS `staff_count` FROM `lrt_staff`;
